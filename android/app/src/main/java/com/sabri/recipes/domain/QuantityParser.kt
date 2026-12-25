package com.sabri.recipes.domain

/** What's in an amount field in Edit. */
sealed interface AmountInput {
    data object Empty : AmountInput
    data class Number(val value: Double) : AmountInput

    /** [text] is how it goes into the note: "1-3". */
    data class Range(val from: Double, val to: Double, val text: String) : AmountInput

    /** "1,000" or "1.250": could be a decimal or a thousand. */
    data object DecimalOrThousand : AmountInput
    data object Unreadable : AmountInput
}

/**
 * Parses what people type in the quantity box: "2", "1.5", "1,5", "1/2", "1 1/2", "½", "1½", and
 * ranges like "1-3" ([read]). Only digits, one decimal comma or dot, fractions and the signs like ½ get
 * through. Kotlin's own toDouble would also take "1e5", "NaN" and "1f".
 */
object QuantityParser {
    private val SIGNS = mapOf(
        '¼' to 0.25, '½' to 0.5, '¾' to 0.75, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3, '⅛' to 0.125,
    )

    // [0-9], not \d: on Android that also means the digits of other scripts.
    private const val SPACE = "[\\s\\u00A0]"
    private const val DECIMAL = "(?:[0-9]+(?:[.,][0-9]+)?|[.,][0-9]+)"

    // Whole number and fraction, fraction, whole number and sign, sign, number. The longest comes first.
    private val NUMBER = Regex(
        "(?:($DECIMAL)$SPACE+)?($DECIMAL)/($DECIMAL)|($DECIMAL)?$SPACE*([¼½¾⅓⅔⅛])|($DECIMAL)",
    )
    private val BETWEEN = Regex("$SPACE*(?:[-–—−]|to|bis)$SPACE*", RegexOption.IGNORE_CASE)
    private val THOUSAND = Regex("([0-9]{1,3})[.,][0-9]{3}")

    /** "2." and "2," while typing a decimal are 2. */
    private val OPEN_END = Regex("(?<![0-9.,/])([0-9]+)[.,]$")

    /** One number at the start of a text. [value] is null for "1/0" or something endless. */
    internal class Scanned(val text: String, val value: Double?, val decimalOrThousand: Boolean, val end: Int)

    /** Two numbers with "-", "to" or "bis" between them. */
    internal class ScannedRange(val from: Scanned, val to: Scanned) {
        val text get() = "${from.text}-${to.text}"
    }

    /** The whole number at [start], never just a part of it: "2,500" isn't 2 with something behind it. */
    internal fun number(s: String, start: Int): Scanned? {
        val m = NUMBER.matchAt(s, start) ?: return null
        val end = m.range.last + 1
        // Reading a number stops at its end. "1.2.3" and "1/2/3" aren't numbers.
        if (end < s.length && (s[end].isDigit() || s[end] in "/¼½¾⅓⅔⅛" || s[end] in ".," && s.getOrNull(end + 1)?.isDigit() == true)) return null
        val parts = m.groupValues.map { it.replace(',', '.').ifEmpty { null } }
        val whole = (parts[1] ?: parts[4] ?: parts[6])?.toDouble() ?: 0.0
        val fraction = when {
            parts[2] != null -> parts[2]!!.toDouble() / parts[3]!!.toDouble()
            parts[5] != null -> SIGNS.getValue(parts[5]!!.single())
            else -> 0.0
        }
        val unclear = m.groupValues.drop(1).any { part ->
            // "0,125" is clear: nobody writes a thousand like that.
            THOUSAND.matchEntire(part)?.let { it.groupValues[1].any { digit -> digit != '0' } } == true
        }
        return Scanned(m.value, (whole + fraction).takeIf { it.isFinite() }, unclear, end)
    }

    internal fun range(s: String, start: Int): ScannedRange? {
        val from = number(s, start) ?: return null
        val between = BETWEEN.matchAt(s, from.end) ?: return null
        return ScannedRange(from, number(s, between.range.last + 1) ?: return null)
    }

    fun read(input: String): AmountInput {
        val s = input.trim().replace(OPEN_END, "$1")
        if (s.isEmpty()) return AmountInput.Empty
        number(s, 0)?.takeIf { it.end == s.length }?.let { n ->
            if (n.decimalOrThousand) return AmountInput.DecimalOrThousand
            return if (n.value == null) AmountInput.Unreadable else AmountInput.Number(n.value)
        }
        val range = range(s, 0)?.takeIf { it.to.end == s.length } ?: return AmountInput.Unreadable
        if (range.from.decimalOrThousand || range.to.decimalOrThousand) return AmountInput.DecimalOrThousand
        val from = range.from.value ?: return AmountInput.Unreadable
        val to = range.to.value ?: return AmountInput.Unreadable
        return if (to > from) AmountInput.Range(from, to, range.text) else AmountInput.Unreadable
    }

    /** One number, or null for everything else. */
    fun parse(input: String): Double? = (read(input) as? AmountInput.Number)?.value
}
