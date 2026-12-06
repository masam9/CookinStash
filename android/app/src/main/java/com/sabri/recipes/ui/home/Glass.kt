package com.sabri.recipes.ui.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.sabri.recipes.ui.theme.LocalAppDarkTheme
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

/**
 * The frosted glass on Home: the bottom bar ([BottomBar]) and the strip behind the pinned category
 * row. It blurs Home's list under a translucent surface tint, light or dark with the theme.
 */
@Composable
internal fun homeGlass(): HazeStyle {
    val colors = MaterialTheme.colorScheme
    val dark = LocalAppDarkTheme.current
    // Dark glass stays dark; the tint is strong enough that the icons stay readable over a dark photo.
    return HazeStyle(
        backgroundColor = colors.background,
        tints = listOf(HazeTint(colors.surface.copy(alpha = if (dark) 0.8f else 0.68f))),
        blurRadius = 22.dp,
        noiseFactor = 0f,
    )
}

/** The thin light edge around Home's glass. */
@Composable
@ReadOnlyComposable
internal fun homeGlassEdge(): Color = MaterialTheme.colorScheme.surfaceBright.copy(alpha = 0.6f)

/** The shadow under Home's glass. */
internal val HomeGlassShadow = 6.dp
