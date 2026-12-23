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
 * the tapped spot until the old picture is gone, so the new colors spread out in a circle.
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
    internal val progress = Animatable(0f)

    /**
     * False while the circle hasn't passed the status bar yet: the status bar icons keep their old
     * light/dark look until then, so they stay readable on the old picture.
     */
    var barsShowNew by mutableStateOf(true)
        private set

    private val runs = SingleRun()
    private var job: Job? = null

    /** Applies [apply] (the color or mode change) behind a circle growing from [from] (root coordinates). */
    fun change(from: Offset?, apply: () -> Unit) {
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
            snapshot = shot
            barsShowNew = false
            apply()
            try {
                progress.animateTo(1f, Motion.tween(Motion.Reveal, Motion.Enter)) {
                    if (!barsShowNew) {
                        val radius = Motion.revealRadius(value, center, view.width.toFloat(), view.height.toFloat(), 0f)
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
 * (edge to edge, so also behind the system bars). The hole's edge is soft over 1.5 dp.
 */
@Composable
fun ThemeRevealOverlay(reveal: ThemeReveal) {
    val shot = reveal.snapshot ?: return
    Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        drawImage(shot, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
        val soft = 1.5.dp.toPx()
        val radius = Motion.revealRadius(reveal.progress.value, reveal.center, size.width, size.height, soft)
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
    }
}
