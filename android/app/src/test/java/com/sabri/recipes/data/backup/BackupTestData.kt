package com.sabri.recipes.data.backup

import com.sabri.recipes.data.db.CategoryEntity
import com.sabri.recipes.data.db.IngredientEntity
import com.sabri.recipes.data.db.RecipeEntity
import com.sabri.recipes.data.db.RecipeWithDetails
import com.sabri.recipes.domain.CategoryName
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Shared bits for the backup tests: a small library, picture bytes and hand-made zips. */
internal object BackupTestData {
    /** 2026-12-01, a normal "now" for the tests. */
    const val NOW = 1_796_083_200_000L

    val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 0, 16, 'J'.code.toByte(), 'F'.code.toByte()) +
        ByteArray(200) { (it * 7).toByte() }
    val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) + ByteArray(100) { (it * 3).toByte() }

    fun recipe(
        id: Long,
        title: String,
        sourceUrl: String? = "https://www.tiktok.com/@cook/video/$id",
        thumbnailUrl: String? = "https://cdn.example.com/$id.jpg",
        ingredients: List<Pair<Double?, String>> = listOf(1.0 to "egg"),
        categories: List<CategoryEntity> = emptyList(),
        createdAt: Long = NOW - id * 1000,
        servings: Int? = 2,
        prepMinutes: Int? = 5,
        cookMinutes: Int? = 10,
        steps: List<String> = listOf("Mix.", "Cook."),
        notes: String? = null,
    ) = RecipeWithDetails(
        recipe = RecipeEntity(
            id = id, title = title, servings = servings, prepMinutes = prepMinutes, cookMinutes = cookMinutes,
            sourceUrl = sourceUrl, platform = "tiktok", author = "cook", thumbnailUrl = thumbnailUrl,
            steps = steps, warnings = emptyList(), notes = notes, createdAt = createdAt,
        ),
        ingredients = ingredients.mapIndexed { i, (q, name) ->
            IngredientEntity(id = id * 100 + i, recipeId = id, position = i, section = null, quantity = q, unit = "g", name = name, note = null)
        }.reversed(), // Room doesn't promise an order; the export must sort by position
        categories = categories,
    )

    /** A zip with exactly these entries, in this order. */
    fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    /**
     * A zip written by hand, byte by byte (entries stored, no central directory), for what
     * ZipOutputStream refuses to make: the same name twice.
     */
    fun rawZip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
        fun le32(v: Long) { repeat(4) { out.write(((v shr (8 * it)) and 0xFF).toInt()) } }
        for ((name, data) in entries) {
            val n = name.toByteArray()
            le32(0x04034b50); le16(20); le16(0); le16(0); le16(0); le16(0)
            le32(CRC32().apply { update(data) }.value); le32(data.size.toLong()); le32(data.size.toLong())
            le16(n.size); le16(0); out.write(n); out.write(data)
        }
        le32(0x06054b50); repeat(18) { out.write(0) }
        return out.toByteArray()
    }

    /** A zip whose entry [name] unpacks to [size] bytes of [fill] (after [head]), written without holding it in memory. */
    fun zipWithBig(before: List<Pair<String, ByteArray>>, name: String, head: ByteArray, size: Long, fill: Byte = 0, after: List<Pair<String, ByteArray>> = emptyList()): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.setLevel(Deflater.BEST_COMPRESSION)
            for ((n, b) in before) { zip.putNextEntry(ZipEntry(n)); zip.write(b); zip.closeEntry() }
            zip.putNextEntry(ZipEntry(name))
            zip.write(head)
            val chunk = ByteArray(1024 * 1024) { fill }
            var left = size - head.size
            while (left > 0) {
                val n = minOf(left, chunk.size.toLong()).toInt()
                zip.write(chunk, 0, n)
                left -= n
            }
            zip.closeEntry()
            for ((n, b) in after) { zip.putNextEntry(ZipEntry(n)); zip.write(b); zip.closeEntry() }
        }
        return out.toByteArray()
    }

    fun json(text: String): ByteArray = text.trimIndent().toByteArray()

    /** A valid backup.json with the given recipes (JSON objects) and categories. */
    fun backupJson(recipes: List<String> = emptyList(), categories: String = "[]", version: String = "1"): ByteArray =
        """{"format":"cookinstash-backup","version":$version,"createdAt":$NOW,"categories":$categories,"recipes":[${recipes.joinToString(",")}]}"""
            .toByteArray()

    /** One recipe as JSON; [extra] is added as more fields (or overrides when the same key comes later). */
    fun recipeJson(
        title: String = "Soup",
        sourceUrl: String? = "https://www.youtube.com/watch?v=abc",
        picture: Int? = null,
        extra: String = "",
    ): String {
        val link = sourceUrl?.let { "\"$it\"" } ?: "null"
        val more = if (extra.isEmpty()) "" else ",$extra"
        return """{"title":"$title","servings":4,"prepMinutes":10,"cookMinutes":30,"author":"me","sourceUrl":$link,""" +
            """"notes":null,"warnings":[],"steps":["Boil."],"createdAt":${NOW - 1000},"categories":[],"picture":${picture ?: "null"},""" +
            """"ingredients":[{"section":null,"quantity":1.5,"unit":"l","name":"water","note":null}]$more}"""
    }

    suspend fun check(bytes: ByteArray, aside: File?, limits: BackupLimits = BackupLimits()): BackupCheck =
        BackupReader.check(ByteArrayInputStream(bytes), aside, NOW, limits)

    fun ok(result: BackupCheck): BackupContent {
        if (result !is BackupCheck.Ok) throw AssertionError("expected a good backup, got $result")
        return result.content
    }

    fun refused(result: BackupCheck): BackupProblem {
        if (result !is BackupCheck.Refused) throw AssertionError("expected a refusal, got $result")
        return result.problem
    }
}

