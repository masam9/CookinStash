package com.sabri.recipes.ui.settings

import com.sabri.recipes.data.backup.BackupFlow
import com.sabri.recipes.data.backup.BackupProblem
import com.sabri.recipes.data.backup.BackupState
import com.sabri.recipes.data.backup.BackupSummary
import kotlin.math.max
import kotlin.math.min

/**
 * Where a little recipe card is, in dp from its resting place (the top middle of the tin's room),
 * turned by [rotation] degrees around its own middle.
 */
internal data class CardPose(val x: Float, val y: Float, val rotation: Float)

/** How a card gets to a new place. */
internal enum class Flight {
    /** It just is there (it appears with the card, or it's already there). */
    NONE,

    /** Into the tin: sideways over the opening, then down. The tin gives a little when it lands. */
    INTO,

    /** Out of the tin: up first, then to the side, with the sheet's spring. */
    OUT,

    /** Peeking out of the open tin, one after another, with the sheet's spring. */
    PEEK,

    /** Into the row that stays after an import. */
    ROW,

    /** Fades away (nothing to show in this step). */
    HIDE,
}

/** One little card in a step: where it goes, whether it shows, and how it gets there. */
internal data class TinCard(val pose: CardPose, val visible: Boolean, val flight: Flight)

/** Where the honey check pops up, if at all. */
internal enum class CheckSpot { NONE, LID, BELOW }

/** Which texts the card shows. A new count is the same panel; a new step is a new one (fade-through). */
internal enum class Panel { IDLE, PACKING, SAVED, CHECKING, ASKING, ADDING, ADDED, NOTHING_NEW, FAILED }

/** How much the tin is squashed: [x] wider, [y] lower (1 = its normal shape). */
internal data class Squash(val x: Float, val y: Float)

/** A part of the tin, in dp inside the tin's room. */
internal data class TinPart(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right: Float get() = left + width
    val bottom: Float get() = top + height
}

/** What the tin shows in one step of the card. */
internal data class TinScene(
    val lidOpen: Boolean,
    val cards: List<TinCard>,
    /** The tin has slid away (after an import, the recipes stay in a row). */
    val away: Boolean,
    /** Checking: the shut tin wobbles now and then. */
    val wobbling: Boolean,
    /** Saved: the tin hops once, like the egg when a recipe is ready. */
    val hop: Boolean,
    val check: CheckSpot,
)

/**
 * The backup card's numbers that don't need Android: the tin's parts and where the little recipe
 * cards go in each step (from the sketch, in dp), how the cards follow the real progress, the tin's
 * wobble and give, and how far the settings scroll for a card. Durations are in [Motion].
 */
internal object BackupMotion {
    // ── The tin's room and its parts (dp) ────────────────────────────────────────────────────────

    const val RoomWidth = 348f
    const val RoomHeight = 172f

    const val CardWidth = 62f
    const val CardHeight = 50f
    const val CardCorner = 12f
    const val CardBorder = 3f

    /** A card at rest: in the middle, at the top of the room. */
    const val CardLeft = (RoomWidth - CardWidth) / 2f

    /** The inside of the lid, standing up behind the recipes while the tin is open. */
    val LidInside = TinPart(106f, 26f, 136f, 56f)
    const val LidInsideCorner = 12f

    /** The dark opening of the tin. */
    val Opening = TinPart(110f, 76f, 128f, 40f)

    /** The tin's front, with the egg on it. */
    val Body = TinPart(106f, 88f, 136f, 74f)
    const val BodyTopCorner = 6f
    const val BodyBottomCorner = 16f

    /** The shut lid. */
    val Lid = TinPart(100f, 66f, 148f, 26f)
    const val LidTopCorner = 10f
    const val LidBottomCorner = 6f

    /** The egg from the app icon, in the middle of the front. */
    const val EggSize = 58f
    val Egg = TinPart(Body.left + (Body.width - EggSize) / 2f, Body.top + (Body.height - EggSize) / 2f, EggSize, EggSize)

    /** The tin wobbles, hops and gives around this point: the middle of its bottom edge. */
    const val PivotX = 0.5f
    const val PivotY = 0.94f

    /** Opening, the lid tips away: it lifts this far while it flattens to this much of its height. */
    const val LidLift = 14f
    const val LidFlat = 0.15f

    /** How much darker than `primary` (black over it): the lid, its inside and the tin's inside. */
    const val LidShade = 0.16f
    const val LidInsideShade = 0.28f
    const val OpeningShade = 0.45f

    /** After an import, the tin slides this far down while it fades away. */
    const val AwayDistance = 70f

    /** The honey check. */
    const val CheckSize = 44f
    const val CheckBorder = 3f

