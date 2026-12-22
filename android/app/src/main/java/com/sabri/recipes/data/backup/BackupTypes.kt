package com.sabri.recipes.data.backup

import android.net.Uri
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import java.io.File

/**
 * Where the backup card is. The UI only shows this; the work runs in the app's scope, so closing the
 * sheet or rotating doesn't stop it, and opening settings again shows the current card.
 *
 * Export: Idle → Packing → Saved (or Failed). Import: Idle → Checking → Asking → Adding → Added,
 * or Checking → NothingNew, or Checking → Failed. Cancel and Done go back to Idle.
 */
sealed interface BackupState {
    /** The two buttons. */
    data object Idle : BackupState

    /** Export: [done] of [total] recipes packed. [covers]: up to 6, the ones that drop into the tin. */
    data class Packing(val done: Int, val total: Int, val covers: List<BackupCover>) : BackupState

    /** Export finished: [recipes] and [pictures] are in the file; [missing] recipes had a picture link but no file. */
    data class Saved(val recipes: Int, val pictures: Int, val missing: Int) : BackupState

    /** Import: the picked file is being read and checked. Nothing is added yet. */
    data object Checking : BackupState

    /** Import: the file is fine and has something new. [covers]: up to 3 new recipes that peek out. */
    data class Asking(val plan: BackupSummary, val covers: List<BackupCover>) : BackupState

    /**
     * Import, after "Add": the recipes are already saved (one transaction); [done] of [total] new
     * recipes have their picture put in place (or have none). No Cancel here. [covers]: up to 5 new
     * recipes that hop out.
     */
    data class Adding(val done: Int, val total: Int, val covers: List<BackupCover>) : BackupState

    /** Import finished. [covers]: up to 5 of the added recipes, with their stored pictures. */
    data class Added(val added: Int, val skipped: Int, val covers: List<BackupCover>) : BackupState

    /** Import: everything in the file is already in the library. No question. */
    data object NothingNew : BackupState

    /** Something went wrong in [flow]. Nothing was changed. */
    data class Failed(val problem: BackupProblem, val flow: BackupFlow) : BackupState
}

enum class BackupFlow { EXPORT, IMPORT }

/**
 * One little card in the tin: the recipe's local picture file, or null for the letter tile made from
 * [title]. Only files inside the app (the picture store, or the import's put-aside folder).
 */
data class BackupCover(val title: String, val picture: File?)

/** What an import would do, for the question before anything is added. */
data class BackupSummary(
    /** Recipes that will be added. */
    val newRecipes: Int,
    /** How many of those come with a picture ("5 new recipes with pictures" when more than 0). */
    val newWithPictures: Int,
    /** Recipes already in the library (or twice in the file), skipped. */
    val skipped: Int,
    /** Categories that will be created, in the file's order. */
    val newCategories: List<String>,
)

/** Why an export or import stopped. Each has one sentence in the card. */
enum class BackupProblem {
    /** Not a zip, or a zip without our backup.json: "This file isn't a CookinStash backup." */
    NOT_A_BACKUP,

    /** Ours, but broken, cut off, wrong types or a missing picture: "This backup is damaged." */
    DAMAGED,

    /** A newer format version: "This backup was made with a newer CookinStash. Update the app first." */
    TOO_NEW,

    /** Over one of the limits: "This backup is too big for CookinStash." */
    TOO_BIG,

    /** The phone ran out of space: "There isn't enough space on this phone." */
    NO_SPACE,

    /** Export only: "The backup couldn't be saved." with "Your recipes are fine." */
    EXPORT_FAILED,
}

/**
 * What the backup card can do. [BackupController] is the real one; the UI only talks to this, so it
 * can be built and looked at with a fake that plays through the states.
 *
 * Only one export or import runs at a time: starting one while Packing, Checking, Asking or Adding
 * does nothing. From a finished card (Saved, Added, NothingNew, Failed) a new start replaces it.
 */
interface Backup {
    val state: StateFlow<BackupState>

    /** True while there's nothing to export ("Export recipes" is off, "Nothing to back up yet."). */
    val libraryIsEmpty: Flow<Boolean>

    /** The name the "save to" picker suggests: `CookinStash-backup-YYYY-MM-DD.zip`, today's date. */
    fun suggestedFileName(): String

    /** Packs everything into [target], the empty file the "save to" picker created. */
    fun export(target: Uri)

    /** Reads and checks [source], the file the "open" picker returned. Reads it exactly once. */
    fun import(source: Uri)

    /** "Add N recipes" in Asking. */
    fun confirm()

    /** "Cancel" in Packing, Checking, Asking or Failed. Back to Idle; nothing is changed. */
    fun cancel()

    /** "Done" in Saved, Added or NothingNew. Back to Idle. */
    fun done()

    /** "Try again" after a failed export: the same target again. */
    fun retryExport()
}
