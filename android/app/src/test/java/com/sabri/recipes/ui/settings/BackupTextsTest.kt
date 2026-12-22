package com.sabri.recipes.ui.settings

import com.sabri.recipes.data.backup.BackupFlow
import com.sabri.recipes.data.backup.BackupProblem
import com.sabri.recipes.data.backup.BackupState
import com.sabri.recipes.data.backup.BackupSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTextsTest {

    // ── The section ──────────────────────────────────────────────────────────

    @Test
    fun sectionTextsAreExactlyAsWritten() {
        assertEquals("Backup", BackupTexts.Heading)
        assertEquals(
            "Saves your recipes, categories and pictures in one file, for example before you switch phones. " +
                "Your Gemini key is never in it.",
            BackupTexts.Intro,
        )
        assertEquals("Export recipes", BackupTexts.Export)
        assertEquals("Import recipes", BackupTexts.Import)
        assertEquals("Nothing to back up yet.", BackupTexts.NothingToBackUp)
        assertEquals("Import a backup", BackupTexts.ImportBackup)
    }

    // ── Export ───────────────────────────────────────────────────────────────

    @Test
    fun packingShowsTheTitleAndARollingCounter() {
        assertEquals("Packing your recipes", BackupTexts.Packing)
        assertEquals("of 42", BackupTexts.ofTotal(42))
        assertEquals("28 of 42", BackupTexts.counter(28, 42))
    }

    @Test
    fun savedCountsRecipesAndPicturesInSingularAndPlural() {
        assertEquals("Backup saved", BackupTexts.Saved)
        assertEquals("42 recipes and 40 pictures", BackupTexts.savedSummary(42, 40))
        assertEquals("1 recipe and 1 picture", BackupTexts.savedSummary(1, 1))
        assertEquals("2 recipes and 1 picture", BackupTexts.savedSummary(2, 1))
        assertEquals("3 recipes and no pictures", BackupTexts.savedSummary(3, 0))
    }

    @Test
    fun missingPicturesOnlyShowWhenSomeAreMissing() {
        assertNull(BackupTexts.missing(0))
        assertEquals("1 picture couldn't be found. That recipe is still in the backup.", BackupTexts.missing(1))
        assertEquals("2 pictures couldn't be found. Those recipes are still in the backup.", BackupTexts.missing(2))
        assertEquals("The file has no password: anyone who gets it can read your recipes.", BackupTexts.NoPassword)
    }

    // ── Import ───────────────────────────────────────────────────────────────

    @Test
    fun checkingSaysNothingIsAddedYet() {
        assertEquals("Checking the file", BackupTexts.Checking)
        assertEquals("Nothing is added yet.", BackupTexts.NothingAddedYet)
    }

    @Test
    fun theQuestionCountsInSingularAndPlural() {
        assertEquals("Add 5 recipes?", BackupTexts.askTitle(5))
        assertEquals("Add 1 recipe?", BackupTexts.askTitle(1))
        assertEquals("Add 5 recipes", BackupTexts.addButton(5))
        assertEquals("Add 1 recipe", BackupTexts.addButton(1))
    }

    @Test
    fun newRecipesSayWithPicturesOnlyWhenThereAreAny() {
        assertEquals("5 new recipes with pictures", BackupTexts.newRecipes(5, withPictures = 5))
        assertEquals("5 new recipes with pictures", BackupTexts.newRecipes(5, withPictures = 1))
        assertEquals("5 new recipes", BackupTexts.newRecipes(5, withPictures = 0))
        assertEquals("1 new recipe with a picture", BackupTexts.newRecipes(1, withPictures = 1))
        assertEquals("1 new recipe", BackupTexts.newRecipes(1, withPictures = 0))
    }

    @Test
    fun skippedOnlyShowsWhenThereAreAny() {
        assertNull(BackupTexts.skipped(0))
        assertEquals("2 you already have, skipped", BackupTexts.skipped(2))
        assertEquals("1 you already have, skipped", BackupTexts.skipped(1))
    }

    @Test
    fun newCategoriesNameOneOrTwoAndCountMore() {
        assertNull(BackupTexts.newCategories(emptyList()))
        assertEquals("1 new category: Soups", BackupTexts.newCategories(listOf("Soups")))
        assertEquals("2 new categories: Soups and Desserts", BackupTexts.newCategories(listOf("Soups", "Desserts")))
        assertEquals("4 new categories", BackupTexts.newCategories(listOf("A", "B", "C", "D")))
        assertEquals("3 new categories", BackupTexts.newCategories(listOf("A", "B", "C")))
    }

    @Test
    fun ownRecipesStayAsTheyAre() {
        assertEquals("Your own recipes stay exactly as they are.", BackupTexts.OwnStay)
        assertEquals("Adding your recipes", BackupTexts.Adding)
    }

    @Test
    fun addedCountsInSingularAndPlural() {
        assertEquals("5 recipes added", BackupTexts.added(5))
        assertEquals("1 recipe added", BackupTexts.added(1))
        assertNull(BackupTexts.addedSkipped(0))
        assertEquals("2 were skipped because you already have them.", BackupTexts.addedSkipped(2))
        assertEquals("1 was skipped because you already have it.", BackupTexts.addedSkipped(1))
    }

    @Test
    fun nothingNewHasNoQuestion() {
        assertEquals("You already have everything in this backup.", BackupTexts.NothingNew)
    }

    // ── Errors ───────────────────────────────────────────────────────────────

    @Test
    fun everyProblemHasItsSentence() {
        assertEquals("This file isn't a CookinStash backup.", BackupTexts.problem(BackupProblem.NOT_A_BACKUP))
        assertEquals("This backup is damaged.", BackupTexts.problem(BackupProblem.DAMAGED))
        assertEquals(
            "This backup was made with a newer CookinStash. Update the app first.",
            BackupTexts.problem(BackupProblem.TOO_NEW),
        )
        assertEquals("This backup is too big for CookinStash.", BackupTexts.problem(BackupProblem.TOO_BIG))
        assertEquals("There isn't enough space on this phone.", BackupTexts.problem(BackupProblem.NO_SPACE))
        assertEquals("The backup couldn't be saved.", BackupTexts.problem(BackupProblem.EXPORT_FAILED))
    }

    @Test
    fun exportErrorsSayTheRecipesAreFineAndOfferTryAgain() {
        assertEquals("Your recipes are fine.", BackupTexts.afterProblem(BackupFlow.EXPORT))
        assertEquals("Try again", BackupTexts.retry(BackupFlow.EXPORT))
    }

    @Test
    fun importErrorsSayNothingWasChangedAndOfferAnotherFile() {
        assertEquals("Nothing was changed.", BackupTexts.afterProblem(BackupFlow.IMPORT))
        assertEquals("Pick another file", BackupTexts.retry(BackupFlow.IMPORT))
    }

    @Test
    fun buttonsAreExactlyAsWritten() {
        assertEquals("Done", BackupTexts.Done)
        assertEquals("Cancel", BackupTexts.Cancel)
    }

    // ── What TalkBack reads when the card changes ───────────────────────────

    @Test
    fun theTitleOfEveryStateIsReadOnceAndNotTheCounter() {
        val summary = BackupSummary(newRecipes = 5, newWithPictures = 5, skipped = 2, newCategories = listOf("Soups"))
        assertNull(BackupTexts.title(BackupState.Idle))
        assertEquals("Packing your recipes", BackupTexts.title(BackupState.Packing(28, 42, emptyList())))
        // The counter isn't part of the title, so a new count isn't a new title.
        assertEquals(
            BackupTexts.title(BackupState.Packing(1, 42, emptyList())),
            BackupTexts.title(BackupState.Packing(2, 42, emptyList())),
        )
        assertEquals("Backup saved", BackupTexts.title(BackupState.Saved(42, 40, 2)))
        assertEquals("Checking the file", BackupTexts.title(BackupState.Checking))
        assertEquals("Add 5 recipes?", BackupTexts.title(BackupState.Asking(summary, emptyList())))
        assertEquals("Adding your recipes", BackupTexts.title(BackupState.Adding(3, 5, emptyList())))
        assertEquals("5 recipes added", BackupTexts.title(BackupState.Added(5, 2, emptyList())))
        assertEquals("You already have everything in this backup.", BackupTexts.title(BackupState.NothingNew))
        assertEquals(
            "This backup is damaged.",
            BackupTexts.title(BackupState.Failed(BackupProblem.DAMAGED, BackupFlow.IMPORT)),
        )
    }
}
