package com.sabri.recipes.domain

/** The Gemini key and model as they're stored, from what was typed or pasted. */
object GeminiFields {
    /** A pasted key often brings spaces or a line break along. */
    fun cleanKey(typed: String): String = typed.filterNot { it.isWhitespace() }

    fun cleanModel(typed: String): String = typed.trim().removePrefix("models/")
}
