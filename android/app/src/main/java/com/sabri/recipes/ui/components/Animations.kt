package com.sabri.recipes.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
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
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Small motion pieces shared by all screens (docs/design/MOTION.md). Each one checks
// LocalReduceMotion itself, so a screen never has to.

// ── Pressing ──────────────────────────────────────────────────────────────────────────────────────

/**
 * A subtle squish to [Motion.PressScale] (96 %) while pressed, springing back with [Motion.pop] on
 * release. A quick tap still squishes all the way before it springs back; the tap itself is never
 * delayed.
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
                    press = launch { scale.animateTo(Motion.PressScale, Motion.tween(Motion.Short, Motion.Exit)) }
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

/** Rises [distance] into place while fading in over [durationMillis], [delayMillis] after it first appears. */
@Composable
fun Modifier.riseIn(delayMillis: Int = 0, distance: Dp = 24.dp, durationMillis: Int = Motion.Medium): Modifier {
    if (!Motion.extras(LocalReduceMotion.current)) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, Motion.tween(durationMillis, Motion.Enter, delayMillis)) }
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

/** Slides down a little while fading in ([Motion.Medium]) when it first appears. */
@Composable
fun Modifier.dropIn(distance: Dp = 16.dp): Modifier {
    if (!Motion.extras(LocalReduceMotion.current)) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) { progress.animateTo(1f, Motion.tween(Motion.Medium, Motion.Enter)) }
    return graphicsLayer {
        alpha = progress.value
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
    onTextLayout: (TextLayoutResult) -> Unit = {},
) {
    if (!Motion.extras(LocalReduceMotion.current)) {
        Text(text, modifier, style = style, color = color, fontWeight = fontWeight, textAlign = textAlign, onTextLayout = onTextLayout)
        return
    }
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        contentAlignment = Alignment.CenterEnd,
        transitionSpec = {
            // Short, so a staggered row still finishes within 250 ms.
            val slide = Motion.tween<IntOffset>(Motion.Short, Motion.Standard, delayMillis)
            val size = SizeTransform(clip = true) { _, _ -> Motion.tween<IntSize>(Motion.Short, Motion.Standard, delayMillis) }
            when (roll) {
                Motion.Roll.NONE -> fadeIn(Motion.tween(Motion.Short)) togetherWith fadeOut(Motion.tween(Motion.Short))
                else -> {
                    val dir = if (roll == Motion.Roll.UP) 1 else -1
                    (slideInVertically(slide) { h -> h * dir } + fadeIn(Motion.tween(Motion.Short, delayMillis = delayMillis))) togetherWith
                        (slideOutVertically(slide) { h -> -h * dir } + fadeOut(Motion.tween(Motion.Short, delayMillis = delayMillis)))
                }
            } using size
        },
        label = "roll",
    ) { shown ->
        Text(
            shown, style = style, color = color, fontWeight = fontWeight, textAlign = textAlign,
            onTextLayout = { if (shown == text) onTextLayout(it) },
        )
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

private class Holder<T>(var value: T? = null)

/**
 * A dialog that fades in while scaling up from 95 % ([Motion.Dialog]), and fades out over
 * [Motion.Short] when [value] turns null. Simple motion: it doesn't grow out of a button. [content]
 * gets the last non-null [value], so it can still be drawn while it fades out.
 */
@Composable
fun <T : Any> AnimatedDialog(
    value: T?,
    onDismissRequest: () -> Unit,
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
            if (reduce) progress.snapTo(1f) else progress.animateTo(1f, Motion.tween(Motion.Dialog, Motion.Enter))
        } else if (open) {
            if (reduce) progress.snapTo(0f) else progress.animateTo(0f, Motion.tween(Motion.Short, Motion.Exit))
            open = false
            last.value = null
        }
    }
    val shown = last.value ?: return
    if (!opening && !open) return
    Dialog(onDismissRequest = onDismissRequest) {
        Box(
            Modifier.graphicsLayer {
                val p = progress.value
                val scale = 0.95f + 0.05f * p
                scaleX = scale
                scaleY = scale
                alpha = p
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

// ── Switching content sideways ────────────────────────────────────────────────────────────────────

/**
 * One motion for switching what a part of a screen shows: Ingredients ↔ Steps on the recipe screen.
 * (Home's category switch has its own row-by-row timing, [CategorySwitch].) The old content slides out the other way and
 * is gone after [Motion.Fade]; only then the new content slides in from [ShiftDp] on the side of the
 * tapped tab or chip and fades in. So the two are never blended. Items in the new content can arrive
 * one after another ([item], [enter] with a delay).
 */
object ContentSwitch {
    const val ShiftDp = 40
    const val OutSlideMillis = Motion.Short
    const val OutFadeMillis = Motion.Fade
    const val InDelayMillis = Motion.Fade
    const val InMillis = Motion.Dialog

    /** The new content, coming in from the side of [direction] (1 = from the right). */
    fun enter(direction: Int, shiftPx: Int, delayMillis: Int = 0): EnterTransition =
        slideInHorizontally(Motion.tween(InMillis, Motion.Enter, InDelayMillis + delayMillis)) { direction * shiftPx } +
            fadeIn(Motion.tween(InMillis, Motion.Enter, InDelayMillis + delayMillis))

    /** The old content, leaving toward the other side. */
    fun exit(direction: Int, shiftPx: Int): ExitTransition =
        slideOutHorizontally(Motion.tween(OutSlideMillis, Motion.Exit)) { -direction * shiftPx } +
            fadeOut(Motion.tween(OutFadeMillis, Motion.Exit))

    /** Both together, for an AnimatedContent. The height just changes, so the page never moves by itself. */
    fun transform(direction: Int, shiftPx: Int): ContentTransform =
        ContentTransform(
            targetContentEnter = enter(direction, shiftPx),
            initialContentExit = exit(direction, shiftPx),
            sizeTransform = SizeTransform(clip = false) { _, _ -> snap() },
        )

    /** One staggered item inside the new content (on top of [enter]), [delayMillis] later than the first. */
    fun item(shiftPx: Int, delayMillis: Int): EnterTransition =
        slideInHorizontally(Motion.tween(Motion.Short, Motion.Enter, InDelayMillis + delayMillis)) { shiftPx } +
            fadeIn(Motion.tween(Motion.Short, delayMillis = InDelayMillis + delayMillis))

    /** Where the old content is [elapsedMillis] into its exit: x offset (px) and alpha, as in [exit]. */
    fun exitAt(elapsedMillis: Float, direction: Int, shiftPx: Int): Pair<Float, Float> {
        val slide = Motion.Exit.transform((elapsedMillis / OutSlideMillis).coerceIn(0f, 1f))
        val fade = Motion.Exit.transform((elapsedMillis / OutFadeMillis).coerceIn(0f, 1f))
        return -direction * shiftPx * slide to 1f - fade
    }
}

/**
 * Switching category on Home: the cards change row by row. The old row slides 40 dp to the side and
 * fades out (linear); the new row comes in from the chip's side and fades in a moment later, when the
 * old one has almost gone. Each row starts [Motion.CategoryRowDelay] after the row above it. So while
 * one row swaps, the rows above already show the new cards and the rows below still the old ones: the
 * list is never empty, and old and new are never both clearly visible in the same place.
 *
 * Not [ContentSwitch]'s timing: its old content is gone before the new one starts, which can't be
 * seen with text (the recipe tabs) but shows as a blink with big pictures.
 */
object CategorySwitch {
    /** One row of cards on screen when the switch started (px in the list): where its old picture is. */
    data class Band(val top: Float, val bottom: Float)

    /** The old and the new cards of a row at one moment: x offsets (px) and opacities. */
    data class RowState(val oldX: Float, val oldAlpha: Float, val newX: Float, val newAlpha: Float)

    /** When row [row] (0 = the first one on screen) starts leaving, after the tap. */
    fun oldStart(row: Int): Int = min(row.coerceAtLeast(0), Motion.CategoryRows - 1) * Motion.CategoryRowDelay

    /** When the new cards of row [row] start coming in, after the tap. */
    fun newStart(row: Int): Int = oldStart(row) + Motion.CategoryInDelay

    /** When the last of [rows] old rows has gone. */
    fun oldDone(rows: Int): Int = oldStart(rows - 1) + Motion.CategoryOut

    /** When the last of [rows] new rows has fully arrived. */
    fun settled(rows: Int): Int = newStart(rows - 1) + Motion.CategoryIn

    /**
     * Row [row] at [elapsedMillis] after the tap. [composedAtMillis]: when the row's new cards were
     * composed (they wait for the database); a row composed after its start time starts right then.
     */
    fun rowAt(elapsedMillis: Float, row: Int, direction: Int, shiftPx: Int, composedAtMillis: Float = 0f): RowState {
        val out = ((elapsedMillis - oldStart(row)) / Motion.CategoryOut).coerceIn(0f, 1f)
        val inStart = max(newStart(row).toFloat(), composedAtMillis)
        val incoming = Motion.Enter.transform(((elapsedMillis - inStart) / Motion.CategoryIn).coerceIn(0f, 1f))
        return RowState(
            oldX = -direction * shiftPx * out,
            oldAlpha = 1f - out,
            newX = direction * shiftPx * (1f - incoming),
            newAlpha = incoming,
        )
    }

    /** How long new cards composed [composedAtMillis] after the tap wait before coming in (never negative). */
    fun newDelay(row: Int, composedAtMillis: Int): Int = (newStart(row) - composedAtMillis).coerceAtLeast(0)

    /** The new cards of row [row], composed [composedAtMillis] after the tap: the same timing as [rowAt]. */
    fun enter(direction: Int, shiftPx: Int, row: Int, composedAtMillis: Int): EnterTransition {
        val delay = newDelay(row, composedAtMillis)
        return slideInHorizontally(Motion.tween(Motion.CategoryIn, Motion.Enter, delay)) { direction * shiftPx } +
            fadeIn(Motion.tween(Motion.CategoryIn, Motion.Enter, delay))
    }

    /** The rows of cards from their top (y) and height (px): cards with the same top are one row. Top to bottom. */
    fun bands(cards: List<Pair<Int, Int>>): List<Band> =
        cards.groupBy({ it.first }, { it.first + it.second })
            .map { (top, bottoms) -> Band(top.toFloat(), bottoms.max().toFloat()) }
            .sortedBy { it.top }
}

/**
 * A picture of a list, for sliding its old content out after the list has already changed (a lazy
 * list can't keep its old items). [capture] takes the picture and the rows of cards in it;
 * [slideOut] moves the rows out one after another, as in [CategorySwitch]. Attach with [crossfadeSource].
 */
@Stable
class ListCrossfade internal constructor(internal val layer: GraphicsLayer) {
    internal var image by mutableStateOf<ImageBitmap?>(null)
    internal var clipTop by mutableFloatStateOf(0f)
    internal var bands: List<CategorySwitch.Band> = emptyList()
    internal var elapsed by mutableFloatStateOf(0f)
    internal var direction = 1
    internal var shiftPx = 0

    /**
     * Pictures the list as it is now. Only what's below [top] (px) moves, in [bands] (the rows of cards
     * on screen; when there are none, everything below [top] as one row). False if that failed.
     */
    suspend fun capture(top: Float = 0f, bands: List<CategorySwitch.Band> = emptyList()): Boolean {
        val shot = runCatching { layer.toImageBitmap() }.getOrNull() ?: return false
        clipTop = top
        this.bands = bands
        elapsed = 0f
        image = shot
        return true
    }

    /** Slides the rows out toward the side away from [direction], row by row, then drops the picture. */
    suspend fun slideOut(direction: Int, shiftPx: Int) {
        val shot = image ?: return
        this.direction = direction
        this.shiftPx = shiftPx
        try {
            val done = CategorySwitch.oldDone(bands.size.coerceAtLeast(1)).toFloat()
            val time = Animatable(0f)
            time.animateTo(done, Motion.tween(done.toInt(), LinearEasing)) { elapsed = value }
        } finally {
            if (image === shot) image = null
        }
    }

    /** Drops the picture at once. */
    fun clear() {
        image = null
    }

    val showing: Boolean get() = image != null
}

@Composable
fun rememberListCrossfade(): ListCrossfade {
    val layer = rememberGraphicsLayer()
    return remember(layer) { ListCrossfade(layer) }
}

/**
 * Records what's drawn (for the next [ListCrossfade.capture]) and draws the leaving rows on top: the
 * picture once per row, clipped to that row, with the row's own offset and opacity. The gaps between
 * rows are background anyway.
 */
fun Modifier.crossfadeSource(crossfade: ListCrossfade): Modifier = drawWithContent {
    crossfade.layer.record { this@drawWithContent.drawContent() }
    drawLayer(crossfade.layer)
    val shot = crossfade.image ?: return@drawWithContent
    val top = crossfade.clipTop
    val bands = crossfade.bands.ifEmpty { listOf(CategorySwitch.Band(top, size.height)) }
    bands.forEachIndexed { row, band ->
        val state = CategorySwitch.rowAt(crossfade.elapsed, row, crossfade.direction, crossfade.shiftPx)
        val bandTop = max(band.top, top)
        if (state.oldAlpha <= 0f || band.bottom <= bandTop) return@forEachIndexed
        clipRect(top = bandTop, bottom = band.bottom) {
            translate(left = state.oldX) { drawImage(shot, alpha = state.oldAlpha) }
        }
    }
}
