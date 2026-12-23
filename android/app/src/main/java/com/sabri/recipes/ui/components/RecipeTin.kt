package com.sabri.recipes.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.sabri.recipes.R
import com.sabri.recipes.data.backup.BackupCover
import com.sabri.recipes.ui.settings.BackupMotion
import com.sabri.recipes.ui.settings.CardPose
import com.sabri.recipes.ui.settings.CheckSpot
import com.sabri.recipes.ui.settings.Flight
import com.sabri.recipes.ui.settings.TinCard
import com.sabri.recipes.ui.settings.TinPart
import com.sabri.recipes.ui.settings.TinScene
import com.sabri.recipes.ui.theme.LocalAppDarkTheme
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * The recipe tin of the backup card: a tin in the app's `primary` with the fried egg from the app icon
 * on its front, and little recipe cards ([covers]) that hop into it (export) or out of it (import).
 * [scene] says what it shows in this step (BackupMotion.scene); the moves are in docs/design/MOTION.md,
 * "Backup card and the recipe tin". The positions are the sketch's, in a room of 348 × 172 dp, drawn
 * smaller when the card is narrower.
 *
 * The cards are drawn between the inside of the lid and the tin's front, so they really go in.
 * Nothing waits for the moves: a card that's still flying goes on from where it is when the next step
 * comes. With "Remove animations" the tin is simply open or shut, and nothing hops, wobbles or flies.
 * Decoration only: TalkBack skips it.
 */
