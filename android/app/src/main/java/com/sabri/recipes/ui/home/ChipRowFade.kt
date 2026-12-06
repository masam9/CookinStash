package com.sabri.recipes.ui.home

/**
 * The soft fades at the ends of Home's chip row (issue #66). A side fades while the row can still
 * scroll that way, so a chip is never cut off hard. When all chips fit, there's no fade at all.
 */
internal object ChipRowFade {
    /** How strong the (start, end) fades should be: full on a side the row can scroll to, none otherwise. */
    fun targets(canScrollBackward: Boolean, canScrollForward: Boolean): Pair<Float, Float> =
        (if (canScrollBackward) 1f else 0f) to (if (canScrollForward) 1f else 0f)

    /** The (left, right) fades on screen. In a right-to-left layout the start is on the right. */
    fun leftRight(start: Float, end: Float, rtl: Boolean): Pair<Float, Float> =
        if (rtl) end to start else start to end
}
