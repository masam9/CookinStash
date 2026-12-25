package com.sabri.recipes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What I can type as an amount in Edit. */
class AmountInputTest {
    private fun read(text: String): String = when (val a = QuantityParser.read(text)) {
        AmountInput.Empty -> "empty"
        AmountInput.Unreadable -> "unreadable"
        AmountInput.DecimalOrThousand -> "decimal or thousand?"
        is AmountInput.Number -> "${a.value}"
        is AmountInput.Range -> "${a.from} to ${a.to}, ${a.text}"
    }

    @Test fun whatWorkedBeforeStillWorks() {
        val same = mapOf(
            "2" to 2.0, "1.5" to 1.5, "1,5" to 1.5, "1/2" to 0.5, "1 1/2" to 1.5, "½" to 0.5, "1½" to 1.5, "1 ½" to 1.5,
            " 2 " to 2.0, "0.125" to 0.125, "0,125" to 0.125, ".5" to 0.5, ",5" to 0.5, "2." to 2.0, "2," to 2.0, "0" to 0.0,
            "1000" to 1000.0, "1.5/2" to 0.75, "12.25" to 12.25, "0.0625" to 0.0625, "1234.567" to 1234.567, "1  1/2" to 1.5,
        )
        for ((text, value) in same) assertEquals(text, value, QuantityParser.parse(text)!!, 1e-9)
    }

    @Test fun ranges() {
        for (text in listOf("1-3", "1–3", "1—3", "1−3", "1 to 3", "1 bis 3", "1to3", " 1 - 3 ")) {
            assertEquals(text, "1.0 to 3.0, 1-3", read(text))
            assertNull("not one number", QuantityParser.parse(text))
        }
        assertEquals("0.5 to 1.0, 1/2-1", read("1/2-1"))
        assertEquals("1.5 to 2.0, 1½-2", read("1½–2"))
        assertEquals("1.5 to 2.0, 1,5-2", read("1,5-2"))
        assertEquals("1.0 to 1.5, 1-1 1/2", read("1-1 1/2"))
        assertEquals("1.0 to 2.0, 1-2", read("1-2."))
    }

    @Test fun unreadable() {
        for (text in listOf(
            "a pinch", "-2", "1-1/2", "3-1", "1e5", "2-2", "1-", "-", "1-2-3", "NaN", "Infinity", "1f", "1d", "0x10", "+2",
            "1/0", "1/2/3", "/2", "1/", "1.2.3", "1..2", "1.5.", "1,000,000", "1.000,50", "2 eggs", "1-3 cloves", "½½", "½1",
            "1 000", "2 3", "1 or 2", "2+", "٣", "9".repeat(400),
        )) {
            assertEquals(text, "unreadable", read(text))
            assertNull(text, QuantityParser.parse(text))
        }
    }

    @Test fun decimalOrThousand() {
        for (text in listOf("1,000", "1.250", "12.500", "125,000", "1,000-2", "1-1.500", "1,000-1,500")) {
            assertEquals(text, "decimal or thousand?", read(text))
            assertNull(text, QuantityParser.parse(text))
        }
        for (text in listOf("0,125", "0.125", "1000", "1,00", "1.2500", "1234.500")) {
            assertEquals(text, true, QuantityParser.read(text) is AmountInput.Number)
        }
    }

    @Test fun empty() {
        assertEquals("empty", read(""))
        assertEquals("empty", read("  "))
    }

    @Test fun everythingTheFieldIsFilledWithCanBeRead() {
        for (unit in listOf("cup", "g")) for (n in 1..4000) {
            val from = n / 37.0
            val text = IngredientFormatter.formatRange(from, from * 1.7, unit)
            val read = QuantityParser.read(text)
            assertEquals("$text $read", true, read is AmountInput.Range)
        }
    }
}
