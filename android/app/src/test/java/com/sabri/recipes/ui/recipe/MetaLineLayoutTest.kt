package com.sabri.recipes.ui.recipe

import com.sabri.recipes.ui.recipe.MetaLineLayout.fitsOnOneLine
import com.sabri.recipes.ui.recipe.MetaLineLayout.twoLines
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MetaLineLayoutTest {
    // Widths in px. The separator " · " is about 30 px at body size on a typical phone.
    private val separator = 30

    @Test fun fitsExactly() {
        assertTrue(fitsOnOneLine(infoWidth = 400, separatorWidth = separator, categoriesWidth = 470, maxWidth = 900))
    }

    @Test fun onePixelTooWide() {
        assertFalse(fitsOnOneLine(infoWidth = 401, separatorWidth = separator, categoriesWidth = 470, maxWidth = 900))
    }

    @Test fun shortInfoShortCategoriesWideScreen() {
        assertTrue(fitsOnOneLine(infoWidth = 250, separatorWidth = separator, categoriesWidth = 200, maxWidth = 1300))
    }

    @Test fun longAuthorTwoCategoriesPhoneWidth() {
        // "Chris 🙌 Glasgow Foodie 📍🏴" and "⛩️🧋 Asian, ❤️ Favorites" on a 1080 px phone minus page padding.
        assertFalse(fitsOnOneLine(infoWidth = 620, separatorWidth = separator, categoriesWidth = 450, maxWidth = 1000))
    }

    // Heights in px on a 2.625x phone: one body line is 53 px, the 48 dp touch target is 126 px, so the
    // text sits 37 px down inside it.

    @Test fun twoLinesLiftsCategoriesByTheSpaceAboveTheText() {
        val lines = twoLines(infoHeight = 53, categoriesHeight = 126, slackAbove = 37)
        assertEquals(16, lines.categoriesY)
    }

    @Test fun twoLinesTextStartsRightUnderTheInfo() {
        val lines = twoLines(infoHeight = 53, categoriesHeight = 126, slackAbove = 37)
        assertEquals(53, lines.categoriesY + 37)
    }

    @Test fun twoLinesHeightIsLowerByTheSameAmount() {
        val lines = twoLines(infoHeight = 53, categoriesHeight = 126, slackAbove = 37)
        assertEquals(53 + 126 - 37, lines.height)
    }

    @Test fun twoLinesWrappedInfo() {
        // A long author that wraps: the info is two lines tall.
        val lines = twoLines(infoHeight = 106, categoriesHeight = 126, slackAbove = 37)
        assertEquals(69, lines.categoriesY)
        assertEquals(195, lines.height)
    }

    @Test fun twoLinesTextTallerThanTouchTargetIsNotMoved() {
        // Largest font size, or categories wrapping: the text is taller than 48 dp, so there's no space above it.
        val lines = twoLines(infoHeight = 106, categoriesHeight = 212, slackAbove = 0)
        assertEquals(106, lines.categoriesY)
        assertEquals(318, lines.height)
    }

    @Test fun twoLinesNegativeSlackNeverPushesCategoriesDown() {
        val lines = twoLines(infoHeight = 53, categoriesHeight = 126, slackAbove = -5)
        assertEquals(53, lines.categoriesY)
        assertEquals(179, lines.height)
    }

    @Test fun twoLinesUnspecifiedSlackCountsAsZero() {
        // Compose's AlignmentLine.Unspecified is Int.MIN_VALUE.
        val lines = twoLines(infoHeight = 53, categoriesHeight = 126, slackAbove = Int.MIN_VALUE)
        assertEquals(53, lines.categoriesY)
        assertEquals(179, lines.height)
    }

    @Test fun twoLinesNeverAboveTheTop() {
        // More space above the text than the info is tall: the categories stop at the top edge.
        val lines = twoLines(infoHeight = 20, categoriesHeight = 126, slackAbove = 50)
        assertEquals(0, lines.categoriesY)
        assertEquals(126, lines.height)
    }
}
