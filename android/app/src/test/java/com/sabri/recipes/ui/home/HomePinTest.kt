package com.sabri.recipes.ui.home

import com.sabri.recipes.ui.home.HomePin.isPinned
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomePinTest {
    // A phone-like screen in px: the status bar is 120 px tall.
    private val statusBar = 120

    @Test fun rowWellBelowTheStatusBarIsNotPinned() {
        assertFalse(isPinned(chipsTop = 520, chipsAboveScreen = false, statusBarHeight = statusBar))
        assertFalse(isPinned(chipsTop = statusBar + 1, chipsAboveScreen = false, statusBarHeight = statusBar))
    }

    @Test fun rowTopExactlyAtTheStatusBarIsPinned() {
        assertTrue(isPinned(chipsTop = statusBar, chipsAboveScreen = false, statusBarHeight = statusBar))
        // Scrolled a little further: the row's top is under the status bar.
        assertTrue(isPinned(chipsTop = -40, chipsAboveScreen = false, statusBarHeight = statusBar))
    }

    @Test fun rowScrolledOffTheTopIsPinned() {
        assertTrue(isPinned(chipsTop = null, chipsAboveScreen = true, statusBarHeight = statusBar))
    }

    @Test fun rowNotOnScreenAndNotAboveItIsNotPinned() {
        // The list hasn't been laid out yet.
        assertFalse(isPinned(chipsTop = null, chipsAboveScreen = false, statusBarHeight = statusBar))
    }
}
