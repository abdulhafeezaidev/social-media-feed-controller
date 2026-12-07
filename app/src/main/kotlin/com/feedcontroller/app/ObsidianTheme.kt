package com.feedcontroller.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * Neutral Monochrome Dark design system inspired by YouTube Dark & Spotify Dark.
 * Strictly zero neon purple/teal gradients and zero glowing card borders.
 */
object MonochromeColors {
    val Background = Color(0xFF0F0F0F)
    val Surface = Color(0xFF1C1C1E)
    val Pill = Color(0xFF272727)
    val Divider = Color(0xFF2C2C2E)
    val Primary = Color(0xFFFFFFFF)
    val OnPrimary = Color(0xFF0F0F0F)
    val TextPrimary = Color(0xFFF1F1F1)
    val TextSecondary = Color(0xFFAAAAAA)
    val TextMuted = Color(0xFF71717A)
}

private val MonochromeDarkScheme = darkColorScheme(
    primary = MonochromeColors.Primary,
    onPrimary = MonochromeColors.OnPrimary,
    secondary = MonochromeColors.TextSecondary,
    background = MonochromeColors.Background,
    onBackground = MonochromeColors.TextPrimary,
    surface = MonochromeColors.Surface,
    onSurface = MonochromeColors.TextPrimary,
    surfaceVariant = MonochromeColors.Pill,
    onSurfaceVariant = MonochromeColors.TextSecondary,
    outline = MonochromeColors.Divider,
)

@Composable
fun MonochromeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MonochromeDarkScheme,
        content = content,
    )
}