    fun checkSpot(spot: CheckSpot): TinPart = when (spot) {
        CheckSpot.BELOW -> TinPart((RoomWidth - CheckSize) / 2f, 112f, CheckSize, CheckSize)
        else -> TinPart(222f, 44f, CheckSize, CheckSize)
    }

    // ── The steps ────────────────────────────────────────────────────────────────────────────────

    /** Which flow [state] belongs to; null for the two buttons. */
    fun flowOf(state: BackupState): BackupFlow? = when (state) {
        BackupState.Idle -> null
        is BackupState.Packing, is BackupState.Saved -> BackupFlow.EXPORT
        BackupState.Checking, is BackupState.Asking, is BackupState.Adding, is BackupState.Added,
        BackupState.NothingNew -> BackupFlow.IMPORT
        is BackupState.Failed -> state.flow
    }

    fun panelOf(state: BackupState): Panel = when (state) {
        BackupState.Idle -> Panel.IDLE
        is BackupState.Packing -> Panel.PACKING
        is BackupState.Saved -> Panel.SAVED
        BackupState.Checking -> Panel.CHECKING
        is BackupState.Asking -> Panel.ASKING
        is BackupState.Adding -> Panel.ADDING
        is BackupState.Added -> Panel.ADDED
        BackupState.NothingNew -> Panel.NOTHING_NEW
        is BackupState.Failed -> Panel.FAILED
    }

    /**
     * How many of [cards] cards the real progress ([done] of [total]) has passed: one per
     * (cards + 1)th of the work, so the last one is in before the work is done, and all are in at the
     * end. Nothing runs on a timer.
     */
    fun cardsPassed(done: Int, total: Int, cards: Int): Int = when {
        cards <= 0 -> 0
        total <= 0 || done >= total -> cards
        done <= 0 -> 0
        else -> min(cards, (done.toLong() * (cards + 1) / total).toInt())
    }

    /** The card at [pose], ignoring its turn. */
    fun cardRect(pose: CardPose): TinPart = TinPart(CardLeft + pose.x, pose.y, CardWidth, CardHeight)

    /** How many recipes peek out while the import asks first. */
    const val PeekCards = 3

    /**
     * Card [i] of [count] spread out above the tin in a gentle arc: export 53 dp apart, import 62 dp
     * (the sketch). Closer together and flatter when that wouldn't fit the room or would touch the tin.
     */
    fun spread(i: Int, count: Int, flow: BackupFlow): CardPose {
        val mid = (count - 1) / 2f
        val d = i - mid
        val widest = max(mid, 0.5f)
        val step = min(if (flow == BackupFlow.EXPORT) 53f else 62f, CardLeft / widest)
        val dip = min(if (flow == BackupFlow.EXPORT) 2.4f else 4f, (Opening.top - CardHeight - SpreadTop) / (widest * widest))
        return CardPose(x = d * step, y = SpreadTop + d * d * dip, rotation = d * 5f)
    }

    private const val SpreadTop = 8f

    /** Card [i] inside the tin, hidden behind its front, every other one turned the other way. */
    fun inside(i: Int): CardPose {
        val side = if (i % 2 == 1) 1f else -1f
        return CardPose(x = side * 6f, y = 98f, rotation = side * 3f)
    }

    /** Card [i] (of the first [PeekCards]) peeking out of the open tin. */
    fun peek(i: Int): CardPose = CardPose(x = (i - 1) * 40f, y = if (i == 1) 34f else 42f, rotation = (i - 1) * 9f)

    /** Card [i] of [count] in the row that stays after an import. */
    fun row(i: Int, count: Int): CardPose = spread(i, count, BackupFlow.IMPORT).let { it.copy(y = it.y + 36f) }

    /** What the tin shows for [state] with [cards] little cards. */
    fun scene(state: BackupState, cards: Int): TinScene {
        fun all(card: (Int) -> TinCard) = List(cards.coerceAtLeast(0), card)
        val hidden = all { TinCard(inside(it), visible = false, flight = Flight.HIDE) }
        val shut = TinScene(lidOpen = false, cards = hidden, away = false, wobbling = false, hop = false, check = CheckSpot.NONE)
        return when (state) {
            BackupState.Idle, BackupState.NothingNew, is BackupState.Failed -> shut
            BackupState.Checking -> shut.copy(wobbling = true)
            is BackupState.Packing -> {
                val passed = cardsPassed(state.done, state.total, cards)
                shut.copy(
                    lidOpen = true,
                    cards = all {
                        if (it < passed) TinCard(inside(it), true, Flight.INTO)
                        else TinCard(spread(it, cards, BackupFlow.EXPORT), true, Flight.NONE)
                    },
                )
            }
            is BackupState.Saved -> shut.copy(
                cards = all { TinCard(inside(it), true, Flight.INTO) },
                hop = true,
                check = CheckSpot.LID,
            )
            is BackupState.Asking -> shut.copy(
                lidOpen = true,
                cards = all { if (it < PeekCards) TinCard(peek(it), true, Flight.PEEK) else TinCard(inside(it), true, Flight.NONE) },
            )
            is BackupState.Adding -> {
                val passed = cardsPassed(state.done, state.total, cards)
                shut.copy(
                    lidOpen = true,
                    cards = all {
                        when {
                            it < passed -> TinCard(spread(it, cards, BackupFlow.IMPORT), true, Flight.OUT)
                            it < PeekCards -> TinCard(peek(it), true, Flight.PEEK)
                            else -> TinCard(inside(it), true, Flight.NONE)
                        }
                    },
                )
            }
            is BackupState.Added -> shut.copy(
                lidOpen = true,
                cards = all { TinCard(row(it, cards), true, Flight.ROW) },
                away = true,
                check = CheckSpot.BELOW,
            )
        }
    }

