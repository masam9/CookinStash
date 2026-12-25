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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * How things move in CookinStash. The rules for when to use what are in docs/design/MOTION.md;
 * screens use only these values, never their own durations or curves.
 */
object Motion {
    /** Quick fades: the old content leaving in a fade-through or a screen change. */
    const val Fade = 100

    /** Small state changes inside a screen: colors, a check mark, a dialog closing. */
    const val Short = 150

    /** Dialogs and menus appearing (fade plus scale from 95 %). */
    const val Dialog = 200

    /** Taps that change content inside a screen: tabs, chips, counters. */
    const val Medium = 250

    /** Moving between screens (shared axis), and changes of the whole screen or a whole list. */
    const val Screen = 300

    /** Opening a recipe from its picture, the one big moment. */
    const val RecipeOpen = 400

    /** Going back from a recipe: the picture shrinking back into its card. */
    const val RecipeClose = 350

    /** Going back from a recipe: the text sheet sliding down off the screen. */
    const val SheetDrop = 250

    /** Things arriving (decelerate). */
    val Enter = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** Things leaving (accelerate). */
    val Exit = CubicBezierEasing(0.3f, 0f, 1f, 1f)

    /** Something moving from A to B on screen. */
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /**
     * An ease-in-out: slow start, faster middle, slow end. For opening a recipe from its
     * picture, so the picture's growth and the sheet sliding up are spread evenly over the whole time
     * instead of mostly happening in the first frames.
     */
    val Gentle = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

    /** A small spring in a fixed time: overshoots a little, then settles. The tin lid's inside, the letters of Home's title. */
    val SmallSpring = CubicBezierEasing(0.22f, 1.28f, 0.42f, 1f)

    /** One slow shape change of the egg while the app waits (a loop, so it may be longer than [Screen]). */
    const val Wobble = 1600

