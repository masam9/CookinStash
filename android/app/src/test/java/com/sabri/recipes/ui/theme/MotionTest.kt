package com.sabri.recipes.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import com.sabri.recipes.domain.ImportStage
import com.sabri.recipes.ui.components.EggGrowth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    // ── The "Add recipe" button only reacts to real scrolling ────────────────

    @Test
    fun buttonShrinksOnlyAfterScrollingDown48dp() {
        val latch = ScrollLatch(thresholdPx = 48f)
        assertEquals(null, latch.onScroll(-20f))
        assertEquals(null, latch.onScroll(-20f))
        assertEquals(false, latch.onScroll(-10f))
        assertFalse(latch.expanded)
        // Further scrolling down changes nothing.
        assertEquals(null, latch.onScroll(-200f))
    }

    @Test
    fun smallMovesBackAndForthChangeNothing() {
        val latch = ScrollLatch(thresholdPx = 48f)
        repeat(20) {
            assertEquals(null, latch.onScroll(-30f))
            assertEquals(null, latch.onScroll(30f))
        }
        assertTrue(latch.expanded)
    }

    @Test
    fun buttonGrowsAfterScrollingUp48dpOrAtTheTop() {
        val latch = ScrollLatch(thresholdPx = 48f, expanded = false)
        assertEquals(null, latch.onScroll(40f))
        assertEquals(true, latch.onScroll(10f))
        latch.onScroll(-100f)
        assertFalse(latch.expanded)
        assertEquals(true, latch.atTop())
        assertEquals(null, latch.atTop())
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
    fun cornersGoFromTheCardsToSquare() {
        assertEquals(52f, RecipeOpening.corner(52f, 0f), 0.0001f)
        assertEquals(0f, RecipeOpening.corner(52f, 1f), 0.0001f)
    }

    // ── Mode and color changes crossfade every color ─────────────────────────

    @Test
    fun colorSchemeCrossfadeStartsAndEndsOnTheSchemes() {
        val light = FixedColorSets.getValue(com.sabri.recipes.domain.AppColor.TOMATO).forMode(false)
        val dark = FixedColorSets.getValue(com.sabri.recipes.domain.AppColor.BLUEBERRY).forMode(true)
        val start = lerp(light, dark, 0f)
        val end = lerp(light, dark, 1f)
        assertColor(light.primary, start.primary)
        assertColor(light.background, start.background)
        assertColor(dark.primary, end.primary)
        assertColor(dark.background, end.background)
        assertColor(dark.onSurfaceVariant, end.onSurfaceVariant)
        assertColor(dark.surfaceContainerHighest, end.surfaceContainerHighest)
        // Halfway it's neither of them.
        val mid = lerp(light, dark, 0.5f)
        assertTrue(mid.background != light.background && mid.background != dark.background)
    }

    private fun assertColor(expected: Color, actual: Color) {
        assertEquals(expected.red, actual.red, 0.01f)
        assertEquals(expected.green, actual.green, 0.01f)
        assertEquals(expected.blue, actual.blue, 0.01f)
    }
}
