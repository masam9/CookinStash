package com.sabri.recipes.ui.cards

import androidx.compose.ui.geometry.Rect
import com.sabri.recipes.ui.theme.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CardGeometryTest {
    private val eps = 0.001f

    // A phone 400 × 800 dp at density 2 (px below). Status bar 25 dp, navigation bar at the bottom.
    private val density = 2f
    private val width = 800f
    private val height = 1600f
    private val statusBar = 50f

    // The green +: 64 dp, 16 dp from the right edge, its bottom 28 dp above a 24 dp navigation bar.
    private val plus = Rect(656f, 1392f, 784f, 1520f)

    // The tag button at the end of the chip row, whose bottom is at 300 px; the bar's top at 1392 px.
    private val tag = Rect(696f, 204f, 792f, 300f)
    private val rowBottom = 300f
    private val barTop = 1392f

    private fun assertRect(expected: Rect, actual: Rect) {
        assertEquals(expected.left, actual.left, eps)
        assertEquals(expected.top, actual.top, eps)
        assertEquals(expected.right, actual.right, eps)
        assertEquals(expected.bottom, actual.bottom, eps)
    }

    // ── Add: above the + ─────────────────────────────────────────────────────

    @Test fun addCardSitsTwelveDpAboveThePlusAndTwelveDpFromTheSides() {
        val slot = CardGeometry.addSlot(plus, width, height, statusBar, keyboard = 0f, density)
        assertTrue(slot.fromBottom)
        // 12 dp from the sides, its bottom 12 dp above the +, at most up to 8 dp below the status bar.
        assertEquals(24f, slot.left, eps)
        assertEquals(776f, slot.right, eps)
        assertEquals(1368f, slot.bottom, eps)
        assertEquals(66f, slot.top, eps)
        // It wraps its content and grows upward from there.
        assertRect(Rect(24f, 668f, 776f, 1368f), CardGeometry.place(slot, 700f))
    }

    @Test fun addCardGrowsFromTheCenterOfThePlus() {
        val card = CardGeometry.place(CardGeometry.addSlot(plus, width, height, statusBar, 0f, density), 700f)
        val origin = CardGeometry.origin(card, plus)
        // The +'s center (720, 1456): near the card's right edge, below its bottom.
        assertEquals((720f - 24f) / 752f, origin.x, eps)
        assertEquals((1456f - 668f) / 700f, origin.y, eps)
        assertTrue(origin.y > 1f)
    }

    @Test fun addCardThatDoesNotFitStopsBelowTheStatusBarAndScrolls() {
        val slot = CardGeometry.addSlot(plus, width, height, statusBar, 0f, density)
        val card = CardGeometry.place(slot, 5000f)
        assertRect(Rect(24f, 66f, 776f, 1368f), card)
        assertTrue(card.height < 5000f)
    }

    @Test fun addCardMovesAboveTheKeyboard() {
        // A keyboard 700 px high: the card's bottom is 12 dp above it, and the card gets shorter.
        val slot = CardGeometry.addSlot(plus, width, height, statusBar, keyboard = 700f, density)
        assertEquals(876f, slot.bottom, eps)
        assertEquals(810f, slot.maxHeight, eps)
        assertRect(Rect(24f, 476f, 776f, 876f), CardGeometry.place(slot, 400f))
        // Taller content scrolls inside: the card never reaches under the keyboard or the status bar.
        assertRect(Rect(24f, 66f, 776f, 876f), CardGeometry.place(slot, 1200f))
    }

    @Test fun aKeyboardBelowThePlusChangesNothing() {
        val slot = CardGeometry.addSlot(plus, width, height, statusBar, keyboard = 40f, density)
        assertEquals(1368f, slot.bottom, eps)
    }

    @Test fun addCardNeverGetsANegativeHeight() {
        // Landscape with the keyboard: hardly any room left.
        val slot = CardGeometry.addSlot(Rect(656f, 300f, 784f, 428f), width, 700f, statusBar, keyboard = 640f, density)
        assertEquals(0f, slot.maxHeight, eps)
        assertEquals(0f, CardGeometry.place(slot, 300f).height, eps)
    }

    // ── Categories: below the chip row ───────────────────────────────────────

    @Test fun categoriesCardSitsEightDpBelowTheChipRow() {
        val slot = CardGeometry.categoriesSlot(rowBottom, barTop, width, density)
        assertFalse(slot.fromBottom)
        assertEquals(316f, slot.top, eps)
        // It ends 12 dp above the bottom bar.
        assertEquals(1368f, slot.bottom, eps)
        // It wraps its content and grows downward from there.
        assertRect(Rect(24f, 316f, 776f, 816f), CardGeometry.place(slot, 500f))
    }

    @Test fun categoriesCardDropsFromTheCenterOfTheTagButton() {
        val card = CardGeometry.place(CardGeometry.categoriesSlot(rowBottom, barTop, width, density), 500f)
        val origin = CardGeometry.origin(card, tag)
        // The button's center (744, 252): near the right edge, above the card.
        assertEquals((744f - 24f) / 752f, origin.x, eps)
        assertEquals((252f - 316f) / 500f, origin.y, eps)
        assertTrue(origin.y < 0f)
    }

    @Test fun manyCategoriesStopAboveTheBottomBarAndScroll() {
        val slot = CardGeometry.categoriesSlot(rowBottom, barTop, width, density)
        assertRect(Rect(24f, 316f, 776f, 1368f), CardGeometry.place(slot, 3000f))
    }

    @Test fun categoriesCardDropsFromThePinnedRowToo() {
        // Pinned under the status bar, the row (with its glass) ends higher up; the card follows it.
        val slot = CardGeometry.categoriesSlot(rowBottom = 166f, barTop = barTop, screenWidth = width, density = density)
        assertEquals(182f, slot.top, eps)
    }

    @Test fun categoriesKeepTheirTitleAndButtonInPlaceWhenThereIsRoom() {
        assertTrue(CardGeometry.categoriesKeepsEnds(maxHeightDp = 500f, fontScale = 1f))
        assertTrue(CardGeometry.categoriesKeepsEnds(maxHeightDp = 260f, fontScale = 0.85f))
        // Landscape: everything scrolls together, so nothing is cut off.
        assertFalse(CardGeometry.categoriesKeepsEnds(maxHeightDp = 200f, fontScale = 1f))
        // The largest font needs more room.
        assertFalse(CardGeometry.categoriesKeepsEnds(maxHeightDp = 500f, fontScale = 2f))
        assertTrue(CardGeometry.categoriesKeepsEnds(maxHeightDp = 600f, fontScale = 2f))
    }

    // ── Both ─────────────────────────────────────────────────────────────────

    @Test fun onWideScreensTheCardIsAtMost560DpWideAndCentered() {
        val slot = CardGeometry.addSlot(Rect(1400f, 1392f, 1528f, 1520f), screenWidth = 2000f, screenHeight = height, statusBar = statusBar, keyboard = 0f, density = density)
        assertEquals(440f, slot.left, eps)
        assertEquals(1560f, slot.right, eps)
    }

    @Test fun aCardNotMeasuredYetGrowsFromItsMiddle() {
        val origin = CardGeometry.origin(Rect(24f, 300f, 776f, 300f), plus)
        assertEquals(0.5f, origin.x, eps)
        assertEquals(0.5f, origin.y, eps)
    }

    // ── Motion ───────────────────────────────────────────────────────────────

    @Test fun blocksRiseInOneAfterAnother() {
        assertEquals(120, CardMotion.riseDelay(0))
        assertEquals(155, CardMotion.riseDelay(1))
        assertEquals(330, CardMotion.riseDelay(6))
        // At most 8 one after another; the rest come with the last of them.
        assertEquals(365, CardMotion.riseDelay(7))
        assertEquals(365, CardMotion.riseDelay(30))
    }

    @Test fun aBlockThatShowsLateStillArrivesButNotLongAfter() {
        // Shown right away: it waits for its turn.
        assertEquals(190, CardMotion.riseWait(index = 2, elapsed = 0L))
        // Its data took 100 ms: it waits less.
        assertEquals(90, CardMotion.riseWait(index = 2, elapsed = 100L))
        // Past its turn but while the others still arrive: at once.
        assertEquals(0, CardMotion.riseWait(index = 2, elapsed = 250L))
        // Scrolled into view later: it just shows.
        assertNull(CardMotion.riseWait(index = 2, elapsed = 1000L))
    }

    @Test fun behindBlursAndDimsTheSameForBothCards() {
        // Both cards: the whole screen, 6 dp and a 22 % scrim. Categories has no values of its own.
        val full = CardMotion.behind(1f)
        assertEquals(6f, full.blurDp, eps)
        assertEquals(0.22f, full.scrim, eps)
        val half = CardMotion.behind(0.5f)
        assertEquals(3f, half.blurDp, eps)
        assertEquals(0.11f, half.scrim, eps)
        assertEquals(0f, CardMotion.behind(0f).blurDp, eps)
        // Never past its ends.
        assertEquals(6f, CardMotion.behind(1.2f).blurDp, eps)
        assertEquals(0f, CardMotion.behind(-0.1f).scrim, eps)
    }

    @Test fun thePlusShrinksTo86PercentAsItTurnsIntoAnX() {
        assertEquals(1f, CardMotion.buttonScale(0f), eps)
        assertEquals(0.86f, CardMotion.buttonScale(1f), eps)
        assertEquals(135f, CardMotion.ButtonTurn, eps)
    }

    @Test fun cardTimingsAreTheOnesAgreedOn() {
        assertEquals(0.12f, CardMotion.StartScale, eps)
        assertEquals(120, Motion.CardFadeIn)
        assertEquals(120, Motion.CardRiseStart)
        assertEquals(35, Motion.CardRiseStep)
        assertEquals(240, Motion.CardClose)
        assertEquals(400, Motion.CardBehindIn)
        // The fade-out starts 80 ms in and ends with the shrinking.
        assertEquals(80, Motion.CardFadeOutDelay)
        assertEquals(Motion.CardClose, Motion.CardFadeOutDelay + Motion.CardFadeOut)
    }
}
