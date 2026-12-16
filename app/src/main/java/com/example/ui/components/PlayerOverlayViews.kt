package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.example.service.MediaControlService
import com.example.service.MediaControlUiState
import com.example.service.PlayerDisplayMode
import com.example.ui.theme.SmcAccentTeal
import com.example.ui.theme.SmcAccentTealDark
import com.example.ui.theme.SmcBackground
import com.example.ui.theme.SmcCardBorder
import com.example.ui.theme.SmcCardSurface
import com.example.ui.theme.SmcControlSurface
import com.example.ui.theme.SmcPlayerBackground
import com.example.ui.theme.SmcTextPrimary
import com.example.ui.theme.SmcTextSecondary

/**
 * Single permanent AndroidView host for [com.example.player.BackgroundYouTubeWebView].
 *
 * Because this composable NEVER unmounts or changes parent when switching between
 * COMPACT, EXPANDED, and FULLSCREEN modes, Chromium never fires onDetachedFromWindow()
 * and playback continues without interruption or 1-second auto-pause glitches.
 */
@Composable
fun PersistentYouTubeWebViewLayer(
    displayMode: PlayerDisplayMode,
    isPageLoading: Boolean,
    targetRect: IntRect?,
    isFullscreen: Boolean,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current

    LaunchedEffect(displayMode, isFullscreen, targetRect) {
        com.example.diagnostics.PlaybackDiagnostics.log(
            "UI",
            "WebViewLayer mode=$displayMode fs=$isFullscreen rect=${targetRect?.let { "${it.left},${it.top} ${it.width}x${it.height}" } ?: "null"}",
        )
    }

    LaunchedEffect(displayMode) {
        MediaControlService.activeInstance?.setPlayerDisplayMode(displayMode)
    }

    val boxModifier = when {
        isFullscreen -> modifier.fillMaxSize()
        targetRect != null && targetRect.width > 0 && targetRect.height > 0 -> {
            val widthDp = with(density) { targetRect.width.toDp() }
            val heightDp = with(density) { targetRect.height.toDp() }
            val shape = if (displayMode == PlayerDisplayMode.COMPACT) {
                RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
            } else {
                RoundedCornerShape(0.dp)
            }
            modifier
                .offset { IntOffset(targetRect.left, targetRect.top) }
                .size(width = widthDp, height = heightDp)
                .clip(shape)
        }
        else -> modifier.fillMaxSize()
    }

    Box(modifier = boxModifier.background(SmcPlayerBackground)) {
        var hostContainer by remember { mutableStateOf<FrameLayout?>(null) }

        AndroidView(
            factory = { ctx ->
                com.example.diagnostics.PlaybackDiagnostics.log("UI", "AndroidView factory created")
                FrameLayout(ctx).apply {
                    setBackgroundColor(android.graphics.Color.parseColor("#0A1016"))
                    hostContainer = this
                    MediaControlService.activeInstance?.getPlayerWebView()?.attachTo(this)
                }
            },
            update = { container ->
                hostContainer = container
                val serviceWebView = MediaControlService.activeInstance?.getPlayerWebView()
                if (serviceWebView != null && serviceWebView.parent !== container) {
                    serviceWebView.attachTo(container)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("youtube_webview_container"),
        )

        // Detach only when Activity leaves composition (never during Expand/Collapse!)
        DisposableEffect(Unit) {
            onDispose {
                com.example.diagnostics.PlaybackDiagnostics.log("UI", "PersistentYouTubeWebViewLayer onDispose")
                val container = hostContainer
                val serviceWebView = MediaControlService.activeInstance?.getPlayerWebView()
                if (container != null && serviceWebView != null && serviceWebView.parent === container) {
                    serviceWebView.detachFromParent()
                }
            }
        }

        AnimatedVisibility(
            visible = isPageLoading && !isFullscreen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp),
                color = SmcAccentTeal,
                trackColor = Color.Transparent,
            )
        }
    }
}

/**
 * Full-height spacious YouTube browse/search chrome. The middle slot reports its bounds
 * to [PersistentYouTubeWebViewLayer] so the exact same live WebView expands in place.
 */
