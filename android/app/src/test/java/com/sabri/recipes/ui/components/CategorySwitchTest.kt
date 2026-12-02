package com.sabri.recipes.ui.components

import com.sabri.recipes.ui.components.CategorySwitch.Band
import com.sabri.recipes.ui.theme.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategorySwitchTest {
    private val shift = 100
    private val rows = 0..7 // 0 = the first row on screen; rows 5 and later start like row 4

    private fun at(ms: Int, row: Int, composedAt: Float = 0f) =
        CategorySwitch.rowAt(ms.toFloat(), row, direction = 1, shiftPx = shift, composedAtMillis = composedAt)

    // ── Old and new never mix, and a row is never empty ─────────────────────────────────────────

    @Test fun oldAndNewAreNeverBothAbove10Percent() {
        for (row in rows) for (ms in 0..1_500) {
            val s = at(ms, row)
            assertTrue("row $row at $ms ms: old ${s.oldAlpha}, new ${s.newAlpha}", s.oldAlpha <= 0.1f || s.newAlpha <= 0.1f)
        }
    }

    @Test fun aRowIsNeverEmpty() {
        for (row in rows) for (ms in 0..1_500) {
            val s = at(ms, row)
            val visible = s.newAlpha + s.oldAlpha * (1f - s.newAlpha)
            assertTrue("row $row at $ms ms: visible $visible", visible >= 0.08f)
        }
    }

    // ── The timing ─────────────────────────────────────────────────────────────────────────────

    @Test fun theFirstNewRowStartsWithin200Ms() {
        assertTrue(CategorySwitch.newStart(0) <= 200)
        assertEquals(0f, at(CategorySwitch.newStart(0), 0).newAlpha, 0.0001f)
        assertTrue(at(CategorySwitch.newStart(0) + 1, 0).newAlpha > 0f)
    }

    @Test fun rowsAre70MsApartAndRow6OnStartsLikeRow5() {
        assertEquals(listOf(0, 70, 140, 210, 280, 280, 280), (0..6).map { CategorySwitch.oldStart(it) })
        assertEquals(CategorySwitch.newStart(4), CategorySwitch.newStart(5))
        assertEquals(CategorySwitch.newStart(4), CategorySwitch.newStart(9))
        assertEquals(at(400, 4), at(400, 7))
    }

    @Test fun theOldRowLeavesLinearlyIn200Ms() {
        assertEquals(1f, at(0, 0).oldAlpha, 0.0001f)
        assertEquals(0.5f, at(100, 0).oldAlpha, 0.0001f)
        assertEquals(0.15f, at(Motion.CategoryInDelay, 0).oldAlpha, 0.0001f) // when the new row starts
        assertEquals(0f, at(200, 0).oldAlpha, 0.0001f)
        assertEquals(-shift.toFloat(), at(200, 0).oldX, 0.0001f) // 40 dp away from the chip's side
        assertEquals(1f, at(69, 1).oldAlpha, 0.0001f) // row 2 hasn't started yet
    }

    @Test fun theNewRowComesFromTheChipsSide() {
        assertEquals(shift.toFloat(), at(CategorySwitch.newStart(0), 0).newX, 0.0001f)
        assertEquals(0f, at(CategorySwitch.newStart(0) + Motion.CategoryIn, 0).newX, 0.0001f)
        val fromLeft = CategorySwitch.rowAt(CategorySwitch.newStart(0).toFloat(), 0, direction = -1, shiftPx = shift)
        assertEquals(-shift.toFloat(), fromLeft.newX, 0.0001f)
    }

    @Test fun threeRowsHaveSettledWithin650Ms() {
        assertTrue(CategorySwitch.settled(3) <= 650)
        for (row in 0..2) {
            val s = at(650, row)
            assertEquals(0f, s.oldAlpha, 0.0001f)
            assertEquals(1f, s.newAlpha, 0.0001f)
            assertEquals(0f, s.newX, 0.0001f)
        }
    }

    @Test fun aLateRowStartsAtOnceAndKeepsItsTimeBase() {
        // Composed 250 ms after the tap, after its start time (170 ms): it starts right then…
        assertEquals(0, CategorySwitch.newDelay(0, 250))
        assertEquals(0f, at(250, 0, composedAt = 250f).newAlpha, 0.0001f)
        assertTrue(at(260, 0, composedAt = 250f).newAlpha > 0f)
        // …and runs its full 300 ms from there, counted from the tap, not restarted later.
        assertEquals(1f, at(550, 0, composedAt = 250f).newAlpha, 0.0001f)
        assertEquals(at(400, 0, composedAt = 250f), at(400, 0, composedAt = 250f))
        // A row that's composed in time keeps its start time.
        assertEquals(CategorySwitch.newStart(1) - 100, CategorySwitch.newDelay(1, 100))
        assertEquals(at(300, 1), at(300, 1, composedAt = 100f))
    }

    // ── The rows of cards on screen ────────────────────────────────────────────────────────────

    @Test fun bigCardsAreOneRowEach() {
        val bands = CategorySwitch.bands(listOf(300 to 400, 700 to 400, 1_100 to 380))
        assertEquals(listOf(Band(300f, 700f), Band(700f, 1_100f), Band(1_100f, 1_480f)), bands)
    }

    @Test fun twoCompactCardsWithTheSameTopAreOneRow() {
        val bands = CategorySwitch.bands(listOf(300 to 250, 300 to 270, 570 to 250, 570 to 250, 820 to 260))
        assertEquals(listOf(Band(300f, 570f), Band(570f, 820f), Band(820f, 1_080f)), bands)
    }

    @Test fun bandsAreTopToBottomAndCanStartAboveTheScreen() {
        val bands = CategorySwitch.bands(listOf(500 to 200, -120 to 200, 180 to 200))
        assertEquals(listOf(-120f, 180f, 500f), bands.map { it.top })
        assertTrue(CategorySwitch.bands(emptyList()).isEmpty())
    }
}
