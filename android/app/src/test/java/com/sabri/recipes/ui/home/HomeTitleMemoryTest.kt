package com.sabri.recipes.ui.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** When Home's title plays something. */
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
}
