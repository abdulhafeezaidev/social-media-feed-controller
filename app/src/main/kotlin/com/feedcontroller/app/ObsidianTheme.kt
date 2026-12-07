package com.feedcontroller.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/**
 * OLED Obsidian Studio design tokens (grounded in DESIGN.md).
 */
object ObsidianColors {
    val Canvas = Color(0xFF07090E)
    val SurfaceElevated = Color(0xFF111622)
    val SurfaceGlass = Color(0xD9111622)
    val Hairline = Color(0xFF232B3E)
    val AccentPrimary = Color(0xFF7C6BFF)
    val AccentEmerald = Color(0xFF22D3A6)
    val AccentAmber = Color(0xFFF59E0B)
    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
}

private val ObsidianColorScheme = darkColorScheme(
    primary = ObsidianColors.AccentPrimary,
    onPrimary = Color(0xFF0B0E17),
    secondary = ObsidianColors.AccentEmerald,
    background = ObsidianColors.Canvas,
    onBackground = ObsidianColors.TextPrimary,
    surface = ObsidianColors.SurfaceElevated,
    onSurface = ObsidianColors.TextPrimary,
    surfaceVariant = Color(0xFF182032),
    onSurfaceVariant = ObsidianColors.TextSecondary,
    outline = ObsidianColors.Hairline,
)

@Composable
fun ObsidianTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ObsidianColorScheme,
        content = content,
    )
}
