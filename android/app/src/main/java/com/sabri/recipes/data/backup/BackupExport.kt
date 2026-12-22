package com.sabri.recipes.data.backup

import com.sabri.recipes.data.PictureFormat
import com.sabri.recipes.data.db.CategoryEntity
import com.sabri.recipes.data.db.RecipeWithDetails
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Everything an export writes, read from the database in one go. */
data class LibrarySnapshot(val recipes: List<RecipeWithDetails>, val categories: List<CategoryEntity>)

/** Picture entry `pictures/[number]`, copied from [file], belonging to the recipe at [recipeIndex]. */
data class ExportPicture(val number: Int, val file: File, val recipeIndex: Int)

/** What an export will write: backup.json, the pictures, and the counts for the card. */
class ExportPlan internal constructor(
    internal val file: BackupJsonFile,
    val pictures: List<ExportPicture>,
    /** Recipes with a picture link but no (good) picture file. */
    val missing: Int,
    /** Up to 6 recipes for the tin, with their stored pictures. */
    val covers: List<BackupCover>,
) {
    val recipes: Int get() = file.recipes.size
}

object BackupExport {
    private const val COVERS = 6

    /**
     * Turns the library into the file's own classes, field by field. The only inputs are the library
     * data and [pictureFor] (the picture store's file of a recipe): no settings, no other files, no
     * searching or downloading. A picture file that's empty, too big or not a picture counts as missing.
     */
    fun plan(library: LibrarySnapshot, pictureFor: (Long) -> File?, now: Long): ExportPlan {
        val order = library.categories.withIndex().associate { (i, c) -> c.id to i }
        val pictures = mutableListOf<ExportPicture>()
        val covers = mutableListOf<BackupCover>()
        var missing = 0
        val recipes = library.recipes.mapIndexed { index, details ->
            val r = details.recipe
            val file = pictureFor(r.id)?.takeIf { isGoodPicture(it) }
            if (file != null) pictures += ExportPicture(pictures.size + 1, file, index)
            else if (r.thumbnailUrl != null) missing++
            if (covers.size < COVERS) covers += BackupCover(r.title, file)
            BackupJsonRecipe(
                title = r.title,
                servings = r.servings,
                prepMinutes = r.prepMinutes,
                cookMinutes = r.cookMinutes,
                author = r.author,
                sourceUrl = r.sourceUrl,
                notes = r.notes,
                warnings = r.warnings,
                steps = r.steps,
                createdAt = r.createdAt,
                categories = details.categories.sortedBy { order[it.id] ?: Int.MAX_VALUE }.map { it.name },
                picture = if (file != null) pictures.size else null,
                ingredients = details.sortedIngredients.map {
                    BackupJsonIngredient(
                        section = it.section,
                        quantity = it.quantity?.takeIf { q -> q.isFinite() }, // JSON has no NaN or Infinity
                        unit = it.unit,
                        name = it.name,
                        note = it.note,
                    )
                },
            )
        }
        val file = BackupJsonFile(
            format = BackupFormat.FORMAT,
            version = BackupFormat.VERSION,
            createdAt = now,
            categories = library.categories.map { BackupJsonCategory(it.name, it.emoji) },
            recipes = recipes,
        )
        return ExportPlan(file, pictures, missing, covers)
    }

    private fun isGoodPicture(file: File): Boolean = try {
        val size = file.length()
        size in 1..BackupLimits.PICTURE_BYTES &&
            file.inputStream().use { input ->
                val head = ByteArray(PictureFormat.HEAD_BYTES)
                var read = 0
                while (read < head.size) {
                    val n = input.read(head, read, head.size - read)
                    if (n < 0) break
                    read += n
                }
                PictureFormat.isPicture(head.copyOf(read))
            }
    } catch (e: IOException) {
        false
    }
}

object BackupWriter {
    /**
     * Writes the zip for [plan] into [out]: backup.json first, then each picture byte for byte, stored
     * without compression (they are compressed already). [onProgress] gets the number of recipes packed
     * so far. Doesn't close [out]. A picture that changed meanwhile and got too big fails the export.
     */
    suspend fun write(plan: ExportPlan, out: OutputStream, limits: BackupLimits = BackupLimits(), onProgress: (Int) -> Unit = {}) {
        val zip = ZipOutputStream(out)
        zip.putNextEntry(ZipEntry(BackupFormat.JSON_ENTRY))
        zip.write(BackupFormat.writeJson.encodeToString(BackupJsonFile.serializer(), plan.file).toByteArray(Charsets.UTF_8))
        zip.closeEntry()

        zip.setLevel(Deflater.NO_COMPRESSION)
        val buffer = ByteArray(64 * 1024)
        for (picture in plan.pictures) {
            currentCoroutineContext().ensureActive()
            zip.putNextEntry(ZipEntry(BackupFormat.pictureEntry(picture.number)))
            picture.file.inputStream().use { input ->
                var size = 0L
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    size += n
                    if (size > limits.pictureBytes) throw IOException("a picture grew too big")
                    zip.write(buffer, 0, n)
                }
            }
            zip.closeEntry()
            onProgress(picture.recipeIndex + 1)
        }
        onProgress(plan.recipes)
        zip.finish()
    }
}
