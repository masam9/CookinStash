package com.sabri.recipes.data.backup

import com.sabri.recipes.domain.CategoryName
import com.sabri.recipes.domain.CategoryNames
import com.sabri.recipes.domain.UrlParser

/** A recipe already in the library, as far as "do I have this one already" needs it. */
data class ExistingRecipe(val sourceUrl: String?, val title: String, val ingredientNames: List<String>)

/** What an import would add. */
data class ImportPlan(
    val newRecipes: List<ImportRecipe>,
    /** Already in the library, or twice in the file. */
    val skipped: Int,
    /** Categories to create, in the file's order. Only when there's a new recipe at all. */
    val newCategories: List<ImportCategory>,
) {
    val summary: BackupSummary
        get() = BackupSummary(
            newRecipes = newRecipes.size,
            newWithPictures = newRecipes.count { it.picture != null },
            skipped = skipped,
            newCategories = newCategories.map { it.name },
        )
}

object BackupPlan {
    /**
     * Which recipes of [content] are new. A recipe is already there when:
     * - it has a link, and a recipe has the same link after [UrlParser.cleanUrl] (tracking parameters
     *   and the #fragment don't count);
     * - it has no link, and a recipe has the same title (ignoring case and spaces at the ends) and the
     *   same ingredient names in the same order (the same way).
     * The same recipe twice in the file is added once. Categories are matched with
     * [CategoryNames.existingId]; the ones not there yet are new, in the file's order.
     */
    fun make(content: BackupContent, existing: List<ExistingRecipe>, categories: List<CategoryName>): ImportPlan {
        val have = HashSet<String>()
        for (e in existing) {
            e.sourceUrl?.takeIf { it.isNotBlank() }?.let { have += linkKey(it) }
            have += textKey(e.title, e.ingredientNames)
        }
        val new = mutableListOf<ImportRecipe>()
        var skipped = 0
        for (r in content.recipes) {
            val text = textKey(r.title, r.ingredients.map { it.name })
            val key = r.sourceUrl?.let(::linkKey) ?: text
            if (key in have) {
                skipped++
            } else {
                have += key
                have += text
                new += r
            }
        }
        val newCategories = if (new.isEmpty()) emptyList() else content.categories.filter { CategoryNames.existingId(it.name, categories) == null }
        return ImportPlan(new, skipped, newCategories)
    }

    private fun linkKey(url: String) = "link\u0000" + UrlParser.cleanUrl(url.trim())

    private fun textKey(title: String, ingredientNames: List<String>) =
        "text\u0000" + norm(title) + ingredientNames.joinToString("") { "\u0000" + norm(it) }

    /** Like CategoryNames: lowercase() without a locale, spaces at the ends don't count. */
    private fun norm(s: String) = s.trim().lowercase()
}
