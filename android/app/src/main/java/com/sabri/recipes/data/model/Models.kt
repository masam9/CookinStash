package com.sabri.recipes.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException

/** The app's JSON settings (Gemini requests/answers). */
val AppJson = Json { ignoreUnknownKeys = true; explicitNulls = false }

@Serializable
data class SourceDto(
    val platform: String,
    val url: String,
    val author: String? = null,
    val thumbnail: String? = null,
)

@Serializable
data class IngredientDto(
    val section: String? = null,
    val quantity: Double? = null,
    val unit: String? = null,
    val name: String,
    val note: String? = null,
)

/** A finished extraction, ready to be saved by RecipeRepository. */
@Serializable
data class RecipeDto(
    val source: SourceDto? = null,
    val title: String,
    val servings: Int? = null,
    @SerialName("prep_minutes") val prepMinutes: Int? = null,
    @SerialName("cook_minutes") val cookMinutes: Int? = null,
    val ingredients: List<IngredientDto> = emptyList(),
    val steps: List<String> = emptyList(),
    val confidence: String = "medium",
    val warnings: List<String> = emptyList(),
)

/**
 * Error shown to the user, with a machine [code] (same codes the old backend used, plus newer ones):
 * fetch_failed, no_recipe, no_recipe_in_text, text_too_long, no_api_key, key_unreadable, bad_api_key,
 * bad_model, location_unsupported, busy, llm_error, network, unknown.
 *
 * [message] is the short text for the user. [detail] is optional technical info for the "Details"
 * section, e.g. `HTTP 404 · NOT_FOUND · <Google's message>`.
 */
class ExtractException(
    val code: String,
    override val message: String,
    val detail: String? = null,
) : Exception(message) {
    companion object {
        /** Turns any failure into a readable [ExtractException]. Cancellation is passed through. */
        fun from(t: Throwable): ExtractException = when (t) {
            is CancellationException -> throw t
            is ExtractException -> t
            is IOException -> ExtractException("network", "No connection. Check your internet connection.")
            else -> ExtractException("unknown", t.message ?: "Something went wrong.")
        }
    }
}
