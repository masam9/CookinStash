package com.sabri.recipes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QuantityDraftTest {

    // An amount I didn't touch keeps the stored number, not the rounded text.

    @Test fun unchangedTextKeepsTheOriginalExactly() {
        assertEquals(12.5, QuantityDraft.resolve("13", filledText = "13", original = 12.5)!!, 0.0)
        assertEquals(0.03, QuantityDraft.resolve("0", filledText = "0", original = 0.03)!!, 0.0)
        assertEquals(1.45, QuantityDraft.resolve("1½", filledText = "1½", original = 1.45)!!, 0.0)
    }

    @Test fun spacesAroundUnchangedTextStillKeepTheOriginal() {
        assertEquals(12.5, QuantityDraft.resolve(" 13 ", filledText = "13", original = 12.5)!!, 0.0)
        assertEquals(12.5, QuantityDraft.resolve("13", filledText = " 13", original = 12.5)!!, 0.0)
    }

    @Test fun changedTextIsParsedAsBefore() {
        assertEquals(13.0, QuantityDraft.resolve("13", filledText = "12", original = 12.0)!!, 0.0)
        assertEquals(0.5, QuantityDraft.resolve("1/2", filledText = "13", original = 12.5)!!, 0.0)
        assertEquals(1.5, QuantityDraft.resolve("1,5", filledText = "2", original = 2.0)!!, 0.0)
    }

    @Test fun emptiedFieldIsNull() {
        assertNull(QuantityDraft.resolve("", filledText = "13", original = 12.5))
        assertNull(QuantityDraft.resolve("   ", filledText = "13", original = 12.5))
    }

    @Test fun typedBackToTheSameTextKeepsTheOriginal() {
        // Only the final text counts: "13" -> "1" -> "13" ends where it started.
        assertEquals(12.5, QuantityDraft.resolve("13", filledText = "13", original = 12.5)!!, 0.0)
    }

    @Test fun newIngredientIsParsedAsBefore() {
        assertEquals(2.0, QuantityDraft.resolve("2", filledText = null, original = null)!!, 0.0)
        assertEquals(0.5, QuantityDraft.resolve("½", filledText = null, original = null)!!, 0.0)
        assertNull(QuantityDraft.resolve("", filledText = null, original = null))
    }

    @Test fun noAmountLeftEmptyStaysNull() {
        assertNull(QuantityDraft.resolve("", filledText = "", original = null))
    }

    @Test fun typingIntoAFieldThatWasFilledEmptyIsParsed() {
        // Filled "" for no amount, and I typed something: parse it.
        assertEquals(3.0, QuantityDraft.resolve("3", filledText = "", original = null)!!, 0.0)
    }
}
