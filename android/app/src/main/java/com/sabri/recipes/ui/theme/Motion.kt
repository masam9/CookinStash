package com.sabri.recipes.ui.theme

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * How things move in CookinStash. The rules for when to use what are in docs/design/MOTION.md;
 * screens use only these values, never their own durations or curves.
 */
object Motion {
    /** Small state changes: colors, fades, a check mark. */
    const val Short = 150

    /** Taps that change content: tabs, chips, cards appearing. */
    const val Medium = 250

    /** Layout changes: grid toggle, list items moving. */
    const val Long = 400

    /** Moving between screens, the shared picture. */
    const val Screen = 450

    /** Things arriving (decelerate). */
    val Enter = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Things leaving (accelerate). */
    val Exit = CubicBezierEasing(0.3f, 0f, 1f, 1f)

    /** Something moving from A to B on screen. */
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** One slow shape change of the egg while the app waits (a loop, so it may be longer than [Screen]). */
    const val Wobble = 1600

    /** The small bounce on a check, a selected circle, a finished stage. */
    fun <T> pop(): SpringSpec<T> = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)

    /** Items arriving one after another: this much later per item… */
    const val StaggerMillis = 40

    /** …for at most this many items; the rest arrive together with the last of them. */
    const val StaggerItems = 5

    /** Steps arriving one by one after switching to the Steps tab. Off: they arrive together. */
    const val StaggerSteps = true

    /** Recipe cards rising in one by one after choosing a category. Off: they rise together. */
    const val StaggerCards = true

    /**
     * Changing the app color: true = the new colors spread out from the tapped circle, false = a
     * quick crossfade. Switch to false if the spread isn't smooth on a phone.
     */
    const val ColorSpread = true

    fun <T> tween(durationMillis: Int, easing: Easing = Standard, delayMillis: Int = 0): TweenSpec<T> =
        androidx.compose.animation.core.tween(durationMillis, delayMillis, easing)

    /** [pop] normally, a plain [tween] when animations are reduced (no bounce). */
    fun <T> popOrTween(reduce: Boolean): FiniteAnimationSpec<T> = if (reduce) tween(Motion.Short) else pop()

    // ── Rules that don't need a phone (unit-tested) ─────────────────────────────────────────────

    /** "Remove animations" is on when Android's animator duration scale is 0. */
    fun reduceMotionFor(animatorDurationScale: Float): Boolean = animatorDurationScale == 0f

    /** Delay of the item at [index] in a staggered group; 0 for everyone when reduced or [enabled] is off. */
    fun staggerDelay(index: Int, reduce: Boolean, enabled: Boolean = true): Int =
        if (reduce || !enabled || index <= 0) 0 else min(index, StaggerItems - 1) * StaggerMillis

    /** Whether the small creative extras run: pop, stretch, squish, rise, wobble. */
    fun extras(reduce: Boolean): Boolean = !reduce

    /** Whether looping animations (the egg wobble) run. */
    fun loops(reduce: Boolean): Boolean = !reduce

    /**
     * How wide the segmented-control thumb is while it travels: 1 at both ends, 25 % wider halfway.
     * [travelled] runs 0 → 1 from the old segment to the new one.
     */
    fun thumbStretch(travelled: Float, reduce: Boolean): Float =
        if (reduce) 1f else 1f + 0.25f * sin(PI.toFloat() * travelled.coerceIn(0f, 1f))

    /** Which way changed numbers roll: up when the value grows, down when it shrinks. */
    fun rollDirection(from: Int?, to: Int?): Roll = when {
        from == null || to == null || from == to -> Roll.NONE
        to > from -> Roll.UP
        else -> Roll.DOWN
    }

    enum class Roll { UP, DOWN, NONE }
}

/** True when the phone's "Remove animations" is on: everything instant, loops still, no extras. */
val LocalReduceMotion = staticCompositionLocalOf { false }

/**
 * Reads Android's animator duration scale and follows it while the app is open. Compose itself
 * already finishes its animations at once when the scale is 0; this flag also stops the loops and
 * skips the extras.
 */
@Composable
internal fun rememberReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var reduce by remember { mutableStateOf(readReduceMotion(resolver)) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduce = readReduceMotion(resolver)
            }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        reduce = readReduceMotion(resolver)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduce
}

private fun readReduceMotion(resolver: ContentResolver): Boolean =
    Motion.reduceMotionFor(Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f))
