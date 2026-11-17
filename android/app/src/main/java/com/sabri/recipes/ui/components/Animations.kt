package com.sabri.recipes.ui.components

import android.view.View
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

// Small motion pieces shared by all screens (docs/design/MOTION.md). Each one checks
// LocalReduceMotion itself, so a screen never has to.

// ── Pressing ──────────────────────────────────────────────────────────────────────────────────────

/**
 * A short squish to 90 % while pressed, springing back with [Motion.pop] on release. A quick tap
 * still squishes all the way before it springs back; the tap itself is never delayed.
 */
@Composable
fun Modifier.squish(interactionSource: InteractionSource): Modifier {
    if (!Motion.extras(LocalReduceMotion.current)) return this
    val scale = remember { Animatable(1f) }
    LaunchedEffect(interactionSource) {
        var press: Job? = null
        var release: Job? = null
        interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is PressInteraction.Press -> {
                    release?.cancel()
                    press = launch { scale.animateTo(0.9f, Motion.tween(Motion.Short, Motion.Exit)) }
                }
                is PressInteraction.Release, is PressInteraction.Cancel -> {
                    val pressing = press
                    release = launch {
                        pressing?.join()
                        scale.animateTo(1f, Motion.pop())
                    }
                }
            }
        }
    }
    return graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/** A remembered interaction source, for buttons that [squish]. */
@Composable
fun rememberPress(): MutableInteractionSource = remember { MutableInteractionSource() }

// ── Arriving ──────────────────────────────────────────────────────────────────────────────────────

/** Rises [distance] into place while fading in, [delayMillis] after it first appears. */
@Composable
fun Modifier.riseIn(delayMillis: Int = 0, distance: Dp = 24.dp): Modifier {
    if (!Motion.extras(LocalReduceMotion.current)) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, Motion.tween(Motion.Medium, Motion.Enter, delayMillis)) }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * distance.toPx()
    }
}

/** Pops in from 60 % with [Motion.pop], [delayMillis] after it first appears. */
@Composable
fun Modifier.popIn(delayMillis: Int = 0): Modifier {
    if (!Motion.extras(LocalReduceMotion.current)) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(delayMillis.toLong())
        progress.animateTo(1f, Motion.pop())
    }
    return graphicsLayer {
        val scale = 0.6f + 0.4f * progress.value
        scaleX = scale
        scaleY = scale
        alpha = progress.value.coerceIn(0f, 1f)
    }
}

/** Drops in from above with a small bounce ([Motion.pop]) when it first appears. */
@Composable
fun Modifier.dropIn(distance: Dp = 16.dp): Modifier {
    if (!Motion.extras(LocalReduceMotion.current)) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, Motion.pop()) }
    return graphicsLayer {
        alpha = progress.value.coerceIn(0f, 1f)
        translationY = (progress.value - 1f) * distance.toPx()
    }
}

// ── Numbers ───────────────────────────────────────────────────────────────────────────────────────

/**
 * Text that rolls like a counter when it changes: the new text comes up from below when [roll] is
 * [Motion.Roll.UP], down from above when [Motion.Roll.DOWN]. Fast changes end on the last text.
 */
@Composable
fun RollingText(
    text: String,
    roll: Motion.Roll,
    style: TextStyle,
    modifier: Modifier = Modifier,
    delayMillis: Int = 0,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
) {
    if (!Motion.extras(LocalReduceMotion.current)) {
        Text(text, modifier, style = style, color = color, fontWeight = fontWeight, textAlign = textAlign)
        return
    }
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        contentAlignment = Alignment.CenterEnd,
        transitionSpec = {
            val slide = Motion.tween<IntOffset>(Motion.Medium, Motion.Standard, delayMillis)
            val size = SizeTransform(clip = true) { _, _ -> Motion.tween<IntSize>(Motion.Medium, Motion.Standard, delayMillis) }
            when (roll) {
                Motion.Roll.NONE -> fadeIn(Motion.tween(Motion.Short)) togetherWith fadeOut(Motion.tween(Motion.Short))
                else -> {
                    val dir = if (roll == Motion.Roll.UP) 1 else -1
                    (slideInVertically(slide) { h -> h * dir } + fadeIn(Motion.tween(Motion.Medium, delayMillis = delayMillis))) togetherWith
                        (slideOutVertically(slide) { h -> -h * dir } + fadeOut(Motion.tween(Motion.Short, delayMillis = delayMillis)))
                }
            } using size
        },
        label = "roll",
    ) { shown ->
        Text(shown, style = style, color = color, fontWeight = fontWeight, textAlign = textAlign)
    }
}

