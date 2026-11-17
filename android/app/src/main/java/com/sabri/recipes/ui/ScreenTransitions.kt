package com.sabri.recipes.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect

// Moving between screens is simple (docs/design/MOTION.md): a shared axis slide. The one exception
// is opening a recipe from its picture on Home; for that, Nav.kt remembers where the picture was.

/**
 * A recipe was opened by tapping its card on the screen with route [fromRoute]. The card's picture
 * ([pictureUrl], already loaded) sat at [bounds] (root coordinates, px) with corners of [cornerPx];
 * the recipe screen grows it from there into its header and shrinks it back on the way out.
 */
data class ScreenOrigin(val fromRoute: String?, val pictureUrl: String, val bounds: Rect, val cornerPx: Float)

/** The enter/exit scope of the screen being drawn (from the nav host). */
val LocalScreenScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** How the screen being drawn was opened from a picture, or null (every other way of opening it). */
val LocalScreenOrigin = staticCompositionLocalOf<ScreenOrigin?> { null }

/** The route of the screen on top right now (the one being opened, or the one going back to). */
val LocalTopRoute = staticCompositionLocalOf<String?> { null }
