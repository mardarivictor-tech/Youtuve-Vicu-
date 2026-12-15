package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import kotlin.math.roundToInt

/**
 * Monitors:
 * 1) Active microphone / voice-assistant sessions (e.g., Gemini Live) via
 *    [AudioManager.AudioRecordingCallback] to duck STREAM_MUSIC to the user's
 *    configured percentage (0%–50%, default 15%) and restore it 2 seconds after
 *    microphone capture stops.
 * 2) Live STREAM_MUSIC volume changes via [VOLUME_CHANGED_ACTION] with dirty-checking
 *    to avoid unnecessary UI recompositions.
 */
class GeminiDuckingMonitor(
    private val context: Context,
    private val onVolumePercentChanged: (Int) -> Unit,
    private val onDuckingStateChanged: (Boolean) -> Unit,
) {
    private val audioManager =
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var duckingEnabled: Boolean = true

    @Volatile
    private var duckTargetPercent: Int = 15

    private var isDucked: Boolean = false
    private var isMicCurrentlyActive: Boolean = false
    private var savedVolumeBeforeDuck: Int = -1
    private var lastReportedPercent: Int = -1
    private var isStarted: Boolean = false

    private val restoreRunnable = Runnable {
        if (!isMicCurrentlyActive) {
            restoreSavedVolume()
        }
    }

    private val recordingCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
            val activeList = configs.orEmpty()
            val micActive = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                activeList.any { !it.isClientSilenced }
            } else {
                activeList.isNotEmpty()
            }
            handleMicStateChanged(micActive)
        }
    }

    private val volumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val streamType = intent?.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1) ?: -1
            if (streamType == -1 || streamType == AudioManager.STREAM_MUSIC) {
                reportVolumeIfChanged()
            }
        }
    }

    fun start() {
        if (isStarted) return
        isStarted = true

        audioManager.registerAudioRecordingCallback(recordingCallback, mainHandler)

        val filter = IntentFilter(VOLUME_CHANGED_ACTION)
        ContextCompat.registerReceiver(
            context,
            volumeReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )

        reportVolumeIfChanged(force = true)

        val initialActive = audioManager.activeRecordingConfigurations.orEmpty().let { list ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                list.any { !it.isClientSilenced }
            } else {
                list.isNotEmpty()
            }
        }
        if (initialActive) {
            handleMicStateChanged(true)
        }
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        mainHandler.removeCallbacks(restoreRunnable)
        restoreSavedVolume()
        try {
            audioManager.unregisterAudioRecordingCallback(recordingCallback)
        } catch (_: Exception) {
        }
        try {
            context.unregisterReceiver(volumeReceiver)
        } catch (_: Exception) {
        }
    }

    fun updateSettings(enabled: Boolean, targetPercent: Int) {
        val clamped = targetPercent.coerceIn(0, 50)
        duckingEnabled = enabled
        duckTargetPercent = clamped

        mainHandler.post {
            if (!enabled && isDucked) {
                mainHandler.removeCallbacks(restoreRunnable)
                restoreSavedVolume()
            } else if (enabled && isMicCurrentlyActive) {
                applyDucking(updateEvenIfDucked = true)
            }
        }
    }

    fun getCurrentVolumePercent(): Int {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return ((current.toFloat() / max.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
    }

    fun setVolumePercent(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val targetIndex = ((clamped / 100f) * max).roundToInt().coerceIn(0, max)
        if (targetIndex != current) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
        }
        if (isDucked) {
            savedVolumeBeforeDuck = targetIndex
        }
        reportVolumeIfChanged()
    }

    fun stepVolumeUp() {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val next = (current + 1).coerceAtMost(max)
        if (next != current) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
        }
        if (isDucked) {
            savedVolumeBeforeDuck = next
        }
        reportVolumeIfChanged()
    }

    fun stepVolumeDown() {
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val next = (current - 1).coerceAtLeast(0)
        if (next != current) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
        }
        if (isDucked) {
            savedVolumeBeforeDuck = next
        }
        reportVolumeIfChanged()
    }

    private fun reportVolumeIfChanged(force: Boolean = false) {
        val percent = getCurrentVolumePercent()
        if (force || percent != lastReportedPercent) {
            lastReportedPercent = percent
            onVolumePercentChanged(percent)
        }
    }

    private fun handleMicStateChanged(micActive: Boolean) {
        isMicCurrentlyActive = micActive
        if (micActive) {
            mainHandler.removeCallbacks(restoreRunnable)
            if (duckingEnabled) {
                applyDucking(updateEvenIfDucked = false)
            }
        } else {
            if (isDucked) {
                mainHandler.removeCallbacks(restoreRunnable)
                mainHandler.postDelayed(restoreRunnable, RESTORE_DELAY_MS)
            }
        }
    }

    private fun applyDucking(updateEvenIfDucked: Boolean) {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val targetIndex = ((duckTargetPercent / 100f) * max).roundToInt().coerceIn(0, max)

        if (!isDucked) {
            savedVolumeBeforeDuck = current
            if (targetIndex < current) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetIndex, 0)
            }
            isDucked = true
            onDuckingStateChanged(true)
            reportVolumeIfChanged()
        } else if (updateEvenIfDucked) {
            val cappedTarget = if (savedVolumeBeforeDuck >= 0) {
                targetIndex.coerceAtMost(savedVolumeBeforeDuck)
            } else {
                targetIndex
            }
            if (cappedTarget != current) {
                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, cappedTarget, 0)
            }
            reportVolumeIfChanged()
        }
    }

    private fun restoreSavedVolume() {
        if (!isDucked) return
        val restoreIndex = savedVolumeBeforeDuck
        isDucked = false
        savedVolumeBeforeDuck = -1
        if (restoreIndex >= 0) {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            audioManager.setStreamVolume(
                AudioManager.STREAM_MUSIC,
                restoreIndex.coerceIn(0, max),
                0,
            )
        }
        onDuckingStateChanged(false)
        reportVolumeIfChanged()
    }

    companion object {
        private const val VOLUME_CHANGED_ACTION = "android.media.VOLUME_CHANGED_ACTION"
        private const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        private const val RESTORE_DELAY_MS = 2000L
    }
}
