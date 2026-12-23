package com.sabri.recipes.ui.home

import com.sabri.recipes.ui.home.HomeSelection.stillThere
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeSelectionTest {
    @Test fun aDeletedCategoryGoesBackToAll() {
        assertNull(stillThere(5, setOf(1, 2)))
        assertNull("the last one", stillThere(5, emptySet()))
    }

    @Test fun whileTheListIsLoadingNothingIsReset() {
        assertEquals(5L, stillThere(5, null))
    }

    @Test fun anotherCategoryDeletedChangesNothing() {
        assertEquals(5L, stillThere(5, setOf(1, 5)))
        assertNull(stillThere(null, setOf(1)))
    }

    @Test fun theTitleIsVisibleWhileAnyOfItIsBelowTheStatusBar() {
        // The header item starts under the 120 px status bar; the title ends 280 px into it.
        assertTrue(HomePin.titleVisible(headerTop = 0, titleBottom = 280, statusBarHeight = 120))
        assertTrue(HomePin.titleVisible(headerTop = -159, titleBottom = 280, statusBarHeight = 120))
        assertFalse(HomePin.titleVisible(headerTop = -160, titleBottom = 280, statusBarHeight = 120))
        assertFalse("scrolled away", HomePin.titleVisible(headerTop = null, titleBottom = 280, statusBarHeight = 120))
    }
}