/** A library in memory, for the importer and the engine. "Transactions" roll back on an exception. */
internal class FakeLibrary(
    val recipes: MutableList<RecipeWithDetails> = mutableListOf(),
    val categories: MutableList<CategoryEntity> = mutableListOf(
        CategoryEntity(1, "Breakfast", "🍳", 0),
        CategoryEntity(2, "Dinner", "🍝", 1),
    ),
) : BackupLibrary {
    var failOnRecipe: Int = -1
    private var nextRecipeId = 1000L
    private var nextCategoryId = 100L
    private var inserted = 0

    override suspend fun snapshot() = LibrarySnapshot(recipes.toList(), categories.sortedBy { it.sortOrder })

    override suspend fun existingRecipes() = recipes.map { r ->
        ExistingRecipe(r.recipe.sourceUrl, r.recipe.title, r.sortedIngredients.map { it.name })
    }

    override suspend fun categories() = categories.map { CategoryName(it.id, it.name) }

    override suspend fun nextSortOrder() = (categories.maxOfOrNull { it.sortOrder } ?: -1) + 1

    override suspend fun addCategory(name: String, emoji: String, sortOrder: Int): Long {
        if (categories.any { it.name == name }) return -1
        val id = nextCategoryId++
        categories += CategoryEntity(id, name, emoji, sortOrder)
        return id
    }

    override suspend fun addRecipe(recipe: ImportRecipe, categoryIds: List<Long>): Long {
        if (inserted++ == failOnRecipe) throw IllegalStateException("disk said no")
        val id = nextRecipeId++
        recipes += RecipeWithDetails(
            recipe.toEntity().copy(id = id),
            recipe.toIngredientEntities().mapIndexed { i, ing -> ing.copy(id = id * 100 + i, recipeId = id, position = i) },
            categories.filter { it.id in categoryIds },
        )
        return id
    }

    /** Runs [block] as one transaction: on an exception everything goes back to how it was. */
    suspend fun <R> transaction(block: suspend (BackupLibrary) -> R): R {
        val r = recipes.toList()
        val c = categories.toList()
        return try {
            block(this)
        } catch (e: Throwable) {
            recipes.clear(); recipes += r
            categories.clear(); categories += c
            throw e
        }
    }
}
