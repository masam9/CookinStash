package com.sabri.recipes.domain

/** The short info lines under a recipe's title. Parts the recipe doesn't have are left out. */
object RecipeSummary {
    /** Prep + cook time in minutes, or null when neither is known. */
    fun totalMinutes(prepMinutes: Int?, cookMinutes: Int?): Int? =
        if (prepMinutes == null && cookMinutes == null) null else (prepMinutes ?: 0) + (cookMinutes ?: 0)

    /** Big card: "25 min · 8 ingredients · TikTok". Compact grid: "25 min · TikTok". */
    fun cardLine(prepMinutes: Int?, cookMinutes: Int?, ingredientCount: Int, platform: String?, compact: Boolean): String =
        listOfNotNull(
            totalMinutes(prepMinutes, cookMinutes)?.let { "$it min" },
            if (compact || ingredientCount == 0) null
            else "$ingredientCount ${if (ingredientCount == 1) "ingredient" else "ingredients"}",
            UrlParser.platformLabel(platform),
        ).joinToString(" · ")

    /** Recipe screen, before the categories: "Prep 10 min · Cook 15 min · @chef". */
    fun detailLine(prepMinutes: Int?, cookMinutes: Int?, author: String?): String =
        listOfNotNull(
            prepMinutes?.let { "Prep $it min" },
            cookMinutes?.let { "Cook $it min" },
            author?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
}
