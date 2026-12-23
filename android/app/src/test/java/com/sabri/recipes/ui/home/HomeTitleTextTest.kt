package com.sabri.recipes.ui.home

import com.sabri.recipes.domain.CategoryName
import com.sabri.recipes.ui.home.HomeTitleText.Fit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What Home's title says, which size fits, and where a word can be cut. */
class HomeTitleTextTest {
    private val categories = listOf(CategoryName(1, "Breakfast"), CategoryName(2, " Dinner "))

    @Test fun theTitleIsTheSelectedCategory() {
        assertEquals("My stash", HomeTitleText.title(null, categories))
        assertEquals("Breakfast", HomeTitleText.title(1, categories))
        assertEquals("Dinner", HomeTitleText.title(2, categories))
    }

    @Test fun aCategoryThatIsntLoadedHasNoTitleYet() {
        assertNull(HomeTitleText.title(1, emptyList()))
        assertEquals("My stash", HomeTitleText.title(null, emptyList()))
    }

    @Test fun theBiggestStyleThatFits() {
        assertEquals(Fit.BIG, HomeTitleText.fit(big = 200f, small = 150f, room = 200f))
        assertEquals(Fit.SMALL, HomeTitleText.fit(big = 201f, small = 150f, room = 200f))
        assertEquals(Fit.SMALL, HomeTitleText.fit(big = 300f, small = 200f, room = 200f))
        assertEquals(Fit.SMALL_CUT, HomeTitleText.fit(big = 300f, small = 201f, room = 200f))
    }

    @Test fun aNameThatsTooLongIsCutBetweenLetters() {
        fun cut(word: String, room: Int) = HomeTitleText.cut(word) { it.length <= room }
        assertEquals("Breakfa…", cut("Breakfast and more", 8))
        assertEquals("no space before the dots", "Breakfast…", cut("Breakfast and more", 11))
        assertEquals("an accent isn't torn off", "Cr…", cut("Cre\u0300me", 4))
        assertEquals("…", cut("Breakfast", 1))
        assertEquals("…", cut("Breakfast", 0))
    }

    // ── Letters ─────────────────────────────────────────────────────────────

    private fun pieces(word: String) = HomeTitleText.pieces(word).zipWithNext { a, b -> word.substring(a, b) }

    @Test fun latinGreekAndCyrillicNamesAreCutIntoLetters() {
        assertEquals(9, pieces("Breakfast").size)
        assertEquals(8, pieces("My stash").size)
        assertEquals(listOf("Ζ", "υ", "μ"), pieces("Ζυμ"))
        assertEquals(listOf("Б", "о", "р", "щ"), pieces("Борщ"))
        assertEquals(listOf("5", "-", "m", "i", "n", " ", "(", "€", ")", "!"), pieces("5-min (€)!"))
        assertEquals(listOf("A"), pieces("A"))
    }

    @Test fun anAccentStaysWithItsLetter() {
        val word = "Crème brûlée"
        assertEquals(12, pieces(word).size)
        val separate = java.text.Normalizer.normalize(word, java.text.Normalizer.Form.NFD)
        assertEquals(15, separate.length)
        assertEquals(12, pieces(separate).size)
        assertEquals("e\u0300", pieces(separate)[2])
    }

    @Test fun everythingElseIsOnePiece() {
        for (word in listOf("فطور", "ארוחת בוקר", "朝ごはん", "नाश्ता", "Brunch 🥐", "🍳", "👩‍🍳", "Top 1️⃣", "Pie ٣", "Hearts ❤️", "a\u202Eb")) {
            assertEquals(word, listOf(word), pieces(word))
        }
        assertEquals(emptyList<String>(), pieces(""))
    }
}
