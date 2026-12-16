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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.service.PlayerDisplayMode
import com.example.ui.components.AutomationSystemCard
import com.example.ui.components.CircularMediaControlsRow
import com.example.ui.components.EmbeddedYouTubePlayerCard
import com.example.ui.components.ExpandedYouTubeChrome
import com.example.ui.components.FullscreenChromeOverlay
import com.example.ui.components.PersistentYouTubeWebViewLayer
import com.example.ui.components.ServiceControlPillButton
import com.example.ui.components.SettingsBottomSheet
import com.example.ui.components.TopHeaderBar
import com.example.ui.components.VolumeControlCard
import com.example.ui.components.YouTubeSearchBar
import com.example.ui.theme.SmcBackground
import com.example.ui.theme.SmcBackgroundGradientTop
import kotlin.math.roundToInt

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

    var rootCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var compactRect by remember { mutableStateOf<IntRect?>(null) }
    var expandedRect by remember { mutableStateOf<IntRect?>(null) }

    fun measureInRoot(child: LayoutCoordinates): IntRect? {
        val root = rootCoords ?: return null
        if (!root.isAttached || !child.isAttached) return null
        val pos = root.localPositionOf(child, Offset.Zero)
        val size = child.size
        return IntRect(
            left = pos.x.roundToInt(),
            top = pos.y.roundToInt(),
            right = (pos.x + size.width).roundToInt(),
            bottom = (pos.y + size.height).roundToInt(),
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootCoords = it },
    ) {
        // Layer 1: Main Smart Media Control Dashboard (layout & controls preserved unchanged)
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
                                    isPlaying = state.isPlaying,
                                    currentTitle = state.currentTitle,
                                    onStartService = viewModel::startService,
                                    onQuickLoad = viewModel::loadQuery,
                                    onExpandClick = viewModel::expandPlayer,
                                    onFullscreenClick = viewModel::enterFullscreen,
                                    onPlayerSlotPositioned = { coords ->
                                        measureInRoot(coords)?.let { compactRect = it }
                                    },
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
                            isPlaying = state.isPlaying,
                            currentTitle = state.currentTitle,
                            onStartService = viewModel::startService,
                            onQuickLoad = viewModel::loadQuery,
                            onExpandClick = viewModel::expandPlayer,
                            onFullscreenClick = viewModel::enterFullscreen,
                            onPlayerSlotPositioned = { coords ->
                                measureInRoot(coords)?.let { compactRect = it }
                            },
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

        // Layer 2: Expanded or Fullscreen backdrop chrome (sits underneath the single live WebView)
        if (isExpandedActive) {
            ExpandedYouTubeChrome(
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
                onExpandedSlotPositioned = { coords ->
                    measureInRoot(coords)?.let { expandedRect = it }
                },
            )
        } else if (isFullscreenActive) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            )
        }

        // Layer 3: Single Permanent WebView Layer — NEVER detaches when resizing Compact <-> Expanded <-> Fullscreen
        if (state.isServiceRunning && state.isWebViewLoaded) {
            PersistentYouTubeWebViewLayer(
                displayMode = displayMode,
                isPageLoading = state.isPageLoading,
                targetRect = if (isExpandedActive) (expandedRect ?: compactRect) else compactRect,
                isFullscreen = isFullscreenActive,
            )
        }

        // Clean status-bar scrim in Compact mode so scrolling the player tucks neatly under the status bar
        if (!isFullscreenActive && !isExpandedActive) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(SmcBackgroundGradientTop),
            )
        }

        // Layer 4: Fullscreen controls & native HTML5 fullscreen view above the WebView
        if (isFullscreenActive) {
            FullscreenChromeOverlay(
                isNativeFullscreen = state.isNativeFullscreen,
                searchQuery = searchQuery,
                onSearchQueryChange = viewModel::onSearchQueryChange,
                onClearSearch = viewModel::clearSearchQuery,
                onSubmitSearch = viewModel::submitSearch,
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
