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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.R
import com.example.service.MediaControlService
import com.example.service.MediaControlUiState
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
 * Full-height spacious YouTube browse/search overlay so the user can comfortably
 * browse search results, pick a clip, see what is currently playing, and jump to fullscreen.
 */
@Composable
fun ExpandedYouTubeOverlay(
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

        // Large spacious WebView host (same live WebView instance — zero reload!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(SmcPlayerBackground),
        ) {
            var hostContainer by remember { mutableStateOf<FrameLayout?>(null) }

            AndroidView(
                factory = { ctx ->
                    FrameLayout(ctx).apply {
                        setBackgroundColor(android.graphics.Color.parseColor("#0A1016"))
                        hostContainer = this
                        MediaControlService.activeInstance?.getPlayerWebView()?.let { wv ->
                            wv.setCompactMode(false)
                            wv.attachTo(this)
                        }
                    }
                },
                update = { container ->
                    hostContainer = container
                    val serviceWebView = MediaControlService.activeInstance?.getPlayerWebView()
                    if (serviceWebView != null && serviceWebView.parent !== container) {
                        serviceWebView.setCompactMode(false)
                        serviceWebView.attachTo(container)
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("expanded_youtube_webview"),
            )

            DisposableEffect(Unit) {
                onDispose {
                    val container = hostContainer
                    val serviceWebView = MediaControlService.activeInstance?.getPlayerWebView()
                    if (container != null && serviceWebView != null && serviceWebView.parent === container) {
                        serviceWebView.detachFromParent()
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = state.isPageLoading,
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
 * Edge-to-edge immersive fullscreen overlay supporting both YouTube's native HTML5
 * fullscreen custom view and direct fullscreen video mode, with landscape rotation toggle.
 */
@Composable
fun FullscreenVideoOverlay(
    isNativeFullscreen: Boolean,
    onExitFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    var isLandscapeLocked by remember { mutableStateOf(false) }

    BackHandler {
        onExitFullscreen()
    }

    // Hide system bars while in fullscreen and restore cleanly on exit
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        var hostContainer by remember { mutableStateOf<FrameLayout?>(null) }

        AndroidView(
            factory = { ctx ->
                FrameLayout(ctx).apply {
                    setBackgroundColor(android.graphics.Color.BLACK)
                    hostContainer = this
                    val wv = MediaControlService.activeInstance?.getPlayerWebView()
                    if (wv != null) {
                        if (isNativeFullscreen) {
                            if (!wv.attachNativeFullscreenTo(this)) {
                                wv.setCompactMode(true)
                                wv.attachTo(this)
                            }
                        } else {
                            wv.setCompactMode(true)
                            wv.attachTo(this)
                        }
                    }
                }
            },
            update = { container ->
                hostContainer = container
                val wv = MediaControlService.activeInstance?.getPlayerWebView() ?: return@AndroidView
                if (isNativeFullscreen) {
                    if (!wv.attachNativeFullscreenTo(container) && wv.parent !== container) {
                        wv.setCompactMode(true)
                        wv.attachTo(container)
                    }
                } else {
                    if (wv.parent !== container) {
                        wv.setCompactMode(true)
                        wv.attachTo(container)
                    }
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .testTag("fullscreen_video_container"),
        )

        DisposableEffect(isNativeFullscreen) {
            onDispose {
                val container = hostContainer
                val wv = MediaControlService.activeInstance?.getPlayerWebView()
                if (container != null && wv != null) {
                    if (isNativeFullscreen) {
                        wv.detachNativeFullscreenView()
                    } else if (wv.parent === container) {
                        wv.detachFromParent()
                    }
                }
            }
        }

        // Unobtrusive top-right floating controls: Rotate + Exit Fullscreen
        Row(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .windowInsetsPadding(WindowInsets.displayCutout)
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
                color = Color.Black.copy(alpha = 0.62f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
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
                color = Color.Black.copy(alpha = 0.62f),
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
