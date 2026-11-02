package com.sabri.recipes.domain

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/** Scales and pretty-prints ingredient quantities. Pure Kotlin so it is unit-testable. */
object IngredientFormatter {

    fun scale(quantity: Double?, fromServings: Int?, toServings: Int?): Double? {
        if (quantity == null) return null
        if (fromServings == null || toServings == null || fromServings <= 0) return quantity
        return quantity * toServings / fromServings
    }

    private val FRACTIONS = listOf(
        0.125 to "⅛", 0.25 to "¼", 1.0 / 3 to "⅓", 0.5 to "½", 2.0 / 3 to "⅔", 0.75 to "¾",
    )

    // Units where fractions read badly ("½ g"); round to whole numbers instead.
    private val METRIC = setOf("g", "gram", "grams", "kg", "ml", "l", "mg", "cl", "dl")

    fun formatQuantity(q: Double?, unit: String? = null): String {
        if (q == null) return ""
        if (q <= 0) return "0"
        val metric = unit?.lowercase()?.trim() in METRIC
        if (metric || q >= 10) {
            val r = if (q >= 10) q.roundToInt().toDouble() else (q * 10).roundToInt() / 10.0
            return if (r == floor(r)) r.toLong().toString() else r.toString()
        }
        val whole = floor(q).toLong()
        val frac = q - whole
        if (frac < 0.06) return whole.toString()
        if (frac > 0.94) return (whole + 1).toString()
        val match = FRACTIONS.minByOrNull { abs(it.first - frac) }!!
        return if (abs(match.first - frac) < 0.06) {
            if (whole > 0) "$whole${match.second}" else match.second
        } else {
            val r = (q * 100).roundToInt() / 100.0
            r.toString().trimEnd('0').trimEnd('.')
        }
    }

    /** "200 g spaghetti, minced" style line used for copy/share. */
    fun line(quantity: Double?, unit: String?, name: String, note: String?): String = buildString {
        val q = formatQuantity(quantity, unit)
        if (q.isNotEmpty()) append(q).append(' ')
        if (!unit.isNullOrBlank()) append(unit).append(' ')
        append(name)
        if (!note.isNullOrBlank()) append(", ").append(note)
    }.trim()
}
