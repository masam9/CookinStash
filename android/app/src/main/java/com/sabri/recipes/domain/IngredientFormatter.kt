package com.sabri.recipes.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToLong

/** Scales and pretty-prints ingredient quantities. Pure Kotlin so it is unit-testable. */
object IngredientFormatter {

    /**
     * The amount for [toServings]. Scaling starts from the amount as it's shown, not as stored:
     * Gemini sends ⅓ as 0.33, which shows as "⅓", so doubling gives ⅔ and tripling gives 1, not
     * 0.66 and 0.99. Metric amounts and amounts that aren't near a whole or a fraction scale as
     * stored. This is only for display; the stored number never changes.
     */
    fun scale(quantity: Double?, fromServings: Int?, toServings: Int?, unit: String? = null): Double? {
        if (quantity == null) return null
        if (fromServings == null || toServings == null || fromServings <= 0) return quantity
        if (fromServings == toServings) return quantity
        return asShown(quantity, unit) * toServings / fromServings
    }

    private fun asShown(q: Double, unit: String?): Double {
        if (q.isNaN() || q.isInfinite() || q <= 0 || isMetric(unit)) return q
        nearWhole(q)?.let { return it.toDouble() }
        nearFraction(q)?.let { return it.whole + it.value }
        return q
    }

    private val FRACTIONS = listOf(
        0.125 to "⅛", 0.25 to "¼", 1.0 / 3 to "⅓", 0.5 to "½", 2.0 / 3 to "⅔", 0.75 to "¾",
    )

    // A fraction is shown only when the part after the whole number is within 1.5% of it, measured
    // against the fraction itself. So 0.33 shows "⅓" (1% off), but 0.3 stays "0.3" (10% off) and
    // 12.3 stays "12.3". Gemini sends ⅓ as 0.33, so this has to forgive at least 1%. Not metric, a
    // whole number counts as a fraction of size 1 (see nearWhole).
    internal const val FRACTION_TOLERANCE = 0.015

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

    internal fun normalizeUnit(unit: String): String = unit.trim().lowercase().removeSuffix(".")

    private fun isMetric(unit: String?): Boolean = unit != null && normalizeUnit(unit) in METRIC

    fun formatQuantity(q: Double?, unit: String? = null): String {
        if (q == null) return ""
        if (q.isNaN() || q.isInfinite()) return ""
        if (q <= 0) return "0"
        val metric = isMetric(unit)
        if (metric) {
            metricWhole(q)?.let { return it.toString() }
        } else {
            nearWhole(q)?.let { return it.toString() }
            nearFraction(q)?.let { return if (it.whole > 0) "${it.whole}${it.glyph}" else it.glyph }
        }
        if (q < 1) {
            return plain(BigDecimal.valueOf(q).round(MathContext(TINY_DIGITS, RoundingMode.HALF_UP)))
        }
        if (metric) return plain(BigDecimal.valueOf(q).setScale(1, RoundingMode.HALF_UP))
        return plain(BigDecimal.valueOf(q).setScale(2, RoundingMode.HALF_UP))
    }

    /** Metric: the whole number within [METRIC_WHOLE_TOLERANCE] of [q], if any (never 0). q is > 0. */
    private fun metricWhole(q: Double): Long? {
        val rounded = q.roundToLong()
        return rounded.takeIf { it > 0 && abs(it - q) / q <= METRIC_WHOLE_TOLERANCE }
    }

    /**
     * Not metric: the whole number [q] is close to, if any (never 0). The whole number counts like
     * one more fraction, of size 1: the part after it must be within [FRACTION_TOLERANCE] of 0 or 1.
     * So 0.99 and 2.01 show "1" and "2", but 1.98 and 100.3 stay as they are, like 12.3.
     */
    private fun nearWhole(q: Double): Long? {
        val whole = floor(q).toLong()
        val frac = q - whole
        val near = when {
            frac <= FRACTION_TOLERANCE -> whole
            1 - frac <= FRACTION_TOLERANCE -> whole + 1
            else -> return null
        }
        return near.takeIf { it > 0 }
    }

    private class Near(val whole: Long, val value: Double, val glyph: String)

    /** The whole part and the fraction [q] is within [FRACTION_TOLERANCE] of, if any. q is > 0. */
    private fun nearFraction(q: Double): Near? {
        val whole = floor(q).toLong()
        val frac = q - whole
        val (value, glyph) = FRACTIONS.minBy { abs(it.first - frac) }
        return if (abs(frac - value) / value <= FRACTION_TOLERANCE) Near(whole, value, glyph) else null
    }

    // "12.50" -> "12.5", "3.00" -> "3". BigDecimal never uses the phone's decimal comma.
    private fun plain(d: BigDecimal): String = d.stripTrailingZeros().toPlainString()

    /** "1–3". One number when both look the same. Also what Edit fills the amount field with. */
    fun formatRange(from: Double, to: Double, unit: String? = null): String = joinRange(from, to, unit, "–")

    private fun joinRange(from: Double, to: Double, unit: String?, between: String): String {
        val low = formatQuantity(from, unit)
        val high = formatQuantity(to, unit)
        return if (low == high) low else "$low$between$high"
    }

    /** An ingredient as it's shown: amount and unit, the same for TalkBack, and what's left of the note. */
    class Shown(val amount: String, val spoken: String, val note: String?)

    /**
     * The stored [quantity], [unit] and [note] for [toServings]. A range in the note ([AmountRange])
     * becomes part of the amount, and the servings change both of its numbers.
     */
    fun shown(quantity: Double?, unit: String?, note: String?, fromServings: Int? = null, toServings: Int? = null): Shown {
        fun scaled(q: Double?) = scale(q, fromServings, toServings, unit)
        fun withUnit(amount: String) = listOf(amount, unit.orEmpty()).filter { it.isNotBlank() }.joinToString(" ")
        val range = AmountRange.find(quantity, unit, note)
        val from = scaled(range?.from)
        val to = scaled(range?.to)
        if (range == null || from == null || to == null) {
            val amount = withUnit(formatQuantity(scaled(quantity), unit))
            return Shown(amount, amount, note?.takeIf { it.isNotBlank() })
        }
        // "1–3" is often read out as "1 3".
        return Shown(withUnit(joinRange(from, to, unit, "–")), withUnit(joinRange(from, to, unit, " to ")), range.rest)
    }

    /** "200 g spaghetti, minced" style line used for copy/share, from what's stored, for [toServings]. */
    fun line(
        quantity: Double?, unit: String?, name: String, note: String?, fromServings: Int? = null, toServings: Int? = null,
    ): String {
        val shown = shown(quantity, unit, note, fromServings, toServings)
        return buildString {
            if (shown.amount.isNotEmpty()) append(shown.amount).append(' ')
            append(name)
            if (shown.note != null) append(", ").append(shown.note)
        }.trim()
    }
}
