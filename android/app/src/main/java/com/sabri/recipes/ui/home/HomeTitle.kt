package com.sabri.recipes.ui.home

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sabri.recipes.ui.components.RollingText
import com.sabri.recipes.ui.theme.EggColors
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The title's top edge, below the status bar. */
private val TitleTop = 12.dp

/** Between the last letter and the yolk. */
private val YolkGap = 1.5.dp

/** The yolk is small, but easy to tap. */
private val YolkTouch = 48.dp

/**
 * The title's movements. It lives outside the list on Home, which throws its header away when it
 * scrolls off: the word is always the right one when the header comes back. Everything that changes
 * per frame is only read while drawing.
 */
@Stable
internal class HomeTitleState(word: String, hidden: Boolean, private val scope: CoroutineScope) {
    /** The word that's shown, or on its way in. */
    var word by mutableStateOf(word)
        private set

    /** The old word while its letters leave. */
    var leaving by mutableStateOf<String?>(null)
        private set

    /** The app has just started, and the title hasn't come in yet. */
    var hidden by mutableStateOf(hidden)
        private set

    /** Letters are moving, since [letterMillis]. */
    var moving by mutableStateOf(false)
        private set
    var letterMillis by mutableFloatStateOf(0f)
        private set

    private var yolk by mutableStateOf<YolkMotion?>(null)
    private var yolkMillis by mutableFloatStateOf(0f)
    private var yolkFrom = YolkPose()
    private var yolkJob: Job? = null

    // A cancelled run may only clean up after itself while nothing newer has started.
    private var letterRun = 0
    private var yolkRun = 0

    /** Where the title ends, from the top edge of the list's header (px). */
    var bottom = 0

    /** [new] is just there, and the yolk with it. */
    fun set(new: String) {
        letterRun++
        word = new
        leaving = null
        hidden = false
        moving = false
        yolkRun++
        yolkJob?.cancel()
        yolk = null
    }

    /** The app starts: the letters come in and the yolk falls in. */
    suspend fun arrive(new: String) {
        play(YolkMotion.FALL)
        runLetters(from = null, to = new)
    }

    /** The old letters leave, the letters of [new] come in, and the yolk hops over to its end. */
    suspend fun change(new: String) {
        // A change that's still running ends at once: this one starts from the word on its way in.
        play(YolkMotion.HOP)
        runLetters(from = word, to = new)
    }

    private suspend fun runLetters(from: String?, to: String) {
        val run = ++letterRun
        letterMillis = 0f
        leaving = from
        word = to
        hidden = false
        moving = true
        val end = HomeTitleMotion.lettersEnd(from.letters(), to.letters())
        try {
            animate(0f, end.toFloat(), animationSpec = Motion.tween(end, LinearEasing)) { value, _ ->
                if (run == letterRun) letterMillis = value
            }
        } finally {
            if (run == letterRun) {
                moving = false
                leaving = null
            }
        }
    }

    private fun String?.letters(): Int = (HomeTitleText.pieces(orEmpty()).size - 1).coerceAtLeast(0)

    /** A recipe was added. Another one during the jump doesn't start it again. */
    fun jump() {
        if (yolk != YolkMotion.JUMP) play(YolkMotion.JUMP)
    }

    /** The yolk was tapped, with [roomDp] to its right. */
    fun tap(roomDp: Float) = play(HomeTitleMotion.onTap(roomDp))

    private fun play(motion: YolkMotion) {
        yolkFrom = pose()
        yolkMillis = 0f
        yolk = motion
        val run = ++yolkRun
        yolkJob?.cancel()
        yolkJob = scope.launch {
            try {
                animate(0f, motion.millis.toFloat(), animationSpec = Motion.tween(motion.millis, LinearEasing)) { value, _ ->
                    if (run == yolkRun) yolkMillis = value
                }
            } finally {
                if (run == yolkRun) yolk = null
            }
        }
    }

    /** Where the yolk is right now. */
    fun pose(): YolkPose = yolk?.let { HomeTitleMotion.yolk(it, yolkMillis, yolkFrom) } ?: YolkPose()
}

/**
 * Home's title state, and what makes it move:
 * - The app starts (once, see [HomeTitleMemory.start]): everything comes in, after Home's first frame.
 * - [title] changes: the letters change and the yolk hops.
 * - [total], the number of all recipes, went up: the yolk jumps once Home is [fullyVisible].
 *
 * [line] is the line for the list that has loaded for [place] (null: not yet); what's shown is
 * [HomeTitleMemory.line]. Nothing plays while the title isn't on screen ([titleVisible], which gets
 * the title's bottom edge in the header) or with "Remove animations".
 */
