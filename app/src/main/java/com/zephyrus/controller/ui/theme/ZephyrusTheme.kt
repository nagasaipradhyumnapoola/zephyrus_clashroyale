package com.zephyrus.controller.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val ZephyrusDarkColorScheme = darkColorScheme(
    primary = ZephyrusColors.Accent,
    onPrimary = ZephyrusColors.Background,
    secondary = ZephyrusColors.CrestPrimary,
    onSecondary = ZephyrusColors.Background,
    background = ZephyrusColors.Background,
    onBackground = ZephyrusColors.TextPrimary,
    surface = ZephyrusColors.Surface,
    onSurface = ZephyrusColors.TextPrimary,
    surfaceVariant = ZephyrusColors.SurfaceElevated,
    onSurfaceVariant = ZephyrusColors.TextSecondary,
    outline = ZephyrusColors.BorderSubtle,
    error = ZephyrusColors.StatusError,
    onError = ZephyrusColors.Background
)

@Composable
fun ZephyrusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ZephyrusDarkColorScheme,
        typography = ZephyrusTypography.MaterialTypography,
        content = content
    )
}
