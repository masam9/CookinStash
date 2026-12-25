package com.sabri.recipes.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import com.sabri.recipes.domain.ImportStage
import com.sabri.recipes.ui.components.EggGrowth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {

    // ── The egg follows the real import stages ───────────────────────────────

    @Test
    fun eggGrowsOneStepPerFinishedStage() {
        val reading = EggGrowth.forLink(ImportStage.READING, saved = false)
        val gemini = EggGrowth.forLink(ImportStage.GEMINI, saved = false)
        val saving = EggGrowth.forLink(ImportStage.SAVING, saved = false)
        val saved = EggGrowth.forLink(ImportStage.SAVING, saved = true)
        assertTrue(reading.white < gemini.white && gemini.white < saving.white && saving.white < saved.white)
        assertTrue(reading.yolk < gemini.yolk && gemini.yolk < saving.yolk && saving.yolk < saved.yolk)
    }

    @Test
    fun eggIsNeverFullBeforeTheRecipeIsSaved() {
        ImportStage.entries.forEach { stage ->
            val size = EggGrowth.forLink(stage, saved = false)
            assertTrue("$stage white", size.white < 1f)
            assertTrue("$stage yolk", size.yolk < 1f)
        }
        assertEquals(EggGrowth.Full, EggGrowth.forLink(ImportStage.SAVING, saved = true))
    }

    @Test
    fun savedEggIsFullWhicheverStageWasLastReported() {
        // An already saved link finishes right after "reading": the egg is full then too.
        assertEquals(EggGrowth.Full, EggGrowth.forLink(ImportStage.READING, saved = true))
        assertEquals(3, EggGrowth.stagesDone(ImportStage.READING, saved = true))
        assertEquals(0, EggGrowth.stagesDone(ImportStage.READING, saved = false))
        assertEquals(2, EggGrowth.stagesDone(ImportStage.SAVING, saved = false))
    }

    @Test
    fun pastedTextEggKeepsItsSizeUntilSaved() {
        val waiting = EggGrowth.forText(saved = false)
        assertTrue(waiting.white < 1f && waiting.yolk < 1f)
        assertEquals(waiting, EggGrowth.Text)
        assertEquals(EggGrowth.Full, EggGrowth.forText(saved = true))
    }

    // ── Counters roll the right way ──────────────────────────────────────────

    @Test
    fun numbersRollUpWhenGrowingAndDownWhenShrinking() {
        assertEquals(Motion.Roll.UP, Motion.rollDirection(4, 5))
        assertEquals(Motion.Roll.DOWN, Motion.rollDirection(5, 4))
        assertEquals(Motion.Roll.UP, Motion.rollDirection(1, 12))
        assertEquals(Motion.Roll.NONE, Motion.rollDirection(4, 4))
        assertEquals(Motion.Roll.NONE, Motion.rollDirection(null, 4))
        assertEquals(Motion.Roll.NONE, Motion.rollDirection(4, null))
    }

    // ── "Remove animations" ──────────────────────────────────────────────────

    @Test
    fun reduceMotionFollowsTheAnimatorDurationScale() {
        assertTrue(Motion.reduceMotionFor(0f))
        assertFalse(Motion.reduceMotionFor(1f))
        assertFalse(Motion.reduceMotionFor(0.5f))
        assertFalse(Motion.reduceMotionFor(10f))
    }

    @Test
    fun reduceMotionTurnsOffStaggerPopStretchAndWobble() {
        (0..10).forEach { assertEquals(0, Motion.staggerDelay(it, reduce = true)) }
        assertFalse(Motion.extras(reduce = true))
        assertFalse(Motion.loops(reduce = true))
        assertEquals(1f, Motion.thumbStretch(0.5f, reduce = true))
        assertTrue(Motion.popOrTween<Float>(reduce = true) is TweenSpec)
    }

    @Test
    fun withAnimationsOnTheExtrasRun() {
        assertTrue(Motion.extras(reduce = false))
        assertTrue(Motion.loops(reduce = false))
        assertTrue(Motion.popOrTween<Float>(reduce = false) is SpringSpec)
    }

    // ── Stagger and stretch ──────────────────────────────────────────────────

    @Test
    fun staggerStopsAfterFiveItems() {
        assertEquals(0, Motion.staggerDelay(0, reduce = false))
        assertEquals(Motion.StaggerMillis, Motion.staggerDelay(1, reduce = false))
        assertEquals(4 * Motion.StaggerMillis, Motion.staggerDelay(4, reduce = false))
        // The sixth item and everything after it arrive together with the fifth.
        assertEquals(4 * Motion.StaggerMillis, Motion.staggerDelay(5, reduce = false))
        assertEquals(4 * Motion.StaggerMillis, Motion.staggerDelay(40, reduce = false))
    }

    @Test
    fun staggerCanBeSwitchedOff() {
        assertEquals(0, Motion.staggerDelay(3, reduce = false, enabled = false))
    }

    @Test
    fun staggeredGroupsStayWithinTheLimitInsideAScreen() {
        // The last staggered item (rolling amounts, steps) still finishes within 250 ms.
        assertTrue(Motion.staggerDelay(99, reduce = false) + Motion.Short <= Motion.Medium)
    }

    @Test
    fun durationsFollowTheTimingRule() {
        // Screens 300 ms, inside a screen 150 to 250 ms, the recipe opening at most 400 ms.
        assertEquals(300, Motion.Screen)
        assertTrue(Motion.Short in 150..250 && Motion.Dialog in 150..250 && Motion.Medium in 150..250)
        assertTrue(Motion.RecipeOpen <= 400)
        assertTrue(Motion.Fade < Motion.Screen)
    }

    @Test
    fun thumbStretchesHalfwayAndIsNormalAtBothEnds() {
        assertEquals(1f, Motion.thumbStretch(0f, reduce = false), 0.0001f)
        assertEquals(1f, Motion.thumbStretch(1f, reduce = false), 0.0001f)
        assertEquals(1.25f, Motion.thumbStretch(0.5f, reduce = false), 0.0001f)
        assertEquals(1f, Motion.thumbStretch(-3f, reduce = false), 0.0001f)
    }

    // ── Opening a recipe from its picture ────────────────────────────────────

    private val card = Rect(40f, 600f, 1040f, 1100f)
    private val header = Rect(0f, 0f, 1080f, 960f)

    @Test
    fun pictureGrowsFromTheCardToTheHeader() {
        assertEquals(card, RecipeOpening.picture(card, header, 0f))
        assertEquals(header, RecipeOpening.picture(card, header, 1f))
        val half = RecipeOpening.picture(card, header, 0.5f)
        assertEquals(20f, half.left, 0.01f)
        assertEquals(300f, half.top, 0.01f)
    }

    @Test
    fun sheetTopAlwaysFollowsThePictureBottom() {
        // At every point the sheet is moved exactly as far as the picture's bottom edge still is
        // from its final place, so there's never a gap and the title is never covered.
        listOf(0f, 0.1f, 0.37f, 0.5f, 0.9f, 1f).forEach { p ->
            val picture = RecipeOpening.picture(card, header, p)
            assertEquals(picture.bottom - header.bottom, RecipeOpening.sheetOffset(card, header, p), 0.01f)
        }
        assertEquals(0f, RecipeOpening.sheetOffset(card, header, 1f), 0.0001f)
    }

    @Test
    fun closingSheetSlidesStraightDownOffTheScreen() {
        // Screen 2400 px tall, sheet top at 860 px when going back starts.
        assertEquals(0f, RecipeOpening.closingSheetOffset(0f, 2400f, 860f), 0.001f)
        assertEquals(770f, RecipeOpening.closingSheetOffset(0.5f, 2400f, 860f), 0.001f)
        // At the end its top is exactly at the bottom edge: fully off the screen.
        assertEquals(1540f, RecipeOpening.closingSheetOffset(1f, 2400f, 860f), 0.001f)
    }

    // ── Opening, the mirror of going back ─────────────────────────────────────

    @Test
    fun openingSheetSlidesUpFromBelowTheScreen() {
        // Screen 2400 px tall, the sheet rests with its top at 864 px (320 dp - 32 dp at 3x).
        assertEquals(1536f, RecipeOpening.openingSheetOffset(0f, 2400f, 864f), 0.001f)
        assertEquals(768f, RecipeOpening.openingSheetOffset(0.5f, 2400f, 864f), 0.001f)
        assertEquals(0f, RecipeOpening.openingSheetOffset(1f, 2400f, 864f), 0.001f)
        // Only ever moving up while the opening runs.
        var last = Float.MAX_VALUE
        for (step in 0..100) {
            val offset = RecipeOpening.openingSheetOffset(Motion.Gentle.transform(step / 100f), 2400f, 864f)
            assertTrue("step $step", offset <= last)
            last = offset
        }
    }

    @Test
    fun openingSheetNeverCoversMoreOfThePictureThanTheOverlap() {
        val screen = 2400f
        val overlap = 96f
        val sheetTop = header.bottom - overlap
        // Cards near the top, in the middle and near the bottom of the screen.
        val cards = listOf(
            Rect(60f, 120f, 1020f, 684f),
            Rect(60f, 900f, 1020f, 1464f),
            Rect(60f, 1800f, 1020f, 2364f),
            Rect(540f, 2000f, 1020f, 2354f), // a compact card in the right column
        )
        for (card in cards) for (step in 0..400) {
            // Picture and sheet share the curve and the time, so they get the same progress.
            val p = Motion.Gentle.transform(step / 400f)
            val pictureBottom = RecipeOpening.picture(card, header, p).bottom
            val sheetTopOnScreen = sheetTop + RecipeOpening.openingSheetOffset(p, screen, sheetTop)
            assertTrue("card $card at $step ms: sheet $sheetTopOnScreen, picture $pictureBottom", sheetTopOnScreen >= pictureBottom - overlap - 0.01f)
        }
    }

    @Test
    fun theGentleCurveStartsSlowlyAndEndsSlowly() {
        assertEquals(0f, Motion.Gentle.transform(0f), 0.0001f)
        assertTrue(Motion.Gentle.transform(0.1f) < 0.1f)
        assertTrue(Motion.Gentle.transform(0.1f) < Motion.Enter.transform(0.1f) / 2)
        assertTrue(Motion.Gentle.transform(0.5f) in 0.4f..0.85f)
        assertTrue(1f - Motion.Gentle.transform(0.9f) < 0.1f) // and settles gently
        assertEquals(1f, Motion.Gentle.transform(1f), 0.0001f)
        // The opening's picture no longer does most of its growing in the first 50 ms of 400.
        assertTrue(Motion.Gentle.transform(50f / Motion.RecipeOpen) < 0.1f)
    }

    @Test
    fun closingSheetDoesNotFollowThePicture() {
        // The sheet only depends on how far it has dropped and where it started, never on where
        // the picture is on its way back to the card.
        val before = RecipeOpening.closingSheetOffset(0.3f, 2400f, 860f)
        RecipeOpening.picture(card, header, 0.2f)
        assertEquals(before, RecipeOpening.closingSheetOffset(0.3f, 2400f, 860f), 0.0001f)
        // Always moving down, never back up like the old glued sheet.
        assertTrue(RecipeOpening.closingSheetOffset(0.3f, 2400f, 860f) >= 0f)
    }

    @Test
    fun scrolledSheetStillLeavesTheScreen() {
        // Scrolled up so its top is above the screen: it slides the whole screen height.
        assertEquals(2400f, RecipeOpening.closingSheetOffset(1f, 2400f, -300f), 0.001f)
    }

    @Test
    fun sheetIsGoneBeforeThePictureLands() {
        assertTrue(Motion.SheetDrop < Motion.RecipeClose)
    }

    @Test
    fun cornersGoFromTheCardsToSquare() {
        assertEquals(52f, RecipeOpening.corner(52f, 0f), 0.0001f)
        assertEquals(0f, RecipeOpening.corner(52f, 1f), 0.0001f)
    }

    // ── Mode and color changes: one circle from the tapped spot ──────────────

    @Test
    fun circleGrowsUntilItHasPassedTheFarthestCorner() {
        val center = Offset(900f, 600f)
        assertEquals(0f, Motion.revealRadius(0f, center, 1080f, 2400f, 4f), 0.001f)
        val full = Motion.revealRadius(1f, center, 1080f, 2400f, 4f)
        // The farthest corner is the bottom left one, plus the soft edge.
        assertEquals(kotlin.math.hypot(900f, 1800f) + 4f, full, 0.01f)
    }

    @Test
    fun statusBarSwitchesOnceTheCircleHasPassedIt() {
        val center = Offset(300f, 800f)
        assertFalse(Motion.revealCoversTop(center, 800f, 1080f))
        assertTrue(Motion.revealCoversTop(center, kotlin.math.hypot(780f, 800f), 1080f))
    }

    // ── The paint: the circle of another app color ───────────────────────────

    @Test
    fun paintFollowsTheTable() {
        assertEquals(560, Motion.Paint)
        // t, e, width in dp, strength
        val table = listOf(
            listOf(0f, 0f, 30f, 0.85f),
            listOf(0.1f, 0.054f, 33.8f, 0.85f),
            listOf(0.25f, 0.295f, 50.6f, 0.85f),
            listOf(0.5f, 0.753f, 82.7f, 0.773f),
            listOf(0.75f, 0.952f, 96.6f, 0.386f),
            listOf(1f, 1f, 100f, 0f),
        )
        val center = Offset(900f, 600f)
        val far = kotlin.math.hypot(900f, 1800f) + 60f * 3f
        for ((t, e, width, strength) in table) {
            assertEquals("edge at $t", e, Motion.paintEdge(t, center, 1080f, 2400f, density = 3f) / far, 0.001f)
            assertEquals("width at $t", width, Motion.paintWidth(t), 0.06f)
            assertEquals("strength at $t", strength, Motion.paintStrength(t), 0.001f)
        }
    }

    @Test
    fun paintHasLeftTheScreenBeforeItEnds() {
        val farthest = kotlin.math.hypot(900f, 1800f)
        // Three quarters in, when the band is still visible.
        assertTrue(Motion.paintEdge(0.75f, Offset(900f, 600f), 1080f, 2400f, 3f) > farthest)
        assertTrue(Motion.paintEdge(200f / Motion.Paint, Offset(900f, 600f), 1080f, 2400f, 3f) < farthest)
        assertNull("gone at the end", Motion.paintBand(1f, farthest, 3f))
        assertNull("nothing to draw yet", Motion.paintBand(0f, 0f, 3f))
    }

    @Test
    fun paintBandIsStrongestAtItsEdge() {
        // At half time, with 1 px = 1 dp: 82.7 dp wide, 0.773 strong.
        val band = Motion.paintBand(0.5f, edge = 400f, density = 1f)!!
        assertEquals(401f, band.radius, 0.001f)
        val places = listOf(400f - 82.7f, 400f - 0.4f * 82.7f, 399f, 401f)
        places.forEachIndexed { i, place -> assertEquals(place, band.places[i] * band.radius, 0.1f) }
        listOf(0f, 0.35f * 0.773f, 0.773f, 0f).forEachIndexed { i, strength -> assertEquals(strength, band.strengths[i], 0.001f) }
    }

    @Test
    fun paintStopsNeverGoBackwards() {
        for (density in listOf(1f, 2.625f, 4f)) for (edge in listOf(0.01f, 0.5f, 1f, 3f, 20f, 90f, 400f, 3000f)) for (t in listOf(0f, 0.01f, 0.1f, 0.5f, 0.99f)) {
            val places = Motion.paintBand(t, edge, density)!!.places
            assertEquals(4, places.size)
            assertTrue("$edge, $t: $places", places.all { it in 0f..1f })
            assertTrue("$edge, $t: $places", places.zipWithNext().all { (a, b) -> a <= b })
            assertEquals(1f, places.last(), 0f)
        }
    }

    @Test
    fun onlyOneCircleAtATime() {
        val runs = SingleRun()
        val first = runs.start()
        assertTrue(runs.isCurrent(first))
        val second = runs.start()
        assertFalse("a new tap finishes the running circle", runs.isCurrent(first))
        assertTrue(runs.isCurrent(second))
    }

    @Test
    fun reduceMotionTurnsTheCircleAndTheStaggerOff() {
        // The circle and the arriving cards are extras: with "Remove animations" there's neither.
        assertFalse(Motion.extras(reduce = true))
        assertEquals(0, Motion.staggerDelay(3, reduce = true))
    }

    // ── Category chips slide like the tabs ───────────────────────────────────

    @Test
    fun listSlidesInFromTheSideOfTheTappedChip() {
        // Tapping a chip to the right: the new list comes in from the right.
        assertEquals(1, Motion.slideDirection(fromIndex = 0, toIndex = 2))
        // To the left: from the left.
        assertEquals(-1, Motion.slideDirection(fromIndex = 3, toIndex = 1))
        // Ingredients (0) → Steps (1) and back, the same rule.
        assertEquals(1, Motion.slideDirection(0, 1))
        assertEquals(-1, Motion.slideDirection(1, 0))
    }

    @Test
    fun oldContentIsGoneBeforeTheNewOneShows() {
        // The two are never blended: the old fades out within the delay before the new one fades in.
        assertTrue(com.sabri.recipes.ui.components.ContentSwitch.OutFadeMillis <= com.sabri.recipes.ui.components.ContentSwitch.InDelayMillis)
    }

    // ── Big cards ↔ grid: cards resize, text never doubled ───────────────────

    @Test
    fun cardTextFadesOutFirstAndBackInAtTheEnd() {
        assertEquals(1f, Motion.resizeTextAlpha(0f), 0.0001f)
        // Gone after the first 80 ms of 400.
        assertEquals(0f, Motion.resizeTextAlpha(0.2f), 0.0001f)
        assertEquals(0f, Motion.resizeTextAlpha(0.5f), 0.0001f)
        assertEquals(0f, Motion.resizeTextAlpha(0.7f), 0.0001f)
        // Back during the last 120 ms.
        assertEquals(0.5f, Motion.resizeTextAlpha(0.85f), 0.0001f)
        assertEquals(1f, Motion.resizeTextAlpha(1f), 0.0001f)
        assertEquals(400, Motion.Resize)
    }

    // ── Going back: the hand-off from the flying picture to the card's own picture ──

    /**
     * One frame of going back, as the screens behave: the transition's clock runs to RecipeClose,
     * the recipe screen (with the flying picture) is removed in the frame the clock reaches its end
     * or one frame later, and Home only sees its transition as finished one frame after that.
     */
    private data class LandingFrame(val flyingDrawn: Boolean, val travelling: Boolean, val landing: Float)

    private fun goingBack(frameMs: Float, removalDelayFrames: Int): List<LandingFrame> {
        val end = Motion.RecipeClose.toFloat()
        val lastFrame = generateSequence(0) { it + 1 }.first { it * frameMs >= end }
        val removed = lastFrame + removalDelayFrames
        return (0..removed + 3).map { frame ->
            val clock = (frame * frameMs).coerceAtMost(end)
            LandingFrame(
                flyingDrawn = frame < removed,
                travelling = frame < removed + 1,
                landing = clock / end,
            )
        }
    }

    private fun cardHidden(f: LandingFrame) =
        RecipeOpening.cardPictureHidden(travelling = f.travelling, opened = true, closing = true, landing = f.landing)

    @Test
    fun goingBackThereIsNeverAFrameWithoutAPicture() {
        // 120 Hz and 60 Hz, removal in the last frame or one later, and "Remove animations" (one frame).
        for (frameMs in listOf(1000f / 120, 1000f / 60, Float.MAX_VALUE)) {
            for (delay in 0..1) {
                goingBack(frameMs, delay).forEachIndexed { i, f ->
                    assertTrue("frame $i at ${frameMs}ms, removal +$delay: no picture", f.flyingDrawn || !cardHidden(f))
                }
            }
        }
    }

    @Test
    fun goingBackWaitingForTheTransitionToEndLeftOneEmptyFrame() {
        // The old rule (hidden until Home's transition has ended) is what gave the flash in issue #38.
        val empty = goingBack(1000f / 120, 0).count { !it.flyingDrawn && it.travelling }
        assertEquals(1, empty)
    }

    @Test
    fun goingBackTheCardPictureStaysHiddenUntilThePictureLands() {
        goingBack(1000f / 120, 0).filter { it.landing < 1f }.forEach { assertTrue(it.flyingDrawn && cardHidden(it)) }
    }

    @Test
    fun cardPictureOnlyHidesForTheOpenedCardWhileTravelling() {
        // Opening: hidden the whole way, Home fades out meanwhile.
        assertTrue(RecipeOpening.cardPictureHidden(travelling = true, opened = true, closing = false, landing = 0f))
        assertTrue(RecipeOpening.cardPictureHidden(travelling = true, opened = true, closing = false, landing = 1f))
        // Other cards, and any card once nothing is travelling, always show their picture.
        assertFalse(RecipeOpening.cardPictureHidden(travelling = true, opened = false, closing = true, landing = 0f))
        assertFalse(RecipeOpening.cardPictureHidden(travelling = false, opened = true, closing = true, landing = 0f))
        assertFalse(RecipeOpening.cardPictureHidden(travelling = false, opened = true, closing = false, landing = 0f))
    }

    // ── The backup card's recipe tin ────────────────────────────────────────

    @Test
    fun aRecipeGoesSidewaysBeforeItFallsIntoTheTin() {
        // It starts falling only when it's mostly over the opening…
        assertTrue(Motion.TinDropDelay < Motion.TinOver)
        assertTrue(Motion.Enter.transform(Motion.TinDropDelay.toFloat() / Motion.TinOver) > 0.8f)
        // …slowly at first, fast at the end, and it's in within 400 ms.
        assertTrue(Motion.Fall.transform(0.3f) < 0.1f)
        assertTrue(Motion.TinDropDelay + Motion.TinDrop <= 400)
    }

    @Test
    fun theLidsInsideRisesWithASmallSpring() {
        val most = (0..100).maxOf { Motion.SmallSpring.transform(it / 100f) }
        assertTrue("$most", most > 1f && most < 1.05f)
        assertEquals(1f, Motion.SmallSpring.transform(1f), 0.001f)
        assertTrue(Motion.TinLidOpen < Motion.TinLidInside)
    }

    @Test
    fun theBackupCardsMovesStayShort() {
        assertTrue(Motion.TinGive <= Motion.Medium)
        assertTrue(Motion.TinOutSideDelay < Motion.Fade)
        assertTrue(Motion.TinPeekStart + 2 * Motion.TinPeekStep <= Motion.Medium + Motion.Fade)
        assertEquals(12, Motion.BackupTextRiseDp)
        assertTrue(Motion.TinWobblePause > 0)
    }
}
