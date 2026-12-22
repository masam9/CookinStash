package com.sabri.recipes.ui.settings

import com.sabri.recipes.data.backup.BackupFlow
import com.sabri.recipes.data.backup.BackupProblem
import com.sabri.recipes.data.backup.BackupState

/**
 * Every text of the backup section and its card, with singular and plural ("1 recipe added").
 * Pure, so the wording is unit-tested.
 */
internal object BackupTexts {
    // ── The section ──────────────────────────────────────────────────────────

    const val Heading = "Backup"
    const val Intro =
        "Saves your recipes, categories and pictures in one file, for example before you switch phones. " +
            "Your Gemini key is never in it."
    const val Export = "Export recipes"
    const val Import = "Import recipes"
    const val NothingToBackUp = "Nothing to back up yet."

    /** The second button on the empty Home. */
    const val ImportBackup = "Import a backup"

    // ── Export ───────────────────────────────────────────────────────────────

    const val Packing = "Packing your recipes"
    const val Saved = "Backup saved"
    const val NoPassword = "The file has no password: anyone who gets it can read your recipes."

    // ── Import ───────────────────────────────────────────────────────────────

    const val Checking = "Checking the file"
    const val NothingAddedYet = "Nothing is added yet."
    const val OwnStay = "Your own recipes stay exactly as they are."
    const val Adding = "Adding your recipes"
    const val NothingNew = "You already have everything in this backup."

    // ── Buttons ──────────────────────────────────────────────────────────────

    const val Done = "Done"
    const val Cancel = "Cancel"

    /** The part of the counter after the rolling number: "of 42". */
    fun ofTotal(total: Int): String = "of $total"

    /** The counter as a whole: "28 of 42". */
    fun counter(done: Int, total: Int): String = "$done ${ofTotal(total)}"

    private fun count(n: Int, one: String, many: String) = if (n == 1) "1 $one" else "$n $many"

    /** "42 recipes and 40 pictures". */
    fun savedSummary(recipes: Int, pictures: Int): String {
        val pictureText = if (pictures == 0) "no pictures" else count(pictures, "picture", "pictures")
        return "${count(recipes, "recipe", "recipes")} and $pictureText"
    }

    /** Only when some pictures are missing. */
    fun missing(n: Int): String? = when {
        n <= 0 -> null
        n == 1 -> "1 picture couldn't be found. That recipe is still in the backup."
        else -> "$n pictures couldn't be found. Those recipes are still in the backup."
    }

    /** "Add 5 recipes?" */
    fun askTitle(n: Int): String = "Add ${count(n, "recipe", "recipes")}?"

    /** "Add 5 recipes" */
    fun addButton(n: Int): String = "Add ${count(n, "recipe", "recipes")}"

    /** "5 new recipes with pictures", without "with pictures" when none of them has one. */
    fun newRecipes(n: Int, withPictures: Int): String {
        val recipes = count(n, "new recipe", "new recipes")
        return when {
            withPictures <= 0 -> recipes
            n == 1 -> "$recipes with a picture"
            else -> "$recipes with pictures"
        }
    }

    /** "2 you already have, skipped", only when there are any. */
    fun skipped(n: Int): String? = if (n <= 0) null else "$n you already have, skipped"

    /** "1 new category: Soups", "2 new categories: Soups and Desserts", more than two: "4 new categories". */
    fun newCategories(names: List<String>): String? = when (names.size) {
        0 -> null
        1 -> "1 new category: ${names[0]}"
        2 -> "2 new categories: ${names[0]} and ${names[1]}"
        else -> "${names.size} new categories"
    }

    /** "5 recipes added" */
    fun added(n: Int): String = "${count(n, "recipe", "recipes")} added"

    /** Only when some were skipped. */
    fun addedSkipped(n: Int): String? = when {
        n <= 0 -> null
        n == 1 -> "1 was skipped because you already have it."
        else -> "$n were skipped because you already have them."
    }

    /** The one sentence of an error. */
    fun problem(p: BackupProblem): String = when (p) {
        BackupProblem.NOT_A_BACKUP -> "This file isn't a CookinStash backup."
        BackupProblem.DAMAGED -> "This backup is damaged."
        BackupProblem.TOO_NEW -> "This backup was made with a newer CookinStash. Update the app first."
        BackupProblem.TOO_BIG -> "This backup is too big for CookinStash."
        BackupProblem.NO_SPACE -> "There isn't enough space on this phone."
        BackupProblem.EXPORT_FAILED -> "The backup couldn't be saved."
    }

    /** The line under an error's sentence. */
    fun afterProblem(flow: BackupFlow): String = when (flow) {
        BackupFlow.EXPORT -> "Your recipes are fine."
        BackupFlow.IMPORT -> "Nothing was changed."
    }

    /** The main button under an error. */
    fun retry(flow: BackupFlow): String = when (flow) {
        BackupFlow.EXPORT -> "Try again"
        BackupFlow.IMPORT -> "Pick another file"
    }

    /**
     * The title of the card in [state]: what TalkBack reads when the card changes. Never the counter,
     * so a new count isn't read out. Null for the two buttons.
     */
    fun title(state: BackupState): String? = when (state) {
        BackupState.Idle -> null
        is BackupState.Packing -> Packing
        is BackupState.Saved -> Saved
        BackupState.Checking -> Checking
        is BackupState.Asking -> askTitle(state.plan.newRecipes)
        is BackupState.Adding -> Adding
        is BackupState.Added -> added(state.added)
        BackupState.NothingNew -> NothingNew
        is BackupState.Failed -> problem(state.problem)
    }
}
