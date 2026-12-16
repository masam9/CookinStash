package com.sabri.recipes.domain

/**
 * Turns an amount field in Edit back into the number to store.
 *
 * The field is filled with rounded display text (12.5 shows as "13"), so parsing it would store
 * the rounded number. If the field still holds the text it was filled with ([filledText]), I didn't
 * touch it, so the stored number ([original]) comes back exactly. Otherwise the text is parsed as
 * before. A new ingredient has no [filledText] and is always parsed.
 */
object QuantityDraft {
    fun resolve(text: String, filledText: String?, original: Double?): Double? =
        if (filledText != null && text.trim() == filledText.trim()) original
        else QuantityParser.parse(text)
}
