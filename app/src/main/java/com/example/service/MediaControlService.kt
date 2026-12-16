package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.MutableContextWrapper
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.SettingsRepository
import com.example.data.SmartMediaSettings
import com.example.player.BackgroundYouTubeWebView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Persistent mediaPlayback Foreground Service that owns:
 * - [BackgroundYouTubeWebView] so YouTube keeps playing when minimized or screen-locked
 * - [PowerManager.PARTIAL_WAKE_LOCK] to prevent CPU sleep during audio playback
 * - [CallStateMonitor] to pause on RINGING/OFFHOOK and resume 1.5s after IDLE
 * - [GeminiDuckingMonitor] to duck STREAM_MUSIC when Gemini Live / mic activates
 *   and restore 2s after mic stops
 */
class MediaControlService : Service(), BackgroundYouTubeWebView.PlaybackListener {

    inner class LocalBinder : Binder() {
        fun getService(): MediaControlService = this@MediaControlService
    }

    private val binder = LocalBinder()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var callStateMonitor: CallStateMonitor
    private lateinit var duckingMonitor: GeminiDuckingMonitor

    private var wakeLock: PowerManager.WakeLock? = null
    private var webView: BackgroundYouTubeWebView? = null

    private var currentSettings: SmartMediaSettings = SmartMediaSettings()
    private var wasPlayingBeforeCall: Boolean = false
    private var initialUrlLoaded: Boolean = false

