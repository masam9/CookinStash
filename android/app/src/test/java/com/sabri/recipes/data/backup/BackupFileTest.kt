package com.sabri.recipes.data.backup

import com.sabri.recipes.data.PictureStore
import com.sabri.recipes.data.backup.BackupTestData.JPEG
import com.sabri.recipes.data.backup.BackupTestData.NOW
import com.sabri.recipes.data.backup.BackupTestData.PNG
import com.sabri.recipes.data.backup.BackupTestData.check
import com.sabri.recipes.data.backup.BackupTestData.ok
import com.sabri.recipes.data.backup.BackupTestData.recipe
import com.sabri.recipes.data.db.CategoryEntity
import com.sabri.recipes.data.db.IngredientEntity
import com.sabri.recipes.data.db.RecipeEntity
import com.sabri.recipes.data.db.RecipeWithDetails
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

class BackupFileTest {
    private lateinit var root: File
    private lateinit var store: PictureStore
    private lateinit var aside: File

    @Before fun setUp() {
        root = Files.createTempDirectory("backup-file").toFile()
        store = PictureStore(File(root, "pictures"), OkHttpClient())
        aside = File(root, "aside").apply { mkdirs() }
    }

    @After fun tearDown() {
        root.deleteRecursively()
    }

    private fun picture(id: Long, bytes: ByteArray) {
        File(root, "pictures").mkdirs()
        File(root, "pictures/$id").writeBytes(bytes)
    }

    private suspend fun export(library: LibrarySnapshot, progress: MutableList<Int> = mutableListOf()): Pair<ExportPlan, ByteArray> {
        val plan = BackupExport.plan(library, store::fileFor, NOW)
        val out = ByteArrayOutputStream()
        BackupWriter.write(plan, out) { progress += it }
        return plan to out.toByteArray()
    }

