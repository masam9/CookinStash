package com.sabri.recipes.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.sabri.recipes.domain.ImportStage
import com.sabri.recipes.ui.theme.EggColors
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** How big the egg white and the yolk are drawn, 1 = the size in the app icon. */
data class EggSize(val white: Float, val yolk: Float)

/**
 * The egg's size follows the real import stages: it grows one step each time a stage really
 * finishes, and is only full once the recipe is saved. Nothing here runs on a timer.
 */
object EggGrowth {
    private val White = floatArrayOf(0.55f, 0.7f, 0.85f, 1f)
    private val Yolk = floatArrayOf(0.6f, 0.73f, 0.86f, 1f)

    /** Pasted text has no stages: the egg keeps this size until the recipe is saved. */
    val Text = EggSize(white = 0.8f, yolk = 0.8f)
    val Full = EggSize(white = 1f, yolk = 1f)

    /** Stages finished while [running] runs: none while reading, all three once [saved]. */
    fun stagesDone(running: ImportStage, saved: Boolean): Int = if (saved) 3 else running.number - 1

    /** A link import while [running] runs ([saved] = the recipe is in the database). */
    fun forLink(running: ImportStage, saved: Boolean): EggSize {
        val done = stagesDone(running, saved)
        return EggSize(White[done], Yolk[done])
    }

    /** Pasted text: the same size the whole time, full once [saved]. */
    fun forText(saved: Boolean): EggSize = if (saved) Full else Text
}

// The egg white from tools/icon/gen_icon.py: a start point and eight cubic curves, in the icon's
// 108-unit grid. Its middle is at (54, 55), the yolk's at (55, 54).
private val EggStart = floatArrayOf(50f, 30f)
private val EggCurves = arrayOf(
    floatArrayOf(58f, 28f, 63f, 33f, 70f, 34f),
    floatArrayOf(78f, 35f, 82f, 42f, 80f, 50f),
    floatArrayOf(79f, 55f, 82f, 60f, 80f, 66f),
    floatArrayOf(77f, 75f, 68f, 79f, 60f, 78f),
    floatArrayOf(54f, 77f, 50f, 81f, 43f, 79f),
    floatArrayOf(35f, 77f, 30f, 71f, 30f, 63f),
    floatArrayOf(30f, 58f, 27f, 53f, 29f, 47f),
    floatArrayOf(31f, 38f, 41f, 32f, 50f, 30f),
)
private val WhiteCenter = Offset(54f, 55f)
private val YolkCenter = Offset(55f, 54f)

/** The crisp edge: the egg shape again, shifted and a bit bigger, behind the white (dx, dy, scale). */
private val Crisp = listOf(
    Triple(EggColors.CrispDeep, Offset(1.35f, 1.85f), 1.038f),
    Triple(EggColors.CrispGold, Offset(0.68f, 0.94f), 1.019f),
)

/** The part of the 108 grid the canvas shows: the egg plus its crisp edge, with a little room. */
private const val ViewMin = 24f
private const val ViewSize = 62f

/**
 * The fried egg from the app icon. Its white and yolk grow to [growth]; while [wobbling] the white
 * slowly changes shape; [hop] makes it jump once (the recipe is ready). With "Remove animations"
 * on it never wobbles or hops and jumps straight to [growth]. Decorative: TalkBack skips it.
 */
@Composable
fun FriedEgg(growth: EggSize, wobbling: Boolean, modifier: Modifier = Modifier, hop: Boolean = false) {
    val reduce = LocalReduceMotion.current
    val white by animateFloatAsState(growth.white, Motion.tween(Motion.Medium, Motion.Standard), label = "white")
    val yolk by animateFloatAsState(growth.yolk, Motion.popOrTween(reduce), label = "yolk")
    val wobble by animateFloatAsState(if (wobbling && Motion.loops(reduce)) 1f else 0f, Motion.tween(Motion.Medium), label = "wobble")
    val phase: State<Float> = if (Motion.loops(reduce)) {
        rememberInfiniteTransition(label = "egg").animateFloat(
            initialValue = 0f,
            targetValue = 2f * PI.toFloat(),
            animationSpec = infiniteRepeatable(Motion.tween(Motion.Wobble, LinearEasing)),
            label = "phase",
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    val lift = remember { Animatable(0f) }
    LaunchedEffect(hop) {
        if (hop && Motion.extras(reduce)) {
            lift.animateTo(-1f, Motion.tween(Motion.Short, Motion.Exit))
            lift.animateTo(0f, Motion.pop())
        }
    }
    val outline = MaterialTheme.colorScheme.outlineVariant
    Canvas(
        modifier
            .graphicsLayer { translationY = lift.value * 10.dp.toPx() }
            .clearAndSetSemantics {},
    ) {
        val unit = size.minDimension / ViewSize
        withTransform({
            translate(-ViewMin * unit, -ViewMin * unit)
            scale(unit, unit, pivot = Offset.Zero)
        }) {
            val path = eggPath(phase.value, wobble)
            scale(white, white, pivot = WhiteCenter) {
                Crisp.forEach { (color, shift, grow) ->
                    translate(shift.x, shift.y) {
                        scale(grow, grow, pivot = WhiteCenter) { drawPath(path, color) }
                    }
                }
                drawPath(path, EggColors.White)
                drawPath(path, outline, style = Stroke(width = 1.dp.toPx() / (unit * white)))
            }
            scale(yolk, yolk, pivot = YolkCenter) { drawYolk() }
        }
    }
}

/** The egg white, each point pushed in or out a little by a slow wave while it wobbles. */
private fun eggPath(phase: Float, amount: Float): Path {
    fun moved(x: Float, y: Float): Offset {
        if (amount == 0f) return Offset(x, y)
        val angle = atan2(y - WhiteCenter.y, x - WhiteCenter.x)
        val push = amount * (1.4f * sin(2f * angle + phase) + 0.7f * sin(3f * angle - phase))
        return Offset(x + cos(angle) * push, y + sin(angle) * push)
    }
    return Path().apply {
        val start = moved(EggStart[0], EggStart[1])
        moveTo(start.x, start.y)
        EggCurves.forEach { c ->
            val a = moved(c[0], c[1])
            val b = moved(c[2], c[3])
            val end = moved(c[4], c[5])
            cubicTo(a.x, a.y, b.x, b.y, end.x, end.y)
        }
        close()
    }
}

private fun DrawScope.drawYolk() {
    drawCircle(EggColors.YolkRing, radius = 13f, center = YolkCenter)
    drawCircle(EggColors.Yolk, radius = 11f, center = YolkCenter)
    // The highlight arc on the yolk, from (48.8, 53) to (53, 47.6) as in the icon.
    drawArc(
        color = EggColors.Highlight,
        startAngle = 189f,
        sweepAngle = 63f,
        useCenter = false,
        topLeft = Offset(YolkCenter.x - 6.5f, YolkCenter.y - 6.5f),
        size = Size(13f, 13f),
        style = Stroke(width = 2.4f, cap = StrokeCap.Round),
    )
}
