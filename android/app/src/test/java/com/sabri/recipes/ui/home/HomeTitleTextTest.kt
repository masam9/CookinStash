package com.sabri.recipes.ui.home

import com.sabri.recipes.domain.CategoryName
import com.sabri.recipes.ui.home.HomeTitleText.Fit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What Home's title and the line under it say, which size fits, and where a word can be cut. */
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

    private fun line(count: Int?, category: Long? = null, query: String = "", total: Int? = 50) =
        HomeTitleText.line(count, ListPlace(category, query), total)?.toString()

    @Test fun theLineCountsRecipes() {
        assertEquals("1 recipe", line(1))
        assertEquals("2 recipes", line(2))
        assertEquals("42 recipes", line(42))
        assertEquals("0 recipes", line(0, category = 1))
        assertEquals("1 recipe", line(1, category = 1))
    }

    @Test fun whileSearchingItSaysWhatWasFound() {
        assertEquals("1 found", line(1, query = "egg"))
        assertEquals("3 found", line(3, category = 1, query = "egg"))
        assertNull("the list already says so", line(0, query = "egg"))
        // Only a space typed: the list isn't filtered.
        assertEquals("3 recipes", line(3, query = " "))
    }

    @Test fun nothingWhileLoadingOrWithAnEmptyLibrary() {
        assertNull(line(null))
        assertNull(line(null, category = 1))
        assertNull(line(0, total = 0))
        assertNull("deleted the last recipe of all", line(0, category = 1, total = 0))
        assertNull("don't know yet", line(0, category = 1, total = null))
        assertEquals("8 recipes", line(8, category = 1, total = null))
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