// ── Checking off ──────────────────────────────────────────────────────────────────────────────────

/**
 * A line running through text from left to right as [progress] goes 0 → 1, line by line when the
 * text wraps ([layout]); without a layout, one line through the middle.
 */
fun Modifier.strikeThrough(progress: () -> Float, color: () -> Color, layout: () -> TextLayoutResult? = { null }): Modifier =
    drawWithContent {
        drawContent()
        val p = progress()
        if (p <= 0f) return@drawWithContent
        val stroke = 1.5.dp.toPx()
        val l = layout()
        if (l == null) {
            val y = size.height / 2
            drawLine(color(), Offset(0f, y), Offset(size.width * p, y), stroke)
            return@drawWithContent
        }
        val widths = (0 until l.lineCount).map { l.getLineRight(it) - l.getLineLeft(it) }
        var left = widths.sum() * p
        for (i in 0 until l.lineCount) {
            if (left <= 0f) break
            val start = l.getLineLeft(i)
            val drawn = min(widths[i], left)
            val y = (l.getLineTop(i) + l.getLineBottom(i)) / 2
            drawLine(color(), Offset(start, y), Offset(start + drawn, y), stroke)
            left -= widths[i]
        }
    }

// ── Dialogs ───────────────────────────────────────────────────────────────────────────────────────

/** Where a dialog grows from: the button that opens it. Attach with [dialogOrigin]. */
@Stable
class DialogOrigin {
    private var coordinates: LayoutCoordinates? = null
    private var view: View? = null

    internal fun attach(coordinates: LayoutCoordinates, view: View) {
        this.coordinates = coordinates
        this.view = view
    }

    /** The button's center on the screen right now, or null if it isn't shown. */
    fun center(): Offset? {
        val c = coordinates?.takeIf { it.isAttached } ?: return null
        val v = view ?: return null
        return c.boundsInWindow().center + v.screenOffset()
    }
}

@Composable
fun rememberDialogOrigin(): DialogOrigin = remember { DialogOrigin() }

@Composable
fun Modifier.dialogOrigin(origin: DialogOrigin): Modifier {
    val view = LocalView.current
    return onPlaced { origin.attach(it, view) }
}

private fun View.screenOffset(): Offset {
    val location = IntArray(2)
    rootView.getLocationOnScreen(location)
    return Offset(location[0].toFloat(), location[1].toFloat())
}

private class Holder<T>(var value: T? = null)

/**
 * A dialog that grows out of [from] (a point on the screen, usually [DialogOrigin.center]) with a
 * small overshoot, and shrinks back toward it when [value] turns null. [content] gets the last
 * non-null [value], so it can still be drawn while it shrinks.
 */
@Composable
fun <T : Any> AnimatedDialog(
    value: T?,
    onDismissRequest: () -> Unit,
    from: Offset? = null,
    content: @Composable (T) -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val last = remember { Holder<T>() }
    if (value != null) last.value = value
    var open by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    val opening = value != null
    LaunchedEffect(opening) {
        if (opening) {
            open = true
            if (reduce) progress.snapTo(1f) else progress.animateTo(1f, Motion.pop())
        } else if (open) {
            if (reduce) progress.snapTo(0f) else progress.animateTo(0f, Motion.tween(Motion.Short, Motion.Exit))
            open = false
            last.value = null
        }
    }
    val shown = last.value ?: return
    if (!opening && !open) return
    val origin by rememberUpdatedState(from)
    Dialog(onDismissRequest = onDismissRequest) {
        val view = LocalView.current
        var pivot by remember { mutableStateOf(TransformOrigin.Center) }
        Box(
            Modifier
                .onGloballyPositioned { c ->
                    val f = origin ?: return@onGloballyPositioned
                    val topLeft = c.positionInWindow() + view.screenOffset()
                    if (c.size.width > 0 && c.size.height > 0) {
                        pivot = TransformOrigin((f.x - topLeft.x) / c.size.width, (f.y - topLeft.y) / c.size.height)
                    }
                }
                .graphicsLayer {
                    val p = progress.value
                    val scale = 0.6f + 0.4f * p
                    scaleX = scale
                    scaleY = scale
                    alpha = p.coerceIn(0f, 1f)
                    transformOrigin = pivot
                },
        ) { content(shown) }
    }
}

