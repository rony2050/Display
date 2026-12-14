package com.display.signage.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object SignageColors {
    val CanvasBlack = Color(0xFF000000)
    val SurfaceBase = Color(0xFF0B0E14)
    val SurfaceElevated = Color(0xFF131923)
    val SurfaceCard = Color(0xFF1A2230)
    val SurfaceInteractive = Color(0xFF222C3D)
    val BorderSubtle = Color(0xFF2A3548)
    val SignalAmber = Color(0xFFF59E0B)
    val SignalAmberHover = Color(0xFFD97706)
    val OnPrimary = Color(0xFF0B0E14)
    val LiveCyan = Color(0xFF06B6D4)
    val StatusSuccess = Color(0xFF10B981)
    val StatusError = Color(0xFFEF4444)
    val TextPrimary = Color(0xFFF1F5F9)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)
    val OverlayScrim = Color(0xE00B0E14)
}

private val BroadcastColorScheme = darkColorScheme(
    primary = SignageColors.SignalAmber,
    onPrimary = SignageColors.OnPrimary,
    secondary = SignageColors.LiveCyan,
    onSecondary = Color(0xFF062028),
    background = SignageColors.CanvasBlack,
    onBackground = SignageColors.TextPrimary,
    surface = SignageColors.SurfaceCard,
    onSurface = SignageColors.TextPrimary,
    surfaceVariant = SignageColors.SurfaceInteractive,
    onSurfaceVariant = SignageColors.TextSecondary,
    outline = SignageColors.BorderSubtle,
    error = SignageColors.StatusError,
    onError = Color.White
)

@Composable
fun DisplayTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = BroadcastColorScheme,
        content = content
    )
}
