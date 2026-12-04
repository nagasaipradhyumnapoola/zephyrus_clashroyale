package com.zephyrus.controller

import androidx.compose.ui.graphics.Color
import com.zephyrus.controller.ui.theme.ZephyrusColors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import org.junit.Assert.assertTrue
import org.junit.Test

/** Checks actual opaque sRGB text tokens against their supported UI surfaces. */
class ColorContrastTest {
    private fun luminance(color: Color): Double {
        fun linear(channel: Float): Double = channel.toDouble().let {
            if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)
    }

    @Test fun normalTextTokensMeetAaContrastOnEverySupportedSurface() {
        val texts = mapOf("primary" to ZephyrusColors.TextPrimary,
            "secondary" to ZephyrusColors.TextSecondary, "muted" to ZephyrusColors.TextMuted)
        val surfaces = mapOf("background" to ZephyrusColors.Background,
            "surface" to ZephyrusColors.Surface, "elevated" to ZephyrusColors.SurfaceElevated,
            "pressed" to ZephyrusColors.SurfacePressed)
        for ((textName, text) in texts) for ((surfaceName, surface) in surfaces) {
            val a = luminance(text)
            val b = luminance(surface)
            val ratio = (max(a, b) + 0.05) / (min(a, b) + 0.05)
            assertTrue("$textName on $surfaceName has contrast $ratio, below 4.5:1", ratio >= 4.5)
        }
    }
}
