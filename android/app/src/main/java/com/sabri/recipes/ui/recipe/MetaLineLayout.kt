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
}
