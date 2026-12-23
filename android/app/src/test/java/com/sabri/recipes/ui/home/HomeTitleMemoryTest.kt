package com.sabri.recipes.ui.home

import com.sabri.recipes.ui.home.HomeTitleText.line
import com.sabri.recipes.ui.theme.Motion.Roll
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** When Home's title plays something, and when the number under it may change. */
class HomeTitleMemoryTest {
    private val memory = HomeTitleMemory()

    private fun total(now: Int, fullyVisible: Boolean = true, searching: Boolean = false, titleVisible: Boolean = true) =
        memory.added(now, fullyVisible, searching, titleVisible)

    // ── The app starts ──────────────────────────────────────────────────────

    @Test fun fallsInOnlyTheFirstTimeInTheProcess() {
        assertTrue(memory.startPending)
        assertTrue("asking doesn't use it up", memory.startPending)
        assertTrue(memory.start())
        assertFalse(memory.startPending)
        assertFalse(memory.start())
    }

    @Test fun openedByASharedLinkItNeverFallsIn() {
        memory.skipStart()
        assertFalse(memory.startPending)
        assertFalse(memory.start())
    }

    // ── A recipe was added ──────────────────────────────────────────────────

    @Test fun theFirstNumberIsNotANewRecipe() {
        assertFalse(total(42))
        assertFalse(total(42))
    }

    @Test fun addedWhileHomeIsHiddenPlaysOnceWhenItsFullyVisible() {
        total(42)
        assertFalse(total(43, fullyVisible = false))
        assertFalse("a sheet or a card is still open", total(43, fullyVisible = false))
        assertTrue(total(43))
        assertFalse(total(43))
    }

    @Test fun addedWhileImLookingPlaysAtOnce() {
        total(42)
        assertTrue(total(43))
    }

    @Test fun aBackupPlaysOnce() {
        total(42)
        assertTrue(total(47))
        assertFalse(total(47))
    }

    @Test fun deletedDoesntJumpAndCountsFromThere() {
        total(42)
        assertFalse(total(41))
        assertTrue(total(42))
    }

    @Test fun whileSearchingNothingPlaysAlsoNotAfterwards() {
        total(42)
        assertFalse(total(43, searching = true))
        assertFalse(total(43))
        // The same when I'm not even on Home: coming back to a search, then closing it.
        assertFalse(total(44, fullyVisible = false, searching = true))
        assertFalse(total(44))
    }

    @Test fun whenTheTitleIsScrolledAwayNothingIsMadeUpForLater() {
        total(42)
        assertFalse(total(43, titleVisible = false))
        assertFalse(total(43))
    }

    @Test fun openedByAShareTheImportStillCounts() {
        // Home was never really on screen: the recipes there were when the app started count.
        memory.appStartedWith(42)
        assertTrue(total(43))
        memory.appStartedWith(50)
        assertFalse("only the first time", total(43))
    }

    // ── The number ──────────────────────────────────────────────────────────

    private val all = ListPlace(null, "")
    private fun show(count: Int?, place: ListPlace = all, fullyVisible: Boolean = true) =
        memory.show(line(count, place, total = count), place.takeIf { count != null }, fullyVisible)

    private fun assertShown(text: String?, roll: Roll) {
        assertEquals(text, memory.line?.toString())
        assertEquals(roll, memory.roll)
    }

    @Test fun theFirstNumberIsJustThere() {
        assertNull(memory.line)
        show(null, fullyVisible = false)
        assertNull(memory.line)
        show(42, fullyVisible = false)
        assertShown("42 recipes", Roll.NONE)
    }

    @Test fun theOldNumberStaysUntilHomeIsFullyVisible() {
        show(42)
        show(43, fullyVisible = false)
        assertEquals("42 recipes", memory.line.toString())
        show(43)
        assertShown("43 recipes", Roll.UP)
        show(41, fullyVisible = false)
        assertEquals("43 recipes", memory.line.toString())
        show(41)
        assertShown("41 recipes", Roll.DOWN)
    }

    @Test fun theFirstRecipeWaitsToo() {
        show(0)
        assertNull(memory.line)
        show(1, fullyVisible = false)
        assertNull(memory.line)
        show(1)
        assertEquals("1 recipe", memory.line.toString())
    }

    @Test fun anotherCategoryNeverWaits() {
        // For example: the selected category was deleted in the Categories card.
        memory.show(line(0, ListPlace(5, ""), total = 42), ListPlace(5, ""), fullyVisible = true)
        assertEquals("0 recipes", memory.line.toString())
        show(42, fullyVisible = false)
        assertShown("42 recipes", Roll.UP)
        show(3, ListPlace(null, "egg"), fullyVisible = false)
        assertShown("3 found", Roll.DOWN)
    }

    @Test fun anotherTotalButTheSameCategoryKeepsItsNumber() {
        val breakfast = ListPlace(1, "")
        total(42)
        show(8, breakfast)
        assertTrue("the yolk jumps", total(43))
        show(8, breakfast)
        assertEquals("8 recipes", memory.line.toString())
    }

    @Test fun aNewHomeForgetsTheNumberOfACategoryButNotTheTotal() {
        show(42)
        memory.newHome()
        assertEquals("still my stash: rolls from here", "42 recipes", memory.line.toString())
        show(8, ListPlace(1, ""))
        memory.newHome()
        assertNull("the new Home starts at All", memory.line)
    }
}
