package com.sabri.recipes.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion

// How one screen grows out of the thing that was tapped on the screen before (docs/design/MOTION.md:
// "Opening a recipe" and "Other screens"). Nav.kt remembers for every opened screen what it came
// from (a ScreenOrigin); both screens mark the shared thing with the same key.

/**
 * A screen was opened by tapping the element with [key] on the screen with route [fromRoute].
 * [Kind.WHOLE_SCREEN]: the new screen grows out of that element and shrinks back into it.
 * [Kind.PICTURE]: only the recipe picture travels ([pictureUrl] lets the recipe screen show it at
 * once, before its data has loaded).
 */
data class ScreenOrigin(val key: String, val fromRoute: String?, val kind: Kind, val pictureUrl: String? = null) {
    enum class Kind { WHOLE_SCREEN, PICTURE }
}

/** Keys of the things screens grow out of. The same key goes on both screens. */
object SharedKeys {
    const val SETTINGS = "settings"
    const val CATEGORIES = "categories"
    const val ADD = "add"
    fun card(recipeId: Long) = "card-$recipeId"
    fun picture(recipeId: Long) = "picture-$recipeId"
    fun edit(recipeId: Long) = "edit-$recipeId"
}

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = staticCompositionLocalOf<SharedTransitionScope?> { null }

/** The enter/exit scope of the screen being drawn (from the nav host). */
val LocalScreenScope = staticCompositionLocalOf<AnimatedVisibilityScope?> { null }

/** How the screen being drawn was opened, or null (a share, a notification, after an import). */
val LocalScreenOrigin = staticCompositionLocalOf<ScreenOrigin?> { null }

/** The route of the screen on top right now (the one being opened, or the one going back to). */
val LocalTopRoute = staticCompositionLocalOf<String?> { null }

@OptIn(ExperimentalSharedTransitionApi::class)
private val ScreenBounds = BoundsTransform { _, _ -> Motion.tween(Motion.Screen, Motion.Standard) }

/**
 * Marks the thing a screen grows out of ([isScreen] = false: a button, a card) or the screen that
 * grows ([isScreen] = true). The button vanishes quickly as the screen grows out of it; going back,
 * the screen stays visible until it has nearly shrunk into the button, which then fades back in.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedScreenBounds(key: String, isScreen: Boolean): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val screen = LocalScreenScope.current ?: return this
    if (LocalReduceMotion.current) return this
    val late = Motion.Screen - Motion.Short - 50
    val enter = if (isScreen) fadeIn(Motion.tween(Motion.Short)) else fadeIn(Motion.tween(Motion.Short, delayMillis = late))
    val exit = if (isScreen) fadeOut(Motion.tween(Motion.Short, delayMillis = late)) else fadeOut(Motion.tween(Motion.Short / 2))
    val clip = MaterialTheme.shapes.extraLarge
    return with(shared) {
        this@sharedScreenBounds.sharedBounds(
            rememberSharedContentState(key),
            screen,
            enter = enter,
            exit = exit,
            boundsTransform = ScreenBounds,
            clipInOverlayDuringTransition = OverlayClip(clip),
        )
    }
}

/** The recipe picture that travels from a card on Home to the top of the recipe screen and back. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedPicture(key: String): Modifier {
    val shared = LocalSharedTransitionScope.current ?: return this
    val screen = LocalScreenScope.current ?: return this
    if (LocalReduceMotion.current) return this
    return with(shared) {
        this@sharedPicture.sharedElement(rememberSharedContentState(key), screen, boundsTransform = ScreenBounds)
    }
}
