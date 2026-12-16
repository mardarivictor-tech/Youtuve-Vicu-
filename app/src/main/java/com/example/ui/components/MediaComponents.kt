package com.example.ui.components

import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircleOutline
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.R
import com.example.service.MediaControlService
import com.example.ui.theme.SmcAccentTeal
import com.example.ui.theme.SmcAccentTealContainer
import com.example.ui.theme.SmcAccentTealDark
import com.example.ui.theme.SmcCardBorder
import com.example.ui.theme.SmcCardSurface
import com.example.ui.theme.SmcControlSurface
import com.example.ui.theme.SmcPlayerBackground
import com.example.ui.theme.SmcSliderTrackInactive
import com.example.ui.theme.SmcStatusAmber
import com.example.ui.theme.SmcStatusGreen
import com.example.ui.theme.SmcStopRed
import com.example.ui.theme.SmcStopRedSoft
import com.example.ui.theme.SmcTextPrimary
import com.example.ui.theme.SmcTextSecondary

@Composable
fun TopHeaderBar(
    isServiceRunning: Boolean,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineSmall,
                color = SmcTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                val dotColor by animateColorAsState(
                    targetValue = if (isServiceRunning) SmcStatusGreen else SmcStopRed,
                    label = "service_status_dot",
                )
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = if (isServiceRunning) {
                        stringResource(R.string.status_service_active)
                    } else {
                        stringResource(R.string.status_service_stopped)
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = if (isServiceRunning) SmcStatusGreen else SmcStopRedSoft,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Surface(
            onClick = onSettingsClick,
            shape = CircleShape,
            color = SmcCardSurface,
            border = BorderStroke(1.dp, SmcCardBorder),
            modifier = Modifier
                .size(48.dp)
                .testTag("settings_button"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.Settings,
                    contentDescription = stringResource(R.string.cd_settings_button),
                    tint = SmcTextSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
fun YouTubeSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var isFocused by remember { mutableStateOf(false) }
    val keyboardController = LocalSoftwareKeyboardController.current
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) SmcAccentTeal.copy(alpha = 0.85f) else SmcCardBorder,
        label = "search_border_color",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp),
        shape = RoundedCornerShape(26.dp),
        color = SmcCardSurface,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = stringResource(R.string.cd_search_icon),
                tint = if (isFocused) SmcAccentTeal else SmcTextSecondary,
                modifier = Modifier.size(21.dp),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = stringResource(R.string.search_placeholder),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SmcTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = SmcTextPrimary),
                    cursorBrush = SolidColor(SmcAccentTeal),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            keyboardController?.hide()
                            onSubmit()
                        },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused }
                        .testTag("youtube_search_input"),
                )
            }

            if (query.isNotEmpty()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("youtube_search_clear"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.cd_clear_search),
                        tint = SmcTextSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(
                    onClick = {
                        keyboardController?.hide()
                        onSubmit()
                    },
                    modifier = Modifier
                        .size(40.dp)
                        .testTag("youtube_search_submit"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = stringResource(R.string.cd_search_icon),
                        tint = SmcAccentTeal,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun EmbeddedYouTubePlayerCard(
    isServiceRunning: Boolean,
    isWebViewLoaded: Boolean,
    isHostingWebView: Boolean,
    isPageLoading: Boolean,
    isPlaying: Boolean,
    currentTitle: String,
    onStartService: () -> Unit,
    onQuickLoad: (String) -> Unit,
    onExpandClick: () -> Unit,
    onFullscreenClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = SmcPlayerBackground,
        border = BorderStroke(1.dp, SmcCardBorder),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
            ) {
                if (isServiceRunning && isWebViewLoaded && isHostingWebView) {
                    var hostContainer by remember { mutableStateOf<FrameLayout?>(null) }

                    AndroidView(
                        factory = { ctx ->
                            FrameLayout(ctx).apply {
                                setBackgroundColor(android.graphics.Color.parseColor("#0A1016"))
                                hostContainer = this
                                MediaControlService.activeInstance?.getPlayerWebView()?.let { wv ->
                                    wv.setCompactMode(true)
                                    wv.attachTo(this)
                                }
                            }
                        },
                        update = { container ->
                            hostContainer = container
                            val serviceWebView = MediaControlService.activeInstance?.getPlayerWebView()
                            if (serviceWebView != null && serviceWebView.parent !== container) {
                                serviceWebView.setCompactMode(true)
                                serviceWebView.attachTo(container)
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("youtube_webview_container"),
                    )

                    // Detach without destroying so background audio keeps playing smoothly
                    DisposableEffect(isServiceRunning, isWebViewLoaded, isHostingWebView) {
                        onDispose {
                            val container = hostContainer
                            val serviceWebView = MediaControlService.activeInstance?.getPlayerWebView()
                            if (container != null && serviceWebView != null && serviceWebView.parent === container) {
                                serviceWebView.detachFromParent()
                            }
                        }
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = isPageLoading,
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
                } else if (isServiceRunning && !isWebViewLoaded) {
                    // Lightweight zero-lag ready state until the user searches or taps to open YouTube
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF14222E), SmcPlayerBackground),
                                ),
                            )
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircleOutline,
                            contentDescription = null,
                            tint = SmcAccentTeal,
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = stringResource(R.string.player_ready_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = SmcTextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.player_ready_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = SmcTextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Button(
                                onClick = { onQuickLoad("") },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SmcAccentTeal,
                                    contentColor = SmcAccentTealDark,
                                ),
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("player_open_youtube_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_open_youtube),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                            OutlinedButton(
                                onClick = { onQuickLoad("muzică relaxantă") },
                                border = BorderStroke(1.dp, SmcCardBorder),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = SmcTextPrimary),
                                shape = RoundedCornerShape(50),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("player_quick_music_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.action_quick_relax_music),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                } else if (!isServiceRunning) {
                    // Clean state when user explicitly stopped the background service
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(Color(0xFF13202B), SmcPlayerBackground),
                                ),
                            )
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircleOutline,
                            contentDescription = null,
                            tint = SmcAccentTeal.copy(alpha = 0.85f),
                            modifier = Modifier.size(38.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.player_service_stopped_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = SmcTextPrimary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.player_service_stopped_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = SmcTextSecondary,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onStartService,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SmcAccentTeal,
                                contentColor = SmcAccentTealDark,
                            ),
                            shape = RoundedCornerShape(50),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("player_start_service_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.action_start_service),
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }

            // Sleek Now Playing & Expand/Fullscreen Bar attached cleanly to the player card
            HorizontalDivider(color = SmcCardBorder, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(SmcCardSurface)
                    .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = if (isPlaying) SmcAccentTeal else SmcTextSecondary,
                    modifier = Modifier.size(18.dp),
                )

                Text(
                    text = currentTitle.ifBlank { stringResource(R.string.now_playing_idle) },
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontWeight = if (currentTitle.isNotBlank()) FontWeight.SemiBold else FontWeight.Normal,
                    ),
                    color = if (currentTitle.isNotBlank()) SmcTextPrimary else SmcTextSecondary,
                    maxLines = 1,
                    modifier = Modifier
                        .weight(1f)
                        .basicMarquee(),
                )

                // Expand button ("Mărește") for comfortable YouTube searching & browsing
                Surface(
                    onClick = onExpandClick,
                    shape = RoundedCornerShape(50),
                    color = SmcControlSurface,
                    border = BorderStroke(1.dp, SmcAccentTeal.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .testTag("player_expand_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInFull,
                            contentDescription = stringResource(R.string.action_expand_player),
                            tint = SmcAccentTeal,
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = stringResource(R.string.action_expand_player),
                            style = MaterialTheme.typography.labelSmall,
                            color = SmcAccentTeal,
                            maxLines = 1,
                        )
                    }
                }

                // Fullscreen video button ("Tot ecranul")
                Surface(
                    onClick = onFullscreenClick,
                    shape = CircleShape,
                    color = SmcControlSurface,
                    border = BorderStroke(1.dp, SmcCardBorder),
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("player_fullscreen_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = stringResource(R.string.action_fullscreen_video),
                            tint = SmcTextPrimary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CircularMediaControlsRow(
    isPlaying: Boolean,
    isLoopEnabled: Boolean,
    onToggleLoop: () -> Unit,
    onRewind10s: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onForward10s: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 1. Loop / Repeat ("Repetă")
        val loopBg by animateColorAsState(
            targetValue = if (isLoopEnabled) SmcAccentTeal else SmcCardSurface,
            label = "loop_bg_color",
        )
        val loopIconTint by animateColorAsState(
            targetValue = if (isLoopEnabled) SmcAccentTealDark else SmcTextPrimary,
            label = "loop_icon_tint",
        )
        val loopBorder by animateColorAsState(
            targetValue = if (isLoopEnabled) SmcAccentTeal else SmcCardBorder,
            label = "loop_border",
        )
        CircularMediaAction(
            icon = Icons.Rounded.Repeat,
            label = stringResource(R.string.control_repeat),
            contentDescription = stringResource(R.string.cd_loop_toggle),
            containerColor = loopBg,
            contentColor = loopIconTint,
            borderColor = loopBorder,
            labelColor = if (isLoopEnabled) SmcAccentTeal else SmcTextSecondary,
            onClick = onToggleLoop,
            testTag = "control_loop_button",
        )

        // 2. Rewind ("-10s")
        CircularMediaAction(
            icon = Icons.Rounded.Replay10,
            label = stringResource(R.string.control_rewind),
            contentDescription = stringResource(R.string.cd_rewind_10s),
            containerColor = SmcCardSurface,
            contentColor = SmcTextPrimary,
            borderColor = SmcCardBorder,
            labelColor = SmcTextSecondary,
            onClick = onRewind10s,
            testTag = "control_rewind_button",
        )

        // 3. Large Central Teal Play/Pause Button (fast concentric glow ring, no software shadow blur)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(76.dp)
                    .clip(CircleShape)
                    .background(SmcAccentTeal.copy(alpha = 0.16f)),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(68.dp)
                        .clip(CircleShape)
                        .background(SmcAccentTeal)
                        .clickable(
                            role = Role.Button,
                            onClick = onTogglePlayPause,
                        )
                        .testTag("control_play_pause_button"),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) {
                            stringResource(R.string.cd_pause)
                        } else {
                            stringResource(R.string.cd_play)
                        },
                        tint = SmcAccentTealDark,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
            // Balance vertical alignment with labeled side buttons
            Spacer(modifier = Modifier.height(16.dp))
        }

        // 4. Forward ("+10s")
        CircularMediaAction(
            icon = Icons.Rounded.Forward10,
            label = stringResource(R.string.control_forward),
            contentDescription = stringResource(R.string.cd_forward_10s),
            containerColor = SmcCardSurface,
            contentColor = SmcTextPrimary,
            borderColor = SmcCardBorder,
            labelColor = SmcTextSecondary,
            onClick = onForward10s,
            testTag = "control_forward_button",
        )

        // 5. Red Stop Button ("Stop")
        CircularMediaAction(
            icon = Icons.Rounded.Stop,
            label = stringResource(R.string.control_stop),
            contentDescription = stringResource(R.string.cd_stop_playback),
            containerColor = SmcStopRed,
            contentColor = Color.White,
            borderColor = SmcStopRed,
            labelColor = SmcStopRedSoft,
            onClick = onStop,
            testTag = "control_stop_button",
        )
    }
}

@Composable
private fun CircularMediaAction(
    icon: ImageVector,
    label: String,
    contentDescription: String,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    labelColor: Color,
    onClick: () -> Unit,
    testTag: String,
    buttonSize: Dp = 50.dp,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = containerColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier
                .size(buttonSize)
                .minimumInteractiveComponentSize()
                .testTag(testTag),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = contentColor,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = labelColor,
            maxLines = 1,
        )
    }
}

