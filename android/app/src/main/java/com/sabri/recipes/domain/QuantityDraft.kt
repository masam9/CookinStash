package com.sabri.recipes.domain

/**
 * Turns an amount field in Edit back into the number to store.
 *
 * The field is filled with rounded display text (0.33 shows as "⅓", 1.456 as "1.46"), so parsing
 * it would store the rounded number. If the field still holds the text it was filled with ([filledText]), I didn't
 * touch it, so the stored number ([original]) comes back exactly. Otherwise the text is parsed as
 * before. A new ingredient has no [filledText] and is always parsed.
 */
object QuantityDraft {
    fun resolve(text: String, filledText: String?, original: Double?): Double? =
        if (untouched(text, filledText)) original else QuantityParser.parse(text)

    /** The field still (or again) holds what it was filled with. */
    fun untouched(text: String, filledText: String?): Boolean =
        filledText != null && text.trim() == filledText.trim()
}
