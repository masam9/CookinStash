package com.sabri.recipes.data.remote

/** Pure rules for choosing and listing Gemini models (no network, easy to test). */
object ModelPicker {
    private val FLASH = Regex("""^gemini-(\d+)(?:\.(\d+))?-flash$""")
    private val FLASH_LITE = Regex("""^gemini-(\d+)(?:\.(\d+))?-flash-lite$""")
    private val VERSION = Regex("""^gemini-(\d+)(?:\.(\d+))?""")

    /** Models that can't read a recipe (image/voice/live/embedding/…): hidden from the picker. */
    private val UNSUITABLE = listOf("-image", "-tts", "-live", "audio", "embedding", "aqa")

    /**
     * The replacement for a retired model: the newest stable `gemini-X.Y-flash-lite` in [models]
     * (numeric compare, so 3.10 > 3.8), never [exclude]. Flash-Lite first because it's fast enough
     * for videos; a plain `gemini-X.Y-flash` is the last resort. The exact patterns skip -preview,
     * -exp, -image, -tts, -live, -latest and dated variants.
     */
    fun newestStableFlash(models: List<GeminiModels.Model>, exclude: String): GeminiModels.Model? =
        newest(models, exclude, FLASH_LITE) ?: newest(models, exclude, FLASH)

    private fun newest(models: List<GeminiModels.Model>, exclude: String, pattern: Regex): GeminiModels.Model? =
        models
            .filter { it.id != exclude }
            .mapNotNull { m -> pattern.matchEntire(m.id)?.let { m to version(it) } }
            .maxWithOrNull(compareBy<Pair<GeminiModels.Model, Pair<Int, Int>>>({ it.second.first }, { it.second.second }))
            ?.first

    private fun version(match: MatchResult): Pair<Int, Int> =
        (match.groupValues[1].toIntOrNull() ?: 0) to (match.groupValues[2].toIntOrNull() ?: 0)

    /**
     * The list for "Load all models for my key": unsuitable models hidden, stable models first
     * (newest version first), then preview/experimental ones marked "(preview)".
     */
    fun forPicker(models: List<GeminiModels.Model>): List<GeminiModels.Model> =
        models
            .distinctBy { it.id }
            .filter { m -> UNSUITABLE.none { it in m.id } }
            .map { m -> if (isPreview(m.id) && "(preview)" !in m.displayName.lowercase()) m.copy(displayName = "${m.displayName} (preview)") else m }
            .sortedWith(
                compareBy<GeminiModels.Model> { isPreview(it.id) || "latest" in it.id }
                    .thenByDescending { versionOf(it.id).first }
                    .thenByDescending { versionOf(it.id).second }
                    .thenBy { it.id },
            )

    private fun isPreview(id: String) = "preview" in id || "-exp" in id

    private fun versionOf(id: String): Pair<Int, Int> = VERSION.find(id)?.let(::version) ?: (0 to 0)
}
