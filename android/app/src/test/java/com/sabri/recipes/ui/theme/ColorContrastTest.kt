package com.sabri.recipes.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.sabri.recipes.domain.AppColor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Keeps every fixed color set readable: the text pairs must reach 4.5:1 (WCAG AA), so a later
 * color tweak can't quietly break it. Wallpaper isn't checked: its colors come from Android.
 */
class ColorContrastTest {

    private fun luminance(c: Color): Double {
        fun channel(v: Float): Double = if (v <= 0.03928f) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        return 0.2126 * channel(c.red) + 0.7152 * channel(c.green) + 0.0722 * channel(c.blue)
    }

    private fun contrast(a: Color, b: Color): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (max(la, lb) + 0.05) / (min(la, lb) + 0.05)
    }

    private fun pairs(s: ColorScheme): List<Triple<String, Color, Color>> = listOf(
        Triple("onSurface on background", s.onSurface, s.background),
        Triple("onSurface on surface", s.onSurface, s.surface),
        Triple("onSurfaceVariant on background", s.onSurfaceVariant, s.background),
        Triple("onSurfaceVariant on surface", s.onSurfaceVariant, s.surface),
        Triple("onSurfaceVariant on surfaceVariant", s.onSurfaceVariant, s.surfaceVariant),
        Triple("primary on background", s.primary, s.background),
        Triple("primary on surface", s.primary, s.surface),
        Triple("onPrimary on primary", s.onPrimary, s.primary),
        Triple("onPrimaryContainer on primaryContainer", s.onPrimaryContainer, s.primaryContainer),
        Triple("onTertiaryContainer on tertiaryContainer", s.onTertiaryContainer, s.tertiaryContainer),
        Triple("onErrorContainer on errorContainer", s.onErrorContainer, s.errorContainer),
    )

    @Test fun allSixteenFixedSchemesAreChecked() {
        assertEquals(AppColor.entries.toSet() - AppColor.WALLPAPER, FixedColorSets.keys)
        assertEquals(16, FixedColorSets.values.size * 2)
    }

    @Test fun textReachesFourPointFiveToOneInEveryColorAndMode() {
        val failures = FixedColorSets.flatMap { (color, set) ->
            listOf("light" to set.light, "dark" to set.dark).flatMap { (mode, scheme) ->
                pairs(scheme).mapNotNull { (name, fg, bg) ->
                    val ratio = contrast(fg, bg)
                    if (ratio < 4.5) "${color.id} $mode: $name is ${"%.2f".format(ratio)}:1" else null
                }
            }
        }
        assertTrue("Too little contrast:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun cookinStashKeepsItsColors() {
        val set = FixedColorSets.getValue(AppColor.COOKINSTASH)
        assertEquals(Color(0xFF1E5E46), set.light.primary)
        assertEquals(Color(0xFFF5B83D), set.light.tertiaryContainer) // the honey yellow chip
        assertEquals(Color(0xFF8FD3B4), set.dark.primary)
    }

    @Test fun theErrorCardIsTheSameInEveryColor() {
        FixedColorSets.values.forEach { set ->
            assertEquals(Color(0xFFFCE4DC), set.light.errorContainer)
            assertEquals(Color(0xFF7A1E0E), set.light.onErrorContainer)
            assertEquals(Color(0xFF4A1B12), set.dark.errorContainer)
            assertEquals(Color(0xFFFFD9CF), set.dark.onErrorContainer)
        }
    }
}
