package com.sabri.recipes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IngredientFormatterTest {
    @Test fun scalesWithServings() {
        assertEquals(400.0, IngredientFormatter.scale(200.0, 2, 4)!!, 1e-9)
        assertEquals(0.75, IngredientFormatter.scale(1.5, 4, 2)!!, 1e-9)
    }

    @Test fun nullQuantityStaysNull() = assertNull(IngredientFormatter.scale(null, 2, 4))

    @Test fun unknownServingsLeavesQuantity() = assertEquals(3.0, IngredientFormatter.scale(3.0, null, 4)!!, 1e-9)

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

    @Test fun formatsLine() {
        assertEquals("3 clove garlic, minced", IngredientFormatter.line(3.0, "clove", "garlic", "minced"))
        assertEquals("salt, to taste", IngredientFormatter.line(null, null, "salt", "to taste"))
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
}
