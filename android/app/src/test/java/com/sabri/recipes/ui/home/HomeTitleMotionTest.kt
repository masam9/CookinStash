package com.sabri.recipes.ui.home

import com.sabri.recipes.ui.theme.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The letters and the yolk of Home's title at each moment. */
class HomeTitleMotionTest {
    private val rest = YolkPose()

    @Test fun lettersComeOneAfterAnotherButNotForever() {
        // Letter 1, 8 and 20.
        assertEquals(listOf(120, 302, 302), listOf(0, 7, 19).map(HomeTitleMotion::arriveDelay))
        assertEquals(listOf(0, 98, 98), listOf(0, 7, 19).map(HomeTitleMotion::leaveDelay))
        assertEquals("one letter", 120 + 380, HomeTitleMotion.lettersEnd(leaving = 0, arriving = 1))
        assertEquals(302 + 380, HomeTitleMotion.lettersEnd(leaving = 30, arriving = 30))
        assertEquals("the yolk still moves", 480, HomeTitleMotion.lettersEnd(leaving = 1, arriving = 0))
    }

    @Test fun aLetterComesUpFromBelow() {
        val start = HomeTitleMotion.arriving(0, 120f)
        assertEquals(LetterPose(y = 14f, tall = 0.2f, alpha = 0f), start)
        assertEquals("nothing before its turn", start, HomeTitleMotion.arriving(0, 0f))
        assertEquals(start, HomeTitleMotion.arriving(1, 120f + 26f))
        assertEquals(LetterPose(), HomeTitleMotion.arriving(0, 500f))
        val middle = HomeTitleMotion.arriving(0, 200f)
        assertTrue("$middle", middle.y in 0f..14f && middle.tall in 0.2f..1f && middle.alpha in 0f..1f)
        // The small spring goes a bit past the end, but never more than fully visible.
        assertTrue((0..500).all { HomeTitleMotion.arriving(0, it.toFloat()).alpha in 0f..1f })
    }

    @Test fun aLetterLeavesUpwards() {
        assertEquals(LetterPose(), HomeTitleMotion.leaving(0, 0f))
        assertEquals(LetterPose(), HomeTitleMotion.leaving(3, 3 * 14f))
        val gone = HomeTitleMotion.leaving(0, 160f)
        assertEquals(-14f, gone.y, 0.001f)
        assertEquals(0f, gone.alpha, 0.001f)
        assertTrue("$gone", gone.tall in 0.3f..0.36f)
    }

    @Test fun theYolkMovesToTheNewEndAfterAMoment() {
        assertEquals(0f, HomeTitleMotion.yolkMoved(0f), 0f)
        assertEquals(0f, HomeTitleMotion.yolkMoved(60f), 0f)
        assertTrue(HomeTitleMotion.yolkMoved(200f) in 0.5f..1f)
        assertEquals(1f, HomeTitleMotion.yolkMoved(480f), 0f)
    }

    private fun at(motion: YolkMotion, fraction: Float, of: Int = motion.millis) = HomeTitleMotion.yolk(motion, fraction * of)

    private fun assertPose(expected: YolkPose, actual: YolkPose) {
        assertEquals("up", expected.up, actual.up, 0.01f)
        assertEquals("x", expected.x, actual.x, 0.01f)
        assertEquals("wide", expected.wide, actual.wide, 0.01f)
        assertEquals("tall", expected.tall, actual.tall, 0.01f)
    }

    @Test fun theHopOnACategory() {
        assertEquals(560, YolkMotion.HOP.millis)
        assertPose(rest, at(YolkMotion.HOP, 0f))
        assertPose(YolkPose(wide = 1.3f, tall = 0.7f), at(YolkMotion.HOP, 0.13f))
        assertEquals(26f, at(YolkMotion.HOP, 0.47f).up, 0.01f)
        assertPose(rest, at(YolkMotion.HOP, 0.76f))
        assertPose(YolkPose(wide = 1.4f, tall = 0.6f), at(YolkMotion.HOP, 0.84f))
        assertPose(rest, at(YolkMotion.HOP, 1f))
    }

