package com.stagedeck.controller.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val StageBlack = Color(0xFF09090B)
val StageSurface = Color(0xFF141418)
val StageSurfaceElevated = Color(0xFF1E1E24)
val StageBorder = Color(0xFF27272A)
val StageEmerald = Color(0xFF10B981)
val StageAmber = Color(0xFFF59E0B)
val StageRed = Color(0xFFEF4444)
val StageTextPrimary = Color(0xFFFAFAFA)
val StageTextSecondary = Color(0xFFA1A1AA)

private val StageDeckColorScheme = darkColorScheme(
    primary = StageEmerald,
    onPrimary = Color(0xFF042F2E),
    secondary = Color(0xFF38BDF8),
    background = StageBlack,
    onBackground = StageTextPrimary,
    surface = StageSurface,
    onSurface = StageTextPrimary,
    surfaceVariant = StageSurfaceElevated,
    onSurfaceVariant = StageTextSecondary,
    error = StageRed,
    onError = Color.White,
    outline = StageBorder,
)

@Composable
fun StageDeckTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StageDeckColorScheme,
        content = content,
    )
}
