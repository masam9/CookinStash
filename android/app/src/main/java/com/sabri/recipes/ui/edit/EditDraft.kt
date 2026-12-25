package com.sabri.recipes.ui.edit

import com.sabri.recipes.domain.AmountInput
import com.sabri.recipes.domain.AmountRange
import com.sabri.recipes.domain.IngredientFormatter
import com.sabri.recipes.domain.QuantityDraft
import com.sabri.recipes.domain.QuantityParser

/** Why an amount can't be saved, and the hint that says so. */
enum class AmountMistake(val hint: String) {
    UNREADABLE("Use a number, like 1.5, 1/2 or 1-3. Words like \"pinch\" go in Unit."),
    DECIMAL_OR_THOUSAND("Is that a decimal or a thousand? Please write it another way, like 1 or 1000."),
}

const val SERVINGS_HINT = "Servings must be at least 1."

data class IngredientDraft(
    val key: Long,
    val quantity: String = "",
    val unit: String = "",
    val name: String = "",
    val note: String = "",
    val section: String = "",
    // What the amount and note fields were filled with, and what's stored. All null for a new
    // ingredient. Saving keeps what's stored while the fields still show those texts.
    val filledQuantity: String? = null,
    val originalQuantity: Double? = null,
    val filledNote: String? = null,
    val originalNote: String? = null,
    val originalUnit: String? = null,
    /** The amount can show its hint: I left the field, or tapped Save. Not while I'm typing "1-3". */
    val amountChecked: Boolean = false,
) {
    /** What's wrong with the amount I typed. An untouched one is never wrong, whatever is stored. */
    val mistake: AmountMistake?
        get() = if (QuantityDraft.untouched(quantity, filledQuantity)) null else when (QuantityParser.read(quantity)) {
            AmountInput.Unreadable -> AmountMistake.UNREADABLE
            AmountInput.DecimalOrThousand -> AmountMistake.DECIMAL_OR_THOUSAND
            else -> null
        }

    /** I typed a range or something the app can't read. Leaving asks first, also in a row without a name. */
    val typedMoreThanANumber: Boolean
        get() = mistake != null || !QuantityDraft.untouched(quantity, filledQuantity) && QuantityParser.read(quantity) is AmountInput.Range

    /** The hint to show now, if any. */
    val hint: String? get() = if (amountChecked) mistake?.hint else null

    /** I'm typing in the amount field. A hint goes as soon as it's right, and only comes back on leaving. */
    fun typed(text: String): IngredientDraft = copy(quantity = text).run { copy(amountChecked = hint != null) }

    /** I left the amount field, or tapped Save. */
    fun leftAmount(): IngredientDraft = copy(amountChecked = mistake != null)

    /**
     * The amount and the note as Save writes them. What I didn't touch stays exactly as it was; a range
     * goes back in front of the note, the way Gemini does it ([AmountRange]).
     */
    fun amountAndNote(): Pair<Double?, String?> {
        val amountUntouched = QuantityDraft.untouched(quantity, filledQuantity)
        val noteUntouched = QuantityDraft.untouched(note, filledNote)
        val range = AmountRange.find(originalQuantity, originalUnit, originalNote)
        // "100 to 150 g" only counts because of the "g". With another unit it has to be written anew.
        val stillRange = range == null || AmountRange.find(originalQuantity, unit, originalNote) != null
        if (amountUntouched && noteUntouched && stillRange) return originalQuantity to originalNote

        val typed = if (amountUntouched) null else QuantityParser.read(quantity) as? AmountInput.Range
        val amount = typed?.from ?: QuantityDraft.resolve(quantity, filledQuantity, originalQuantity)
        val inFront = if (amountUntouched) range?.text else typed?.text
        val rest = when {
            !noteUntouched -> note.trim().ifEmpty { null }
            range != null -> range.rest
            else -> originalNote
        }
        return amount to if (inFront == null) rest else listOfNotNull(inFront, rest?.trim()?.ifEmpty { null }).joinToString(", ")
    }

    companion object {
        /** A stored ingredient in the fields: "1–3" as the amount, and the note without the range. */
        fun of(key: Long, section: String?, quantity: Double?, unit: String?, name: String, note: String?): IngredientDraft {
            val range = AmountRange.find(quantity, unit, note)
            val amount = if (range == null) IngredientFormatter.formatQuantity(quantity, unit)
            else IngredientFormatter.formatRange(range.from, range.to, unit)
            val noteText = (if (range == null) note else range.rest).orEmpty()
            return IngredientDraft(
                key = key, quantity = amount, unit = unit.orEmpty(), name = name, note = noteText, section = section.orEmpty(),
                filledQuantity = amount, originalQuantity = quantity,
                filledNote = noteText, originalNote = note, originalUnit = unit,
            )
        }
    }
}

/** Everything I can type on the Edit screen, as plain text. */
data class EditDraft(
    val title: String = "",
    val servings: String = "",
    val prep: String = "",
    val cook: String = "",
    val steps: String = "",
    val ingredients: List<IngredientDraft> = emptyList(),
    /** What the servings field was filled with, so a stored 0 I didn't touch is no mistake. */
    val filledServings: String? = null,
) {
    val servingsMistake: Boolean get() = servings.toIntOrNull() == 0 && !QuantityDraft.untouched(servings, filledServings)

    /** The first thing on the screen that Save can't write. Rows without a name are dropped anyway. */
    fun firstMistake(): EditMistake? {
        if (servingsMistake) return EditMistake.Servings
        val row = ingredients.indexOfFirst { it.name.isNotBlank() && it.mistake != null }
        return if (row >= 0) EditMistake.Amount(row) else null
    }

    /** After tapping Save: every amount that stops it shows its hint. */
    fun withHints(): EditDraft = copy(ingredients = ingredients.map { if (it.name.isBlank()) it else it.leftAmount() })
}

/** Where Save has to stop. */
sealed interface EditMistake {
    data object Servings : EditMistake

    /** The ingredient at [row]. */
    data class Amount(val row: Int) : EditMistake
}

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
 * and notes kept exactly ([IngredientDraft.amountAndNote]), steps one per line without "-" and empty lines.
 * An amount I typed that can't be read is empty here, so Save looks at [EditDraft.firstMistake] first.
 */
fun EditDraft.savable(): SavableRecipe = SavableRecipe(
    title = title.trim(),
    servings = servings.toIntOrNull(),
    prepMinutes = prep.toIntOrNull(),
    cookMinutes = cook.toIntOrNull(),
    steps = steps.lines().map { it.trim().removePrefix("-").trim() }.filter { it.isNotEmpty() },
    ingredients = ingredients.filter { it.name.isNotBlank() }.map {
        val (amount, note) = it.amountAndNote()
        SavableIngredient(
            section = it.section.trim().ifEmpty { null },
            quantity = amount,
            unit = it.unit.trim().ifEmpty { null },
            name = it.name.trim(),
            note = note,
        )
    },
)

/**
 * Whether leaving now would lose something: what Save would write differs from what it would have
 * written right after loading ([loaded]), or I typed a range or an amount the app can't read. False until the
 * recipe has loaded.
 */
fun draftChanged(current: EditDraft, loaded: SavableRecipe?): Boolean =
    loaded != null && (current.savable() != loaded || current.ingredients.any { it.typedMoreThanANumber })
