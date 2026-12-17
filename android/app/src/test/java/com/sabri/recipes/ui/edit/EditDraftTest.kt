package com.sabri.recipes.ui.edit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditDraftTest {

    // A recipe as Edit loads it: 12.5 cups shows as "12½", 0.33 cup as "⅓", 0.03 tsp as "0.03".
    private val flour = IngredientDraft(
        key = 0, quantity = "12½", unit = "cups", name = "flour", filledQuantity = "12½", originalQuantity = 12.5,
    )
    private val sugar = IngredientDraft(
        key = 1, quantity = "⅓", unit = "cup", name = "sugar", note = "fine", section = "Dough",
        filledQuantity = "⅓", originalQuantity = 0.33,
    )
    private val salt = IngredientDraft(
        key = 2, quantity = "0.03", unit = "tsp", name = "salt", filledQuantity = "0.03", originalQuantity = 0.03,
    )
    private val loaded = EditDraft(
        title = "Bread",
        servings = "4",
        prep = "10",
        cook = "45",
        steps = "Mix\nBake",
        ingredients = listOf(flour, sugar, salt),
    )
    private val snapshot = loaded.savable()

    private fun changed(draft: EditDraft) = draftChanged(draft, snapshot)

    // As Edit opens a new recipe: an empty form with 3 blank rows.
    private val newForm = EditDraft(ingredients = List(3) { IngredientDraft(key = it.toLong()) })

    @Test fun loadedAndUntouchedHasNoChanges() = assertFalse(changed(loaded))

    @Test fun titleChangedIsAChange() = assertTrue(changed(loaded.copy(title = "Rye bread")))

    @Test fun spacesAroundTheTitleAreNoChange() = assertFalse(changed(loaded.copy(title = "  Bread ")))

    @Test fun emptyIngredientRowIsNoChange() {
        val draft = loaded.copy(ingredients = loaded.ingredients + IngredientDraft(key = 9))
        assertFalse(changed(draft))
        // A row with only an amount or a unit is still dropped by Save: no name, no ingredient.
        val noName = loaded.copy(ingredients = loaded.ingredients + IngredientDraft(key = 9, quantity = "2", unit = "g"))
        assertFalse(changed(noName))
    }

    @Test fun ingredientWithANameIsAChange() {
        val draft = loaded.copy(ingredients = loaded.ingredients + IngredientDraft(key = 9, name = "yeast"))
        assertTrue(changed(draft))
    }

    @Test fun swappingTwoIngredientsIsAChange() {
        val draft = loaded.copy(ingredients = listOf(sugar, flour, salt))
        assertTrue(changed(draft))
    }

    @Test fun changedAndChangedBackIsNoChange() {
        val edited = loaded.copy(title = "Rye bread", ingredients = listOf(flour.copy(quantity = "13"), sugar, salt))
        assertTrue(changed(edited))
        val back = edited.copy(title = "Bread", ingredients = listOf(flour, sugar, salt))
        assertFalse(changed(back))
        // Typing the amount back to the shown text also counts as back.
        assertFalse(changed(loaded.copy(ingredients = listOf(flour.copy(quantity = " 12½ "), sugar, salt))))
    }

    @Test fun untouchedAmountsAreNoChangeEvenWhenShownRounded() {
        // "⅓" would parse to 0.333…, but the stored 0.33 is what Save keeps.
        assertEquals(0.33, snapshot.ingredients[1].quantity!!, 0.0)
        assertEquals(12.5, snapshot.ingredients[0].quantity!!, 0.0)
        assertFalse(changed(loaded.copy(ingredients = loaded.ingredients.map { it.copy() })))
    }

    @Test fun changedAmountIsAChange() {
        assertTrue(changed(loaded.copy(ingredients = listOf(flour.copy(quantity = "2"), sugar, salt))))
    }

    @Test fun ingredientKeysDontCount() {
        val rekeyed = loaded.copy(ingredients = loaded.ingredients.mapIndexed { i, d -> d.copy(key = 100L + i) })
        assertFalse(changed(rekeyed))
    }

    @Test fun spacesAroundIngredientTextsAreNoChange() {
        val spaced = sugar.copy(name = " sugar ", unit = "cup ", note = " fine", section = "Dough ")
        assertFalse(changed(loaded.copy(ingredients = listOf(flour, spaced, salt))))
    }

    @Test fun newRecipeUntouchedHasNoChanges() {
        assertFalse(draftChanged(newForm, newForm.savable()))
        // Adding or removing blank rows changes nothing that would be saved.
        assertFalse(draftChanged(newForm.copy(ingredients = emptyList()), newForm.savable()))
    }

    @Test fun newRecipeWithAnyTitleIsAChange() {
        assertTrue(draftChanged(newForm.copy(title = "Soup"), newForm.savable()))
    }

    @Test fun extraEmptyStepLineIsNoChange() {
        assertFalse(changed(loaded.copy(steps = "Mix\n\nBake\n")))
        assertFalse(changed(loaded.copy(steps = "- Mix\n  Bake  ")))
    }

    @Test fun newStepIsAChange() = assertTrue(changed(loaded.copy(steps = "Mix\nBake\nCool")))

    @Test fun numbersChangedAreAChange() {
        assertTrue(changed(loaded.copy(servings = "6")))
        assertFalse(changed(loaded.copy(servings = "04")))
    }

    @Test fun noSnapshotYetHasNoChanges() = assertFalse(draftChanged(loaded.copy(title = "x"), null))

    @Test fun savableIsWhatSaveWrites() {
        val s = loaded.copy(
            title = " Bread ",
            ingredients = listOf(sugar.copy(section = " ", unit = "", note = "  ", name = " sugar"), IngredientDraft(key = 5)),
        ).savable()
        assertEquals("Bread", s.title)
        assertEquals(listOf("Mix", "Bake"), s.steps)
        assertEquals(1, s.ingredients.size)
        val ing = s.ingredients[0]
        assertNull(ing.section)
        assertNull(ing.unit)
        assertNull(ing.note)
        assertEquals("sugar", ing.name)
        assertEquals(0.33, ing.quantity!!, 0.0)
    }
}