    // ── The tin's own little moves ───────────────────────────────────────────────────────────────

    // One wobble while checking (the sketch's "peek"): times (0..1) and angles, then it stands still.
    private val WobbleTimes = floatArrayOf(0f, 0.14f, 0.28f, 0.42f, 0.56f, 0.7f)
    private val WobbleAngles = floatArrayOf(0f, -5f, 5f, -4f, 3f, 0f)

    /** The shut tin's turn (degrees) [t] (0..1) into one wobble: a few gentle swings, then a pause. */
    fun wobbleDegrees(t: Float): Float {
        if (t <= 0f || t >= WobbleTimes.last()) return 0f
        val k = WobbleTimes.indexOfLast { it <= t }
        val s = smooth((t - WobbleTimes[k]) / (WobbleTimes[k + 1] - WobbleTimes[k]))
        return WobbleAngles[k] + (WobbleAngles[k + 1] - WobbleAngles[k]) * s
    }

    /** How deep the tin gives when a card lands: 4.5 % lower and 3.5 % wider at the deepest… */
    private const val GiveDepth = 0.045f
    private const val GiveWidth = 0.035f

    /** …this far (0..1) into the give. */
    private const val GiveDeepest = 0.4f

    /** The tin's shape [t] (0..1) into giving under a card that just landed. */
    fun give(t: Float): Squash {
        val p = when {
            t <= 0f || t >= 1f -> 0f
            t < GiveDeepest -> 1f - (1f - t / GiveDeepest).let { it * it }
            else -> 1f - smooth((t - GiveDeepest) / (1f - GiveDeepest))
        }
        return Squash(1f + GiveWidth * p, 1f - GiveDepth * p)
    }

    private fun smooth(s: Float): Float = s.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

    // ── One scroll per flow ──────────────────────────────────────────────────────────────────────

    /**
     * How far the settings scroll up (px) so a card [tallest] px tall, whose top is [top] px below the
     * top of the visible part ([viewport] px high), is fully visible with [margin] below it. Never so
     * far that the card's top goes above [topMargin]; 0 when it already fits.
     */
    fun scrollNeeded(top: Float, tallest: Float, viewport: Float, margin: Float, topMargin: Float): Float {
        val overflow = top + tallest + margin - viewport
        if (overflow <= 0f) return 0f
        return min(overflow, max(0f, top - topMargin))
    }

    /**
     * The steps of [flow] with every optional line and wide numbers: the card is measured with each
     * of them when the flow starts, and the settings scroll once for the tallest.
     */
    fun probes(flow: BackupFlow): List<BackupState> {
        val longest = BackupProblem.entries.maxBy { BackupTexts.problem(it).length }
        return when (flow) {
            BackupFlow.EXPORT -> listOf(
                BackupState.Packing(4999, 5000, emptyList()),
                BackupState.Saved(recipes = 5000, pictures = 4998, missing = 2),
                BackupState.Failed(longest, BackupFlow.EXPORT),
            )
            BackupFlow.IMPORT -> listOf(
                BackupState.Checking,
                // Two long category names: the real names are only known at the question, and the
                // "2 new categories: … and …" line must not wrap onto more lines than measured here.
                BackupState.Asking(
                    BackupSummary(
                        newRecipes = 1234, newWithPictures = 1234, skipped = 1234,
                        newCategories = listOf("Weeknight family dinners", "Sunday baking with the kids"),
                    ),
                    emptyList(),
                ),
                BackupState.Adding(1233, 1234, emptyList()),
                BackupState.Added(added = 1234, skipped = 1234, covers = emptyList()),
                BackupState.NothingNew,
                BackupState.Failed(longest, BackupFlow.IMPORT),
            )
        }
    }
}
