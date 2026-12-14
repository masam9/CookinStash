package com.sabri.recipes.ui.recipe

/**
 * How the line under a recipe's title is laid out: info (times, author), a " · " separator and the
 * categories. If all three fit, they share one line. If not, the categories go on their own line
 * and the separator is left out, so no dot hangs at the end of the first line.
 */
internal object MetaLineLayout {
    /** True when info, separator and categories fit side by side in [maxWidth]. */
    fun fitsOnOneLine(infoWidth: Int, separatorWidth: Int, categoriesWidth: Int, maxWidth: Int): Boolean =
        infoWidth + separatorWidth + categoriesWidth <= maxWidth

    /** Where the categories go when they're on their own line, and how tall the two lines are then. */
    data class TwoLines(val categoriesY: Int, val height: Int)

    /**
     * The categories are at least 48 dp tall so they're easy to tap, with the text centred inside.
     * Placed right under the info, the empty space above the text ([slackAbove]) would show as a gap
     * bigger than a normal line gap. So they move up by that much (the touch area may then overlap
     * the bottom of the info, which isn't tappable) and the whole thing gets that much shorter.
     * They never move down, and never above the top. A negative or unknown [slackAbove] counts as 0.
     */
    fun twoLines(infoHeight: Int, categoriesHeight: Int, slackAbove: Int): TwoLines {
        val categoriesY = infoHeight - slackAbove.coerceIn(0, infoHeight)
        return TwoLines(categoriesY, categoriesY + categoriesHeight)
    }
}
