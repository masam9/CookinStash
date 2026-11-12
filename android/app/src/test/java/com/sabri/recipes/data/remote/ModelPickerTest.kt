package com.sabri.recipes.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelPickerTest {
    private fun models(vararg ids: String) = ids.map { GeminiModels.Model(it, it) }

    private fun pick(vararg ids: String, exclude: String = "gemini-2.5-flash") =
        ModelPicker.newestStableFlash(models(*ids), exclude)?.id

    @Test fun picksTheHighestVersionNumerically() {
        assertEquals("gemini-3.10-flash", pick("gemini-3.8-flash", "gemini-3.10-flash", "gemini-3.9-flash", "gemini-2.5-flash"))
        assertEquals("gemini-4-flash", pick("gemini-3.10-flash", "gemini-4-flash"))
        assertEquals("gemini-4.1-flash", pick("gemini-4-flash", "gemini-4.1-flash"))
    }

    @Test fun skipsEverythingThatIsNotAPlainStableFlash() {
        assertEquals(
            "gemini-3.8-flash",
            pick(
                "gemini-3.8-flash", "gemini-9.0-flash-lite", "gemini-9.0-flash-preview", "gemini-9.0-flash-preview-09-2026",
                "gemini-9.0-flash-exp", "gemini-9.0-flash-image", "gemini-9.0-flash-tts", "gemini-9.0-flash-live",
                "gemini-flash-latest", "gemini-9.0-flash-001", "gemini-9.0-pro", "gemini-9.0-flash-latest",
            ),
        )
    }

    @Test fun neverReturnsTheFailedModel() {
        assertEquals("gemini-3.6-flash", pick("gemini-3.8-flash", "gemini-3.6-flash", exclude = "gemini-3.8-flash"))
        assertNull(pick("gemini-3.8-flash", exclude = "gemini-3.8-flash"))
    }

    @Test fun fallsBackToFlashLiteWhenThereIsNoFlash() {
        assertEquals("gemini-3.10-flash-lite", pick("gemini-3.5-flash-lite", "gemini-3.10-flash-lite", "gemini-4.0-pro"))
        // A Flash always wins over a newer Flash-Lite.
        assertEquals("gemini-3.8-flash", pick("gemini-3.8-flash", "gemini-4.0-flash-lite"))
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