@Composable
fun VolumeControlCard(
    volumePercent: Int,
    isGeminiDuckingActive: Boolean,
    onVolumeChange: (Int) -> Unit,
    onVolumeDown: () -> Unit,
    onVolumeUp: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = SmcCardSurface,
        border = BorderStroke(1.dp, SmcCardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.section_volume_control),
                    style = MaterialTheme.typography.titleSmall,
                    color = SmcTextSecondary,
                )
                AnimatedVisibility(visible = isGeminiDuckingActive) {
                    StatusPill(
                        text = stringResource(R.string.badge_gemini_ducking),
                        color = SmcAccentTeal,
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            var draggingVolume by remember { mutableStateOf<Float?>(null) }
            val displayedVolume = draggingVolume?.toInt() ?: volumePercent

            Text(
                text = buildAnnotatedString {
                    append("Volum curent: ")
                    withStyle(SpanStyle(color = SmcAccentTeal, fontWeight = FontWeight.Bold)) {
                        append("$displayedVolume%")
                    }
                },
                style = MaterialTheme.typography.titleMedium,
                color = SmcTextPrimary,
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                VolumeStepButton(
                    icon = Icons.Rounded.Remove,
                    contentDescription = stringResource(R.string.cd_volume_down),
                    onClick = onVolumeDown,
                    testTag = "volume_down_button",
                )

                Slider(
                    value = draggingVolume ?: volumePercent.toFloat(),
                    onValueChange = { newValue ->
                        draggingVolume = newValue
                        onVolumeChange(newValue.toInt())
                    },
                    onValueChangeFinished = {
                        draggingVolume?.let { onVolumeChange(it.toInt()) }
                        draggingVolume = null
                    },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(
                        thumbColor = SmcAccentTeal,
                        activeTrackColor = SmcAccentTeal,
                        inactiveTrackColor = SmcSliderTrackInactive,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("volume_slider"),
                )

                VolumeStepButton(
                    icon = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cd_volume_up),
                    onClick = onVolumeUp,
                    testTag = "volume_up_button",
                )
            }
        }
    }
}

