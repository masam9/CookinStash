package com.sabri.recipes.ui.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Amounts in Edit: ranges, untouched ones, and what the app can't read. */
class EditAmountTest {
    private fun stored(quantity: Double?, unit: String?, note: String?) =
        IngredientDraft.of(key = 0, section = null, quantity = quantity, unit = unit, name = "garlic", note = note)

    /** What Save writes: "amount | note". */
    private fun IngredientDraft.saved() =
        EditDraft(title = "x", ingredients = listOf(this)).savable().ingredients.single().let { "${it.quantity} | ${it.note}" }

    private fun recipe(vararg rows: IngredientDraft, servings: String = "4", filledServings: String? = "4") =
        EditDraft(title = "Bread", servings = servings, filledServings = filledServings, ingredients = rows.toList())

    @Test fun theFieldsShowTheRange() {
        val range = stored(1.0, "clove", "1-3, minced")
        assertEquals("1–3", range.quantity)
        assertEquals("minced", range.note)
        assertEquals("", stored(100.0, "g", "100 to 150 g").note)
        val normal = stored(2.0, null, "2-3 mm thick")
        assertEquals("2", normal.quantity)
        assertEquals("2-3 mm thick", normal.note)
    }

    @Test fun untouchedIsSavedExactlyAsItWas() {
        val all = listOf(
            Triple(1.0, "clove", "1-3"), Triple(2.0, "clove", "2–3 ,  minced "), Triple(100.0, "g", "100 to 150 g"),
            Triple(2.0, null, "2-3 mm thick"), Triple(0.33, "cup", "1/3-1/2;fine"), Triple(0.33, "cup", null), Triple(0.33, "cup", " fine "),
            Triple(12.5, "g", ""), Triple(null, null, "1-3"), Triple(-2.0, null, "x"), Triple(0.0, null, null), Triple(1.456, "tsp", "1,000 to taste"),
            Triple(100.0, "g", "100-100.4 g"), Triple(1234.5678, "g", "2 - 3"),
        )
        for ((quantity, unit, note) in all) {
            val draft = stored(quantity, unit, note)
            assertEquals("$quantity | $note", draft.saved())
            // Typed and typed back, or a space behind it: still untouched.
            assertEquals("$quantity | $note", draft.typed("7").typed(draft.quantity + " ").copy(note = draft.note + " ").saved())
            assertNull(draft.mistake)
            assertNull(draft.leftAmount().hint)
            assertFalse(draftChanged(recipe(draft), recipe(draft).savable()))
        }
    }

    @Test fun aTypedRangeIsSavedLikeGeminiDoesIt() {
        for (text in listOf("1-3", "1–3", "1 to 3", "1 bis 3")) {
            assertEquals("1.0 | 1-3", IngredientDraft(key = 0, name = "garlic", quantity = text).saved())
            assertEquals("1.0 | 1-3, minced", IngredientDraft(key = 0, name = "garlic", quantity = text, note = " minced ").saved())
            assertEquals("1.0 | 1-3, minced", stored(5.0, null, "minced").typed(text).saved())
        }
    }

    @Test fun numberToRangeAndBack() {
        val one = stored(2.0, "clove", "minced")
        val range = one.typed("2-4")
        assertEquals("2.0 | 2-4, minced", range.saved())
        assertEquals("2.0 | minced", range.typed("2").saved())
        assertEquals("3.0 | minced", range.typed("3").saved())
        // And loaded as a range.
        val loaded = stored(2.0, "clove", "2-4, minced")
        assertEquals("2.0 | minced", loaded.typed("2").saved())
        assertEquals("3.0 | 3-5, minced", loaded.typed("3 to 5").saved())
        assertEquals("null | minced", loaded.typed("").saved())
        assertEquals("5.0 | null", stored(2.0, "clove", "2-4").typed("5").saved())
    }

    @Test fun onlyTheNoteChanged() {
        assertEquals("0.33 | 1/3-1/2, coarse", stored(0.33, "cup", "1/3 to 1/2 cup, fine").copy(note = "coarse").saved())
        assertEquals("1.0 | 1-3", stored(1.0, "clove", "1-3, minced").copy(note = "").saved())
        assertEquals("0.33 | null", stored(0.33, "cup", "fine").copy(note = " ").saved())
    }

    @Test fun anotherUnitDoesntBreakTheRange() {
        // The range counted because of the "g". With "kg" the stored note would be a normal note again.
        val kg = stored(100.0, "g", "100 to 150 g, warm").copy(unit = "kg")
        assertEquals("100.0 | 100-150, warm", kg.saved())
        assertEquals("1.0 | 1-3", stored(1.0, "clove", "1-3").copy(unit = "piece").saved())
    }

