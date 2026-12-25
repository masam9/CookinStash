package com.sabri.recipes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Ranges: the lower number is the amount, and the note starts with the range. */
class AmountRangeTest {
    private fun find(quantity: Double?, unit: String?, note: String?) = AmountRange.find(quantity, unit, note)

    /** "amount | note" as the recipe page shows it. */
    private fun shown(quantity: Double?, unit: String?, note: String?, from: Int? = null, to: Int? = null) =
        IngredientFormatter.shown(quantity, unit, note, from, to).let { "${it.amount} | ${it.note ?: ""}" }

    @Test fun theTable() {
        assertEquals("1–3 clove | ", shown(1.0, "clove", "1-3"))
        assertEquals("2–3 clove | minced", shown(2.0, "clove", "2-3, minced"))
        assertEquals("100–150 g | ", shown(100.0, "g", "100 to 150 g"))
        assertEquals("2 | 2-3 mm thick", shown(2.0, null, "2-3 mm thick"))
        assertEquals("1 | bake 10-15 min", shown(1.0, null, "bake 10-15 min"))
        assertEquals("2 | 3-4", shown(2.0, null, "3-4"))
    }

    @Test fun everyWayToWriteIt() {
        for (sign in listOf("-", "–", "—", "−", "to", "bis", "TO", "Bis")) for (space in listOf("", " ", "  ")) {
            val note = "1$space$sign${space}3"
            assertEquals(note, 3.0, find(1.0, null, note)!!.to, 0.0)
            assertEquals(note, "fresh", find(1.0, null, "$note, fresh")!!.rest)
        }
    }

    @Test fun fractionsAndDecimalsCount() {
        assertEquals("½–1 cup | ", shown(0.5, "cup", "1/2-1"))
        assertEquals("1½–2 cup | ", shown(1.5, "cup", "1½–2"))
        assertEquals("1½–2 | ", shown(1.5, null, "1 1/2 - 2"))
        assertEquals("1½–2 | ", shown(1.5, null, "1,5-2"))
        assertEquals("1.5–2 kg | ", shown(1.5, "kg", "1.5 to 2 kg"))
        assertEquals("1–1½ | ", shown(1.0, null, "1-1 1/2"))
        assertNull("one and a half, not a range", find(1.0, null, "1-1/2"))
    }

    @Test fun theLowerNumberIsTheAmount() {
        // Gemini sends ⅓ as 0.33. The stored number stays the lower one.
        assertEquals(0.33, find(0.33, "cup", "1/3-1/2")!!.from, 0.0)
        assertEquals("⅓–½ cup | ", shown(0.33, "cup", "1/3-1/2"))
        assertNull(find(0.3, "cup", "1/3-1/2"))
        assertNull(find(null, null, "1-3"))
        assertNull(find(3.0, null, "1-3"))
        assertNull(find(Double.NaN, null, "1-3"))
    }

    @Test fun theUpperNumberIsBigger() {
        for (note in listOf("3-1", "3-3", "3-2,5")) assertNull(note, find(3.0, null, note))
    }

    @Test fun whatComesAfterIt() {
        assertEquals("minced", find(2.0, "cloves", "2-3 cloves, minced")!!.rest)
        assertEquals("minced", find(2.0, "cloves", "2-3 Cloves minced")!!.rest)
        assertEquals("minced", find(2.0, "cloves", "2-3; minced")!!.rest)
        assertEquals("level", find(2.0, "Tbsp", "2-3 tbsp. level")!!.rest)
        assertEquals("flat", find(2.0, "tbsp.", "2-3tbsp flat")!!.rest)
        assertNull("only the range", find(2.0, "cloves", " 2-3 cloves ")!!.rest)
        assertNull(find(2.0, null, "2-3,")!!.rest)
        // Another unit, or something else: in doubt it's a normal note.
        for (note in listOf(
            "2-3 cm", "2-3 grams", "2-3 garlic", "2-3g/ml", "2-3 or so", "2-3-4", "2-3%", "2-3.", "2-3x", "2-3/4", "2-3 (big)",
            "2-31/2 inch", "about 2-3", "(2-3)", "2 or 3", "2+", "2-", "2-a", "2", "", "2 tomatoes", "2, 3", "2.-3",
        )) assertNull(note, find(2.0, "g", note))
    }

    @Test fun aNumberIsReadWholeOrNotAtAll() {
        // Not "1-2" with "500" left over, and "1,500" could be both.
        for (note in listOf("1-2,500", "1-2.500", "1-1,500 g", "1-3,4,5")) assertNull(note, find(1.0, "g", note))
        assertNull(find(1.0, "g", "1,000-1,500"))
        assertNull(find(1000.0, "g", "1,000-1,500"))
        assertEquals("1000–1500 g | ", shown(1000.0, "g", "1000-1500 g"))
    }

    @Test fun servingsChangeBothNumbers() {
        assertEquals("2–6 clove | ", shown(1.0, "clove", "1-3", 2, 4))
        assertEquals("¼–¾ clove | minced", shown(1.0, "clove", "1-3, minced", 4, 1))
        assertEquals("1–3 clove | ", shown(1.0, "clove", "1-3", null, 4))
        assertEquals("1–3 clove | ", shown(1.0, "clove", "1-3", 2, null))
        assertEquals("150–225 g | ", shown(100.0, "g", "100-150", 2, 3))
        assertEquals("⅔–1 cup | ", shown(0.33, "cup", "1/3-1/2", 2, 4))
        // The note is compared with the stored amount, never with the scaled one.
        assertEquals("2 | 2-3 days old", shown(1.0, null, "2-3 days old", 2, 4))
        assertEquals("2 | 2-3", shown(1.0, null, "2-3", 2, 4))
    }

    @Test fun shownOnceWhenBothLookTheSame() {
        assertEquals("100 g | ", shown(100.0, "g", "100-100.4"))
        assertEquals("100", IngredientFormatter.shown(100.0, "g", "100-100.4").spoken.removeSuffix(" g"))
    }

    @Test fun noRangeLooksAsBefore() {
        assertEquals(" | to taste", shown(null, null, "to taste"))
        assertEquals("6 clove | minced", shown(3.0, "clove", "minced", 2, 4))
        assertEquals("pinch | ", shown(null, "pinch", " "))
        assertEquals("2 | ", shown(2.0, "", null))
    }

    @Test fun talkBackSaysTo() {
        assertEquals("1 to 3 cloves", IngredientFormatter.shown(1.0, "cloves", "1-3").spoken)
        assertEquals("3 cloves", IngredientFormatter.shown(3.0, "cloves", null).spoken)
    }

    @Test fun theSharedLine() {
        assertEquals("1–3 clove garlic, minced", IngredientFormatter.line(1.0, "clove", "garlic", "1-3, minced"))
        assertEquals("1–3 clove garlic", IngredientFormatter.line(1.0, "clove", "garlic", "1-3"))
        assertEquals("2–6 clove garlic, minced", IngredientFormatter.line(1.0, "clove", "garlic", "1-3, minced", 2, 4))
        assertEquals("4 eggs, 3-4", IngredientFormatter.line(2.0, null, "eggs", "3-4", 2, 4))
    }

    @Test fun theOriginalWritingCanBeKept() {
        assertNotNull(find(100.0, "g", "100 to 150 g"))
        assertEquals("100-150", find(100.0, "g", "100 to 150 g")!!.text)
        assertEquals("1 1/2-2", find(1.5, null, "1 1/2 – 2, big")!!.text)
    }
}