    /** The small bounce on a check, a selected circle, a finished stage. */
    fun <T> pop(): SpringSpec<T> = spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium)

    // The floating glass bar at the bottom of Home (BottomBar in ui/home): one movement per change.

    /** How much the bar and the green button overshoot when they change shape: a slight bounce… */
    const val BarDamping = 0.7f

    /** …that settles in about 450 ms. */
    const val BarStiffness = 200f

    /** Opacity in the bar changes faster than size and place: about 60 % of the movement. */
    const val BarFade = 270

    /** The honey highlight sliding to settings and back: fast, so settings can open right away. */
    const val BarSettingsSlide = 200

    /** Size and place changes of the bar and the green button. */
    fun <T> bar(): SpringSpec<T> = spring(dampingRatio = BarDamping, stiffness = BarStiffness)

    // Settings as a glass sheet over the current screen (SettingsSheet in ui/settings).

    /** How much the settings sheet bounces past its place when it comes up: a little (about 3 %)… */
    const val SheetDamping = 0.75f

    /** …and it's settled after about 450 ms, like the 520 ms overshooting curve of the sketch. */
    const val SheetStiffness = 280f

    /** The settings sheet coming up, and springing back after a short drag. */
    fun <T> sheet(): SpringSpec<T> = spring(dampingRatio = SheetDamping, stiffness = SheetStiffness)

    /** The screen behind the sheet shrinking, rounding, blurring and dimming, with the [Enter] easing. */
    const val SheetBehindIn = 480

    /** Closing: the sheet slides off and the screen behind comes back, with the [Exit] easing. */
    const val SheetClose = 260

    /** Each section in the sheet rises [SheetRiseDp] while fading in, with the [Enter] easing… */
    const val SheetRise = 360

    /** …the first one this long after the tap… */
    const val SheetRiseStart = 140

    /** …and each next one this much later. */
    const val SheetRiseStep = 40

    /** How far a section in the sheet rises, in dp. */
    const val SheetRiseDp = 16

    /** The color circles in the sheet pop in ([pop]) one after another, from this long after the tap… */
    const val SheetPopStart = 200

    /** …this much apart. */
    const val SheetPopStep = 28

    // Home's glass cards (HomeCardsHost in ui/cards): Add recipe out of the +, Categories out of the
    // tag button. A card grows from its button with the [sheet] spring.

    /** A card fades in over this long (linear) while it grows… */
    const val CardFadeIn = 120

    /** …and its blocks rise in like the sheet's sections ([SheetRise], [SheetRiseDp]), the first this long after the tap… */
    const val CardRiseStart = 120

    /** …and each next one this much later. */
    const val CardRiseStep = 35

    /** Closing: the card shrinks back into its button with the [Exit] easing… */
    const val CardClose = 240

    /** …and fades out over this long (linear)… */
    const val CardFadeOut = 160

    /** …starting this long into the closing. */
    const val CardFadeOutDelay = 80

    /** The screen behind a card blurring and dimming, with the [Enter] easing. It comes back in [CardClose]. */
    const val CardBehindIn = 400

    // Home's category row pinned under the status bar (HomeScreen): only the glass behind it moves.

    /** The glass pouring down from the status bar behind the pinned row, with the [Enter] easing. */
    const val PinCurtainIn = 450

    /** The glass pulling back up when the row scrolls on with the list, with the [Exit] easing. */
    const val PinCurtainOut = 250

    // The backup card in settings (BackupSection in ui/settings) and the recipe tin in it (RecipeTin in
    // ui/components). The card grows out of its button with [Resize] and folds back with [Screen]; its
    // texts fade through: the old one is gone after [Fade], then the new one rises [BackupTextRiseDp]
    // over [SheetRise] while it fades in over [Dialog]. Positions are in BackupMotion.

    /** How far a new text in the backup card rises while it fades in, in dp. */
    const val BackupTextRiseDp = 12

    /** Opening the tin: the shut lid tips away, with the [Exit] easing… */
    const val TinLidOpen = 170

    /** …and then its inside rises behind the recipes, with [SmallSpring]. Shutting, the lid comes down with [pop]. */
    const val TinLidInside = 340

    /** A recipe going into the tin: first sideways over the opening, with the [Enter] easing… */
    const val TinOver = 260

    /** …and down into it, starting this long after it set off… */
    const val TinDropDelay = 150

    /** …taking this long, with [Fall]. (Straight down from the start, it would slide behind the tin.) */
    const val TinDrop = 230

    /** Falling: slow at first, fast at the end. */
    val Fall = CubicBezierEasing(0.5f, 0f, 0.9f, 0.6f)

    /** The tin giving a little (3 to 5 %) when a recipe lands in it. */
    const val TinGive = 220

    /** A recipe coming out of the tin goes up first, and this much later to the side (both with [sheet]). */
    const val TinOutSideDelay = 60

    /** Asking first: the recipes peek out of the open tin ([sheet]), the first this long after the lid starts opening… */
    const val TinPeekStart = 180

    /** …and each next one this much later. */
    const val TinPeekStep = 50

    /** One wobble of the shut tin while the file is checked, a few gentle swings (a loop, like [Wobble])… */
    const val TinWobble = 1300

    /** …and the pause before the next one. */
    const val TinWobblePause = 600

    /** How high the tin hops when the backup is saved: the egg's hop ([Short] up with [Exit], down with [pop]). */
    const val TinHopDp = 12

    // Home's title (HomeTitle in ui/home): the letters change when a category is picked, and the little
    // egg yolk behind them hops, jumps, falls in and rolls. It only moves when something happens. The
    // moments within a yolk's movement (squash, top, landing) are in HomeTitleMotion.

    /** An old letter leaving: up, squashed and fading, with the [Exit] easing… */
    const val TitleLetterOut = 160

    /** …each next one this much later… */
    const val TitleLetterOutStep = 14

    /** …up this far, in dp… */
    const val TitleLetterOutDp = 14

    /** …squashed to this part of its height. */
    const val TitleLetterOutTall = 0.34f

    /** A new letter arriving: up from below while fading in, with [SmallSpring]… */
    const val TitleLetterIn = 380

    /** …the first one this long after the tap… */
    const val TitleLetterInStart = 120

    /** …each next one this much later… */
    const val TitleLetterInStep = 26

    /** …from this far below, in dp… */
    const val TitleLetterInDp = 14

    /** …and from this part of its height. */
    const val TitleLetterInTall = 0.2f

    /** At most this many letters move one after another; the rest go together with the last of them. */
    const val TitleLetters = 8

    /** The yolk moving to the end of the new word, with the [Enter] easing… */
    const val YolkMove = 420

    /** …starting this long after the tap. */
    const val YolkMoveDelay = 60

    /** The yolk's hop when a category is picked… */
    const val YolkHop = 560

    /** …this high, in dp. */
    const val YolkHopDp = 26

    /** The yolk's jump for a new recipe… */
    const val YolkJump = 640

    /** …this high, in dp… */
    const val YolkJumpDp = 38

    /** …and the small hop right after it (also when there's no room to roll)… */
    const val YolkSmallHop = 380

    /** …this high, in dp. */
    const val YolkSmallHopDp = 12

    /** The app starts: the yolk falls in and bounces once, all in this time… */
    const val YolkFall = 820

    /** …starting this long after the letters… */
    const val YolkFallDelay = 330

    /** …from this far above the title, in dp… */
    const val YolkFallDp = 80

    /** …and the bounce is this high, in dp. */
    const val YolkBounceDp = 14

    /** Tapping the yolk: it rolls to the right and back… */
    const val YolkRoll = 900

    /** …this far, in dp… */
    const val YolkRollDp = 26

    /** …and this far past its place on the way back, in dp… */
    const val YolkRollBackDp = 3

    /** …but only with this much room to its right, in dp. */
    const val YolkRollRoomDp = 30

    /** The yolk at its flattest, on landing: this much wider… */
    const val YolkWide = 1.4f

    /** …and this part of its height. Its bottom stays on the ground. */
    const val YolkFlat = 0.6f

    /** The yolk going up: fast at first, slow at the top. It comes down with [Fall]. */
    val Toss = CubicBezierEasing(0.15f, 0.6f, 0.4f, 1f)

    /** The yolk giving way on the ground and springing back round, and slowing down while it rolls. */
    val Settle = CubicBezierEasing(0f, 0f, 0.58f, 1f)

    /** Items arriving one after another: this much later per item… */
    const val StaggerMillis = 25

    /** …for at most this many items; the rest arrive together with the last of them. */
    const val StaggerItems = 5

    /** Steps arriving one by one after switching to the Steps tab. Off: they arrive together. */
    const val StaggerSteps = true

    // Switching category on Home: the cards change row by row (CategorySwitch in Animations.kt). All
    // times count from the tap. A row is one line of the grid (one big card, or two compact ones).

    /** One row starts this much later than the row above it… */
    const val CategoryRowDelay = 70

    /** …for at most this many rows; the rows below start together with the last of them. */
    const val CategoryRows = 5

    /** An old row slides 40 dp to the side and fades out over this long, linear. */
    const val CategoryOut = 200

    /** The new row starts this long after its old row started leaving (the old one is at 15 % then). */
    const val CategoryInDelay = 170

    /** A new row slides in from the chip's side and fades in over this long, with the [Enter] easing. */
    const val CategoryIn = 300

    /** How far a screen slides in the shared axis transition, in dp. */
    const val ScreenSlideDp = 30

    /** Pressed buttons shrink to this size, then spring back. */
    const val PressScale = 0.96f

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

    /**
     * Which way a list slides when switching between two chips (or tabs): 1 = the new content comes
     * in from the right (tapped to the right of the selected one), -1 = from the left.
     */
    fun slideDirection(fromIndex: Int, toIndex: Int): Int = if (toIndex < fromIndex) -1 else 1

    /**
     * The card text while cards resize between big cards and the grid ([progress] 0 → 1): it fades
     * out in the first 80 ms and back in during the last 120 ms of the 400 ms, so two sizes of the same
     * text are never shown at once.
     */
    fun resizeTextAlpha(progress: Float): Float = when {
        progress >= 1f -> 1f
        progress < 0.2f -> 1f - progress / 0.2f
        progress > 0.7f -> (progress - 0.7f) / 0.3f
        else -> 0f
    }

    /** How long cards take to resize and move between big cards and the grid. */
    const val Resize = 400

    /** How long the circle with the new mode (light/dark) takes to cover the screen. */
    const val Reveal = 400

    /** The circle's radius at [progress]: from 0 until it has passed the farthest corner, soft edge included. */
    fun revealRadius(progress: Float, center: Offset, width: Float, height: Float, softEdge: Float): Float =
        (farthestCorner(center, width, height) + softEdge) * progress.coerceIn(0f, 1f)

    // Another app color: the same circle, with a band of the new color along the inside of its edge,
    // like wet paint (ThemeRevealOverlay). Light/dark has no paint and stays with [Reveal].

    /** How long the paint takes to cover the screen and fade. Its edge is off the screen after about 370 ms. */
    const val Paint = 560

    /** How the paint spreads: a soft start, fast in the middle, a long soft end. */
    val PaintSpread = CubicBezierEasing(0.32f, 0.06f, 0.3f, 1f)

    /** The edge runs this far past the farthest corner, in dp, so the band leaves and doesn't stop in it. */
    const val PaintPastCornerDp = 60

    /** How wide the band is at the start, in dp… */
    const val PaintWidthDp = 30

    /** …and how much wider it gets until the end, on the [PaintSpread] curve. */
    const val PaintWidthGrowDp = 70

    /** The band's opacity at its edge… */
    const val PaintStrength = 0.85f

    /** …until this part of the time. Then it fades evenly until the end. */
    const val PaintFadeStart = 0.45f

    /** The point inside the band where it starts to thin out: this part of its width behind the edge… */
    const val PaintThinAt = 0.4f

    /** …with this part of the edge's opacity. */
    const val PaintThinStrength = 0.35f

    /** The band's edge is soft over this many dp to both sides. */
    const val PaintSoftDp = 1

    /** The paint's edge in px at [time] (0 to 1, even): [revealRadius] on its own curve. */
    fun paintEdge(time: Float, center: Offset, width: Float, height: Float, density: Float): Float =
        revealRadius(paintSpread(time), center, width, height, PaintPastCornerDp * density)

    /** The band's width in dp at [time]. */
    fun paintWidth(time: Float): Float = PaintWidthDp + PaintWidthGrowDp * paintSpread(time)

    /** The band's opacity at its edge at [time]. */
    fun paintStrength(time: Float): Float =
        PaintStrength * (1f - ((time - PaintFadeStart) / (1f - PaintFadeStart)).coerceIn(0f, 1f))

    private fun paintSpread(time: Float): Float = PaintSpread.transform(time.coerceIn(0f, 1f))

    /** A radial gradient of [radius] px: at each of the [places] (0 is the middle, 1 the rim), how strong the color is. */
    class PaintBand(val radius: Float, val places: List<Float>, val strengths: List<Float>)

    /** The band at [time] for a circle whose [edge] is that many px from the middle, or null when there's nothing to draw. */
    fun paintBand(time: Float, edge: Float, density: Float): PaintBand? {
        val strength = paintStrength(time)
        if (edge <= 0f || strength <= 0f) return null
        val width = paintWidth(time) * density
        val soft = PaintSoftDp * density
        val radius = edge + soft
        // While the circle is smaller than the band, the inner places are all in the middle.
        fun place(distance: Float) = (distance / radius).coerceIn(0f, 1f)
        return PaintBand(
            radius,
            places = listOf(place(edge - width), place(edge - width * PaintThinAt), place(edge - soft), 1f),
            strengths = listOf(0f, strength * PaintThinStrength, strength, 0f),
        )
    }

    /** True once a circle of [radius] around [center] covers the whole status bar (the top edge). */
    fun revealCoversTop(center: Offset, radius: Float, width: Float): Boolean =
        radius >= max(hypot(center.x, center.y), hypot(width - center.x, center.y))

    private fun farthestCorner(c: Offset, w: Float, h: Float): Float =
        max(max(hypot(c.x, c.y), hypot(w - c.x, c.y)), max(hypot(c.x, h - c.y), hypot(w - c.x, h - c.y)))
}