@Composable
private fun VolumeStepButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = SmcControlSurface,
        border = BorderStroke(1.dp, SmcCardBorder),
        modifier = Modifier
            .size(44.dp)
            .minimumInteractiveComponentSize()
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = SmcTextPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun AutomationSystemCard(
    geminiDuckVolumePercent: Int,
    autoPauseOnCall: Boolean,
    geminiVolumeDucking: Boolean,
    autoLoopVideo: Boolean,
    isCallPausedActive: Boolean,
    onGeminiVolumeChange: (Int) -> Unit,
    onAutoPauseOnCallChange: (Boolean) -> Unit,
    onGeminiVolumeDuckingChange: (Boolean) -> Unit,
    onAutoLoopVideoChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = SmcCardSurface,
        border = BorderStroke(1.dp, SmcCardBorder),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.section_auto_system),
                    style = MaterialTheme.typography.titleSmall,
                    color = SmcTextSecondary,
                    modifier = Modifier.weight(1f),
                )
                AnimatedVisibility(visible = isCallPausedActive) {
                    StatusPill(
                        text = stringResource(R.string.badge_call_paused),
                        color = SmcStatusAmber,
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            var draggingGemini by remember { mutableStateOf<Float?>(null) }
            val displayedGemini = draggingGemini?.toInt() ?: geminiDuckVolumePercent

            Text(
                text = buildAnnotatedString {
                    append("Volum YouTube cu Gemini: ")
                    withStyle(SpanStyle(color = SmcAccentTeal, fontWeight = FontWeight.Bold)) {
                        append("$displayedGemini%")
                    }
                },
                style = MaterialTheme.typography.bodyLarge,
                color = SmcTextPrimary,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Slider(
                value = draggingGemini ?: geminiDuckVolumePercent.toFloat(),
                onValueChange = { draggingGemini = it },
                onValueChangeFinished = {
                    draggingGemini?.let { onGeminiVolumeChange(it.toInt()) }
                    draggingGemini = null
                },
                valueRange = 0f..50f,
                colors = SliderDefaults.colors(
                    thumbColor = SmcAccentTeal,
                    activeTrackColor = SmcAccentTeal,
                    inactiveTrackColor = SmcSliderTrackInactive,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("gemini_volume_slider"),
            )

            Text(
                text = stringResource(R.string.caption_gemini_and_calls, displayedGemini),
                style = MaterialTheme.typography.bodySmall,
                color = SmcTextSecondary,
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = SmcCardBorder, thickness = 1.dp)
            Spacer(modifier = Modifier.height(6.dp))

            AutomationToggleRow(
                icon = Icons.Rounded.Call,
                title = stringResource(R.string.toggle_auto_pause_call),
                checked = autoPauseOnCall,
                onCheckedChange = onAutoPauseOnCallChange,
                testTag = "switch_auto_pause_call",
            )

            AutomationToggleRow(
                icon = Icons.Rounded.AutoAwesome,
                title = stringResource(R.string.toggle_gemini_ducking),
                checked = geminiVolumeDucking,
                onCheckedChange = onGeminiVolumeDuckingChange,
                testTag = "switch_gemini_ducking",
            )

            AutomationToggleRow(
                icon = Icons.Rounded.Repeat,
                title = stringResource(R.string.toggle_auto_loop),
                checked = autoLoopVideo,
                onCheckedChange = onAutoLoopVideoChange,
                testTag = "switch_auto_loop",
            )
        }
    }
}

@Composable
private fun AutomationToggleRow(
    icon: ImageVector,
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(vertical = 8.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (checked) SmcAccentTealContainer else SmcControlSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (checked) SmcAccentTeal else SmcTextSecondary,
                modifier = Modifier.size(19.dp),
            )
        }

        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = SmcTextPrimary,
            modifier = Modifier.weight(1f),
        )

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = SmcAccentTealDark,
                checkedTrackColor = SmcAccentTeal,
                checkedBorderColor = SmcAccentTeal,
                uncheckedThumbColor = SmcTextSecondary,
                uncheckedTrackColor = SmcControlSurface,
                uncheckedBorderColor = SmcCardBorder,
            ),
            modifier = Modifier.testTag(testTag),
        )
    }
}