    @Test fun whatIsSavedShowsTheSameAgain() {
        for (text in listOf("1-3", "½-1", "1 1/2 to 2", "1,5–2.25", "1-1½", "0,125-0,25")) for (note in listOf("", "minced", "3 big ones", "2-3 mm")) {
            val typed = IngredientDraft(key = 0, name = "x", quantity = text, note = note)
            val saved = recipe(typed).savable().ingredients.single()
            val again = IngredientDraft.of(1, null, saved.quantity, saved.unit, saved.name, saved.note)
            assertEquals("$text, $note", note, again.note)
            assertTrue("$text -> ${again.quantity}", "–" in again.quantity)
        }
    }

    // ── What the app can't read ─────────────────────────────────────────────

    @Test fun theHints() {
        val number = "Use a number, like 1.5, 1/2 or 1-3. Words like \"pinch\" go in Unit."
        val thousand = "Is that a decimal or a thousand? Please write it another way, like 1 or 1000."
        for (text in listOf("a pinch", "-2", "1-1/2", "3-1", "1e5")) assertEquals(text, number, IngredientDraft(key = 0).typed(text).leftAmount().hint)
        for (text in listOf("1,000", "1.250")) assertEquals(text, thousand, IngredientDraft(key = 0).typed(text).leftAmount().hint)
        for (text in listOf("", "0,125", "0.125", "2", "1-3", "0")) assertNull(text, IngredientDraft(key = 0).typed(text).leftAmount().hint)
    }

    @Test fun noHintWhileTyping() {
        var row = IngredientDraft(key = 0, name = "garlic")
        for (text in listOf("1", "1-", "1-3")) {
            row = row.typed(text)
            assertNull(text, row.hint)
        }
        row = row.typed("1-").leftAmount()
        assertTrue(row.hint != null)
        // It stays while it's still wrong, goes as soon as it's right, and doesn't come back while typing.
        row = row.typed("1-a")
        assertTrue(row.hint != null)
        row = row.typed("1-3")
        assertNull(row.hint)
        row = row.typed("1-")
        assertNull(row.hint)
    }

    @Test fun backAsksForAnAmountItCantRead() {
        val empty = stored(null, null, null)
        val loaded = recipe(empty).savable()
        assertFalse(draftChanged(recipe(empty), loaded))
        assertTrue(draftChanged(recipe(empty.typed("a pinch")), loaded))
        assertTrue(draftChanged(recipe(empty.typed("1,000")), loaded))
        assertFalse(draftChanged(recipe(empty.typed("a pinch").typed("")), loaded))
        // Also in a new row that has no name yet.
        assertTrue(draftChanged(recipe(empty, IngredientDraft(key = 9).typed("a pinch")), loaded))
    }

    @Test fun backAsksForATypedRangeAlsoWithoutAName() {
        val kept = stored(1.0, "clove", "1-3")
        val nameless = kept.copy(name = "")
        val loaded = recipe(kept).savable()
        assertTrue(draftChanged(recipe(kept, IngredientDraft(key = 9).typed("1-2")), loaded))
        assertFalse(draftChanged(recipe(kept, IngredientDraft(key = 9).typed("1-2").typed("")), loaded))
        // An untouched one doesn't.
        assertFalse(draftChanged(recipe(nameless), recipe(nameless).savable()))
    }

    @Test fun saveStopsAtTheFirstMistake() {
        val good = stored(1.0, null, null)
        val bad = IngredientDraft(key = 7, name = "salt").typed("a pinch")
        assertNull(recipe(good).firstMistake())
        assertEquals(EditMistake.Amount(1), recipe(good, bad, bad.copy(key = 8)).firstMistake())
        assertEquals(EditMistake.Servings, recipe(bad, servings = "0").firstMistake())
        // Without a name it's dropped anyway.
        assertNull(recipe(good, bad.copy(name = " ")).firstMistake())
    }

    @Test fun saveShowsEveryHintThatStopsIt() {
        val bad = IngredientDraft(key = 7, name = "salt").typed("a pinch")
        val shown = recipe(stored(1.0, null, null), bad, bad.copy(name = "")).withHints()
        assertEquals(listOf(false, true, false), shown.ingredients.map { it.hint != null })
    }

    @Test fun zeroServings() {
        assertEquals(EditMistake.Servings, recipe(servings = "0").firstMistake())
        assertEquals(EditMistake.Servings, recipe(servings = "00", filledServings = null).firstMistake())
        for (fine in listOf("", "1", "04")) assertNull(recipe(servings = fine).firstMistake())
        // Stored as 0 and not touched.
        assertNull(recipe(servings = "0", filledServings = "0").firstMistake())
        assertEquals(0, recipe(servings = "0", filledServings = "0").savable().servings)
    }
}