    private fun entries(zip: ByteArray): List<Pair<ZipEntry, ByteArray>> {
        val list = mutableListOf<Pair<ZipEntry, ByteArray>>()
        ZipInputStream(ByteArrayInputStream(zip)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                list += e to z.readBytes()
            }
        }
        return list
    }

    @Test fun aRangeIsTheSameAfterABackup() = runTest {
        // It's the lower number plus a note that starts with it (AmountRange), so there's nothing new in the file.
        val soup = recipe(5, "Soup", sourceUrl = null, thumbnailUrl = null, categories = emptyList()).copy(
            ingredients = listOf(
                IngredientEntity(51, 5, 0, null, 1.0, "clove", "garlic", "1-3, minced"),
                IngredientEntity(52, 5, 1, null, 0.33, "cup", "cream", "1/3 to 1/2 cup"),
            ),
        )
        val back = ok(check(export(LibrarySnapshot(listOf(soup), emptyList())).second, aside)).recipes.single()
        assertEquals(
            listOf(ImportIngredient(null, 1.0, "clove", "garlic", "1-3, minced"), ImportIngredient(null, 0.33, "cup", "cream", "1/3 to 1/2 cup")),
            back.ingredients,
        )
    }

    @Test fun writesAndReadsBackEveryFieldExactly() = runTest {
        val dinner = CategoryEntity(2, "Dinner", "🍝", 1)
        val soups = CategoryEntity(7, "Suppen & Brühe", "🍲", 0)
        val soup = RecipeWithDetails(
            recipe = RecipeEntity(
                id = 5, title = "Grießnockerlsuppe 🍜", servings = 4, prepMinutes = 15, cookMinutes = 40,
                sourceUrl = "https://www.instagram.com/reel/C9xYz12AbCd/", platform = "instagram", author = "Öma",
                thumbnailUrl = "https://scontent.cdninstagram.com/secret-token.jpg",
                steps = listOf("Butter schaumig rühren.", "Grieß und Ei unterheben – 10 Min. rasten."),
                warnings = listOf("Gemini wasn't sure about the salt."), notes = "Mit Schnittlauch 🌿",
                createdAt = 1_700_000_000_123L,
            ),
            ingredients = listOf(
                IngredientEntity(51, 5, 0, "Nockerl", 12.5, "cup", "Grieß", "fein"),
                IngredientEntity(52, 5, 1, "Nockerl", 0.333333333333, null, "Ei", null),
                IngredientEntity(53, 5, 2, null, null, null, "Salz", "nach Geschmack"),
                IngredientEntity(54, 5, 3, "Suppe", 1.0E-7, "l", "Rindsuppe", null),
            ).shuffled(),
            categories = listOf(dinner, soups),
        )
        val toast = recipe(9, "Toast", sourceUrl = null, thumbnailUrl = null, categories = listOf(dinner))
        picture(5, JPEG)
        val (plan, zip) = export(LibrarySnapshot(listOf(soup, toast), listOf(soups, dinner)))
        assertEquals(2, plan.recipes)
        assertEquals(1, plan.pictures.size)
        assertEquals(0, plan.missing)

        val content = ok(check(zip, aside))
        assertEquals(listOf(ImportCategory("Suppen & Brühe", "🍲"), ImportCategory("Dinner", "🍝")), content.categories)
        assertEquals(1, content.pictures)
        val back = content.recipes.first { it.title.startsWith("Grieß") }
        assertEquals("Grießnockerlsuppe 🍜", back.title)
        assertEquals(4, back.servings)
        assertEquals(15, back.prepMinutes)
        assertEquals(40, back.cookMinutes)
        assertEquals("Öma", back.author)
        assertEquals("https://www.instagram.com/reel/C9xYz12AbCd/", back.sourceUrl)
        assertEquals("instagram", back.platform)
        assertEquals(listOf("Butter schaumig rühren.", "Grieß und Ei unterheben – 10 Min. rasten."), back.steps)
        assertEquals(listOf("Gemini wasn't sure about the salt."), back.warnings)
        assertEquals("Mit Schnittlauch 🌿", back.notes)
        assertEquals(1_700_000_000_123L, back.createdAt)
        assertEquals(listOf("Suppen & Brühe", "Dinner"), back.categories) // in the categories' order
        assertEquals(
            listOf(
                ImportIngredient("Nockerl", 12.5, "cup", "Grieß", "fein"),
                ImportIngredient("Nockerl", 0.333333333333, null, "Ei", null),
                ImportIngredient(null, null, null, "Salz", "nach Geschmack"),
                ImportIngredient("Suppe", 1.0E-7, "l", "Rindsuppe", null),
            ),
            back.ingredients,
        )
        assertArrayEquals(JPEG, back.picture!!.readBytes())
        assertTrue(back.picture!!.parentFile == aside)

        val plain = content.recipes.first { it.title == "Toast" }
        assertNull(plain.sourceUrl)
        assertNull(plain.platform)
        assertNull(plain.picture)
        assertEquals(listOf("Dinner"), plain.categories)
    }

    @Test fun theFileLooksLikeTheTaskSaysAndKeepsPictureBytes() = runTest {
        picture(1, JPEG)
        picture(2, PNG)
        val (_, zip) = export(LibrarySnapshot(listOf(recipe(1, "A"), recipe(2, "B"), recipe(3, "C")), emptyList()))
        val list = entries(zip)
        assertEquals(listOf("backup.json", "pictures/1", "pictures/2"), list.map { it.first.name })
        assertArrayEquals(JPEG, list[1].second)
        assertArrayEquals(PNG, list[2].second)
        val json = String(list[0].second)
        assertTrue(json.startsWith("{\"format\":\"cookinstash-backup\",\"version\":1,"))
        // Not in the file: the picture's web link, the platform, the database ids.
        assertFalse(json, json.contains("cdn.example.com"))
        assertFalse(json, json.contains("thumbnail"))
        assertFalse(json, json.contains("platform"))
        assertFalse(json, json.contains("\"id\""))
        assertFalse(json, json.contains("recipeId"))
    }

    @Test fun picturesAreStoredWithoutCompression() = runTest {
        val big = JPEG + ByteArray(50_000) // zeros would shrink to almost nothing if compressed
        picture(1, big)
        val (_, zip) = export(LibrarySnapshot(listOf(recipe(1, "A")), emptyList()))
        assertTrue("the picture was compressed: ${zip.size} bytes", zip.size > big.size)
    }

    @Test fun theFakeGeminiKeyIsNowhereInTheFile() = runTest {
        // A careless export could take the key from anywhere around the library: the settings file, the
        // encrypted store, a stray file in the pictures folder, a recipe's picture of another id. Plant it
        // in all of those and make sure none of it ends up in the file.
        val key = "AIzaSyFAKE-KEY-0123456789abcdefghijklmn"
        File(root, "shared_prefs").mkdirs()
        File(root, "shared_prefs/settings.xml").writeText("<map><string name=\"gemini_api_key\">$key</string></map>")
        File(root, "shared_prefs/secrets.xml").writeText("<map><string name=\"gemini_api_key\">$key</string></map>")
        picture(1, JPEG)
        File(root, "pictures/gemini_api_key").writeText(key)
        File(root, "pictures/99").writeBytes(JPEG + key.toByteArray()) // a picture of a recipe that isn't exported
        System.setProperty("gemini_api_key", key)
        try {
            val (_, zip) = export(LibrarySnapshot(listOf(recipe(1, "A"), recipe(2, "B", sourceUrl = null)), listOf(CategoryEntity(1, "Dinner", "🍝", 0))))
            val needles = listOf(key.toByteArray(Charsets.UTF_8), key.toByteArray(Charsets.UTF_16LE), key.toByteArray(Charsets.UTF_16BE), "AIzaSy".toByteArray())
            for (needle in needles) assertFalse("key in the raw zip", zip.contains(needle))
            val list = entries(zip)
            assertEquals(listOf("backup.json", "pictures/1"), list.map { it.first.name })
            for ((entry, bytes) in list) for (needle in needles) assertFalse("key in ${entry.name}", bytes.contains(needle))
        } finally {
            System.clearProperty("gemini_api_key")
        }
    }

    @Test fun anEmptyLibraryMakesAFileThatReadsBack() = runTest {
        val (plan, zip) = export(LibrarySnapshot(emptyList(), emptyList()))
        assertEquals(0, plan.recipes)
        val content = ok(check(zip, aside))
        assertEquals(emptyList<ImportRecipe>(), content.recipes)
        assertEquals(emptyList<ImportCategory>(), content.categories)
    }

    @Test fun aRecipeWithAPictureLinkButNoFileCountsAsMissing() = runTest {
        picture(1, JPEG)
        File(root, "pictures/3").writeText("<html>not a picture</html>") // a broken file is missing too
        val library = LibrarySnapshot(
            listOf(recipe(1, "A"), recipe(2, "B"), recipe(3, "C"), recipe(4, "Typed in", sourceUrl = null, thumbnailUrl = null)),
            emptyList(),
        )
        val (plan, zip) = export(library)
        assertEquals(4, plan.recipes)
        assertEquals(1, plan.pictures.size)
        assertEquals(2, plan.missing) // B and C had a link but no (good) file; the typed-in one never had one
        val content = ok(check(zip, aside))
        assertEquals(4, content.recipes.size)
        assertEquals(listOf("A"), content.recipes.filter { it.picture != null }.map { it.title })
    }

    @Test fun aNonFiniteAmountIsWrittenAsEmpty() = runTest {
        val r = recipe(1, "A", ingredients = listOf(Double.POSITIVE_INFINITY to "salt", Double.NaN to "pepper", 2.0 to "egg"))
        val (_, zip) = export(LibrarySnapshot(listOf(r), emptyList()))
        assertEquals(listOf(null, null, 2.0), ok(check(zip, aside)).recipes.single().ingredients.map { it.quantity })
    }

    @Test fun progressCountsRecipesUpToTheTotal() = runTest {
        picture(2, JPEG)
        val progress = mutableListOf<Int>()
        export(LibrarySnapshot((1L..4L).map { recipe(it, "R$it") }, emptyList()), progress)
        assertEquals(4, progress.last())
        assertEquals(progress.sorted(), progress)
    }

    @Test fun coversAreTheFirstSixWithTheirStoredPictures() = runTest {
        picture(1, JPEG)
        val plan = BackupExport.plan(LibrarySnapshot((1L..8L).map { recipe(it, "R$it") }, emptyList()), store::fileFor, NOW)
        assertEquals((1..6).map { "R$it" }, plan.covers.map { it.title })
        assertEquals(store.fileFor(1), plan.covers[0].picture)
        assertNull(plan.covers[1].picture)
    }

    @Test fun verifyOnlyCheckWritesNothing() = runTest {
        picture(1, JPEG)
        val (_, zip) = export(LibrarySnapshot(listOf(recipe(1, "A")), emptyList()))
        val content = ok(check(zip, aside = null))
        assertEquals(1, content.pictures)
        assertEquals(0, aside.listFiles()!!.size)
    }

    private fun ByteArray.contains(needle: ByteArray): Boolean =
        (0..size - needle.size).any { i -> needle.indices.all { this[i + it] == needle[it] } }
}
