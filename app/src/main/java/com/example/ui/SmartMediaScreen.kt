package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.PlayerDisplayMode
import com.example.ui.components.AutomationSystemCard
import com.example.ui.components.CircularMediaControlsRow
import com.example.ui.components.EmbeddedYouTubePlayerCard
import com.example.ui.components.ExpandedYouTubeOverlay
import com.example.ui.components.FullscreenVideoOverlay
import com.example.ui.components.ServiceControlPillButton
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.components.TopHeaderBar
import com.example.ui.components.VolumeControlCard
import com.example.ui.components.YouTubeSearchBar
import com.example.ui.theme.SmcBackground
import com.example.ui.theme.SmcBackgroundGradientTop

@Composable
fun SmartMediaScreen(
    viewModel: MediaControlViewModel,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val isSettingsOpen by viewModel.isSettingsOpen.collectAsStateWithLifecycle()
    val displayMode by viewModel.displayMode.collectAsStateWithLifecycle()

    val isFullscreenActive =
        displayMode == PlayerDisplayMode.FULLSCREEN || state.isNativeFullscreen
    val isExpandedActive =
        !isFullscreenActive && displayMode == PlayerDisplayMode.EXPANDED
    val isCompactHostingWebView = !isFullscreenActive && !isExpandedActive

    Box(modifier = modifier.fillMaxSize()) {
        // Main Smart Media Control Dashboard (layout & controls preserved unchanged)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(SmcBackgroundGradientTop, SmcBackground, SmcBackground),
                    ),
                )
                .windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val isWideScreen = maxWidth >= 720.dp

                if (isWideScreen) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 1120.dp)
                            .align(Alignment.TopCenter)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 24.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        TopHeaderBar(
                            isServiceRunning = state.isServiceRunning,
                            onSettingsClick = viewModel::openSettings,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(20.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                modifier = Modifier.weight(1.1f),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                YouTubeSearchBar(
                                    query = searchQuery,
                                    onQueryChange = viewModel::onSearchQueryChange,
                                    onClear = viewModel::clearSearchQuery,
                                    onSubmit = viewModel::submitSearch,
                                )
                                EmbeddedYouTubePlayerCard(
                                    isServiceRunning = state.isServiceRunning,
                                    isWebViewLoaded = state.isWebViewLoaded,
                                    isHostingWebView = isCompactHostingWebView,
                                    isPageLoading = state.isPageLoading,
                                    isPlaying = state.isPlaying,
                                    currentTitle = state.currentTitle,
                                    onStartService = viewModel::startService,
                                    onQuickLoad = viewModel::loadQuery,
                                    onExpandClick = viewModel::expandPlayer,
                                    onFullscreenClick = viewModel::enterFullscreen,
                                )
                                CircularMediaControlsRow(
                                    isPlaying = state.isPlaying,
                                    isLoopEnabled = state.autoLoopVideo,
                                    onToggleLoop = viewModel::toggleLoop,
                                    onRewind10s = viewModel::rewind10s,
                                    onTogglePlayPause = viewModel::togglePlayPause,
                                    onForward10s = viewModel::forward10s,
                                    onStop = viewModel::stopPlayback,
                                )
                            }

                            Column(
                                modifier = Modifier.weight(0.9f),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                VolumeControlCard(
                                    volumePercent = state.currentVolumePercent,
                                    isGeminiDuckingActive = state.isGeminiDuckingActive,
                                    onVolumeChange = viewModel::setVolumePercent,
                                    onVolumeDown = viewModel::stepVolumeDown,
                                    onVolumeUp = viewModel::stepVolumeUp,
                                )
                                AutomationSystemCard(
                                    geminiDuckVolumePercent = state.geminiDuckVolumePercent,
                                    autoPauseOnCall = state.autoPauseOnCall,
                                    geminiVolumeDucking = state.geminiVolumeDucking,
                                    autoLoopVideo = state.autoLoopVideo,
                                    isCallPausedActive = state.isCallPausedActive,
                                    onGeminiVolumeChange = viewModel::setGeminiDuckVolumePercent,
                                    onAutoPauseOnCallChange = viewModel::setAutoPauseOnCall,
                                    onGeminiVolumeDuckingChange = viewModel::setGeminiVolumeDucking,
                                    onAutoLoopVideoChange = viewModel::setAutoLoopVideo,
                                )
                                ServiceControlPillButton(
                                    isServiceRunning = state.isServiceRunning,
                                    onStopService = viewModel::stopService,
                                    onStartService = viewModel::startService,
                                )
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 560.dp)
                            .align(Alignment.TopCenter)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        TopHeaderBar(
                            isServiceRunning = state.isServiceRunning,
                            onSettingsClick = viewModel::openSettings,
                        )

                        YouTubeSearchBar(
                            query = searchQuery,
                            onQueryChange = viewModel::onSearchQueryChange,
                            onClear = viewModel::clearSearchQuery,
                            onSubmit = viewModel::submitSearch,
                        )

                        EmbeddedYouTubePlayerCard(
                            isServiceRunning = state.isServiceRunning,
                            isWebViewLoaded = state.isWebViewLoaded,
                            isHostingWebView = isCompactHostingWebView,
                            isPageLoading = state.isPageLoading,
                            isPlaying = state.isPlaying,
                            currentTitle = state.currentTitle,
                            onStartService = viewModel::startService,
                            onQuickLoad = viewModel::loadQuery,
                            onExpandClick = viewModel::expandPlayer,
                            onFullscreenClick = viewModel::enterFullscreen,
                        )

                        CircularMediaControlsRow(
                            isPlaying = state.isPlaying,
                            isLoopEnabled = state.autoLoopVideo,
                            onToggleLoop = viewModel::toggleLoop,
                            onRewind10s = viewModel::rewind10s,
                            onTogglePlayPause = viewModel::togglePlayPause,
                            onForward10s = viewModel::forward10s,
                            onStop = viewModel::stopPlayback,
                        )

                        VolumeControlCard(
                            volumePercent = state.currentVolumePercent,
                            isGeminiDuckingActive = state.isGeminiDuckingActive,
                            onVolumeChange = viewModel::setVolumePercent,
                            onVolumeDown = viewModel::stepVolumeDown,
                            onVolumeUp = viewModel::stepVolumeUp,
                        )

                        AutomationSystemCard(
                            geminiDuckVolumePercent = state.geminiDuckVolumePercent,
                            autoPauseOnCall = state.autoPauseOnCall,
                            geminiVolumeDucking = state.geminiVolumeDucking,
                            autoLoopVideo = state.autoLoopVideo,
                            isCallPausedActive = state.isCallPausedActive,
                            onGeminiVolumeChange = viewModel::setGeminiDuckVolumePercent,
                            onAutoPauseOnCallChange = viewModel::setAutoPauseOnCall,
                            onGeminiVolumeDuckingChange = viewModel::setGeminiVolumeDucking,
                            onAutoLoopVideoChange = viewModel::setAutoLoopVideo,
                        )

                        Spacer(modifier = Modifier.height(2.dp))

                        ServiceControlPillButton(
                            isServiceRunning = state.isServiceRunning,
                            onStopService = viewModel::stopService,
                            onStartService = viewModel::startService,
                        )

                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }

        // Expanded YouTube Search & Browse Overlay
        if (isExpandedActive) {
            ExpandedYouTubeOverlay(
                state = state,
                searchQuery = searchQuery,
                onSearchQueryChange = viewModel::onSearchQueryChange,
                onClearSearch = viewModel::clearSearchQuery,
                onSubmitSearch = viewModel::submitSearch,
                onWebViewBack = viewModel::navigateWebViewBack,
                onTogglePlayPause = viewModel::togglePlayPause,
                onToggleLoop = viewModel::toggleLoop,
                onEnterFullscreen = viewModel::enterFullscreen,
                onCollapse = viewModel::collapsePlayer,
            )
        }

        // Immersive Fullscreen Video Overlay
        if (isFullscreenActive) {
            FullscreenVideoOverlay(
                isNativeFullscreen = state.isNativeFullscreen,
                onExitFullscreen = viewModel::exitFullscreen,
            )
        }
    }

    if (isSettingsOpen) {
        SettingsBottomSheet(
            state = state,
            onDismiss = viewModel::closeSettings,
            onAutoStartChange = viewModel::setAutoStartOnBoot,
            onRequestPermissions = onRequestPermissions,
            onReloadPlayer = viewModel::reloadPlayer,
        )
    }
}