@Composable
internal fun RecipeTin(scene: TinScene, covers: List<BackupCover>, modifier: Modifier = Modifier) {
    val reduce = LocalReduceMotion.current
    val primary = MaterialTheme.colorScheme.primary
    val scope = rememberCoroutineScope()
    val current by rememberUpdatedState(scene)

    // The lid: 0 = shut, 1 = tipped away. Its inside: 0 = folded down, 1 = standing behind the recipes.
    val lid = remember { Animatable(if (scene.lidOpen) 1f else 0f) }
    val lidInside = remember { Animatable(if (scene.lidOpen) 1f else 0f) }
    var lidShut by remember { mutableStateOf(!scene.lidOpen) }
    val lidJob = remember { arrayOfNulls<Job>(1) }
    var lidTarget by remember { mutableStateOf(scene.lidOpen) }
    // The tin giving under a card that landed (0..1 through one give), hopping (-1 = up), sliding away.
    val give = remember { Animatable(1f) }
    val lift = remember { Animatable(0f) }
    val away = remember { Animatable(if (scene.away) 1f else 0f) }
    val awayFade = remember { Animatable(if (scene.away) 1f else 0f) }
    val wobble = remember { Animatable(0f) }
    val check = remember { Animatable(if (scene.check != CheckSpot.NONE) 1f else 0f) }
    val cards = remember { TinCards() }
    scene.cards.forEachIndexed { i, card -> cards.at(i, card) }

    fun landed() {
        if (!Motion.extras(reduce)) return
        scope.launch {
            give.snapTo(0f)
            give.animateTo(1f, Motion.tween(Motion.TinGive, LinearEasing))
        }
    }

    // Every step: the cards whose place changed set off, then the lid opens, or shuts once every card
    // is in. Each move runs on its own, so a new count doesn't stop a card or the lid half-way.
    LaunchedEffect(scene, reduce) {
        var rank = 0
        scene.cards.forEachIndexed { i, card ->
            val motion = cards.at(i, card)
            if (motion.target == card) return@forEachIndexed
            motion.target = card
            val wait = when (card.flight) {
                Flight.INTO, Flight.OUT -> Motion.staggerDelay(rank++, reduce)
                Flight.PEEK -> Motion.TinPeekStart + i * Motion.TinPeekStep
                else -> 0
            }
            motion.job?.cancel()
            motion.job = scope.launch { motion.fly(card, wait, reduce, onLanded = ::landed) }
        }
        if (scene.lidOpen == lidTarget && lidJob[0] != null) return@LaunchedEffect
        lidTarget = scene.lidOpen
        lidJob[0]?.cancel()
        lidJob[0] = scope.launch {
            if (scene.lidOpen) {
                lidShut = false
                if (!Motion.extras(reduce)) {
                    lid.snapTo(1f)
                    lidInside.snapTo(1f)
                    return@launch
                }
                launch { lid.animateTo(1f, Motion.tween(Motion.TinLidOpen, Motion.Exit)) }
                lidInside.animateTo(1f, Motion.tween(Motion.TinLidInside, Motion.SmallSpring, Motion.TinLidOpen))
            } else {
                // Shut only once every card that's going in is in.
                cards.flying().joinAll()
                if (!Motion.extras(reduce)) {
                    lid.snapTo(0f)
                    lidInside.snapTo(0f)
                    lidShut = true
                    return@launch
                }
                launch { lidInside.animateTo(0f, Motion.tween(Motion.Short, Motion.Exit)) }
                launch {
                    // Saved: the egg's hop, while the lid comes down.
                    if (!current.hop) return@launch
                    delay(Motion.Short.toLong())
                    lift.animateTo(-1f, Motion.tween(Motion.Short, Motion.Exit))
                    lift.animateTo(0f, Motion.pop())
                }
                lid.animateTo(0f, Motion.pop())
                lidShut = true
            }
        }
    }

    // Checking: a few gentle swings, then a pause, again and again.
    LaunchedEffect(scene.wobbling, reduce) {
        if (!scene.wobbling || !Motion.loops(reduce)) {
            wobble.snapTo(0f)
            return@LaunchedEffect
        }
        while (true) {
            wobble.snapTo(0f)
            wobble.animateTo(1f, Motion.tween(Motion.TinWobble, LinearEasing))
            delay(Motion.TinWobblePause.toLong())
        }
    }

    // After an import, the tin slides away and the recipes stay in their row.
    LaunchedEffect(scene.away, reduce) {
        val to = if (scene.away) 1f else 0f
        if (!Motion.extras(reduce)) {
            away.snapTo(to)
            awayFade.snapTo(to)
            return@LaunchedEffect
        }
        launch { awayFade.animateTo(to, Motion.tween(Motion.Dialog, LinearEasing)) }
        away.animateTo(to, Motion.tween(Motion.SheetClose, Motion.Exit))
    }

    // The honey check pops up once the lid is down, or once the tin has slid away.
    LaunchedEffect(scene.check, reduce) {
        when {
            scene.check == CheckSpot.NONE -> check.snapTo(0f)
            !Motion.extras(reduce) -> check.snapTo(1f)
            else -> {
                if (scene.check == CheckSpot.LID) {
                    snapshotFlow { lidShut }.first { it }
                } else {
                    delay(Motion.SheetClose.toLong())
                }
                check.animateTo(1f, Motion.pop())
            }
        }
    }

    val dark = LocalAppDarkTheme.current
    val cardEdge = if (dark) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface
    val checkEdge = MaterialTheme.colorScheme.background
    val honey = MaterialTheme.colorScheme.tertiaryContainer
    val onHoney = MaterialTheme.colorScheme.onTertiaryContainer
    val tin: GraphicsLayerScope.() -> Unit = {
        val squash = BackupMotion.give(give.value)
        transformOrigin = TransformOrigin(BackupMotion.PivotX, BackupMotion.PivotY)
        rotationZ = BackupMotion.wobbleDegrees(wobble.value)
        scaleX = squash.x
        scaleY = squash.y
        translationY = (lift.value * Motion.TinHopDp + away.value * BackupMotion.AwayDistance).dp.toPx()
        alpha = 1f - awayFade.value
    }

    Box(modifier.tinRoom().clearAndSetSemantics {}) {
        Box(Modifier.size(BackupMotion.RoomWidth.dp, BackupMotion.RoomHeight.dp)) {
            // Behind the recipes: the tin's dark inside and the inside of the lid.
            Canvas(Modifier.matchParentSize().graphicsLayer(tin)) {
                drawPart(BackupMotion.Opening, shade(primary, BackupMotion.OpeningShade))
                val rise = lidInside.value.coerceAtLeast(0f)
                if (rise > 0f) {
                    // It stands up from its bottom edge.
                    val part = BackupMotion.LidInside
                    val pivot = Offset((part.left + part.width / 2f).dp.toPx(), part.bottom.dp.toPx())
                    withTransform({ scale(1f, rise, pivot) }) {
                        drawPart(part, shade(primary, BackupMotion.LidInsideShade), top = BackupMotion.LidInsideCorner)
                    }
                }
            }
            // The recipes, between the lid's inside and the tin's front.
            covers.forEachIndexed { i, cover ->
                val motion = cards.motionAt(i) ?: return@forEachIndexed
                TinRecipe(cover, motion, cardEdge)
            }
            // In front: the tin's front with the egg, and the lid.
            Box(Modifier.matchParentSize().graphicsLayer(tin)) {
                Canvas(Modifier.matchParentSize()) {
                    drawPart(
                        BackupMotion.Body,
                        primary,
                        top = BackupMotion.BodyTopCorner,
                        bottom = BackupMotion.BodyBottomCorner,
                    )
                }
                val egg = BackupMotion.Egg
                FriedEgg(
                    EggGrowth.Full,
                    wobbling = false,
                    modifier = Modifier.offset(egg.left.dp, egg.top.dp).size(egg.width.dp),
                )
                Canvas(Modifier.matchParentSize()) {
                    val open = lid.value
                    val shown = ((1f - open) / LidFade).coerceIn(0f, 1f)
                    if (shown > 0f) {
                        // It tips away from its top edge: up a little while it flattens.
                        val part = BackupMotion.Lid
                        val lift = -BackupMotion.LidLift.dp.toPx() * open
                        val pivot = Offset((part.left + part.width / 2f).dp.toPx(), part.top.dp.toPx())
                        withTransform({
                            translate(0f, lift)
                            scale(1f, 1f - (1f - BackupMotion.LidFlat) * open, pivot)
                        }) {
                            drawPart(
                                part,
                                shade(primary, BackupMotion.LidShade).copy(alpha = shown),
                                top = BackupMotion.LidTopCorner,
                                bottom = BackupMotion.LidBottomCorner,
                            )
                        }
                    }
                }
            }
            // The honey check.
            if (scene.check != CheckSpot.NONE) {
                val spot = BackupMotion.checkSpot(scene.check)
                Box(
                    Modifier
                        .offset(spot.left.dp, spot.top.dp)
                        .size(spot.width.dp)
                        .graphicsLayer {
                            scaleX = check.value
                            scaleY = check.value
                        }
                        .background(honey, CircleShape)
                        .border(BackupMotion.CheckBorder.dp, checkEdge, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    CookIcon(R.drawable.ic_check, null, tint = onHoney, size = 24.dp)
                }
            }
        }
    }
}

/** The last part of the lid's tip-away in which it fades out. */
private const val LidFade = 0.15f

/** [primary] with black over it, [amount] 0 to 1: the darker parts of the tin. */
private fun shade(primary: Color, amount: Float): Color = Color.Black.copy(alpha = amount).compositeOver(primary)

/** One part of the tin, with rounded [top] and [bottom] corners (dp). */
private fun DrawScope.drawPart(part: TinPart, color: Color, top: Float = 0f, bottom: Float = 0f) {
    val t = CornerRadius(top.dp.toPx())
    val b = CornerRadius(bottom.dp.toPx())
    val path = Path().apply {
        addRoundRect(
            RoundRect(
                left = part.left.dp.toPx(),
                top = part.top.dp.toPx(),
                right = part.right.dp.toPx(),
                bottom = part.bottom.dp.toPx(),
                topLeftCornerRadius = t,
                topRightCornerRadius = t,
                bottomRightCornerRadius = b,
                bottomLeftCornerRadius = b,
            ),
        )
    }
    drawPath(path, color)
}

/**
 * The tin's room: 348 × 172 dp, or smaller in a narrower card, where everything is drawn smaller.
 * Also used to measure the card before it shows (BackupSection).
 */
internal fun Modifier.tinRoom(): Modifier = layout { measurable, constraints ->
    val width = BackupMotion.RoomWidth.dp.roundToPx()
    val height = BackupMotion.RoomHeight.dp.roundToPx()
    val scale = if (constraints.hasBoundedWidth) min(1f, constraints.maxWidth / width.toFloat()) else 1f
    val placeable = measurable.measure(Constraints.fixed(width, height))
    layout((width * scale).roundToInt(), (height * scale).roundToInt()) {
        placeable.placeWithLayer(0, 0) {
            scaleX = scale
            scaleY = scale
            transformOrigin = TransformOrigin(0f, 0f)
        }
    }
}

/**
 * One little recipe card: its real picture, or the letter tile, with a light border. Both are drawn at
 * twice the size and shown at half, so the card is a small copy of the app's own picture or tile.
 */
@Composable
private fun TinRecipe(cover: BackupCover, motion: CardMotion, edge: Color) {
    val shape = RoundedCornerShape(BackupMotion.CardCorner.dp)
    // The letter tile is a picture here, not text to read: it keeps its size at every font size.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        Box(
            Modifier
                .offset(BackupMotion.CardLeft.dp, 0.dp)
                .size(BackupMotion.CardWidth.dp, BackupMotion.CardHeight.dp)
                .graphicsLayer {
                    translationX = motion.x.value.dp.toPx()
                    translationY = motion.y.value.dp.toPx()
                    rotationZ = motion.rotation.value
                    alpha = motion.alpha.value
                }
                .shadow(4.dp, shape),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .requiredSize((BackupMotion.CardWidth * 2).dp, (BackupMotion.CardHeight * 2).dp)
                    .graphicsLayer {
                        scaleX = 0.5f
                        scaleY = 0.5f
                    },
            ) {
                RecipePicture(
                    // The same model string as everywhere else (PictureStore.pictureModel), so a picture
                    // already in memory shows at once. A file that's gone falls back to the letter tile.
                    url = cover.picture?.let { "file://" + it.absolutePath },
                    title = cover.title,
                    modifier = Modifier.matchParentSize(),
                    shape = RoundedCornerShape((BackupMotion.CardCorner * 2).dp),
                )
            }
            Box(Modifier.matchParentSize().border(BackupMotion.CardBorder.dp, edge, shape))
        }
    }
}