/**
 * The look of Material's alert dialog (same colors, shape, type and spacing), for use inside
 * [AnimatedDialog]. The buttons wrap onto a second line with very large fonts.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DialogCard(
    title: String,
    confirmButton: @Composable () -> Unit,
    dismissButton: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.sizeIn(minWidth = 280.dp, maxWidth = 560.dp).semantics { paneTitle = title },
        shape = AlertDialogDefaults.shape,
        color = AlertDialogDefaults.containerColor,
        tonalElevation = AlertDialogDefaults.TonalElevation,
    ) {
        Column(Modifier.padding(24.dp)) {
            Text(
                title,
                Modifier.padding(bottom = 16.dp),
                style = MaterialTheme.typography.headlineSmall,
                color = AlertDialogDefaults.titleContentColor,
            )
            if (text != null) {
                CompositionLocalProvider(LocalContentColor provides AlertDialogDefaults.textContentColor) {
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) {
                        Box(Modifier.weight(1f, fill = false).padding(bottom = 24.dp)) { text() }
                    }
                }
            }
            FlowRow(
                Modifier.align(Alignment.End),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                dismissButton?.invoke()
                confirmButton()
            }
        }
    }
}

/** A text button for [DialogCard]. */
@Composable
fun DialogButton(text: String, onClick: () -> Unit, enabled: Boolean = true) = CookTextButton(text, onClick, enabled = enabled)

/** A text button that squishes when pressed. [color] defaults to the button's own (primary). */
@Composable
fun CookTextButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = Color.Unspecified) {
    val press = rememberPress()
    TextButton(onClick = onClick, enabled = enabled, interactionSource = press, modifier = modifier.squish(press)) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color)
    }
}

// ── Changing the app color ────────────────────────────────────────────────────────────────────────

/**
 * Lets the new app colors spread out from a tapped point: the screen is captured before the change,
 * then drawn on top with a growing hole ([Motion.ColorSpread]) or fading out (crossfade).
 */
@Stable
class ThemeReveal internal constructor(
    internal val layer: GraphicsLayer,
    private val scope: CoroutineScope,
    private val reduce: () -> Boolean,
) {
    internal var snapshot by mutableStateOf<ImageBitmap?>(null)
    internal var center by mutableStateOf(Offset.Unspecified)
    internal val progress = Animatable(0f)
    private var job: Job? = null

    /** Runs [apply] (the color or mode change) behind a reveal starting at [from], in root coordinates. */
    fun change(from: Offset?, apply: () -> Unit) {
        if (reduce()) {
            apply()
            return
        }
        job?.cancel()
        job = scope.launch {
            val shot = runCatching { layer.toImageBitmap() }.getOrNull()
            if (shot == null) {
                apply()
                return@launch
            }
            progress.snapTo(0f)
            center = from ?: Offset.Unspecified
            snapshot = shot
            apply()
            try {
                progress.animateTo(1f, Motion.tween(if (Motion.ColorSpread) Motion.Screen else Motion.Medium, Motion.Enter))
            } finally {
                if (snapshot === shot) snapshot = null
            }
        }
    }
}

val LocalThemeReveal = staticCompositionLocalOf<ThemeReveal?> { null }

@Composable
fun rememberThemeReveal(): ThemeReveal {
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()
    val reduce by rememberUpdatedState(LocalReduceMotion.current)
    return remember(layer, scope) { ThemeReveal(layer, scope) { reduce } }
}

/** Goes on the root of the app: records what's drawn (for the next capture) and draws the reveal. */
fun Modifier.themeReveal(reveal: ThemeReveal): Modifier = drawWithContent {
    reveal.layer.record {
        this@drawWithContent.drawContent()
        val shot = reveal.snapshot ?: return@record
        val p = reveal.progress.value
        if (Motion.ColorSpread) {
            val c = reveal.center.takeIf { it.isSpecified } ?: Offset(size.width / 2, size.height / 2)
            val far = max(max(hypot(c.x, c.y), hypot(size.width - c.x, c.y)), max(hypot(c.x, size.height - c.y), hypot(size.width - c.x, size.height - c.y)))
            val hole = Path().apply { addOval(Rect(c, far * p)) }
            clipPath(hole, ClipOp.Difference) { drawImage(shot) }
        } else {
            drawImage(shot, alpha = 1f - p)
        }
    }
    drawLayer(reveal.layer)
}

/** The center of what this is attached to, in root coordinates (for [ThemeReveal.change]). */
fun Modifier.rootCenter(onCenter: (Offset) -> Unit): Modifier = onGloballyPositioned { onCenter(it.boundsInRoot().center) }
