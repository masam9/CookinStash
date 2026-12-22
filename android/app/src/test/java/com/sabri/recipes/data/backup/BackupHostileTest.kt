package com.sabri.recipes.data.backup

import com.sabri.recipes.data.backup.BackupProblem.DAMAGED
import com.sabri.recipes.data.backup.BackupProblem.NOT_A_BACKUP
import com.sabri.recipes.data.backup.BackupProblem.TOO_BIG
import com.sabri.recipes.data.backup.BackupProblem.TOO_NEW
import com.sabri.recipes.data.backup.BackupTestData.JPEG
import com.sabri.recipes.data.backup.BackupTestData.NOW
import com.sabri.recipes.data.backup.BackupTestData.backupJson
import com.sabri.recipes.data.backup.BackupTestData.check
import com.sabri.recipes.data.backup.BackupTestData.ok
import com.sabri.recipes.data.backup.BackupTestData.rawZip
import com.sabri.recipes.data.backup.BackupTestData.recipeJson
import com.sabri.recipes.data.backup.BackupTestData.refused
import com.sabri.recipes.data.backup.BackupTestData.zip
import com.sabri.recipes.data.backup.BackupTestData.zipWithBig
import kotlinx.coroutines.test.runTest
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
import java.io.FilterInputStream
import java.io.InputStream
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupHostileTest {
    private lateinit var root: File
    private lateinit var aside: File

    @Before fun setUp() {
        root = Files.createTempDirectory("backup-hostile").toFile()
        aside = File(root, "backup-import/job").apply { mkdirs() }
    }

    @After fun tearDown() {
        root.deleteRecursively()
    }

    /** Every file anywhere under the temp root, except the put-aside folder itself. */
    private fun allFiles(): List<String> = root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).path }.toList()

    private fun assertNothingLeft() = assertEquals(emptyList<String>(), allFiles())

    private suspend fun refusedWith(expected: BackupProblem, bytes: ByteArray, limits: BackupLimits = BackupLimits()) {
        assertEquals(expected, refused(check(bytes, aside, limits)))
        assertNothingLeft()
    }

    private val goodJson get() = backupJson(listOf(recipeJson(picture = 1)))

    // --- Not ours, cut off -------------------------------------------------------------------------

    @Test fun notAZip() = runTest { refusedWith(NOT_A_BACKUP, "just some text, not a zip".toByteArray()) }

    @Test fun aPhoto() = runTest { refusedWith(NOT_A_BACKUP, JPEG) }

    @Test fun anEmptyFile() = runTest { refusedWith(NOT_A_BACKUP, ByteArray(0)) }

    @Test fun aZipWithoutBackupJson() = runTest {
        refusedWith(NOT_A_BACKUP, zip("photo.jpg" to JPEG, "notes.txt" to "hi".toByteArray()))
    }

    @Test fun anotherAppsJson() = runTest {
        refusedWith(NOT_A_BACKUP, zip("backup.json" to """{"format":"other-app","version":1}""".toByteArray()))
        refusedWith(NOT_A_BACKUP, zip("backup.json" to """{"version":1}""".toByteArray()))
    }

    @Test fun aZipCutOffInTheMiddle() = runTest {
        val whole = zip("backup.json" to goodJson, "pictures/1" to JPEG + ByteArray(5000) { it.toByte() })
        for (cut in listOf(whole.size / 2, 60, whole.size - 200)) {
            val problem = refused(check(whole.copyOf(cut), aside))
            assertEquals("cut at $cut", DAMAGED, problem)
            assertNothingLeft()
        }
    }

    @Test fun aZipCutOffRightAfterItsLastEntry() = runTest {
        val whole = zip("backup.json" to goodJson, "pictures/1" to JPEG)
        for (cut in 1..120) {
            assertEquals("cut $cut from the end", DAMAGED, refused(check(whole.copyOf(whole.size - cut), aside)))
        }
        assertNothingLeft()
        assertEquals(1, ok(check(whole, aside)).pictures)
    }

    @Test fun aZipWithACommentIsFineButJunkAfterTheEndIsNot() = runTest {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.setComment("made by hand")
            z.putNextEntry(ZipEntry("backup.json")); z.write(goodJson); z.closeEntry()
            z.putNextEntry(ZipEntry("pictures/1")); z.write(JPEG); z.closeEntry()
        }
        assertEquals(1, ok(check(out.toByteArray(), aside)).pictures)
        aside.listFiles()!!.forEach { it.delete() }
        refusedWith(DAMAGED, out.toByteArray() + "junk".toByteArray())
    }

    // --- Names -------------------------------------------------------------------------------------

    @Test fun pathNamesAreNeverUsedAsPaths() = runTest {
        for (name in listOf("../../x", "/etc/x", "pictures/../x", "pictures/../../x", "pictures/1/../../x", "..\\..\\x")) {
            val bytes = zip("backup.json" to goodJson, "pictures/1" to JPEG, name to JPEG)
            // The JVM reads these names; Android may refuse them with a ZipException. Both are fine,
            // as long as nothing is written anywhere but the put-aside folder, under a name the app made.
            when (val result = check(bytes, aside)) {
                is BackupCheck.Ok -> assertEquals(1, result.content.pictures)
                is BackupCheck.Refused -> assertEquals(DAMAGED, result.problem)
            }
            val files = allFiles()
            assertTrue("$name: $files", files.all { it.startsWith("backup-import${File.separator}job${File.separator}") })
            assertTrue("$name: $files", files.none { it.contains("x") || it.contains("pictures") || it.contains("..") })
            aside.listFiles()!!.forEach { it.delete() }
        }
        assertFalse(File(root, "x").exists())
        assertFalse(File("/etc/x").exists() && File("/etc/x").readBytes().contentEquals(JPEG))
    }

    @Test fun onlyPicturesWithOneToFiveDigitsAreRead() = runTest {
        val json = backupJson(listOf(recipeJson(title = "A", picture = 1)))
        val content = ok(check(zip("backup.json" to json, "pictures/1" to JPEG, "pictures/123456" to JPEG, "pictures/x1" to JPEG, "pictures/1.jpg" to JPEG), aside))
        assertEquals(1, content.pictures)
        assertEquals(1, aside.listFiles()!!.size)
    }

    @Test fun aDuplicateEntryIsDamaged() = runTest {
        refusedWith(DAMAGED, rawZip("backup.json" to goodJson, "pictures/1" to JPEG, "pictures/1" to JPEG))
        refusedWith(DAMAGED, rawZip("backup.json" to goodJson, "pictures/1" to JPEG, "pictures/01" to JPEG))
        refusedWith(DAMAGED, rawZip("backup.json" to goodJson, "pictures/1" to JPEG, "backup.json" to goodJson))
        refusedWith(DAMAGED, rawZip("backup.json" to goodJson, "pictures/2" to JPEG, "pictures/2" to JPEG, "pictures/1" to JPEG))
        // The hand-made zip itself is fine without the duplicate.
        assertEquals(1, ok(check(rawZip("backup.json" to goodJson, "pictures/1" to JPEG), aside)).pictures)
    }

    @Test fun backupJsonMustComeFirst() = runTest {
        refusedWith(NOT_A_BACKUP, zip("pictures/1" to JPEG, "backup.json" to goodJson))
    }

    // --- Limits ------------------------------------------------------------------------------------

    @Test fun aPictureOver10MbStopsReadingAtTheLimit() = runTest {
        val tail = ByteArray(3_000_000).also { kotlin.random.Random(1).nextBytes(it) } // doesn't compress
        val bytes = zipWithBig(
            before = listOf("backup.json" to goodJson), name = "pictures/1", head = JPEG, size = 10L * 1024 * 1024 + 1,
            after = listOf("rest" to tail),
        )
        val input = CountingStream(ByteArrayInputStream(bytes))
        assertEquals(TOO_BIG, refused(BackupReader.check(input, aside, NOW)))
        assertTrue("read ${input.count} of ${bytes.size}", input.count < bytes.size - tail.size / 2)
        assertNothingLeft()
    }

    @Test fun aPictureOfExactly10MbIsFine() = runTest {
        val bytes = zipWithBig(listOf("backup.json" to goodJson), "pictures/1", JPEG, 10L * 1024 * 1024)
        assertEquals(1, ok(check(bytes, aside)).pictures)
    }

    @Test fun aJsonOver20MbStopsReadingAtTheLimit() = runTest {
        val tail = ByteArray(3_000_000).also { kotlin.random.Random(2).nextBytes(it) }
        val bytes = zipWithBig(
            before = emptyList(), name = "backup.json", head = "{\"format\":\"cookinstash-backup\",\"version\":1,\"x\":\"".toByteArray(),
            size = 20L * 1024 * 1024 + 1, fill = 'a'.code.toByte(), after = listOf("rest" to tail),
        )
        val input = CountingStream(ByteArrayInputStream(bytes))
        assertEquals(TOO_BIG, refused(BackupReader.check(input, aside, NOW)))
        assertTrue(input.count < bytes.size - tail.size / 2)
        assertNothingLeft()
    }

    @Test fun tooManyEntries() = runTest {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("backup.json")); z.write(goodJson); z.closeEntry()
            z.putNextEntry(ZipEntry("pictures/1")); z.write(JPEG); z.closeEntry()
            repeat(10_000) { z.putNextEntry(ZipEntry("junk/$it")); z.closeEntry() }
        }
        refusedWith(TOO_BIG, out.toByteArray())
    }

    @Test fun tenThousandEntriesAreFine() = runTest {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { z ->
            z.putNextEntry(ZipEntry("backup.json")); z.write(goodJson); z.closeEntry()
            z.putNextEntry(ZipEntry("pictures/1")); z.write(JPEG); z.closeEntry()
            repeat(9_998) { z.putNextEntry(ZipEntry("junk/$it")); z.closeEntry() }
        }
        assertEquals(1, ok(check(out.toByteArray(), aside)).pictures)
    }

    @Test fun everythingUnpackedCountsSkippedEntriesToo() = runTest {
        val small = BackupLimits(totalBytes = 1_000_000)
        val bytes = zipWithBig(listOf("backup.json" to goodJson, "pictures/1" to JPEG), "junk.bin", ByteArray(0), 1_000_001)
        refusedWith(TOO_BIG, bytes, small)
        assertEquals(2L * 1024 * 1024 * 1024, BackupLimits().totalBytes)
    }

    @Test fun countAndTextLimits() = runTest {
        val small = BackupLimits(recipes = 2, categories = 1, listItems = 2, longText = 20, text = 10)
        suspend fun over(json: ByteArray) = assertEquals(TOO_BIG, refused(check(zip("backup.json" to json), aside, small)))
        over(backupJson(List(3) { recipeJson(title = "R$it", sourceUrl = null) }))
        over(backupJson(categories = """[{"name":"A","emoji":""},{"name":"B","emoji":""}]"""))
        over(backupJson(listOf(recipeJson(title = "Soup", sourceUrl = null, extra = """"steps":["1","2","3"]"""))))
        over(backupJson(listOf(recipeJson(title = "Soup", sourceUrl = null, extra = """"notes":"${"n".repeat(21)}""""))))
        over(backupJson(listOf(recipeJson(title = "A very long title", sourceUrl = null))))
        over(backupJson(listOf(recipeJson(title = "Soup", sourceUrl = null, extra = """"author":"${"a".repeat(11)}""""))))
        // At the limits it's fine.
        ok(check(zip("backup.json" to backupJson(listOf(recipeJson(title = "Soup", sourceUrl = null, extra = """"notes":"${"n".repeat(20)}","steps":["1","2"]""")))), aside, small))
        assertEquals(500, BackupLimits().listItems)
        assertEquals(10_000, BackupLimits().longText)
        assertEquals(2_000, BackupLimits().text)
        assertEquals(5_000, BackupLimits().recipes)
        assertEquals(500, BackupLimits().categories)
        assertEquals(10_000, BackupLimits().entries)
        assertEquals(20L * 1024 * 1024, BackupLimits().jsonBytes)
        assertEquals(10L * 1024 * 1024, BackupLimits().pictureBytes)
    }

    @Test fun tooManyRecipesStopsBeforeAnyPictureIsRead() = runTest {
        val small = BackupLimits(recipes = 1)
        val json = backupJson(listOf(recipeJson(title = "A", picture = 1), recipeJson(title = "B", sourceUrl = null)))
        val tail = ByteArray(3_000_000).also { kotlin.random.Random(3).nextBytes(it) }
        val bytes = zip("backup.json" to json, "pictures/1" to JPEG + tail)
        val input = CountingStream(ByteArrayInputStream(bytes))
        assertEquals(TOO_BIG, refused(BackupReader.check(input, aside, NOW, small)))
        assertTrue("read ${input.count} of ${bytes.size}", input.count < tail.size / 2)
        assertNothingLeft()
    }

    @Test fun aPictureNumberSharedByTwoRecipesIsDamaged() = runTest {
        // The reviewer's attack: 2000 recipes all naming one 10 MB picture would be copied 2000 times
        // after the commit. The export never writes a number twice, so a file that does is damaged,
        // and that's known before any picture is read.
        val recipes = (1..2000).map { recipeJson(title = "R$it", sourceUrl = null, picture = 1) }
        val bytes = zipWithBig(listOf("backup.json" to backupJson(recipes)), "pictures/1", JPEG, 10L * 1024 * 1024)
        val input = CountingStream(ByteArrayInputStream(bytes))
        assertEquals(DAMAGED, refused(BackupReader.check(input, aside, NOW)))
        assertTrue("read ${input.count} of ${bytes.size}", input.count < bytes.size)
        assertNothingLeft()
        val two = backupJson(listOf(recipeJson(title = "A", sourceUrl = null, picture = 1), recipeJson(title = "B", sourceUrl = null, picture = 1)))
        refusedWith(DAMAGED, zip("backup.json" to two, "pictures/1" to JPEG))
    }

    @Test fun anyEntryNameTwiceIsDamaged() = runTest {
        refusedWith(DAMAGED, rawZip("backup.json" to goodJson, "pictures/1" to JPEG, "junk" to JPEG, "junk" to JPEG))
        refusedWith(DAMAGED, rawZip("backup.json" to goodJson, "pictures/1" to JPEG, "dir/" to ByteArray(0), "dir/" to ByteArray(0)))
        val long = "x".repeat(5_000)
        refusedWith(DAMAGED, rawZip("backup.json" to goodJson, "pictures/1" to JPEG, long to JPEG, long to JPEG))
        // Different names, long or short, are fine.
        assertEquals(1, ok(check(rawZip("backup.json" to goodJson, "pictures/1" to JPEG, long to JPEG, "${long}y" to JPEG, "junk" to JPEG), aside)).pictures)
    }

    @Test fun oddAmountsAndLongEmojiAreFixed() = runTest {
        val json = backupJson(
            listOf(
                recipeJson(
                    title = "A", sourceUrl = null,
                    extra = """"categories":["Soups"],"ingredients":[{"quantity":1000001,"name":"a"},{"quantity":-0.5,"name":"b"},{"quantity":1000000,"name":"c"},{"quantity":0,"name":"d"}]""",
                ),
            ),
            categories = """[{"name":"Dinner","emoji":"${"🍝".repeat(9)}"},{"name":"Family","emoji":"👨‍👩‍👧‍👦"}]""",
        )
        val content = ok(check(zip("backup.json" to json), aside))
        assertEquals(listOf(null, null, 1_000_000.0, 0.0), content.recipes.single().ingredients.map { it.quantity })
        assertEquals(listOf("", "👨‍👩‍👧‍👦", ""), content.categories.map { it.emoji }) // 18 chars is too long; 11 is fine
        assertEquals(1_000_000.0, BackupLimits.MAX_AMOUNT, 0.0)
        assertEquals(16, BackupLimits.EMOJI)
    }

    @Test fun pictureSizesThatCanBeShown() {
        assertNull(BackupLimits.pictureSizeProblem(1080, 1920))
        assertNull(BackupLimits.pictureSizeProblem(8192, 2929)) // 23.99 million pixels
        assertNull(BackupLimits.pictureSizeProblem(1, 1))
        assertEquals("size unknown", BackupLimits.pictureSizeProblem(-1, -1))
        assertEquals("size unknown", BackupLimits.pictureSizeProblem(0, 100))
        assertEquals("size unknown", BackupLimits.pictureSizeProblem(100, 0))
        assertEquals("too large", BackupLimits.pictureSizeProblem(8193, 10))
        assertEquals("too large", BackupLimits.pictureSizeProblem(10, 8193))
        assertEquals("too large", BackupLimits.pictureSizeProblem(30_000, 30_000))
        assertEquals("too large", BackupLimits.pictureSizeProblem(6000, 4001)) // 24,006,000 pixels
        assertNull(BackupLimits.pictureSizeProblem(6000, 4000)) // exactly 24 million
        assertEquals(8192, BackupLimits.PICTURE_SIDE)
        assertEquals(24_000_000L, BackupLimits.PICTURE_PIXELS)
    }

    // --- Pictures ----------------------------------------------------------------------------------

    @Test fun aPictureThatIsReallyTextIsLeftOutButTheRecipeComes() = runTest {
        val json = backupJson(listOf(recipeJson(title = "A", picture = 1), recipeJson(title = "B", sourceUrl = null, picture = 2)))
        val content = ok(check(zip("backup.json" to json, "pictures/1" to "<html>hello</html>".toByteArray(), "pictures/2" to JPEG), aside))
        assertEquals(2, content.recipes.size)
        assertNull(content.recipes[0].picture)
        assertArrayEquals(JPEG, content.recipes[1].picture!!.readBytes())
        assertEquals(1, content.pictures)
        assertEquals(1, aside.listFiles()!!.size) // the text file isn't kept
    }

    @Test fun anEmptyPictureIsLeftOut() = runTest {
        val content = ok(check(zip("backup.json" to goodJson, "pictures/1" to ByteArray(0)), aside))
        assertNull(content.recipes.single().picture)
    }

    @Test fun aPictureTheJsonNamesButTheZipLacksIsDamaged() = runTest {
        refusedWith(DAMAGED, zip("backup.json" to goodJson))
        refusedWith(DAMAGED, zip("backup.json" to goodJson, "pictures/2" to JPEG))
        refusedWith(DAMAGED, zip("backup.json" to backupJson(listOf(recipeJson(picture = -1)))))
    }

    @Test fun picturesNoRecipeNamesAreNotKept() = runTest {
        val content = ok(check(zip("backup.json" to goodJson, "pictures/1" to JPEG, "pictures/7" to JPEG), aside))
        assertEquals(1, content.pictures)
        assertEquals(1, aside.listFiles()!!.size)
    }

    // --- JSON --------------------------------------------------------------------------------------

    @Test fun aNewerVersion() = runTest {
        refusedWith(TOO_NEW, zip("backup.json" to backupJson(version = "2")))
        // A newer version may change anything else: it's still "too new", not "damaged".
        refusedWith(TOO_NEW, zip("backup.json" to """{"format":"cookinstash-backup","version":3,"recipes":"elsewhere"}""".toByteArray()))
    }

    @Test fun wrongTypesMissingFieldsAndBrokenJsonAreDamaged() = runTest {
        val broken = listOf(
            """{"format":"cookinstash-backup","version":1,"createdAt":1,"categories":[],"recipes":{}}""",
            """{"format":"cookinstash-backup","version":"1","createdAt":1,"categories":[],"recipes":[]}""",
            """{"format":"cookinstash-backup","version":0,"createdAt":1,"categories":[],"recipes":[]}""",
            """{"format":"cookinstash-backup","version":1,"createdAt":1,"categories":[]}""",
            """{"format":"cookinstash-backup","version":1,"createdAt":1,"categories":[],"recipes":[""",
            """{"format":"cookinstash-backup","version":1,""",
            """[1,2,3]""",
            """not json at all""",
            "",
        ).map { it.toByteArray() } + listOf(
            backupJson(listOf(recipeJson(extra = """"servings":"four""""))),
            backupJson(listOf(recipeJson(extra = """"servings":4.5"""))),
            backupJson(listOf(recipeJson(extra = """"steps":"Boil.""""))),
            backupJson(listOf(recipeJson(extra = """"ingredients":[{"quantity":1}]"""))),
            backupJson(listOf(recipeJson(extra = """"picture":"1""""))),
            backupJson(listOf("""{"servings":4}""")),
            backupJson(categories = """[{"emoji":"x"}]"""),
            backupJson(categories = """["Dinner"]"""),
        )
        for (json in broken) {
            assertEquals(String(json), DAMAGED, refused(check(zip("backup.json" to json), aside)))
        }
        assertNothingLeft()
    }

    @Test fun unknownFieldsAreIgnored() = runTest {
        val json = """{"format":"cookinstash-backup","version":1,"createdAt":1,"future":{"a":[1,2]},"categories":[{"name":"Soups","emoji":"🍲","color":"red"}],
            "recipes":[${recipeJson(extra = """"rating":5,"thumbnailUrl":"https://evil.tld/x.jpg","platform":"youtube"""")}]}"""
        val content = ok(check(zip("backup.json" to json.toByteArray()), aside))
        assertEquals("Soups", content.categories.single().name)
        assertEquals("youtube", content.recipes.single().platform) // from the link, not from the file
    }

    @Test fun veryDeepNestingNeverCrashes() = runTest {
        val depth = 200_000
        val deep = "[".repeat(depth) + "]".repeat(depth)
        val deepObject = "{\"a\":".repeat(depth) + "1" + "}".repeat(depth)
        val cases = listOf(
            deep,
            """{"format":"cookinstash-backup","version":1,"x":$deep}""",
            """{"format":"cookinstash-backup","version":1,"createdAt":1,"categories":[],"recipes":[],"x":$deepObject}""",
            """{"format":"cookinstash-backup","version":1,"createdAt":1,"categories":[],"recipes":$deep}""",
            """{"format":$deep,"version":1}""",
            """{"format":"cookinstash-backup","version":1,"createdAt":1,"categories":[],"recipes":[${recipeJson(extra = "\"notes\":$deepObject")}]}""",
        )
        for (json in cases) {
            val result = check(zip("backup.json" to json.toByteArray()), aside)
            assertTrue(json.take(60), result is BackupCheck.Refused || result is BackupCheck.Ok)
        }
        assertEquals(DAMAGED, refused(check(zip("backup.json" to cases[3].toByteArray()), aside)))
        assertNothingLeft()
    }

    @Test fun onlyWebLinksAreKept() = runTest {
        val links = listOf("file:///data/data/com.sabri.recipes/shared_prefs/settings.xml", "content://media/external/1", "javascript:alert(1)", "intent://x#Intent;scheme=http;end", "ftp://example.com/x", "  ")
        val json = backupJson(links.mapIndexed { i, l -> recipeJson(title = "R$i", sourceUrl = l) } + recipeJson(title = "Web", sourceUrl = "HTTPS://www.TikTok.com/@a/video/1"))
        val content = ok(check(zip("backup.json" to json), aside))
        assertEquals(links.size + 1, content.recipes.size)
        for (r in content.recipes.dropLast(1)) {
            assertNull(r.title, r.sourceUrl)
            assertNull(r.title, r.platform)
        }
        assertEquals("HTTPS://www.TikTok.com/@a/video/1", content.recipes.last().sourceUrl)
        assertEquals("tiktok", content.recipes.last().platform)
    }

    @Test fun oddValuesAreFixed() = runTest {
        val json = backupJson(
            listOf(
                recipeJson(title = "   ", extra = """"servings":0,"prepMinutes":-5,"cookMinutes":-1,"createdAt":0"""),
                recipeJson(title = "B", sourceUrl = null, extra = """"servings":-2,"createdAt":4070908800000"""),
                recipeJson(title = "C", sourceUrl = null, extra = """"createdAt":946684799999,"ingredients":[{"section":" ","quantity":1e999,"unit":"","name":"salt","note":""},{"section":null,"quantity":-1e999,"unit":null,"name":"x","note":null}]"""),
                recipeJson(title = "D", sourceUrl = null, extra = """"createdAt":946684800000,"prepMinutes":0"""),
            ),
        )
        val r = ok(check(zip("backup.json" to json), aside)).recipes
        assertEquals("Untitled recipe", r[0].title)
        assertNull(r[0].servings)
        assertNull(r[0].prepMinutes)
        assertNull(r[0].cookMinutes)
        assertEquals(NOW, r[0].createdAt) // 1970
        assertNull(r[1].servings)
        assertEquals(NOW, r[1].createdAt) // 2099
        assertEquals(NOW, r[2].createdAt) // a moment before 2000
        assertEquals(ImportIngredient(null, null, null, "salt", null), r[2].ingredients[0])
        assertNull(r[2].ingredients[1].quantity)
        assertEquals(946_684_800_000L, r[3].createdAt) // 2000-01-01 itself is fine
        assertEquals(0, r[3].prepMinutes)
    }

    @Test fun recipeCategoriesTheFileDoesntListBecomeCategoriesToo() = runTest {
        val json = backupJson(
            listOf(recipeJson(extra = """"categories":["Soups","dinner"," ","Soups"]""")),
            categories = """[{"name":"Dinner","emoji":"🍝"},{"name":"dinner","emoji":"x"},{"name":"  ","emoji":""}]""",
        )
        val content = ok(check(zip("backup.json" to json), aside))
        assertEquals(listOf(ImportCategory("Dinner", "🍝"), ImportCategory("Soups", "")), content.categories)
        assertEquals(listOf("Soups", "dinner"), content.recipes.single().categories)
    }

    private class CountingStream(input: InputStream) : FilterInputStream(input) {
        var count = 0L
        override fun read(): Int = super.read().also { if (it >= 0) count++ }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count += it }
    }
}