@Composable
internal fun rememberHomeTitle(
    memory: HomeTitleMemory,
    title: String,
    line: CountLine?,
    place: ListPlace?,
    total: Int?,
    searching: Boolean,
    fullyVisible: Boolean,
    titleVisible: (titleBottom: Int) -> Boolean,
): HomeTitleState {
    val extras by rememberUpdatedState(Motion.extras(LocalReduceMotion.current))
    val visible by rememberUpdatedState(titleVisible)
    val loaded by rememberUpdatedState(place != null)
    val scope = rememberCoroutineScope()
    val state = remember { HomeTitleState(title, hidden = memory.startPending && extras, scope) }

    LaunchedEffect(title) {
        if (memory.startPending) {
            // After the first frame with the recipes in it, so it doesn't stutter while they load.
            withTimeoutOrNull(Motion.Screen.toLong()) { snapshotFlow { loaded }.first { it } }
            repeat(2) { withFrameNanos { } }
            if (memory.start() && extras && visible(state.bottom)) state.arrive(title) else state.set(title)
        } else if (state.hidden) {
            state.set(title)
        } else if (title != state.word) {
            if (extras && visible(state.bottom)) state.change(title) else state.set(title)
        }
    }
    LaunchedEffect(line, place, fullyVisible) { memory.show(line, place, fullyVisible) }
    LaunchedEffect(total, fullyVisible, searching) {
        if (total != null && memory.added(total, fullyVisible, searching, visible(state.bottom)) && extras) state.jump()
    }
    return state
}

/**
 * "My stash" or the selected category, with a little egg yolk as its full stop, and the number of
 * recipes ([line], rolling the way of [roll]) under it. See docs/design/MOTION.md, "Home's title".
 *
 * One line, always as tall as `displaySmall`: a name that doesn't fit gets the smaller style, then a
 * "…". TalkBack reads [title] and the number as one heading.
 */
