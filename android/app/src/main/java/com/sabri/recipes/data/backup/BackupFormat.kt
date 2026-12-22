package com.sabri.recipes.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.io.File
import java.io.IOException

/**
 * What a backup file looks like:
 *
 * ```
 * backup.json      always the first entry
 * pictures/1       the picture exactly as the app keeps it, stored without compression
 * pictures/2
 * ```
 *
 * backup.json is written from the classes below, field by field. Never from the Room entities: then a
 * field added to the database later can't end up in the file by accident. Not in the file: the Gemini
 * key or any other setting, ticked ingredients, the picture's web link and the platform (it comes from
 * the link).
 */
internal object BackupFormat {
    const val FORMAT = "cookinstash-backup"
    const val VERSION = 1
    const val JSON_ENTRY = "backup.json"
    private const val PICTURE_PREFIX = "pictures/"

    /** The only picture names that are read: `pictures/` and 1 to 5 digits. */
    private val PICTURE_ENTRY = Regex("pictures/[0-9]{1,5}")

    fun pictureEntry(number: Int) = "$PICTURE_PREFIX$number"

    /** The picture number of entry [name], or null when it isn't one of ours. Never used as a path. */
    fun pictureNumber(name: String): Int? =
        if (PICTURE_ENTRY.matches(name)) name.substring(PICTURE_PREFIX.length).toInt() else null

    /** Writes every field, nulls and empty lists included, so the file always has the same shape. */
    val writeJson = Json { encodeDefaults = true; explicitNulls = true }

    /**
     * Reads leniently only where it's harmless: unknown fields are ignored (small additions in a later
     * version don't break this one), and a non-finite amount (1e999) is read and then dropped. Wrong
     * types, missing fields and broken JSON still fail.
     */
    val readJson = Json { ignoreUnknownKeys = true; allowSpecialFloatingPointValues = true }
}

/** Read first, on its own: a newer version may change everything else. */
@Serializable
internal class BackupJsonHeader(val format: JsonElement? = null, val version: JsonElement? = null)

@Serializable
internal class BackupJsonFile(
    val format: String,
    val version: Int,
    val createdAt: Long,
    val categories: List<BackupJsonCategory>,
    val recipes: List<BackupJsonRecipe>,
)

@Serializable
internal class BackupJsonCategory(val name: String, val emoji: String = "")

@Serializable
internal class BackupJsonRecipe(
    val title: String,
    val servings: Int? = null,
    val prepMinutes: Int? = null,
    val cookMinutes: Int? = null,
    val author: String? = null,
    val sourceUrl: String? = null,
    val notes: String? = null,
    val warnings: List<String> = emptyList(),
    val steps: List<String>,
    val createdAt: Long,
    /** Category names, in the categories' order. */
    val categories: List<String> = emptyList(),
    /** The number of the picture entry (`pictures/1`), or null. */
    val picture: Int? = null,
    val ingredients: List<BackupJsonIngredient>,
)

@Serializable
internal class BackupJsonIngredient(
    val section: String? = null,
    val quantity: Double? = null,
    val unit: String? = null,
    val name: String,
    val note: String? = null,
)

/** A backup that passed every check, with its odd values fixed. Kept in memory between the question and "Add". */
data class BackupContent(
    /** Categories in the file's order, no blank names and no two with the same name. */
    val categories: List<ImportCategory>,
    val recipes: List<ImportRecipe>,
    /** Good pictures in the file (those that passed the first-bytes check). */
    val pictures: Int,
)

data class ImportCategory(val name: String, val emoji: String)

data class ImportRecipe(
    val title: String,
    val servings: Int?,
    val prepMinutes: Int?,
    val cookMinutes: Int?,
    val author: String?,
    /** Only http and https; anything else was dropped. */
    val sourceUrl: String?,
    /** Worked out from [sourceUrl], never taken from the file. */
    val platform: String?,
    val notes: String?,
    val warnings: List<String>,
    val steps: List<String>,
    val createdAt: Long,
    val categories: List<String>,
    /** The put-aside picture (a name the app made up), or null. Null in a check that only verifies. */
    val picture: File?,
    val ingredients: List<ImportIngredient>,
)

data class ImportIngredient(
    val section: String?,
    val quantity: Double?,
    val unit: String?,
    val name: String,
    val note: String?,
)

/**
 * True when [this] (or a cause) says the phone is full: a file write (`ENOSPC`, as Android and the JVM
 * word it) or the database (SQLiteFullException, "SQLITE_FULL").
 */
internal fun Throwable.isNoSpace(): Boolean =
    generateSequence(this) { it.cause }.take(10).any { e ->
        val message = e.message.orEmpty()
        (e is IOException && ("ENOSPC" in message || "No space left" in message)) ||
            e.javaClass.simpleName == "SQLiteFullException" || "SQLITE_FULL" in message
    }
