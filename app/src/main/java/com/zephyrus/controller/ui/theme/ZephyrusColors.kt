package com.zephyrus.controller.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * ZEPHYRUS color tokens derived from the monochrome shield crest
 * paired with a restrained tactical ice-cyan telemetry accent.
 */
object ZephyrusColors {
    val Background = Color(0xFF09090B)
    val Surface = Color(0xFF121216)
    val SurfaceElevated = Color(0xFF1A1A20)
    val SurfacePressed = Color(0xFF23232B)

    val BorderSubtle = Color(0xFF27272F)
    val BorderActive = Color(0xFF3F3F4C)

    val TextPrimary = Color(0xFFF4F4F5)
    val TextSecondary = Color(0xFFA1A1AA)
    // Normal-size captions need >= 4.5:1 even on the lightest pressed surface.
    val TextMuted = Color(0xFF92929E)

    val CrestPrimary = Color(0xFFF4F4F5)
    val Accent = Color(0xFF38BDF8)
    val AccentMuted = Color(0xFF0E3A4D)

    val StatusReady = Color(0xFF34D399)
    val StatusWarning = Color(0xFFFBBF24)
    val StatusError = Color(0xFFF87171)
    val StatusStandby = Color(0xFF94A3B8)
}
