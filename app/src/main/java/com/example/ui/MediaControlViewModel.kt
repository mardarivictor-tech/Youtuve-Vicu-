package com.example.ui

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SettingsRepository
import com.example.service.MediaControlService
import com.example.service.MediaControlStateHolder
import com.example.service.MediaControlUiState
import com.example.service.PlayerDisplayMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class MediaControlViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val settingsRepository = SettingsRepository(appContext)
    private val audioManager =
        appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _isSettingsOpen = MutableStateFlow(false)
    val isSettingsOpen: StateFlow<Boolean> = _isSettingsOpen.asStateFlow()

    private val _displayMode = MutableStateFlow(PlayerDisplayMode.COMPACT)
    val displayMode: StateFlow<PlayerDisplayMode> = _displayMode.asStateFlow()

    private var modeBeforeFullscreen: PlayerDisplayMode = PlayerDisplayMode.COMPACT

    val uiState: StateFlow<MediaControlUiState> = combine(
        MediaControlStateHolder.state,
        settingsRepository.settingsFlow,
    ) { serviceState, settings ->
        serviceState.copy(
            autoPauseOnCall = settings.autoPauseOnCall,
            geminiVolumeDucking = settings.geminiVolumeDucking,
            geminiDuckVolumePercent = settings.geminiDuckVolumePercent,
            autoLoopVideo = settings.autoLoopVideo,
            autoStartOnBoot = settings.autoStartOnBoot,
            currentVolumePercent = if (serviceState.isServiceRunning) {
                serviceState.currentVolumePercent
            } else {
                readSystemVolumePercent()
            },
            hasPhoneStatePermission = checkPhoneStatePermission(),
            hasNotificationPermission = checkNotificationPermission(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MediaControlUiState(
            currentVolumePercent = readSystemVolumePercent(),
            hasPhoneStatePermission = checkPhoneStatePermission(),
            hasNotificationPermission = checkNotificationPermission(),
        ),
    )

    fun startServiceIfNeeded() {
        if (MediaControlService.activeInstance == null) {
            MediaControlService.startService(appContext)
        }
    }

    fun startService() {
        MediaControlService.startService(appContext)
    }

    fun stopService() {
        MediaControlService.stopService(appContext)
    }

    fun onSearchQueryChange(newValue: String) {
        _searchQuery.value = newValue
    }

    fun clearSearchQuery() {
        _searchQuery.value = ""
    }

    fun submitSearch() {
        loadQuery(_searchQuery.value.trim())
    }

    fun loadQuery(query: String) {
        val service = MediaControlService.activeInstance
        if (service != null) {
            service.loadSearchOrUrl(query)
        } else {
            val intent = android.content.Intent(appContext, MediaControlService::class.java).apply {
                action = MediaControlService.ACTION_LOAD_QUERY
                putExtra(MediaControlService.EXTRA_QUERY, query)
            }
            ContextCompat.startForegroundService(appContext, intent)
        }
    }

    fun expandPlayer() {
        com.example.diagnostics.PlaybackDiagnostics.log("VM", "expandPlayer (from=${_displayMode.value}, loaded=${uiState.value.isWebViewLoaded}, playing=${uiState.value.isPlaying})")
        val service = MediaControlService.activeInstance
        if (service == null) {
            loadQuery("")
        } else if (!uiState.value.isWebViewLoaded) {
            service.loadSearchOrUrl("")
        }
        MediaControlService.activeInstance?.setPlayerDisplayMode(PlayerDisplayMode.EXPANDED)
        _displayMode.value = PlayerDisplayMode.EXPANDED
    }

    fun collapsePlayer() {
        com.example.diagnostics.PlaybackDiagnostics.log("VM", "collapsePlayer (from=${_displayMode.value}, playing=${uiState.value.isPlaying})")
        MediaControlService.activeInstance?.exitNativeFullscreen()
        MediaControlService.activeInstance?.setPlayerDisplayMode(PlayerDisplayMode.COMPACT)
        _displayMode.value = PlayerDisplayMode.COMPACT
    }

    fun enterFullscreen() {
        com.example.diagnostics.PlaybackDiagnostics.log("VM", "enterFullscreen (from=${_displayMode.value}, playing=${uiState.value.isPlaying})")
        if (_displayMode.value != PlayerDisplayMode.FULLSCREEN) {
            modeBeforeFullscreen = _displayMode.value
        }
        val service = MediaControlService.activeInstance
        if (service == null) {
            loadQuery("")
        } else if (!uiState.value.isWebViewLoaded) {
            service.loadSearchOrUrl("")
        }
        MediaControlService.activeInstance?.setPlayerDisplayMode(PlayerDisplayMode.FULLSCREEN)
        _displayMode.value = PlayerDisplayMode.FULLSCREEN
    }

    fun exitFullscreen() {
        com.example.diagnostics.PlaybackDiagnostics.log("VM", "exitFullscreen (to=$modeBeforeFullscreen, playing=${uiState.value.isPlaying})")
        MediaControlService.activeInstance?.exitNativeFullscreen()
        val target = if (modeBeforeFullscreen == PlayerDisplayMode.EXPANDED) {
            PlayerDisplayMode.EXPANDED
        } else {
            PlayerDisplayMode.COMPACT
        }
        MediaControlService.activeInstance?.setPlayerDisplayMode(target)
        _displayMode.value = target
    }

    fun navigateWebViewBack(): Boolean {
        return MediaControlService.activeInstance?.navigateWebViewBack() ?: false
    }

    fun togglePlayPause() {
        com.example.diagnostics.PlaybackDiagnostics.log("VM", "togglePlayPause (mode=${_displayMode.value}, uiPlaying=${uiState.value.isPlaying})")
        val service = MediaControlService.activeInstance
        if (service != null) {
            service.togglePlayPause()
        } else {
            startService()
        }
    }

    fun rewind10s() {
        MediaControlService.activeInstance?.seekBy(-10)
    }

    fun forward10s() {
        MediaControlService.activeInstance?.seekBy(10)
    }

    fun stopPlayback() {
        MediaControlService.activeInstance?.stopPlayback()
    }

    fun toggleLoop() {
        val next = !uiState.value.autoLoopVideo
        setAutoLoopVideo(next)
    }

    fun setVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        val service = MediaControlService.activeInstance
        if (service != null) {
            service.setVolumePercent(clamped)
        } else {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val idx = ((clamped / 100f) * max).roundToInt().coerceIn(0, max)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, idx, 0)
            MediaControlStateHolder.update { it.copy(currentVolumePercent = readSystemVolumePercent()) }
        }
    }

    fun stepVolumeUp() {
        val service = MediaControlService.activeInstance
        if (service != null) {
            service.stepVolumeUp()
        } else {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (cur + 1).coerceAtMost(max), 0)
            MediaControlStateHolder.update { it.copy(currentVolumePercent = readSystemVolumePercent()) }
        }
    }

    fun stepVolumeDown() {
        val service = MediaControlService.activeInstance
        if (service != null) {
            service.stepVolumeDown()
        } else {
            val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (cur - 1).coerceAtLeast(0), 0)
            MediaControlStateHolder.update { it.copy(currentVolumePercent = readSystemVolumePercent()) }
        }
    }

    fun setGeminiDuckVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(0, 50)
        val service = MediaControlService.activeInstance
        if (service != null) {
            service.setGeminiDuckVolumePercent(clamped)
        } else {
            viewModelScope.launch { settingsRepository.setGeminiDuckVolumePercent(clamped) }
        }
    }

    fun setAutoPauseOnCall(enabled: Boolean) {
        val service = MediaControlService.activeInstance
        if (service != null) {
            service.setAutoPauseOnCall(enabled)
        } else {
            viewModelScope.launch { settingsRepository.setAutoPauseOnCall(enabled) }
        }
    }

    fun setGeminiVolumeDucking(enabled: Boolean) {
        val service = MediaControlService.activeInstance
        if (service != null) {
            service.setGeminiVolumeDucking(enabled)
        } else {
            viewModelScope.launch { settingsRepository.setGeminiVolumeDucking(enabled) }
        }
    }

    fun setAutoLoopVideo(enabled: Boolean) {
        val service = MediaControlService.activeInstance
        if (service != null) {
            service.setAutoLoop(enabled)
        } else {
            viewModelScope.launch { settingsRepository.setAutoLoopVideo(enabled) }
        }
    }

    fun setAutoStartOnBoot(enabled: Boolean) {
        val service = MediaControlService.activeInstance
        if (service != null) {
            service.setAutoStartOnBoot(enabled)
        } else {
            viewModelScope.launch { settingsRepository.setAutoStartOnBoot(enabled) }
        }
    }

    fun reloadPlayer() {
        MediaControlService.activeInstance?.reloadPlayer()
    }

    fun onPermissionsUpdated() {
        MediaControlService.activeInstance?.refreshPermissions()
        MediaControlStateHolder.update {
            it.copy(
                hasPhoneStatePermission = checkPhoneStatePermission(),
                hasNotificationPermission = checkNotificationPermission(),
            )
        }
    }

    fun openSettings() {
        _isSettingsOpen.value = true
    }

    fun closeSettings() {
        _isSettingsOpen.value = false
    }

    private fun readSystemVolumePercent(): Int {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return ((current.toFloat() / max.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }

    private fun checkPhoneStatePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.READ_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun checkNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }
}