/** Where one little card is (dp and degrees), and the move that's taking it somewhere. */
private class CardMotion(card: TinCard) {
    val x = Animatable(card.pose.x)
    val y = Animatable(card.pose.y)
    val rotation = Animatable(card.pose.rotation)
    val alpha = Animatable(if (card.visible) 1f else 0f)
    var target: TinCard = card
    var job: Job? = null

    /** Moves to [card] after [wait] ms, the way its flight says. [onLanded]: it just dropped into the tin. */
    suspend fun fly(card: TinCard, wait: Int, reduce: Boolean, onLanded: () -> Unit) = coroutineScope {
        val to = card.pose
        if (!Motion.extras(reduce)) {
            snap(to)
            alpha.snapTo(if (card.visible) 1f else 0f)
            return@coroutineScope
        }
        if (card.flight == Flight.HIDE || !card.visible) {
            alpha.animateTo(0f, Motion.tween(Motion.Fade, LinearEasing))
            snap(to)
            return@coroutineScope
        }
        if (alpha.value < 1f) launch { alpha.animateTo(1f, Motion.tween(Motion.Fade, LinearEasing)) }
        delay(wait.toLong())
        when (card.flight) {
            Flight.NONE, Flight.HIDE -> snap(to)
            // Sideways over the opening first, then down: in a straight line it would slide behind the tin.
            Flight.INTO -> {
                coroutineScope {
                    launch { x.animateTo(to.x, Motion.tween(Motion.TinOver, Motion.Enter)) }
                    launch { rotation.animateTo(to.rotation, Motion.tween(Motion.TinDrop, Motion.Fall, Motion.TinDropDelay)) }
                    y.animateTo(to.y, Motion.tween(Motion.TinDrop, Motion.Fall, Motion.TinDropDelay))
                }
                onLanded()
            }
            // Up first, then to the side.
            Flight.OUT, Flight.PEEK -> {
                launch { rotation.animateTo(to.rotation, Motion.sheet()) }
                launch {
                    delay(Motion.TinOutSideDelay.toLong())
                    x.animateTo(to.x, Motion.sheet())
                }
                y.animateTo(to.y, Motion.sheet())
            }
            Flight.ROW -> {
                launch { x.animateTo(to.x, Motion.tween(Motion.Resize, Motion.Standard)) }
                launch { rotation.animateTo(to.rotation, Motion.tween(Motion.Resize, Motion.Standard)) }
                y.animateTo(to.y, Motion.tween(Motion.Resize, Motion.Standard))
            }
        }
    }

    private suspend fun snap(to: CardPose) {
        x.snapTo(to.x)
        y.snapTo(to.y)
        rotation.snapTo(to.rotation)
    }
}

/** The tin's little cards by index; a card keeps its place and move across steps. */
private class TinCards {
    private val cards = mutableListOf<CardMotion>()

    /** Card [i], made at [card]'s place the first time it's asked for. */
    fun at(i: Int, card: TinCard): CardMotion {
        while (cards.size <= i) cards += CardMotion(card)
        return cards[i]
    }

    fun motionAt(i: Int): CardMotion? = cards.getOrNull(i)

    /** The moves of the cards that are on their way into the tin. */
    fun flying(): List<Job> = cards.filter { it.target.flight == Flight.INTO }.mapNotNull { it.job }
}
