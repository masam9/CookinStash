package com.sabri.recipes.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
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
    fun staggeredGroupsStayWithinTheLongestDuration() {
        // The last staggered item still finishes within the 450 ms limit.
        assertTrue(Motion.staggerDelay(99, reduce = false) + Motion.Medium <= Motion.Screen)
    }

    @Test
    fun thumbStretchesHalfwayAndIsNormalAtBothEnds() {
        assertEquals(1f, Motion.thumbStretch(0f, reduce = false), 0.0001f)
        assertEquals(1f, Motion.thumbStretch(1f, reduce = false), 0.0001f)
        assertEquals(1.25f, Motion.thumbStretch(0.5f, reduce = false), 0.0001f)
        assertEquals(1f, Motion.thumbStretch(-3f, reduce = false), 0.0001f)
    }
}