@Composable
internal fun HomeTitle(state: HomeTitleState, title: String, line: CountLine?, roll: Motion.Roll) {
    val colors = MaterialTheme.colorScheme
    val big = MaterialTheme.typography.displaySmall
    val small = MaterialTheme.typography.headlineMedium
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    // Always as tall as the big style, so a smaller one never moves the rest.
    val sizer = remember(measurer, big, density) { measurer.measure("My", big) }
    val height = sizer.size.height
    val ground = sizer.firstBaseline
    val above = WindowInsets.statusBars.getTop(density) + with(density) { TitleTop.roundToPx() }
    SideEffect { state.bottom = above + height }

    Column(
        Modifier.fillMaxWidth().statusBarsPadding().padding(top = TitleTop).clearAndSetSemantics {
            heading()
            contentDescription = if (line == null) title else "$title, $line"
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(with(density) { height.toDp() })) {
            val width = constraints.maxWidth.toFloat()
            // The yolk grows with the letters.
            val yolk = with(density) { YolkSizeDp.dp.toPx() * big.fontSize.toPx() / big.fontSize.value.dp.toPx() }
            val gap = with(density) { YolkGap.toPx() }
            val measure = remember(measurer, big, small, density, width) {
                { text: String -> Word.measure(text, measurer, big, small, room = width - gap - yolk, ground) }
            }
            // Each word is measured once: the one that leaves was just on screen.
            val measured = remember(measure) { HashMap<String, Word>() }
            val word = measured.getOrPut(state.word) { measure(state.word) }
            val leaving = state.leaving?.let { measured.getOrPut(it) { measure(it) } }
            val ink = colors.onBackground

            Spacer(
                Modifier.fillMaxSize().drawBehind {
                    if (state.hidden) return@drawBehind
                    if (!state.moving) {
                        word.draw(this, ink)
                    } else {
                        val millis = state.letterMillis
                        leaving?.draw(this, ink) { HomeTitleMotion.leaving(it, millis) }
                        // They come from below, but never over the line under the title.
                        clipRect(left = -size.width, top = -size.height, right = 2 * size.width, bottom = size.height) {
                            word.draw(this, ink) { HomeTitleMotion.arriving(it, millis) }
                        }
                    }
                    val end = if (state.moving && leaving != null) {
                        leaving.width + (word.width - leaving.width) * HomeTitleMotion.yolkMoved(state.letterMillis)
                    } else word.width
                    drawYolk(state.pose(), left = end + gap, ground = ground, size = yolk)
                },
            )

            // Only decoration, so TalkBack doesn't see it (the title above clears everything in it).
            val yolkLeft = word.width + gap
            val roomDp by rememberUpdatedState(with(density) { (width - yolkLeft - yolk).toDp().value })
            val extras by rememberUpdatedState(Motion.extras(LocalReduceMotion.current))
            Box(
                Modifier
                    .offset {
                        val touch = YolkTouch.toPx()
                        // At the right edge it moves in, and still covers the yolk.
                        val x = (yolkLeft + yolk / 2 - touch / 2).coerceIn(0f, (width - touch).coerceAtLeast(0f))
                        IntOffset(x.roundToInt(), (ground - yolk / 2 - touch / 2).roundToInt())
                    }
                    .wrapContentSize(Alignment.TopStart, unbounded = true)
                    .size(YolkTouch)
                    .pointerInput(state) { detectTapGestures { if (extras) state.tap(roomDp) } },
            )
        }
        Box(Modifier.fillMaxWidth()) {
            val style = MaterialTheme.typography.bodyMedium
            Text(" ", style = style) // keeps the line's space when it's empty
            if (line != null) {
                Row {
                    RollingText("${line.count}", roll, style, color = colors.onSurfaceVariant)
                    Text(" ${line.word}", style = style, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * One title, measured once in the style that fits and drawn from that [layout], also while its
 * letters move: each letter is a piece of the whole word, so the spacing is the same as at rest.
 * [top] puts its letters on the ground. [cuts]: the left edge of each letter (px).
 */
private class Word(private val layout: TextLayoutResult, private val top: Float, private val cuts: List<Float>) {
    val width: Float = layout.size.width.toFloat()

    fun draw(scope: DrawScope, color: Color) = with(scope) { drawText(layout, color, Offset(0f, top)) }

    fun draw(scope: DrawScope, color: Color, pose: (letter: Int) -> LetterPose) = with(scope) {
        cuts.forEachIndexed { i, cut ->
            val letter = pose(i)
            if (letter.alpha <= 0f) return@forEachIndexed
            val down = letter.y.dp.toPx()
            withTransform({
                translate(top = down)
                scale(1f, letter.tall, pivot = Offset(0f, top + layout.firstBaseline))
                // The first and the last piece keep what hangs out of the word.
                clipRect(
                    left = if (i == 0) -size.width else cut,
                    top = -size.height,
                    right = cuts.getOrElse(i + 1) { 2 * size.width },
                    bottom = 2 * size.height,
                )
            }) { drawText(layout, color, Offset(0f, top), letter.alpha) }
        }
    }

    companion object {
        fun measure(text: String, measurer: TextMeasurer, big: TextStyle, small: TextStyle, room: Float, ground: Float): Word {
            // The name's own direction, so the "…" of an Arabic name is at its end. The word itself
            // stays at the left edge, and the yolk behind it on the right.
            fun layout(shown: String, style: TextStyle) =
                measurer.measure(shown, style.copy(textDirection = TextDirection.Content), softWrap = false, maxLines = 1)

            val inBig = layout(text, big)
            val inSmall by lazy(LazyThreadSafetyMode.NONE) { layout(text, small) }
            val fit = if (inBig.size.width <= room) HomeTitleText.Fit.BIG
            else HomeTitleText.fit(inBig.size.width.toFloat(), inSmall.size.width.toFloat(), room)
            val shown = if (fit == HomeTitleText.Fit.SMALL_CUT) HomeTitleText.cut(text) { layout(it, small).size.width <= room } else text
            val layout = when (fit) {
                HomeTitleText.Fit.BIG -> inBig
                HomeTitleText.Fit.SMALL -> inSmall
                HomeTitleText.Fit.SMALL_CUT -> layout(shown, small)
            }
            // Going by the whole name, also when it's cut off: the time it takes is worked out from that too.
            val onePiece = HomeTitleText.pieces(text).size <= 2
            val cuts = if (onePiece) listOf(0f)
            else HomeTitleText.pieces(shown).dropLast(1).map { layout.getHorizontalPosition(it, usePrimaryDirection = true) }
            return Word(layout, ground - layout.firstBaseline, cuts)
        }
    }
}

/** The yolk, [size] px wide, with its left edge at [left] and its bottom on the [ground] when it rests. */
private fun DrawScope.drawYolk(pose: YolkPose, left: Float, ground: Float, size: Float) {
    val radius = size / 2
    val x = left + radius + pose.x.dp.toPx()
    val bottom = ground - pose.up.dp.toPx()
    withTransform({
        translate(x, bottom)
        scale(pose.wide, pose.tall, pivot = Offset.Zero)
        rotate(pose.turn, pivot = Offset(0f, -radius))
    }) {
        drawCircle(EggColors.Yolk, radius, Offset(0f, -radius))
        drawCircle(EggColors.Highlight, radius * 0.22f, Offset(-radius * 0.36f, -radius * 1.36f))
    }
}
