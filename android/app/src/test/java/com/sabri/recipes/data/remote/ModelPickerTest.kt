package com.sabri.recipes.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelPickerTest {
    private fun models(vararg ids: String) = ids.map { GeminiModels.Model(it, it) }

    private fun pick(vararg ids: String, exclude: String = "gemini-2.5-flash") =
        ModelPicker.newestStableFlash(models(*ids), exclude)?.id

    @Test fun picksTheHighestFlashLiteVersionNumerically() {
        assertEquals(
            "gemini-3.10-flash-lite",
            pick("gemini-3.8-flash-lite", "gemini-3.10-flash-lite", "gemini-3.9-flash-lite", "gemini-2.5-flash-lite"),
        )
        assertEquals("gemini-4-flash-lite", pick("gemini-3.10-flash-lite", "gemini-4-flash-lite"))
        assertEquals("gemini-4.1-flash-lite", pick("gemini-4-flash-lite", "gemini-4.1-flash-lite"))
        // A Flash-Lite always wins over a newer plain Flash (Flash was too slow for videos).
        assertEquals("gemini-3.5-flash-lite", pick("gemini-3.5-flash-lite", "gemini-4.0-flash"))
    }

    @Test fun skipsPreviewExperimentalAndSpecialModels() {
        assertEquals(
            "gemini-3.5-flash-lite",
            pick(
                "gemini-3.5-flash-lite", "gemini-9.0-flash-lite-preview", "gemini-9.0-flash-preview-09-2026",
                "gemini-9.0-flash-exp", "gemini-9.0-flash-image", "gemini-9.0-flash-tts", "gemini-9.0-flash-live",
                "gemini-flash-latest", "gemini-flash-lite-latest", "gemini-9.0-flash-lite-001", "gemini-9.0-pro",
            ),
        )
    }

    @Test fun neverReturnsTheFailedModel() {
        assertEquals(
            "gemini-3.1-flash-lite",
            pick("gemini-3.5-flash-lite", "gemini-3.1-flash-lite", exclude = "gemini-3.5-flash-lite"),
        )
        assertNull(pick("gemini-3.5-flash-lite", exclude = "gemini-3.5-flash-lite"))
    }

    @Test fun fallsBackToPlainFlashWhenThereIsNoFlashLite() {
        assertEquals("gemini-3.10-flash", pick("gemini-3.8-flash", "gemini-3.10-flash", "gemini-4.0-pro"))
        assertEquals("gemini-3.8-flash", pick("gemini-3.5-flash-lite", "gemini-3.8-flash", exclude = "gemini-3.5-flash-lite"))
    }

    @Test fun nothingSuitableIsNull() {
        assertNull(pick())
        assertNull(pick("gemini-3.8-pro", "gemini-4.0-flash-preview", "gemini-flash-latest"))
    }

    @Test fun pickerListHidesUnsuitableModelsAndPutsStableNewestFirst() {
        val listed = ModelPicker.forPicker(
            models(
                "gemini-2.5-flash", "gemini-4.0-flash-preview", "gemini-3.8-flash", "gemini-3.10-flash",
                "gemini-3.8-flash-image", "gemini-3.8-flash-tts", "gemini-3.8-flash-live", "gemini-embedding-001",
                "gemini-3.8-flash-native-audio", "aqa", "gemini-flash-latest", "gemini-3.8-pro", "gemini-3.8-flash",
            ),
        )
        assertEquals(
            listOf(
                "gemini-3.10-flash", "gemini-3.8-flash", "gemini-3.8-pro", "gemini-2.5-flash",
                "gemini-4.0-flash-preview", "gemini-flash-latest",
            ),
            listed.map { it.id },
        )
        assertEquals("gemini-4.0-flash-preview (preview)", listed.first { it.id == "gemini-4.0-flash-preview" }.displayName)
        assertEquals("gemini-3.8-flash", listed.first { it.id == "gemini-3.8-flash" }.displayName)
    }
}