/**
 * Lets only one run of something happen at a time: starting a new run makes every older one stale,
 * so it can stop at once (used for the color circle: a second tap finishes the first circle).
 */
class SingleRun {
    private var current = 0

    fun start(): Int = ++current

    fun isCurrent(run: Int): Boolean = run == current
}

/**
 * Where things are while a recipe opens from its picture, for [progress] 0 (the card on Home) to 1
 * (the recipe screen). Pure, so it can be tested.
 */
object RecipeOpening {
    /** The picture's bounds: from the card's picture to the full-width header. */
    fun picture(from: Rect, to: Rect, progress: Float): Rect = Rect(
        lerpF(from.left, to.left, progress),
        lerpF(from.top, to.top, progress),
        lerpF(from.right, to.right, progress),
        lerpF(from.bottom, to.bottom, progress),
    )

    /**
     * How far the sheet is pushed down: always so that its top stays on the picture's bottom edge
     * (minus the usual overlap), so there's never a gap or a covered title.
     */
    fun sheetOffset(from: Rect, to: Rect, progress: Float): Float = lerpF(from.bottom - to.bottom, 0f, progress)

    /**
     * Going back: how far the sheet has slid down, for [drop] 0 (in place) to 1 (just off the bottom
     * of a screen [screenHeight] tall). [sheetTop] is where its top is on screen when going back
     * starts (lower when scrolled). It doesn't follow the picture: it only goes straight down.
     */
    fun closingSheetOffset(drop: Float, screenHeight: Float, sheetTop: Float): Float =
        drop.coerceIn(0f, 1f) * (screenHeight - sheetTop.coerceAtLeast(0f)).coerceAtLeast(0f)

