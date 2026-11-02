package com.sabri.recipes.domain

/** Parses what people type in the quantity box: "2", "1.5", "1,5", "1/2", "1 1/2", "½", "1½". */
object QuantityParser {
    private val UNICODE = mapOf(
        '¼' to 0.25, '½' to 0.5, '¾' to 0.75, '⅓' to 1.0 / 3, '⅔' to 2.0 / 3, '⅛' to 0.125,
    )

    fun parse(input: String): Double? {
        var s = input.trim().replace(',', '.')
        if (s.isEmpty()) return null
        var total = 0.0
        UNICODE.forEach { (ch, v) ->
            if (ch in s) { total += v; s = s.replace(ch.toString(), " ") }
        }
        for (part in s.split(' ').filter { it.isNotBlank() }) {
            total += if ('/' in part) {
                val (a, b) = part.split('/', limit = 2)
                val d = b.toDoubleOrNull() ?: return null
                if (d == 0.0) return null
                (a.toDoubleOrNull() ?: return null) / d
            } else {
                part.toDoubleOrNull() ?: return null
            }
        }
        return total
    }
}
