package com.sabri.recipes.data

import com.sabri.recipes.data.local.PostReader
import com.sabri.recipes.data.local.folderSize
import com.sabri.recipes.data.local.guardDownload
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.data.model.IngredientDto
import com.sabri.recipes.data.model.SourceContent
import com.sabri.recipes.data.remote.ExtractedRecipe
import com.sabri.recipes.data.remote.RecipeAi
import com.sabri.recipes.domain.ImportStage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class LocalExtractorTest {
    private lateinit var cacheDir: File
    private lateinit var reader: FakeReader
    private lateinit var ai: FakeAi
    private lateinit var extractor: LocalExtractor

    private val good = recipe(isRecipe = true, ingredients = 3, confidence = "high")
    private val weak = recipe(isRecipe = true, ingredients = 1, confidence = "low")
    private val none = recipe(isRecipe = false, ingredients = 0, confidence = "low")

    @Before fun setUp() {
        cacheDir = Files.createTempDirectory("extract-test").toFile().apply { deleteOnExit() }
        reader = FakeReader()
        ai = FakeAi()
        extractor = LocalExtractor(reader, ai, cacheDir, log = {})
    }

    @Test fun goodCaptionSkipsTheVideoPass() = runBlocking<Unit> {
        reader.platform = "tiktok"
        reader.downloadHangs = true // proves the parallel download is cancelled, not awaited
        ai.caption = good

        val dto = extractor.extract("Look https://www.tiktok.com/@chef/video/1?is_from_webapp=1")

        assertEquals("Recipe", dto.title)
        assertEquals("tiktok", dto.source!!.platform)
        assertEquals(0, ai.youtubeCalls + ai.videoFileCalls)
        assertEquals(listOf("https://www.tiktok.com/@chef/video/1"), reader.infoUrls) // tracking params removed
        assertNoTempFiles()
    }

    @Test fun badCaptionOnYoutubeWatchesByUrl() = runBlocking<Unit> {
        reader.platform = "youtube"
        ai.caption = weak
        ai.video = good

        val dto = extractor.extract("https://youtu.be/abc?si=xyz")

        assertEquals(1, ai.youtubeCalls)
        assertEquals(0, ai.videoFileCalls)
        assertEquals(0, reader.downloads)
        assertEquals(3, dto.ingredients.size)
    }

    @Test fun badCaptionOnTiktokDownloadsWatchesAndDeletesTheVideo() = runBlocking<Unit> {
        reader.platform = "tiktok"
        ai.caption = none
        ai.video = good

        val dto = extractor.extract("https://www.tiktok.com/@chef/video/1")

        assertEquals(1, reader.downloads)
        assertEquals(1, ai.videoFileCalls)
        assertTrue("the AI got a real file", ai.lastVideoExisted)
        assertFalse("the video is deleted afterwards", reader.lastFile!!.exists())
        assertEquals(3, dto.ingredients.size)
        assertNoTempFiles()
    }

    @Test fun downloadFailsAndNoRecipeIsNoRecipeInText() = runBlocking<Unit> {
        reader.platform = "instagram"
        reader.downloadFails = true
        ai.caption = none

        expectCode("no_recipe_in_text") { extractor.extract("https://www.instagram.com/reel/abc/") }
        assertEquals(0, ai.videoFileCalls)
        assertNoTempFiles()
    }

    @Test fun downloadFailsButCaptionHadARecipeKeepsIt() = runBlocking<Unit> {
        reader.platform = "instagram"
        reader.downloadFails = true
        ai.caption = weak

        val dto = extractor.extract("https://www.instagram.com/reel/abc/")
        assertEquals(1, dto.ingredients.size)
    }

    // The real guard around a download that never moves, with a clock that doesn't wait.

    @Test fun stuckDownloadButCaptionHadARecipeKeepsIt() = runBlocking<Unit> {
        reader.platform = "tiktok"
        reader.downloadStuck = true
        ai.caption = weak

        val dto = withTimeout(2_000) { extractor.extract("https://www.tiktok.com/@chef/video/1") }

        assertEquals(1, dto.ingredients.size)
        assertEquals(0, ai.videoFileCalls)
        assertNoTempFiles()
    }

    @Test fun stuckDownloadAndNoRecipeIsNoRecipeInText() = runBlocking<Unit> {
        reader.platform = "tiktok"
        reader.downloadStuck = true
        ai.caption = none

        val e = expectCode("no_recipe_in_text") { withTimeout(2_000) { extractor.extract("https://www.tiktok.com/@chef/video/1") } }

        assertEquals(
            "No recipe in the caption and the video couldn't be downloaded. You can paste the recipe text instead.",
            e.message,
        )
        assertNoTempFiles()
    }

    @Test fun cancelledImportStaysACancelAndLeavesNoFolder() = runBlocking<Unit> {
        reader.platform = "tiktok"
        reader.downloadHangs = true
        ai.caption = none
        var error: Throwable? = null
        val job = launch {
            try {
                extractor.extract("https://www.tiktok.com/@chef/video/1")
            } catch (e: Throwable) {
                error = e
                throw e
            }
        }
        while (reader.downloads == 0) yield()

        job.cancelAndJoin()

        assertTrue("was $error", error is CancellationException)
        assertNoTempFiles()
    }

    @Test fun youtubeVideoPassFailingKeepsTheCaptionRecipe() = runBlocking<Unit> {
        for (code in listOf("bad_model", "llm_error")) {
            reader.platform = "youtube"
            ai.caption = weak
            ai.youtubeError = ExtractException(code, "model wasn't found", detail = "HTTP 404 · NOT_FOUND · video")

            val dto = extractor.extract("https://youtu.be/abc")

            assertEquals(1, dto.ingredients.size)
        }
        assertEquals(2, ai.youtubeCalls)
    }

    @Test fun youtubeVideoPassFailingWithoutCaptionRecipeKeepsTheDetail() = runBlocking<Unit> {
        reader.platform = "youtube"
        ai.caption = none
        ai.youtubeError = ExtractException("bad_model", "model wasn't found", detail = "HTTP 400 · INVALID_ARGUMENT · video")

        val e = expectCode("no_recipe_in_text") { extractor.extract("https://youtu.be/abc") }

        assertEquals("HTTP 400 · INVALID_ARGUMENT · video", e.detail)
        assertTrue(e.message, "YouTube" in e.message)
    }

    @Test fun youtubeVideoPassBusyPassesThrough() = runBlocking<Unit> {
        reader.platform = "youtube"
        ai.caption = weak
        ai.youtubeError = ExtractException("busy", "Gemini is overloaded right now.", detail = "HTTP 503")

        expectCode("busy") { extractor.extract("https://youtu.be/abc") }
    }

    // ── progress stages ────────────────────────────────────────────────────────

    private suspend fun stagesOf(text: String): List<ImportStage> {
        val stages = mutableListOf<ImportStage>()
        extractor.extract(text) { stages += it }
        return stages
    }

    @Test fun youtubeStage1EndsWhenThePostIsRead() = runBlocking<Unit> {
        reader.platform = "youtube"
        ai.caption = good
        assertEquals(listOf(ImportStage.READING, ImportStage.GEMINI, ImportStage.SAVING), stagesOf("https://youtu.be/abc"))
    }

    @Test fun tiktokWithAGoodCaptionNeverWaitsForTheVideo() = runBlocking<Unit> {
        reader.platform = "tiktok"
        reader.downloadHangs = true
        ai.caption = good
        assertEquals(listOf(ImportStage.READING, ImportStage.SAVING), stagesOf("https://www.tiktok.com/@chef/video/1"))
    }

    @Test fun tiktokVideoPassGoesThroughAllStages() = runBlocking<Unit> {
        reader.platform = "tiktok"
        ai.caption = none
        ai.video = good
        assertEquals(listOf(ImportStage.READING, ImportStage.GEMINI, ImportStage.SAVING), stagesOf("https://www.tiktok.com/@chef/video/1"))
    }

    @Test fun aFailedImportStopsAtItsStage() = runBlocking<Unit> {
        reader.platform = "youtube"
        ai.caption = none
        ai.video = none
        val stages = mutableListOf<ImportStage>()
        expectCode("no_recipe") { extractor.extract("https://youtu.be/abc") { stages += it } }
        assertEquals(listOf(ImportStage.READING, ImportStage.GEMINI), stages)
    }

    @Test fun noRecipeAnywhereIsNoRecipe() = runBlocking<Unit> {
        reader.platform = "youtube"
        ai.caption = none
        ai.video = none
        expectCode("no_recipe") { extractor.extract("https://youtu.be/abc") }
    }

    @Test fun ytDlpFailureUpdatesOnceAndRetriesOnce() = runBlocking<Unit> {
        reader.platform = "youtube"
        reader.infoFailures = 1
        reader.updateInstallsNewVersion = true
        ai.caption = good

        extractor.extract("https://youtu.be/abc")

        assertEquals(1, reader.updates)
        assertEquals(2, reader.infoUrls.size)
    }

    @Test fun ytDlpFailureWithNothingToUpdateGivesUp() = runBlocking<Unit> {
        reader.infoFailures = 5
        reader.updateInstallsNewVersion = false

        expectCode("fetch_failed") { extractor.extract("https://youtu.be/abc") }
        assertEquals(1, reader.updates)
        assertEquals(1, reader.infoUrls.size)
    }

    @Test fun ytDlpFailingAgainAfterUpdateNeverLoops() = runBlocking<Unit> {
        reader.infoFailures = 5
        reader.updateInstallsNewVersion = true

        expectCode("fetch_failed") { extractor.extract("https://youtu.be/abc") }
        assertEquals(1, reader.updates)
        assertEquals(2, reader.infoUrls.size)
    }

    @Test fun noLinkIsFetchFailed() = runBlocking<Unit> {
        expectCode("fetch_failed") { extractor.extract("just words") }
        assertEquals(0, reader.infoUrls.size)
    }

    @Test fun pastedText() = runBlocking<Unit> {
        ai.caption = good
        val dto = extractor.extractText("Pancakes: 250 g flour, 2 eggs, 500 ml milk")
        assertEquals(null, dto.source)
        assertEquals("other", ai.lastSource!!.platform)
    }

    @Test fun pastedTextWithoutRecipe() = runBlocking<Unit> {
        ai.caption = none
        expectCode("no_recipe_in_text") { extractor.extractText("Follow me for more videos!") }
        expectCode("no_recipe_in_text") { extractor.extractText("hi") }
    }

    private fun assertNoTempFiles() =
        assertEquals("temp folder cleaned up", emptyList<String>(), cacheDir.list()!!.toList())

    private suspend fun expectCode(code: String, block: suspend () -> Unit): ExtractException {
        try {
            block()
        } catch (e: ExtractException) {
            assertEquals(code, e.code)
            return e
        }
        fail("expected ExtractException $code")
        throw AssertionError()
    }

    private fun recipe(isRecipe: Boolean, ingredients: Int, confidence: String) = ExtractedRecipe(
        isRecipe = isRecipe, title = "Recipe",
        ingredients = List(ingredients) { IngredientDto(name = "ingredient $it") },
        confidence = confidence,
    )

    private class FakeReader : PostReader {
        var platform = "tiktok"
        var infoFailures = 0
        var updateInstallsNewVersion = false
        var downloadFails = false
        var downloadHangs = false
        var downloadStuck = false
        val infoUrls = mutableListOf<String>()
        var downloads = 0
        var updates = 0
        var lastFile: File? = null

        override suspend fun info(url: String): SourceContent {
            infoUrls += url
            if (infoFailures-- > 0) throw ExtractException("fetch_failed", "Couldn't read that post: broken")
            return SourceContent(platform, url, "Title", "caption", "chef", null)
        }

        override suspend fun downloadVideo(url: String, dir: File): File {
            downloads++
            dir.mkdirs()
            val file = File(dir, "video.mp4").apply { writeBytes(ByteArray(100)) }
            lastFile = file
            if (downloadHangs) awaitCancellation()
            if (downloadStuck) {
                var clock = 0L
                guardDownload(80L * 1024 * 1024, { folderSize(dir) }, { clock }, { clock += it; yield() }, {}) { awaitCancellation() }
            }
            if (downloadFails) throw ExtractException("fetch_failed", "Couldn't download the video: blocked")
            return file
        }

        override suspend fun update(): Boolean {
            updates++
            return updateInstallsNewVersion
        }
    }

    private class FakeAi : RecipeAi {
        var caption: ExtractedRecipe = ExtractedRecipe()
        var video: ExtractedRecipe = ExtractedRecipe()
        var youtubeCalls = 0
        var videoFileCalls = 0
        var lastVideoExisted = false
        var lastSource: SourceContent? = null
        var youtubeError: ExtractException? = null

        override suspend fun extractFromText(src: SourceContent): ExtractedRecipe {
            lastSource = src
            return caption
        }

        override suspend fun extractFromYoutube(src: SourceContent): ExtractedRecipe {
            youtubeCalls++
            youtubeError?.let { throw it }
            return video
        }

        override suspend fun extractFromVideoFile(src: SourceContent, file: File): ExtractedRecipe {
            videoFileCalls++
            lastVideoExisted = file.exists()
            return video
        }
    }
}
