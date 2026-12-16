package com.example.service

import com.example.data.SmartMediaSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PlayerDisplayMode {
    COMPACT,
    EXPANDED,
    FULLSCREEN,
}

data class MediaControlUiState(
    val isServiceRunning: Boolean = false,
    val isWebViewLoaded: Boolean = false,
    val isPlaying: Boolean = false,
    val hasActiveVideo: Boolean = false,
    val isPageLoading: Boolean = false,
    val isNativeFullscreen: Boolean = false,
    val currentTitle: String = "",
    val currentUrl: String = SmartMediaSettings.DEFAULT_YOUTUBE_URL,
    val currentVolumePercent: Int = 50,
    val geminiDuckVolumePercent: Int = 15,
    val autoPauseOnCall: Boolean = true,
    val geminiVolumeDucking: Boolean = true,
    val autoLoopVideo: Boolean = false,
    val autoStartOnBoot: Boolean = true,
    val isGeminiDuckingActive: Boolean = false,
    val isCallPausedActive: Boolean = false,
    val hasPhoneStatePermission: Boolean = false,
    val hasNotificationPermission: Boolean = true,
)

object MediaControlStateHolder {
    private val _state = MutableStateFlow(MediaControlUiState())
    val state: StateFlow<MediaControlUiState> = _state.asStateFlow()

    fun update(transform: (MediaControlUiState) -> MediaControlUiState) {
        _state.update(transform)
    }
}