    /**
     * Opening, the mirror of [closingSheetOffset]: how far the sheet is still below its place, for
     * [progress] 0 (just off the bottom of a screen [screenHeight] tall) to 1 (in place). [sheetTop] is
     * where its top rests on screen. It moves on the same curve as the picture, so it never covers
     * more of the growing picture than the usual overlap.
     */
    fun openingSheetOffset(progress: Float, screenHeight: Float, sheetTop: Float): Float =
        (1f - progress.coerceIn(0f, 1f)) * (screenHeight - sheetTop.coerceAtLeast(0f)).coerceAtLeast(0f)

    /** The picture's corner radius: the card's at 0, square at 1. */
    fun corner(fromRadius: Float, progress: Float): Float = lerpF(fromRadius, 0f, progress)

    /**
     * Whether the card's own picture on Home is hidden while a picture flies between it and the
     * recipe screen. [travelling]: Home's screen transition is running. [opened]: this card's picture
     * is the one flying. [closing]: going back to Home. [landing]: 0 to 1 on the same clock as the
     * picture going back (it is 1 in the frame the picture lands).
     *
     * Going back, the card's picture shows again as soon as the flying one has landed, not when Home's
     * transition has ended: Home only learns that one frame after the recipe screen (and the flying
     * picture with it) is gone, which left one frame with neither picture.
     */
    fun cardPictureHidden(travelling: Boolean, opened: Boolean, closing: Boolean, landing: Float): Boolean =
        travelling && opened && !(closing && landing >= 1f)

    private fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t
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