@Composable
fun ServiceControlPillButton(
    isServiceRunning: Boolean,
    onStopService: () -> Unit,
    onStartService: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val borderColor = if (isServiceRunning) SmcStopRed.copy(alpha = 0.72f) else SmcAccentTeal
    val contentColor = if (isServiceRunning) SmcStopRedSoft else SmcAccentTeal

    OutlinedButton(
        onClick = {
            if (isServiceRunning) onStopService() else onStartService()
        },
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.25.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = if (isServiceRunning) {
                SmcStopRed.copy(alpha = 0.08f)
            } else {
                SmcAccentTeal.copy(alpha = 0.10f)
            },
            contentColor = contentColor,
        ),
        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .testTag(if (isServiceRunning) "stop_service_button" else "start_service_button"),
    ) {
        Icon(
            imageVector = if (isServiceRunning) {
                Icons.Rounded.PowerSettingsNew
            } else {
                Icons.Rounded.PlayCircleOutline
            },
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = if (isServiceRunning) {
                stringResource(R.string.action_stop_service)
            } else {
                stringResource(R.string.action_start_service)
            },
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun StatusPill(
    text: String,
    color: Color,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.15f))
            .border(1.dp, color.copy(alpha = 0.4f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            maxLines = 1,
        )
    }
}
