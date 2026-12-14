package com.sabri.recipes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class CategoryNamesTest {
    private val lunch = CategoryName(1, "Lunch")
    private val dinner = CategoryName(2, "Dinner")
    private val all = listOf(lunch, dinner)

    // New category: nothing is being edited.

    @Test fun exactMatchIsTaken() {
        assertTrue(CategoryNames.isTaken("Dinner", all))
    }

    @Test fun otherCaseIsTaken() {
        assertTrue(CategoryNames.isTaken("dinner", all))
        assertTrue(CategoryNames.isTaken("DINNER", all))
    }

    @Test fun spacesAtTheEndsAreIgnored() {
        assertTrue(CategoryNames.isTaken(" Dinner ", all))
        assertTrue(CategoryNames.isTaken("\tdinner\n", all))
    }

    @Test fun blankIsNotTaken() {
        assertFalse(CategoryNames.isTaken("", all))
        assertFalse(CategoryNames.isTaken("   ", all))
        assertFalse(CategoryNames.isTaken("", all + CategoryName(3, "")))
    }

    @Test fun freeNameIsAllowed() {
        assertFalse(CategoryNames.isTaken("Soup", all))
        assertFalse(CategoryNames.isTaken("Dinners", all))
        assertFalse(CategoryNames.isTaken("Din ner", all))
        assertFalse(CategoryNames.isTaken("Soup", emptyList()))
    }

    // Rename: the category being edited is in the list too.

    @Test fun renamingToAnotherCategorysNameIsTaken() {
        assertTrue(CategoryNames.isTaken("Dinner", all, editing = lunch))
        assertTrue(CategoryNames.isTaken(" dinner ", all, editing = lunch))
    }

    @Test fun renamingToItsOwnNameInAnotherCaseIsAllowed() {
        val old = CategoryName(2, "dinner")
        assertFalse(CategoryNames.isTaken("Dinner", listOf(lunch, old), editing = old))
        assertFalse(CategoryNames.isTaken(" DINNER ", listOf(lunch, old), editing = old))
    }

    @Test fun unchangedNameIsAllowedNextToANearDuplicate() {
        // An old "dinner" from before the check, next to "Dinner": its emoji can still be changed.
        val old = CategoryName(3, "dinner")
        assertFalse(CategoryNames.isTaken("dinner", all + old, editing = old))
        assertFalse(CategoryNames.isTaken("Dinner", all + old, editing = dinner))
    }

    @Test fun renamingANearDuplicateToTheOthersExactNameIsTaken() {
        // "dinner" → "Dinner" while another category is literally "Dinner" (it would hit the unique index).
        val old = CategoryName(3, "dinner")
        assertTrue(CategoryNames.isTaken("Dinner", all + old, editing = old))
    }

    @Test fun keepingItsOwnNameWithSpacesAroundItIsAllowed() {
        // " Lunch " is saved as "Lunch", its own unchanged name.
        assertFalse(CategoryNames.isTaken(" Lunch ", all, editing = lunch))
    }

    @Test fun caseIsComparedTheSameWhateverThePhoneLanguage() {
        // In Turkish, "I".lowercase(locale) is a dotless ı; the check must not depend on that.
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"))
            assertTrue(CategoryNames.isTaken("DINNER", all))
            assertEquals(dinner.id, CategoryNames.existingId("DINNER", all))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test fun renamingToAFreeNameIsAllowed() {
        assertFalse(CategoryNames.isTaken("Brunch", all, editing = lunch))
    }

    // "Add" in the picker on a recipe.

    @Test fun existingIdFindsTheCategoryWithThatName() {
        assertEquals(2L, CategoryNames.existingId("Dinner", all))
        assertEquals(2L, CategoryNames.existingId(" dinner ", all))
        assertEquals(1L, CategoryNames.existingId("LUNCH", all))
    }

    @Test fun existingIdPrefersTheExactNameAmongNearDuplicates() {
        val old = CategoryName(3, "dinner")
        assertEquals(3L, CategoryNames.existingId("dinner", listOf(lunch, dinner, old)))
        assertEquals(2L, CategoryNames.existingId("Dinner", listOf(lunch, old, dinner)))
        assertEquals(3L, CategoryNames.existingId("DINNER", listOf(lunch, old, dinner)))
    }

    @Test fun existingIdIsNullForAFreeOrBlankName() {
        assertNull(CategoryNames.existingId("Soup", all))
        assertNull(CategoryNames.existingId("", all))
        assertNull(CategoryNames.existingId("  ", all + CategoryName(3, "")))
    }
}
