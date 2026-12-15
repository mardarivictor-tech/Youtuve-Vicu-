package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SmartMediaDarkColorScheme = darkColorScheme(
    primary = SmcAccentTeal,
    onPrimary = SmcAccentTealDark,
    primaryContainer = SmcAccentTealContainer,
    onPrimaryContainer = SmcAccentTeal,
    secondary = SmcAccentTeal,
    onSecondary = SmcAccentTealDark,
    secondaryContainer = SmcControlSurface,
    onSecondaryContainer = SmcTextPrimary,
    tertiary = SmcStatusGreen,
    onTertiary = SmcAccentTealDark,
    background = SmcBackground,
    onBackground = SmcTextPrimary,
    surface = SmcCardSurface,
    onSurface = SmcTextPrimary,
    surfaceVariant = SmcControlSurface,
    onSurfaceVariant = SmcTextSecondary,
    outline = SmcCardBorder,
    outlineVariant = SmcSliderTrackInactive,
    error = SmcStopRed,
    onError = SmcTextPrimary,
)

@Composable
fun SmartMediaControlTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = SmartMediaDarkColorScheme,
        typography = Typography,
        content = content,
    )
}

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit,
) {
    SmartMediaControlTheme(content = content)
}
