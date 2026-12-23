package com.sabri.recipes.ui.home

/**
 * When Home's category row pins under the status bar (issue #66). From then on the row stays there
 * while the list scrolls on under it, and the glass pours down behind it. All values are pixels in
 * the list's coordinates, where 0 is the top of the screen.
 */
internal object HomePin {
    /**
     * True when the chip row has reached the status bar or scrolled past it.
     * [chipsTop] is the row's top edge in the list's coordinates, null when it isn't on screen.
     */
    fun isPinned(chipsTop: Int?, chipsAboveScreen: Boolean, statusBarHeight: Int): Boolean =
        chipsAboveScreen || (chipsTop != null && chipsTop <= statusBarHeight)

    /**
     * True while any of Home's title is on screen below the status bar. [headerTop] is the header's
     * top edge in the list's coordinates, null when it isn't on screen; the title ends [titleBottom]
     * below that.
     */
    fun titleVisible(headerTop: Int?, titleBottom: Int, statusBarHeight: Int): Boolean =
        headerTop != null && headerTop + titleBottom > statusBarHeight
}
