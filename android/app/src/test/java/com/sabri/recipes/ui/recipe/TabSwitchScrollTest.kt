package com.sabri.recipes.ui.recipe

import com.sabri.recipes.ui.recipe.TabSwitchScroll.minTabContentHeight
import com.sabri.recipes.ui.recipe.TabSwitchScroll.scrollAfterTabSwitch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TabSwitchScrollTest {
    // A phone-like page in px: the tabs start 900 px into the page, the line is 250 px from the top.
    private val tabsTop = 900
    private val line = 250
    private val onLine = tabsTop - line // 650: the scroll value that puts the tabs on the line

    @Test fun tabsBelowTheLineDontMove() {
        assertEquals(0, scrollAfterTabSwitch(scroll = 0, tabsTopInContent = tabsTop, line = line))
        assertEquals(400, scrollAfterTabSwitch(scroll = 400, tabsTopInContent = tabsTop, line = line))
    }

    @Test fun tabsExactlyOnTheLineDontMove() {
        assertEquals(onLine, scrollAfterTabSwitch(scroll = onLine, tabsTopInContent = tabsTop, line = line))
    }

    @Test fun scrolledIntoTheListPutsTheTabsOnTheLine() {
        assertEquals(onLine, scrollAfterTabSwitch(scroll = onLine + 1, tabsTopInContent = tabsTop, line = line))
        assertEquals(onLine, scrollAfterTabSwitch(scroll = 3_000, tabsTopInContent = tabsTop, line = line))
    }

    @Test fun neverNegative() {
        // Tabs closer to the top of the page than the line (or a line bigger than the page).
        assertEquals(0, scrollAfterTabSwitch(scroll = 50, tabsTopInContent = 100, line = 250))
        assertEquals(0, scrollAfterTabSwitch(scroll = 0, tabsTopInContent = 100, line = 250))
    }

    @Test fun withoutAPictureTheLineIsTheTopOfTheScrollingArea() {
        assertEquals(300, scrollAfterTabSwitch(scroll = 300, tabsTopInContent = 500, line = 0))
        assertEquals(500, scrollAfterTabSwitch(scroll = 800, tabsTopInContent = 500, line = 0))
    }

    @Test fun theMinimumHeightKeepsTabsOnTheLineReachable() {
        val viewport = 2_200
        val tabsHeight = 130
        val bottomPadding = 120
        val min = minTabContentHeight(viewport, line, tabsHeight, bottomPadding)
        assertEquals(2_200 - 250 - 130 - 120, min)

        // A tab that's shorter than that gets the minimum, and the page can then be scrolled exactly
        // far enough for the tabs to sit on the line: the switch never shortens it under that.
        val shortTab = 300
        val pageHeight = tabsTop + tabsHeight + maxOf(shortTab, min) + bottomPadding
        val maxScroll = pageHeight - viewport
        assertTrue(maxScroll >= onLine)
        assertEquals(onLine, maxScroll)
    }

    @Test fun theMinimumHeightIsNeverNegative() {
        assertEquals(0, minTabContentHeight(viewport = 0, line = 0, tabsHeight = 130, bottomPadding = 120))
        assertEquals(0, minTabContentHeight(viewport = 300, line = 250, tabsHeight = 130, bottomPadding = 120))
    }
}
