package com.sabri.recipes.domain

import kotlin.math.abs

/**
 * An amount like "1–3 cloves". It's stored the way Gemini writes it: the lower number is the
 * ingredient's amount, and the note starts with the range ("1-3, minced"). So recipes from before I had
 * ranges get them too, and the database and the backups stay the same.
 */
class AmountRange private constructor(
    /** The stored amount. */
    val from: Double,
    val to: Double,
    /** The range as it's written in the note, always with "-": "1-3". */
    val text: String,
    /** The note without the range, or null if nothing is left. */
    val rest: String?,
) {
    companion object {
        /**
         * The range [note] starts with, or null. When in doubt it's a normal note: the lower number has
         * to be [quantity], the upper one bigger, and after it comes the end, a comma, a semicolon or
         * the ingredient's own [unit]. So "2-3 mm thick" for 2 carrots stays a note.
         */
        fun find(quantity: Double?, unit: String?, note: String?): AmountRange? {
            if (quantity == null || note == null) return null
            val s = note.trim()
            val range = QuantityParser.range(s, 0) ?: return null
            if (range.from.decimalOrThousand || range.to.decimalOrThousand) return null
            val low = range.from.value ?: return null
            val high = range.to.value ?: return null
            // Not "difference > allowed", so NaN isn't a match.
            if (!(abs(low - quantity) <= low * IngredientFormatter.FRACTION_TOLERANCE)) return null
            if (high <= low || high <= quantity) return null
            val end = endOfRange(s, range.to.end, unit) ?: return null
            val rest = s.substring(end).trimStart { it.isWhitespace() || it in SEPARATORS }
            return AmountRange(quantity, high, range.text, rest.ifEmpty { null })
        }

        private const val SEPARATORS = ",;"

        /** Where the rest of the note starts, or null if what comes after the numbers isn't allowed. */
        private fun endOfRange(s: String, numbersEnd: Int, unit: String?): Int? {
            fun ends(at: Int) = at == s.length || s[at] in SEPARATORS
            var i = numbersEnd
            while (i < s.length && s[i].isWhitespace()) i++
            if (ends(i)) return i
            val own = unit?.let(IngredientFormatter::normalizeUnit).orEmpty()
            if (own.isEmpty() || !s.startsWith(own, i, ignoreCase = true)) return null
            i += own.length
            if (i < s.length && s[i] == '.') i++
            return i.takeIf { ends(it) || s[it].isWhitespace() }
        }
    }
}
