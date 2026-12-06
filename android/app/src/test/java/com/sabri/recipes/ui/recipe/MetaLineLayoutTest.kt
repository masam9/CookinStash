package com.sabri.recipes.ui.recipe

import com.sabri.recipes.ui.recipe.MetaLineLayout.fitsOnOneLine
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
}
