package com.sabri.recipes.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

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

    // A fraction is shown only when the part after the whole number is within 1.5% of it, measured
    // against the fraction itself. So 0.33 shows "⅓" (1% off), but 0.3 stays "0.3" (10% off) and
    // 12.3 stays "12.3". Gemini sends ⅓ as 0.33, so this has to forgive at least 1%.
    private const val FRACTION_TOLERANCE = 0.015

    // Metric amounts show a whole number only when that is within 1% of the real value
    // (9.95 g -> "10", 10.5 g -> "10.5").
    private const val METRIC_WHOLE_TOLERANCE = 0.01

    // Below 1, I show 2 significant digits, so a small amount never turns into "0".
    private const val TINY_DIGITS = 2

    // Units where fractions read badly ("½ g"); they get decimals instead. Compared after
    // normalizeUnit, so "Gramm", " ML " and "g." count too. EL, TL, tbsp, tsp, cup are not metric.
    private val METRIC = setOf(
        "g", "gram", "grams", "gramm",
        "kg", "kilogram", "kilograms", "kilogramm", "kilo", "kilos",
        "mg", "milligram", "milligrams", "milligramm",
        "ml", "milliliter", "milliliters", "millilitre", "millilitres",
        "cl", "centiliter", "centiliters", "centilitre", "centilitres",
        "dl", "deciliter", "deciliters", "decilitre", "decilitres",
        "l", "liter", "liters", "litre", "litres",
    )

    private fun normalizeUnit(unit: String): String = unit.trim().lowercase().removeSuffix(".")

    private fun isMetric(unit: String?): Boolean = unit != null && normalizeUnit(unit) in METRIC

    fun formatQuantity(q: Double?, unit: String? = null): String {
        if (q == null) return ""
        if (q.isNaN() || q.isInfinite()) return ""
        if (q <= 0) return "0"
        val metric = isMetric(unit)
        if (!metric) {
            val whole = floor(q).toLong()
            val frac = q - whole
            val (value, glyph) = FRACTIONS.minBy { abs(it.first - frac) }
            if (abs(frac - value) / value <= FRACTION_TOLERANCE) {
                return if (whole > 0) "$whole$glyph" else glyph
            }
        }
        if (q < 1) {
            return plain(BigDecimal.valueOf(q).round(MathContext(TINY_DIGITS, RoundingMode.HALF_UP)))
        }
        if (metric) {
            val rounded = q.roundToLong()
            if (abs(rounded - q) / q <= METRIC_WHOLE_TOLERANCE) return rounded.toString()
            return plain(BigDecimal.valueOf(q).setScale(1, RoundingMode.HALF_UP))
        }
        return plain(BigDecimal.valueOf(q).setScale(2, RoundingMode.HALF_UP))
    }

    // "12.50" -> "12.5", "3.00" -> "3". BigDecimal never uses the phone's decimal comma.
    private fun plain(d: BigDecimal): String = d.stripTrailingZeros().toPlainString()

    /** "200 g spaghetti, minced" style line used for copy/share. */
    fun line(quantity: Double?, unit: String?, name: String, note: String?): String = buildString {
        val q = formatQuantity(quantity, unit)
        if (q.isNotEmpty()) append(q).append(' ')
        if (!unit.isNullOrBlank()) append(unit).append(' ')
        append(name)
        if (!note.isNullOrBlank()) append(", ").append(note)
    }.trim()
}