    @Test fun theJumpForANewRecipeIsAHighOneAndASmallOne() {
        assertEquals(640 + 380, YolkMotion.JUMP.millis)
        assertEquals(38f, at(YolkMotion.JUMP, 0.47f, of = 640).up, 0.01f)
        assertPose(rest, at(YolkMotion.JUMP, 1f, of = 640))
        assertEquals(12f, HomeTitleMotion.yolk(YolkMotion.JUMP, 640 + 0.47f * 380).up, 0.01f)
        assertPose(rest, at(YolkMotion.JUMP, 1f))
        assertEquals(12f, (0..380).maxOf { HomeTitleMotion.yolk(YolkMotion.SMALL_HOP, it.toFloat()).up }, 0.1f)
    }

    @Test fun theYolkFallsInAtTheStart() {
        assertEquals(330 + 820, YolkMotion.FALL.millis)
        fun fall(fraction: Float) = HomeTitleMotion.yolk(YolkMotion.FALL, 330 + fraction * 820)
        assertEquals("waits up there", 80f, HomeTitleMotion.yolk(YolkMotion.FALL, 0f).up, 0f)
        assertEquals(80f, fall(0f).up, 0f)
        assertPose(rest, fall(0.42f))
        assertPose(YolkPose(wide = 1.4f, tall = 0.6f), fall(0.5f))
        assertEquals(14f, fall(0.7f).up, 0.01f)
        assertPose(rest, fall(1f))
    }

    @Test fun theYolkRollsThereAndBack() {
        assertEquals(900, YolkMotion.ROLL.millis)
        val far = at(YolkMotion.ROLL, 0.45f)
        assertEquals(26f, far.x, 0.01f)
        assertTrue("a good half turn: ${far.turn}", far.turn in 190f..260f)
        assertEquals(-3f, (0..900).minOf { HomeTitleMotion.yolk(YolkMotion.ROLL, it.toFloat()).x }, 0.01f)
        assertPose(rest, at(YolkMotion.ROLL, 1f))
        assertEquals(0f, at(YolkMotion.ROLL, 1f).turn, 0f)
        assertTrue("it stays on the ground", (0..900).all { HomeTitleMotion.yolk(YolkMotion.ROLL, it.toFloat()).up == 0f })
    }

    @Test fun neverMoreSquashedThanAllowedAndAlwaysBackAtRest() {
        for (motion in YolkMotion.entries) {
            for (ms in 0..motion.millis) {
                val pose = HomeTitleMotion.yolk(motion, ms.toFloat())
                assertTrue("$motion $ms $pose", pose.wide <= Motion.YolkWide + 0.001f && pose.tall >= Motion.YolkFlat - 0.001f && pose.up >= 0f)
            }
            assertEquals(rest, HomeTitleMotion.yolk(motion, motion.millis.toFloat()))
            assertEquals(rest, HomeTitleMotion.yolk(motion, motion.millis + 100f))
        }
    }

    @Test fun aNewMotionGoesOnFromWhereTheYolkIs() {
        val inTheAir = YolkPose(up = 20f)
        assertEquals(inTheAir, HomeTitleMotion.yolk(YolkMotion.ROLL, 0f, from = inTheAir))
        assertEquals(HomeTitleMotion.yolk(YolkMotion.ROLL, 200f), HomeTitleMotion.yolk(YolkMotion.ROLL, 200f, from = inTheAir))
    }

    @Test fun rollingNeedsRoom() {
        assertEquals(YolkMotion.ROLL, HomeTitleMotion.onTap(roomDp = 30f))
        assertEquals(YolkMotion.SMALL_HOP, HomeTitleMotion.onTap(roomDp = 29.9f))
    }
}