@Composable
fun ExpandedYouTubeChrome(
    state: MediaControlUiState,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSubmitSearch: () -> Unit,
    onWebViewBack: () -> Boolean,
    onTogglePlayPause: () -> Unit,
    onToggleLoop: () -> Unit,
    onEnterFullscreen: () -> Unit,
    onCollapse: () -> Unit,
    onExpandedSlotPositioned: (LayoutCoordinates) -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler {
        if (!onWebViewBack()) {
            onCollapse()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(SmcBackground)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        // Top navigation + search + collapse bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Surface(
                onClick = {
                    if (!onWebViewBack()) {
                        onCollapse()
                    }
                },
                shape = CircleShape,
                color = SmcCardSurface,
                border = BorderStroke(1.dp, SmcCardBorder),
                modifier = Modifier
                    .size(44.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("expanded_webview_back"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cd_webview_back),
                        tint = SmcTextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            YouTubeSearchBar(
                query = searchQuery,
                onQueryChange = onSearchQueryChange,
                onClear = onClearSearch,
                onSubmit = onSubmitSearch,
                modifier = Modifier.weight(1f),
            )

            Surface(
                onClick = onCollapse,
                shape = CircleShape,
                color = SmcControlSurface,
                border = BorderStroke(1.dp, SmcAccentTeal.copy(alpha = 0.55f)),
                modifier = Modifier
                    .size(44.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("expanded_collapse_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.CloseFullscreen,
                        contentDescription = stringResource(R.string.action_collapse_player),
                        tint = SmcAccentTeal,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Measured slot occupied in-place by PersistentYouTubeWebViewLayer
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(SmcPlayerBackground)
                .onGloballyPositioned(onExpandedSlotPositioned)
                .testTag("expanded_youtube_webview"),
        )

        // Bottom Now Playing + quick controls + Fullscreen button
        HorizontalDivider(color = SmcCardBorder, thickness = 1.dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(SmcCardSurface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = if (state.isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = if (state.isPlaying) SmcAccentTeal else SmcTextSecondary,
                modifier = Modifier.size(20.dp),
            )

            Text(
                text = state.currentTitle.ifBlank { stringResource(R.string.now_playing_idle) },
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (state.currentTitle.isNotBlank()) SmcTextPrimary else SmcTextSecondary,
                maxLines = 1,
                modifier = Modifier
                    .weight(1f)
                    .basicMarquee(),
            )

            Surface(
                onClick = onToggleLoop,
                shape = CircleShape,
                color = if (state.autoLoopVideo) SmcAccentTeal else SmcControlSurface,
                border = BorderStroke(
                    1.dp,
                    if (state.autoLoopVideo) SmcAccentTeal else SmcCardBorder,
                ),
                modifier = Modifier
                    .size(42.dp)
                    .testTag("expanded_loop_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = stringResource(R.string.cd_loop_toggle),
                        tint = if (state.autoLoopVideo) SmcAccentTealDark else SmcTextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Surface(
                onClick = onTogglePlayPause,
                shape = CircleShape,
                color = SmcAccentTeal,
                modifier = Modifier
                    .size(44.dp)
                    .testTag("expanded_play_pause_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (state.isPlaying) {
                            stringResource(R.string.cd_pause)
                        } else {
                            stringResource(R.string.cd_play)
                        },
                        tint = SmcAccentTealDark,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }

            Surface(
                onClick = onEnterFullscreen,
                shape = CircleShape,
                color = SmcControlSurface,
                border = BorderStroke(1.dp, SmcCardBorder),
                modifier = Modifier
                    .size(42.dp)
                    .testTag("expanded_fullscreen_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = stringResource(R.string.action_fullscreen_video),
                        tint = SmcTextPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

/**
 * Fullscreen controls & native HTML5 fullscreen host rendered ABOVE [PersistentYouTubeWebViewLayer].
 */
@Composable
fun FullscreenChromeOverlay(
    isNativeFullscreen: Boolean,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onSubmitSearch: () -> Unit,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var isLandscapeLocked by remember { mutableStateOf(false) }
    var isSearchBarVisible by remember { mutableStateOf(false) }

    BackHandler {
        if (isSearchBarVisible) {
            isSearchBarVisible = false
        } else {
            onExitFullscreen()
        }
    }

    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        if (isNativeFullscreen) {
            var nativeContainer by remember { mutableStateOf<FrameLayout?>(null) }
            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        nativeContainer = this
                        MediaControlService.activeInstance?.getPlayerWebView()
                            ?.attachNativeFullscreenTo(this)
                    }
                },
                update = { container ->
                    nativeContainer = container
                    MediaControlService.activeInstance?.getPlayerWebView()
                        ?.attachNativeFullscreenTo(container)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("fullscreen_video_container"),
            )

            DisposableEffect(Unit) {
                onDispose {
                    val container = nativeContainer
                    if (container != null) {
                        MediaControlService.activeInstance?.getPlayerWebView()
                            ?.detachNativeFullscreenView()
                    }
                }
            }
        }

        // Top overlay: optional Fullscreen Search Bar + unobtrusive Search / Rotate / Exit buttons
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (isSearchBarVisible) {
                YouTubeSearchBar(
                    query = searchQuery,
                    onQueryChange = onSearchQueryChange,
                    onClear = onClearSearch,
                    onSubmit = {
                        if (isNativeFullscreen) {
                            MediaControlService.activeInstance?.exitNativeFullscreen()
                        }
                        onSubmitSearch()
                        isSearchBarVisible = false
                    },
                    modifier = Modifier.weight(1f),
                )
            }

            Surface(
                onClick = { isSearchBarVisible = !isSearchBarVisible },
                shape = CircleShape,
                color = if (isSearchBarVisible) SmcAccentTeal else SmcCardSurface.copy(alpha = 0.90f),
                border = BorderStroke(
                    1.dp,
                    if (isSearchBarVisible) SmcAccentTeal else SmcAccentTeal.copy(alpha = 0.65f),
                ),
                modifier = Modifier
                    .size(44.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("fullscreen_search_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.cd_search_icon),
                        tint = if (isSearchBarVisible) SmcAccentTealDark else SmcAccentTeal,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Surface(
                onClick = {
                    isLandscapeLocked = !isLandscapeLocked
                    activity?.requestedOrientation = if (isLandscapeLocked) {
                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                    } else {
                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                    }
                },
                shape = CircleShape,
                color = SmcCardSurface.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, SmcCardBorder),
                modifier = Modifier
                    .size(44.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("fullscreen_rotate_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.ScreenRotation,
                        contentDescription = stringResource(R.string.cd_rotate_screen),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            Surface(
                onClick = onExitFullscreen,
                shape = RoundedCornerShape(50),
                color = SmcCardSurface.copy(alpha = 0.90f),
                border = BorderStroke(1.dp, SmcAccentTeal.copy(alpha = 0.65f)),
                modifier = Modifier
                    .size(44.dp)
                    .minimumInteractiveComponentSize()
                    .testTag("fullscreen_exit_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.FullscreenExit,
                        contentDescription = stringResource(R.string.action_exit_fullscreen),
                        tint = SmcAccentTeal,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
