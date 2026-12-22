package com.sabri.recipes.domain

import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IngredientFormatterTest {
    private fun f(q: Double?, unit: String? = null) = IngredientFormatter.formatQuantity(q, unit)

    @Test fun scalesWithServings() {
        assertEquals(400.0, IngredientFormatter.scale(200.0, 2, 4)!!, 1e-9)
        assertEquals(0.75, IngredientFormatter.scale(1.5, 4, 2)!!, 1e-9)
    }

    @Test fun nullQuantityStaysNull() = assertNull(IngredientFormatter.scale(null, 2, 4))

    @Test fun unknownServingsLeavesQuantity() = assertEquals(3.0, IngredientFormatter.scale(3.0, null, 4)!!, 1e-9)

    // Not metric, a whole number counts like a fraction of size 1: the part after the whole number
    // must be within 1.5% of 0 or 1. Measured like the fractions, so 100.3 stays "100.3" like 12.3.
    @Test fun nearWholeShowsTheWhole() {
        assertEquals("1", f(0.99, "cup"))
        assertEquals("2", f(2.01, "cup"))
        assertEquals("4", f(3.986, "tbsp"))
        assertEquals("1.98", f(1.98, "cup"))
        assertEquals("0.98", f(0.98, null))
        assertEquals("100.3", f(100.3, "cup"))
        assertEquals("0.01", f(0.01, "tsp")) // never snaps to 0
    }

    // Gemini sends ⅓ as 0.33 and ⅔ as 0.67. Scaling starts from what I see (⅓, ⅔), so doubling
    // or tripling gives what I'd measure, not "1.34" or "0.99".
    @Test fun scalingStartsFromTheShownFraction() {
        fun scaled(q: Double, from: Int, to: Int, unit: String?) = f(IngredientFormatter.scale(q, from, to, unit), unit)
        assertEquals("1", scaled(0.33, 2, 6, "cup"))
        assertEquals("1⅓", scaled(0.33, 2, 8, "cup"))
        assertEquals("1⅓", scaled(0.67, 2, 4, "cup"))
        assertEquals("2", scaled(0.67, 2, 6, "cup"))
        assertEquals("1", scaled(0.67, 4, 6, "tbsp"))
        assertEquals("2", scaled(0.99, 2, 4, "cup"))
        assertEquals("½", scaled(0.33, 4, 6, "cup"))
    }

    @Test fun scalingKeepsAmountsThatAreNotNearAFraction() {
        assertEquals(0.6, IngredientFormatter.scale(0.3, 2, 4, "cup")!!, 1e-9)
        assertEquals(24.6, IngredientFormatter.scale(12.3, 2, 4, "cup")!!, 1e-9)
    }

    // Metric is never snapped: 0.33 l doubles to 0.66 l, 800/3 g to 533.33 g ("533").
    @Test fun scalingDoesNotSnapMetric() {
        assertEquals(0.66, IngredientFormatter.scale(0.33, 2, 4, "l")!!, 1e-9)
        assertEquals("533", f(IngredientFormatter.scale(800.0 / 3, 2, 4, "g"), "g"))
    }

    // Without scaling, the stored number comes back exactly.
    @Test fun sameServingsKeepsTheExactNumber() {
        assertEquals(0.33, IngredientFormatter.scale(0.33, 2, 2, "cup")!!, 0.0)
        assertEquals(0.33, IngredientFormatter.scale(0.33, null, 4, "cup")!!, 0.0)
        assertEquals(0.33, IngredientFormatter.scale(0.33, 2, null, "cup")!!, 0.0)
    }

    @Test fun formatsFractions() {
        assertEquals("½", IngredientFormatter.formatQuantity(0.5, "cup"))
        assertEquals("1½", IngredientFormatter.formatQuantity(1.5, "tbsp"))
        assertEquals("⅓", IngredientFormatter.formatQuantity(1.0 / 3, "cup"))
        assertEquals("2", IngredientFormatter.formatQuantity(2.0, null))
        assertEquals("1¼", IngredientFormatter.formatQuantity(5.0 / 4, "tsp"))
    }

    @Test fun metricRoundsInsteadOfFractions() {
        assertEquals("267", IngredientFormatter.formatQuantity(800.0 / 3, "g"))
        assertEquals("2.5", IngredientFormatter.formatQuantity(2.5, "kg"))
    }

    // Table row: metric, up to 1 decimal, whole only within 1%.
    @Test fun metricTableRow() {
        assertEquals("12.5", f(12.5, "g"))
        assertEquals("2.5", f(2.5, "kg"))
        assertEquals("267", f(800.0 / 3, "g"))
        assertEquals("1235", f(1234.6, "g"))
    }

    @Test fun metricWithinOnePercentIsWhole() {
        assertEquals("10", f(9.95, "g"))
        assertEquals("5", f(5.04, "ml"))
        assertEquals("100", f(99.5, "g"))
        assertEquals("200", f(200.0, "g"))
    }

    @Test fun metricOutsideOnePercentKeepsOneDecimal() {
        assertEquals("10.5", f(10.5, "g"))
        assertEquals("12.3", f(12.34, "g"))
        assertEquals("1.2", f(1.2, "l"))
        assertEquals("1.5", f(1.5, "kg"))
    }

    @Test fun metricHasNoTrailingPointZero() {
        assertEquals("4", f(3.96, "g"))
        assertEquals("1", f(1.04, "kg"))
    }

    @Test fun metricBelowOneShowsTwoSignificantDigits() {
        assertEquals("0.5", f(0.5, "g"))
        assertEquals("0.25", f(0.25, "g"))
        assertEquals("0.004", f(0.004, "g"))
        assertEquals("0.046", f(0.0456, "g"))
        assertEquals("0.33", f(0.33, "l"))
    }

    // Table row: fractions at every size, only when close.
    @Test fun fractionTableRow() {
        assertEquals("½", f(0.5))
        assertEquals("⅓", f(1.0 / 3))
        assertEquals("⅓", f(0.33))
        assertEquals("12½", f(12.5))
        assertEquals("1¼", f(1.25))
    }

    @Test fun twelveAndAHalfCupsIsNotThirteen() = assertEquals("12½", f(12.5, "cups"))

    @Test fun thirdOfACupFromFractionOrDecimal() {
        assertEquals("⅓", f(1.0 / 3, "cup"))
        assertEquals("⅓", f(0.33, "cup"))
    }

    @Test fun everyFractionAtEverySize() {
        assertEquals("⅛", f(0.125, "tsp"))
        assertEquals("¼", f(0.25, "tsp"))
        assertEquals("¾", f(0.75, "cup"))
        assertEquals("⅔", f(2.0 / 3, "cup"))
        assertEquals("⅔", f(0.67, "cup"))
        assertEquals("2¾", f(2.75, "cup"))
        assertEquals("20⅓", f(20.0 + 1.0 / 3, "tbsp"))
        assertEquals("1000½", f(1000.5, null))
    }

    // Closeness is measured against the fraction, within 1.5%.
    @Test fun fractionOnlyWhenWithinTolerance() {
        assertEquals("⅛", f(0.124, "tsp")) // 0.8% off
        assertEquals("0.12", f(0.123, "tsp")) // 1.6% off
        assertEquals("⅔", f(0.66, "cup")) // 1.0% off
        assertEquals("0.65", f(0.65, "cup")) // 2.5% off
    }

    // Table row: not close to a fraction, up to 2 decimals.
    @Test fun notCloseToAFractionTableRow() {
        assertEquals("0.3", f(0.3))
        assertEquals("12.3", f(12.3))
        assertEquals("1.45", f(1.45))
    }

    @Test fun thirtyHundredthsOfACupIsNotAThird() = assertEquals("0.3", f(0.3, "cup"))

    @Test fun nonMetricRoundsToTwoDecimals() {
        assertEquals("1.46", f(1.456, "cup"))
        assertEquals("2", f(2.004, "cup"))
        assertEquals("3", f(2.996, "cup"))
    }

    // Table row: whole numbers as they are.
    @Test fun wholeNumberTableRow() {
        assertEquals("2", f(2.0))
        assertEquals("13", f(13.0))
        assertEquals("13", f(13.0, "cups"))
        assertEquals("1", f(1.0, "tbsp"))
    }

    // Table row: more than 0 but tiny, never "0".
    @Test fun tinyTableRow() {
        assertEquals("0.03", f(0.03, "tsp"))
        assertEquals("0.004", f(0.004, "g"))
    }

    @Test fun tinyIsNeverZero() {
        for (q in listOf(0.03, 0.004, 0.0001, 1e-9)) {
            for (unit in listOf("tsp", "g", null)) {
                val text = f(q, unit)
                assertNotEquals("$q $unit", "0", text)
                assertTrue("$q $unit -> $text", QuantityParser.parse(text)!! > 0)
            }
        }
        assertEquals("0.046", f(0.0456, "tsp"))
        assertEquals("0.0001", f(0.0001, "tsp"))
    }

    @Test fun emptyZeroAndNegativeAsBefore() {
        assertEquals("", f(null))
        assertEquals("", f(null, "g"))
        assertEquals("0", f(0.0))
        assertEquals("0", f(0.0, "g"))
        assertEquals("0", f(-1.5, "cup"))
    }

    @Test fun notANumberDoesNotCrash() {
        assertEquals("", f(Double.NaN, "cup"))
        assertEquals("", f(Double.POSITIVE_INFINITY, "g"))
    }

    @Test fun ignoresThePhoneLanguage() {
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("12.5", f(12.5, "g"))
            assertEquals("1.45", f(1.45, "cup"))
            assertEquals("0.03", f(0.03, "tsp"))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun exactValuesRoundTrip() {
        for (q in listOf(12.5, 0.3, 12.3, 1.45, 0.03, 0.004)) {
            assertEquals(q, QuantityParser.parse(f(q, "cup"))!!, 1e-9)
        }
        for (q in listOf(12.5, 2.5, 0.25, 0.004)) {
            assertEquals(q, QuantityParser.parse(f(q, "g"))!!, 1e-9)
        }
    }

    @Test fun writtenOutMetricUnitsAreMetric() {
        val units = listOf(
            "g", "gram", "grams", "gramm", "Gramm", "kg", "kilogram", "kilograms", "kilogramm",
            "Kilogramm", "kilo", "kilos", "mg", "milligram", "milligrams", "milligramm",
            "ml", "milliliter", "milliliters", "millilitre", "millilitres",
            "cl", "centiliter", "centiliters", "centilitre", "centilitres",
            "dl", "deciliter", "deciliters", "decilitre", "decilitres",
            "l", "liter", "liters", "Liter", "litre", "litres",
            "g.", " ML ", "Gramm.", "KG", " l ", "\tml\n",
        )
        for (unit in units) assertEquals("'$unit'", "0.5", f(0.5, unit))
    }

    @Test fun spoonsAndCupsAreNotMetric() {
        for (unit in listOf("EL", "TL", "tbsp", "tsp", "cup", "cups", "Prise", "clove", "", " ", null)) {
            assertEquals("'$unit'", "½", f(0.5, unit))
        }
    }

    @Test fun onlyOneTrailingDotIsDropped() = assertEquals("½", f(0.5, "g.."))

    @Test fun formatsLine() {
        assertEquals("3 clove garlic, minced", IngredientFormatter.line(3.0, "clove", "garlic", "minced"))
        assertEquals("salt, to taste", IngredientFormatter.line(null, null, "salt", "to taste"))
    }

    @Test fun lineUsesTheNewRuleAndKeepsTheUnitAsStored() {
        assertEquals("12½ cups flour", IngredientFormatter.line(12.5, "cups", "flour", null))
        assertEquals("12.5 g sugar", IngredientFormatter.line(12.5, "g", "sugar", null))
        assertEquals("0.5 Gramm Hefe", IngredientFormatter.line(0.5, "Gramm", "Hefe", null))
        assertEquals("0.03 tsp salt, fine", IngredientFormatter.line(0.03, "tsp", "salt", "fine"))
        assertEquals("1.5 Liter Milch", IngredientFormatter.line(1.5, "Liter", "Milch", ""))
        assertEquals("2 eggs", IngredientFormatter.line(2.0, null, "eggs", null))
    }
}

class QuantityParserTest {
    @Test fun parsesCommonForms() {
        assertEquals(2.0, QuantityParser.parse("2")!!, 1e-9)
        assertEquals(1.5, QuantityParser.parse("1,5")!!, 1e-9)
        assertEquals(0.5, QuantityParser.parse("1/2")!!, 1e-9)
        assertEquals(1.5, QuantityParser.parse("1 1/2")!!, 1e-9)
        assertEquals(1.5, QuantityParser.parse("1½")!!, 1e-9)
        assertEquals(0.75, QuantityParser.parse("¾")!!, 1e-9)
    }

    @Test fun rejectsGarbage() {
        assertNull(QuantityParser.parse(""))
        assertNull(QuantityParser.parse("a pinch"))
        assertNull(QuantityParser.parse("1/0"))
    }

    @Test fun roundTripsFormatter() {
        for (q in listOf(0.25, 0.5, 1.0 / 3, 1.5, 2.0, 2.75)) {
            assertEquals(q, QuantityParser.parse(IngredientFormatter.formatQuantity(q, "cup"))!!, 1e-9)
        }
    }
}

class UrlParserTest {
    @Test fun findsUrlInInstagramShareText() {
        val text = "Check out this reel! https://www.instagram.com/reel/C9xYz12AbCd/?igsh=MTc4MmM1YmI2Ng=="
        assertEquals("https://www.instagram.com/reel/C9xYz12AbCd/?igsh=MTc4MmM1YmI2Ng==", UrlParser.findUrl(text))
    }

    @Test fun findsUrlInTikTokShareText() {
        val text = "Easy pasta 🍝 #recipe https://vm.tiktok.com/ZMhAbCdEf/ Watch more!"
        assertEquals("https://vm.tiktok.com/ZMhAbCdEf/", UrlParser.findUrl(text))
    }

    @Test fun noUrl() = assertNull(UrlParser.findUrl("just some words"))

    @Test fun cleansInstagramShare() {
        val raw = UrlParser.findUrl("Check out this reel! https://www.instagram.com/reel/C9xYz12AbCd/?igsh=MTc4MmM1YmI2Ng==")!!
        assertEquals("https://www.instagram.com/reel/C9xYz12AbCd/", UrlParser.cleanUrl(raw))
    }

    @Test fun cleansTikTokShare() {
        val raw = "https://www.tiktok.com/@chef/video/7312345678901234567?is_from_webapp=1&sender_device=pc&_r=1&_t=8abc"
        assertEquals("https://www.tiktok.com/@chef/video/7312345678901234567", UrlParser.cleanUrl(raw))
    }

    @Test fun cleansYouTubeShareButKeepsVideoId() {
        assertEquals("https://youtu.be/dQw4w9WgXcQ", UrlParser.cleanUrl("https://youtu.be/dQw4w9WgXcQ?si=AbCdEf123"))
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42",
            UrlParser.cleanUrl("https://www.youtube.com/watch?v=dQw4w9WgXcQ&feature=share&t=42&utm_source=x#comments"),
        )
    }

    @Test fun cleanKeepsLinksWithoutTracking() {
        assertEquals("https://vm.tiktok.com/ZMhAbCdEf/", UrlParser.cleanUrl("https://vm.tiktok.com/ZMhAbCdEf/"))
        assertEquals("not a url", UrlParser.cleanUrl("not a url"))
    }

    @Test fun platformLooksAtTheHost() {
        assertEquals("other", UrlParser.platformOf("https://example.com/?ref=youtube.com"))
        assertEquals("youtube", UrlParser.platformOf("https://m.youtube.com/shorts/abc"))
    }

    @Test fun detectsPlatforms() {
        assertEquals("youtube", UrlParser.platformOf("https://youtu.be/abc"))
        assertEquals("youtube", UrlParser.platformOf("https://www.youtube.com/shorts/abc"))
        assertEquals("tiktok", UrlParser.platformOf("https://vm.tiktok.com/x"))
        assertEquals("instagram", UrlParser.platformOf("https://instagram.com/p/x"))
        assertEquals("other", UrlParser.platformOf("https://example.com"))
    }

    @Test fun platformKnowsTheRealHostsAndTheirSubdomains() {
        val real = mapOf(
            "https://youtube.com/watch?v=a" to "youtube",
            "https://www.youtube.com/watch?v=a" to "youtube",
            "https://m.youtube.com/watch?v=a" to "youtube",
            "https://music.youtube.com/watch?v=a" to "youtube",
            "https://youtu.be/a" to "youtube",
            "http://youtu.be/a" to "youtube",
            "https://tiktok.com/@a/video/1" to "tiktok",
            "https://www.tiktok.com/@a/video/1" to "tiktok",
            "https://vm.tiktok.com/ZMhAbCdEf/" to "tiktok",
            "https://m.tiktok.com/v/1.html" to "tiktok",
            "https://instagram.com/p/x" to "instagram",
            "https://www.instagram.com/reel/C9xYz12AbCd/?igsh=MTc4MmM1YmI2Ng==" to "instagram",
            "HTTPS://WWW.YOUTUBE.COM/watch?v=a" to "youtube",
            "https://www.youtube.com:443/watch?v=a" to "youtube",
            "https://www.youtube.com./watch?v=a" to "youtube",
            "https://www.youtube.com" to "youtube",
            "https://www.youtube.com?v=a" to "youtube",
            "https://www.youtube.com#x" to "youtube",
        )
        for ((url, platform) in real) assertEquals(url, platform, UrlParser.platformOf(url))
    }

    @Test fun platformRefusesLookAlikes() {
        val fakes = listOf(
            "https://youtube.com.evil.tld/watch?v=a",
            "https://notyoutube.com/watch?v=a",
            "https://evil.tld/youtube.com",
            "https://evil.tld/?u=https://www.youtube.com/",
            "https://youtube.com@evil.tld/watch",
            "https://www.youtube.com:443@evil.tld/",
            "https://evil.tld\\@www.youtube.com/",
            "https://www.youtube.com\\@evil.tld/x",
            "https://evil.tld;@www.youtube.com/x",
            "https://www.tiktok.com\\@evil.tld/@a/video/1",
            "https://www.youtube.com\\/x",
            "https://user@www.youtube.com/watch?v=a", // real share links never have a user part
            "https://evil.tld\\.youtube.com/",
            "https://faketiktok.com/@a/video/1",
            "https://tiktok.com.evil.tld/@a",
            "https://instagram.com-evil.tld/p/x",
            "https://myinstagram.com/p/x",
            "https://youtu.be.evil.tld/a",
            "https://evil.tld#www.youtube.com",
            "https://www.you%74ube.com/watch",
            "https://www.youtube.com:abc/watch",
            "https://[::1]/youtube.com",
            "https:///www.youtube.com/watch",
            "https://",
            "youtube.com/watch?v=a",
            "www.youtube.com",
            "not a link at all youtube.com",
            "ftp://www.youtube.com/x",
            "javascript://www.youtube.com/%0aalert(1)",
            "file://www.youtube.com/etc/passwd",
            "content://www.youtube.com/x",
            "",
        )
        for (url in fakes) assertEquals(url, "other", UrlParser.platformOf(url))
        assertNull(UrlParser.platformOf(null))
    }

    @Test fun platformWorksForRealLinksWithOddCharacters() {
        // java.net.URI refuses some of these (|, spaces, unicode, a bare %).
        assertEquals("tiktok", UrlParser.platformOf("https://www.tiktok.com/@küche_mit_öma/video/7312345678901234567?lang=de|x"))
        assertEquals("instagram", UrlParser.platformOf("https://www.instagram.com/reel/C9x%Yz/?utm_source=ig_web_copy_link&igsh=a b"))
        assertEquals("youtube", UrlParser.platformOf("https://www.youtube.com/@Gordon Ramsay/shorts?x=^{}"))
        assertEquals("tiktok", UrlParser.platformOf("https://vm.tiktok.com/ZMh-Ab_Cd/#🍝"))
        assertEquals("tiktok", UrlParser.platformOf("  https://vm.tiktok.com/ZMhAbCdEf/  "))
    }
}
