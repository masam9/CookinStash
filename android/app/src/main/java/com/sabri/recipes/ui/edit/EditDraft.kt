package com.sabri.recipes.ui.edit

import com.sabri.recipes.domain.QuantityDraft

data class IngredientDraft(
    val key: Long,
    val quantity: String = "",
    val unit: String = "",
    val name: String = "",
    val note: String = "",
    val section: String = "",
    // What the amount field was filled with, and the stored number behind it. Both null for a new
    // ingredient. Saving keeps the stored number while the field still shows that text.
    val filledQuantity: String? = null,
    val originalQuantity: Double? = null,
)

/** Everything I can type on the Edit screen, as plain text. */
data class EditDraft(
    val title: String = "",
    val servings: String = "",
    val prep: String = "",
    val cook: String = "",
    val steps: String = "",
    val ingredients: List<IngredientDraft> = emptyList(),
)

/** One ingredient as Save writes it. No list key: that's only for the list's animations. */
data class SavableIngredient(
    val section: String?,
    val quantity: Double?,
    val unit: String?,
    val name: String,
    val note: String?,
)

/** A recipe as Save writes it. The ingredients are in the order they're saved. */
data class SavableRecipe(
    val title: String,
    val servings: Int?,
    val prepMinutes: Int?,
    val cookMinutes: Int?,
    val steps: List<String>,
    val ingredients: List<SavableIngredient>,
)

/**
 * What Save would write for this draft. Save uses this too, so "changed" and "saved" can't drift
 * apart: texts trimmed, empty texts as null, ingredients without a name dropped, untouched amounts
 * kept exactly ([QuantityDraft.resolve]), steps one per line without "-" and empty lines.
 */
fun EditDraft.savable(): SavableRecipe = SavableRecipe(
    title = title.trim(),
    servings = servings.toIntOrNull(),
    prepMinutes = prep.toIntOrNull(),
    cookMinutes = cook.toIntOrNull(),
    steps = steps.lines().map { it.trim().removePrefix("-").trim() }.filter { it.isNotEmpty() },
    ingredients = ingredients.filter { it.name.isNotBlank() }.map {
        SavableIngredient(
            section = it.section.trim().ifEmpty { null },
            quantity = QuantityDraft.resolve(it.quantity, it.filledQuantity, it.originalQuantity),
            unit = it.unit.trim().ifEmpty { null },
            name = it.name.trim(),
            note = it.note.trim().ifEmpty { null },
        )
    },
)

/**
 * Whether leaving now would lose something: what Save would write differs from what it would have
 * written right after loading ([loaded]). False until the recipe has loaded.
 */
fun draftChanged(current: EditDraft, loaded: SavableRecipe?): Boolean =
    loaded != null && current.savable() != loaded
