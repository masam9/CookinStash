package com.sabri.recipes.ui.recipe

/**
 * Where the recipe page scrolls to when switching between Ingredients and Steps, so it never jumps.
 * All values are pixels in the scrolling page. "The line" is where the tabs sit when they're at the
 * top: right under the floating buttons (with a picture), or the top of the scrolling area (without).
 */
internal object TabSwitchScroll {

    /**
     * The scroll value after switching tabs. Tabs at or below the line: unchanged. Tabs above it
     * (scrolled into the list): the tabs go exactly onto the line, so the new tab starts right below them.
     */
    fun scrollAfterTabSwitch(scroll: Int, tabsTopInContent: Int, line: Int): Int {
        val tabsOnLine = (tabsTopInContent - line).coerceAtLeast(0)
        return if (scroll > tabsOnLine) tabsOnLine else scroll
    }

    /**
     * The smallest height of the tab content that keeps "tabs on the line" reachable for either tab:
     * from the top of the tabs to the end of the page is then at least the [viewport] minus the [line].
     * With it a switch never makes the page shorter than the scroll position, so it's never clamped.
     * [tabsHeight] is the height of the tabs (the tab content starts right below them), [bottomPadding]
     * the space after the tab content at the end of the page.
     */
    fun minTabContentHeight(viewport: Int, line: Int, tabsHeight: Int, bottomPadding: Int): Int =
        (viewport - line - tabsHeight - bottomPadding).coerceAtLeast(0)
}