    private val resumeAfterCallRunnable = Runnable {
        if (wasPlayingBeforeCall) {
            wasPlayingBeforeCall = false
            MediaControlStateHolder.update { it.copy(isCallPausedActive = false) }
            webView?.playVideo()
            updateNotification()
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        com.example.diagnostics.PlaybackDiagnostics.init(applicationContext)
        com.example.diagnostics.PlaybackDiagnostics.log("SVC", "MediaControlService.onCreate")

        settingsRepository = SettingsRepository(applicationContext)
        createNotificationChannel()
        acquireWakeLock()

        duckingMonitor = GeminiDuckingMonitor(
            context = applicationContext,
            onVolumePercentChanged = { percent ->
                MediaControlStateHolder.update { it.copy(currentVolumePercent = percent) }
            },
            onDuckingStateChanged = { isDucking ->
                MediaControlStateHolder.update { it.copy(isGeminiDuckingActive = isDucking) }
                updateNotification()
            },
        ).also { it.start() }

        callStateMonitor = CallStateMonitor(
            context = applicationContext,
            onCallActive = ::handleCallStarted,
            onCallIdle = ::handleCallEnded,
        ).also { it.start() }

        MediaControlStateHolder.update {
            it.copy(
                isServiceRunning = true,
                isWebViewLoaded = webView != null,
                currentVolumePercent = duckingMonitor.getCurrentVolumePercent(),
                hasPhoneStatePermission = callStateMonitor.hasPermission(),
                hasNotificationPermission = hasNotificationPermission(),
            )
        }

        // Observe persisted settings cleanly without forcing heavy WebView homepage load on cold start
        serviceScope.launch {
            settingsRepository.settingsFlow.collectLatest { settings ->
                currentSettings = settings
                duckingMonitor.updateSettings(
                    enabled = settings.geminiVolumeDucking,
                    targetPercent = settings.geminiDuckVolumePercent,
                )
                webView?.setLoopEnabled(settings.autoLoopVideo)
                MediaControlStateHolder.update {
                    it.copy(
                        autoPauseOnCall = settings.autoPauseOnCall,
                        geminiVolumeDucking = settings.geminiVolumeDucking,
                        geminiDuckVolumePercent = settings.geminiDuckVolumePercent,
                        autoLoopVideo = settings.autoLoopVideo,
                        autoStartOnBoot = settings.autoStartOnBoot,
                    )
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInForegroundCompat()

        when (intent?.action) {
            ACTION_STOP_SERVICE -> {
                stopSelfCleanly()
                return START_NOT_STICKY
            }
            ACTION_PLAY_PAUSE -> togglePlayPause()
            ACTION_REWIND -> seekBy(-10)
            ACTION_FORWARD -> seekBy(10)
            ACTION_STOP_PLAYBACK -> stopPlayback()
            ACTION_TOGGLE_LOOP -> toggleLoop()
            ACTION_LOAD_QUERY -> {
                val query = intent.getStringExtra(EXTRA_QUERY).orEmpty()
                if (query.isNotBlank()) loadSearchOrUrl(query)
            }
            ACTION_REFRESH_PERMISSIONS -> refreshPermissions()
            else -> updateNotification()
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onDestroy() {
        mainHandler.removeCallbacks(resumeAfterCallRunnable)
        callStateMonitor.stop()
        duckingMonitor.stop()
        webView?.destroySafely()
        webView = null
        releaseWakeLock()
        serviceScope.cancel()
        activeInstance = null

        MediaControlStateHolder.update {
            it.copy(
                isServiceRunning = false,
                isWebViewLoaded = false,
                isPlaying = false,
                hasActiveVideo = false,
                isPageLoading = false,
                isNativeFullscreen = false,
                isGeminiDuckingActive = false,
                isCallPausedActive = false,
            )
        }
        super.onDestroy()
    }

    // --- Public controls used by UI / ViewModel ---

    fun getPlayerWebView(): BackgroundYouTubeWebView? = webView

    fun setPlayerDisplayMode(mode: PlayerDisplayMode) {
        webView?.setDisplayMode(mode)
    }

    fun navigateWebViewBack(): Boolean {
        return webView?.navigateBackIfPossible() ?: false
    }

    fun requestVideoFullscreen() {
        webView?.requestVideoFullscreen()
    }

    fun exitNativeFullscreen() {
        webView?.exitNativeFullscreen()
    }

    private fun ensureWebView(): BackgroundYouTubeWebView {
        webView?.let { return it }
        val wrappedContext = MutableContextWrapper(applicationContext)
        return BackgroundYouTubeWebView(wrappedContext, this).also { created ->
            created.setLoopEnabled(currentSettings.autoLoopVideo)
            webView = created
            MediaControlStateHolder.update { it.copy(isWebViewLoaded = true) }
        }
    }

    fun loadSearchOrUrl(rawInput: String, autoPlayOnLoad: Boolean = false) {
        val view = ensureWebView()
        initialUrlLoaded = true
        view.loadYouTubeInput(rawInput, autoPlayOnLoad = autoPlayOnLoad)
    }

    fun reloadPlayer() {
        val view = webView
        if (view != null) {
            view.reload()
        } else {
            loadSearchOrUrl(currentSettings.lastUrl)
        }
    }

    fun togglePlayPause() {
        mainHandler.removeCallbacks(resumeAfterCallRunnable)
        wasPlayingBeforeCall = false
        val view = webView
        if (view == null) {
            loadSearchOrUrl(currentSettings.lastUrl, autoPlayOnLoad = true)
        } else {
            view.togglePlayPause()
        }
    }

    fun seekBy(deltaSeconds: Int) {
        webView?.seekBySeconds(deltaSeconds)
    }

    fun stopPlayback() {
        mainHandler.removeCallbacks(resumeAfterCallRunnable)
        wasPlayingBeforeCall = false
        MediaControlStateHolder.update { it.copy(isCallPausedActive = false) }
        webView?.stopVideo()
    }

    fun toggleLoop() {
        val next = !currentSettings.autoLoopVideo
        setAutoLoop(next)
    }

    fun setAutoLoop(enabled: Boolean) {
        webView?.setLoopEnabled(enabled)
        serviceScope.launch {
            settingsRepository.setAutoLoopVideo(enabled)
        }
    }

    fun setAutoPauseOnCall(enabled: Boolean) {
        if (!enabled) {
            mainHandler.removeCallbacks(resumeAfterCallRunnable)
            wasPlayingBeforeCall = false
            MediaControlStateHolder.update { it.copy(isCallPausedActive = false) }
        }
        serviceScope.launch {
            settingsRepository.setAutoPauseOnCall(enabled)
        }
    }

    fun setGeminiVolumeDucking(enabled: Boolean) {
        duckingMonitor.updateSettings(enabled, currentSettings.geminiDuckVolumePercent)
        serviceScope.launch {
            settingsRepository.setGeminiVolumeDucking(enabled)
        }
    }

    fun setGeminiDuckVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(0, 50)
        duckingMonitor.updateSettings(currentSettings.geminiVolumeDucking, clamped)
        serviceScope.launch {
            settingsRepository.setGeminiDuckVolumePercent(clamped)
        }
    }

    fun setAutoStartOnBoot(enabled: Boolean) {
        serviceScope.launch {
            settingsRepository.setAutoStartOnBoot(enabled)
        }
    }

    fun setVolumePercent(percent: Int) {
        duckingMonitor.setVolumePercent(percent)
    }

    fun stepVolumeUp() {
        duckingMonitor.stepVolumeUp()
    }

    fun stepVolumeDown() {
        duckingMonitor.stepVolumeDown()
    }

    fun refreshPermissions() {
        callStateMonitor.stop()
        callStateMonitor.start()
        MediaControlStateHolder.update {
            it.copy(
                hasPhoneStatePermission = callStateMonitor.hasPermission(),
                hasNotificationPermission = hasNotificationPermission(),
            )
        }
        updateNotification()
    }

    fun stopSelfCleanly() {
        webView?.stopVideo()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    // --- Call Handling (Pause on RINGING/OFFHOOK, resume 1.5s after IDLE) ---

    private fun handleCallStarted() {
        mainHandler.removeCallbacks(resumeAfterCallRunnable)
        if (!currentSettings.autoPauseOnCall) return

        val currentlyPlaying = MediaControlStateHolder.state.value.isPlaying
        if (currentlyPlaying) {
            wasPlayingBeforeCall = true
            MediaControlStateHolder.update { it.copy(isCallPausedActive = true) }
            webView?.pauseVideo()
            updateNotification()
        }
    }

    private fun handleCallEnded() {
        if (!wasPlayingBeforeCall) {
            MediaControlStateHolder.update { it.copy(isCallPausedActive = false) }
            updateNotification()
            return
        }
        mainHandler.removeCallbacks(resumeAfterCallRunnable)
        mainHandler.postDelayed(resumeAfterCallRunnable, CALL_RESUME_DELAY_MS)
    }

    // --- BackgroundYouTubeWebView.PlaybackListener ---

    override fun onPlaybackStateChanged(
        isPlaying: Boolean,
        hasVideo: Boolean,
        title: String,
        url: String,
    ) {
        val prev = MediaControlStateHolder.state.value
        val resolvedUrl = if (url.isNotBlank()) url else prev.currentUrl
        if (prev.isPlaying == isPlaying &&
            prev.hasActiveVideo == hasVideo &&
            prev.currentTitle == title &&
            prev.currentUrl == resolvedUrl
        ) {
            return
        }
        val changedNotification = prev.isPlaying != isPlaying || prev.currentTitle != title
        MediaControlStateHolder.update {
            it.copy(
                isPlaying = isPlaying,
                hasActiveVideo = hasVideo,
                currentTitle = title,
                currentUrl = resolvedUrl,
            )
        }
        if (url.startsWith("https://m.youtube.com/watch") && url != currentSettings.lastUrl) {
            serviceScope.launch { settingsRepository.setLastUrl(url) }
        }
        if (changedNotification) {
            updateNotification()
        }
    }

    override fun onLoadingChanged(isLoading: Boolean, url: String) {
        val prev = MediaControlStateHolder.state.value
        val resolvedUrl = if (url.isNotBlank()) url else prev.currentUrl
        if (prev.isPageLoading == isLoading && prev.currentUrl == resolvedUrl) return
        MediaControlStateHolder.update {
            it.copy(
                isPageLoading = isLoading,
                currentUrl = resolvedUrl,
            )
        }
    }

    override fun onNativeFullscreenChanged(isFullscreen: Boolean) {
        MediaControlStateHolder.update { it.copy(isNativeFullscreen = isFullscreen) }
    }

    // --- Foreground Notification & WakeLock ---

    private fun startInForegroundCompat() {
        val notification = buildNotification()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification())
    }

    private fun buildNotification(): Notification {
        val uiState = MediaControlStateHolder.state.value

        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val statusLine = when {
            uiState.isCallPausedActive -> getString(R.string.notification_call_paused)
            uiState.isGeminiDuckingActive -> getString(R.string.notification_ducking)
            uiState.isPlaying -> uiState.currentTitle.ifBlank { getString(R.string.notification_playing) }
            else -> getString(R.string.notification_paused)
        }

        val rewindAction = NotificationCompat.Action(
            android.R.drawable.ic_media_rew,
            getString(R.string.control_rewind),
            serviceActionPendingIntent(ACTION_REWIND, 101),
        )
        val playPauseAction = NotificationCompat.Action(
            if (uiState.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
            if (uiState.isPlaying) getString(R.string.cd_pause) else getString(R.string.cd_play),
            serviceActionPendingIntent(ACTION_PLAY_PAUSE, 102),
        )
        val forwardAction = NotificationCompat.Action(
            android.R.drawable.ic_media_ff,
            getString(R.string.control_forward),
            serviceActionPendingIntent(ACTION_FORWARD, 103),
        )
        val stopAction = NotificationCompat.Action(
            android.R.drawable.ic_menu_close_clear_cancel,
            getString(R.string.control_stop),
            serviceActionPendingIntent(ACTION_STOP_SERVICE, 104),
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_media)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(statusLine)
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(rewindAction)
            .addAction(playPauseAction)
            .addAction(forwardAction)
            .addAction(stopAction)
            .build()
    }

    private fun serviceActionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, MediaControlService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        if (wakeLock?.isHeld == true) return
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "SmartMediaControl::BackgroundPlaybackWakeLock",
        ).apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {
        } finally {
            wakeLock = null
        }
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    companion object {
        const val CHANNEL_ID = "smart_media_playback_channel"
        const val NOTIFICATION_ID = 4201
        private const val CALL_RESUME_DELAY_MS = 1500L

        const val ACTION_START = "com.example.action.START"
        const val ACTION_STOP_SERVICE = "com.example.action.STOP_SERVICE"
        const val ACTION_PLAY_PAUSE = "com.example.action.PLAY_PAUSE"
        const val ACTION_REWIND = "com.example.action.REWIND"
        const val ACTION_FORWARD = "com.example.action.FORWARD"
        const val ACTION_STOP_PLAYBACK = "com.example.action.STOP_PLAYBACK"
        const val ACTION_TOGGLE_LOOP = "com.example.action.TOGGLE_LOOP"
        const val ACTION_LOAD_QUERY = "com.example.action.LOAD_QUERY"
        const val ACTION_REFRESH_PERMISSIONS = "com.example.action.REFRESH_PERMISSIONS"
        const val EXTRA_QUERY = "extra_query"

        @Volatile
        var activeInstance: MediaControlService? = null
            private set

        fun startService(context: Context, action: String = ACTION_START) {
            val intent = Intent(context, MediaControlService::class.java).apply {
                this.action = action
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopService(context: Context) {
            val instance = activeInstance
            if (instance != null) {
                instance.stopSelfCleanly()
            } else {
                context.stopService(Intent(context, MediaControlService::class.java))
            }
        }
    }
}
