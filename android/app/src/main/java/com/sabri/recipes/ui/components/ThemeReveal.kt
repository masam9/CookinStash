package com.sabri.recipes.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import com.sabri.recipes.ui.theme.SingleRun
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.roundToInt

/**
 * Changing the app color or mode (docs/design/MOTION.md): the whole app switches to the new colors at
 * once underneath, and a picture of the old screen is drawn on top. A round hole in it grows from
 * the tapped spot until the old picture is gone, so the new colors spread out in a circle. For
 * another color, a band of that color runs along the inside of the circle's edge, like wet paint.
 *
 * Old and new are on screen together, so the layout has to be the same before and after the change.
 *
 * The picture is a copy of the whole window (PixelCopy), so the circle also covers the status and
 * navigation bar areas. Only one circle runs at a time: a new change finishes the running one at
 * once and starts from the new tap. With "Remove animations" on, the change is instant.
 */
@Stable
class ThemeReveal internal constructor(
    private val view: View,
    private val scope: CoroutineScope,
    private val reduce: () -> Boolean,
) {
    internal var snapshot by mutableStateOf<ImageBitmap?>(null)
    internal var center by mutableStateOf(Offset.Zero)

    /** The new color running along the circle's edge, or null for light/dark. Set together with [snapshot]. */
    internal var paint by mutableStateOf<Color?>(null)

    /** How far the circle is, 0 to 1. With [paint] it's the even time, and [Motion] puts the curve on it. */
    internal val progress = Animatable(0f)

    /** The circle's radius right now. [softEdge] only counts without paint: its edge runs further anyway. */
    internal fun radius(width: Float, height: Float, density: Float, softEdge: Float): Float =
        if (paint == null) Motion.revealRadius(progress.value, center, width, height, softEdge)
        else Motion.paintEdge(progress.value, center, width, height, density)

    /**
     * False while the circle hasn't passed the status bar yet: the status bar icons keep their old
     * light/dark look until then, so they stay readable on the old picture.
     */
    var barsShowNew by mutableStateOf(true)
        private set

    private val runs = SingleRun()
    private var job: Job? = null

    /**
     * Applies [apply] (the color or mode change) behind a circle growing from [from] (root coordinates).
     * [paint] is the new color for the band along its edge; without it, the circle has no band.
     */
    fun change(from: Offset?, paint: Color? = null, apply: () -> Unit) {
        val run = runs.start()
        val running = snapshot != null
        job?.cancel()
        snapshot = null
        barsShowNew = true
        if (reduce() || from == null) {
            apply()
            return
        }
        job = scope.launch {
            // A circle that was still running ends at once; wait until that's on screen before the
            // next picture is taken, so it never contains half of the previous circle.
            if (running) repeat(2) { withFrameNanos { } }
            val shot = capture()
            if (!runs.isCurrent(run)) return@launch
            if (shot == null) {
                apply()
                return@launch
            }
            progress.snapTo(0f)
            center = from
            this@ThemeReveal.paint = paint
            snapshot = shot
            barsShowNew = false
            apply()
            try {
                val spec = if (paint == null) Motion.tween<Float>(Motion.Reveal, Motion.Enter) else Motion.tween(Motion.Paint, LinearEasing)
                progress.animateTo(1f, spec) {
                    if (!barsShowNew) {
                        val radius = radius(view.width.toFloat(), view.height.toFloat(), view.resources.displayMetrics.density, softEdge = 0f)
                        if (Motion.revealCoversTop(center, radius, view.width.toFloat())) barsShowNew = true
                    }
                }
            } finally {
                if (snapshot === shot) {
                    snapshot = null
                    barsShowNew = true
                }
            }
        }
    }

    /** A copy of what the window shows right now, or null if that isn't possible. */
    private suspend fun capture(): ImageBitmap? {
        val window = view.context.findActivity()?.window ?: return null
        val root = view.rootView
        if (root.width <= 0 || root.height <= 0) return null
        val bitmap = runCatching { Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888) }.getOrNull() ?: return null
        return suspendCancellableCoroutine { cont ->
            runCatching {
                PixelCopy.request(
                    window,
                    bitmap,
                    { result -> if (cont.isActive) cont.resume(if (result == PixelCopy.SUCCESS) bitmap.asImageBitmap() else null) },
                    Handler(Looper.getMainLooper()),
                )
            }.onFailure { if (cont.isActive) cont.resume(null) }
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

val LocalThemeReveal = staticCompositionLocalOf<ThemeReveal?> { null }

@Composable
fun rememberThemeReveal(): ThemeReveal {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val reduce by rememberUpdatedState(LocalReduceMotion.current)
    return remember(view, scope) { ThemeReveal(view, scope) { reduce } }
}

/**
 * Draws the old screen with the growing hole. Goes on top of everything, filling the whole window
 * (edge to edge, so also behind the system bars). The hole's edge is soft over 1.5 dp. The paint is drawn
 * after the hole, so it covers the new screen for a moment.
 */
@Composable
fun ThemeRevealOverlay(reveal: ThemeReveal) {
    val shot = reveal.snapshot ?: return
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        drawImage(shot, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
        val soft = 1.5.dp.toPx()
        val radius = reveal.radius(size.width, size.height, density, softEdge = soft)
        if (radius > 0f) {
            val solid = ((radius - soft) / radius).coerceIn(0f, 1f)
            drawCircle(
                brush = Brush.radialGradient(
                    0f to Color.Black,
                    solid to Color.Black,
                    1f to Color.Transparent,
                    center = reveal.center,
                    radius = radius,
                ),
                radius = radius,
                center = reveal.center,
                blendMode = BlendMode.DstOut,
            )
        }
        val paint = reveal.paint ?: return@Canvas
        val band = Motion.paintBand(reveal.progress.value, radius, density) ?: return@Canvas
        drawCircle(
            brush = Brush.radialGradient(
                // Always the same color, also where it's invisible, so there's no grey in between.
                *Array(band.places.size) { i -> band.places[i] to paint.copy(alpha = band.strengths[i]) },
                center = reveal.center,
                radius = band.radius,
            ),
            radius = band.radius,
            center = reveal.center,
        )
    }
}
