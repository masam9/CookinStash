package com.sabri.recipes.data

import android.util.Log
import com.sabri.recipes.data.local.PostReader
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.data.model.RecipeDto
import com.sabri.recipes.data.model.SourceContent
import com.sabri.recipes.data.model.SourceDto
import com.sabri.recipes.data.remote.ExtractedRecipe
import com.sabri.recipes.data.remote.RecipeAi
import com.sabri.recipes.domain.ImportStage
import com.sabri.recipes.domain.StageReporter
import com.sabri.recipes.domain.UrlParser
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Turns a shared link into a recipe, entirely on the phone (port of the old backend's main.py).
 *
 * 1. Read the caption with yt-dlp (fast, cheap) and ask Gemini.
 * 2. Not good enough? Let Gemini watch the video: YouTube by URL, TikTok/Instagram as a downloaded
 *    file. For those the download already starts in parallel with step 1.
 */
class LocalExtractor(
    private val reader: PostReader,
    private val ai: RecipeAi,
    private val cacheDir: File,
    private val log: (String) -> Unit = { Log.i(TAG, it) },
) {
    /**
     * [onStage] follows the import for the progress screen: [ImportStage.READING] until the post is
     * read (TikTok/Instagram: and the video is downloaded, or not needed), [ImportStage.GEMINI]
     * while Gemini works on it, [ImportStage.SAVING] once the recipe is final.
     */
    suspend fun extract(sharedText: String, onStage: suspend (ImportStage) -> Unit = {}): RecipeDto = coroutineScope {
        val stages = StageReporter(onStage)
        stages.reach(ImportStage.READING)
        val started = now()
        val url = UrlParser.findUrl(sharedText)?.let(UrlParser::cleanUrl)
            ?: throw ExtractException("fetch_failed", "No link found in the shared text.")

        val src = timed("yt-dlp info") { readInfo(url) }
        // YouTube: Gemini watches the URL itself, so reading the post info is all of step 1.
        if (src.platform == "youtube") stages.reach(ImportStage.GEMINI)
        val workDir = File(cacheDir, "$IMPORT_FOLDER_PREFIX${UUID.randomUUID()}")
        var download: Deferred<Result<File>>? = null
        try {
            // TikTok/Instagram: start downloading while the caption is being read; cancelled if not needed.
            if (src.platform != "youtube") {
                download = async {
                    runCatching { timed("download") { reader.downloadVideo(src.url, workDir) } }
                        .also { if (it.isSuccess) stages.reach(ImportStage.GEMINI) }
                }
            }

            var recipe = timed("caption pass") { ai.extractFromText(src) }
            log("caption pass: is_recipe=${recipe.isRecipe} ingredients=${recipe.ingredients.size} confidence=${recipe.confidence}")

            if (goodEnough(recipe)) {
                download?.cancelAndJoin()
            } else {
                log("caption not enough, watching the video (${src.platform})")
                if (download == null) {
                    recipe = watchYoutube(src, captionRecipe = recipe)
                } else {
                    val file = download.await().getOrElse { e ->
                        log("video download failed: ${(e as? ExtractException)?.message ?: e.javaClass.simpleName}")
                        if (!recipe.isRecipe) {
                            throw ExtractException(
                                "no_recipe_in_text",
                                "No recipe in the caption and the video couldn't be downloaded. " +
                                    "You can paste the recipe text instead.",
                            )
                        }
                        null
                    }
                    if (file != null) {
                        recipe = timed("video pass (${file.length() / 1024} KB)") { ai.extractFromVideoFile(src, file) }
                    }
                }
            }

            if (!recipe.isRecipe) {
                throw ExtractException(
                    "no_recipe",
                    "Couldn't find a recipe in this post. You can paste the recipe text instead.",
                )
            }
            stages.reach(ImportStage.SAVING)
            log("total: ${now() - started} ms")
            recipe.toRecipeDto(SourceDto(src.platform, src.url, src.author, src.thumbnail))
        } finally {
            // Make sure yt-dlp has stopped writing before the folder (and the video) is deleted.
            withContext(NonCancellable) {
                download?.cancelAndJoin()
                workDir.deleteRecursively()
            }
        }
    }

    /**
     * The YouTube video pass. The caption pass has just worked, so the key and the model are fine:
     * a `bad_model` / `llm_error` here is about the video (e.g. Gemini can't watch it). Keep the
     * caption recipe if there is one, otherwise offer pasting the text. Other errors (busy, key,
     * network, location) are the real cause and pass through.
     */
    private suspend fun watchYoutube(src: SourceContent, captionRecipe: ExtractedRecipe): ExtractedRecipe = try {
        timed("video pass (YouTube URL)") { ai.extractFromYoutube(src) }
    } catch (e: ExtractException) {
        if (e.code != "bad_model" && e.code != "llm_error") throw e
        log("YouTube video pass failed (${e.code}): ${e.detail ?: e.message}")
        if (!captionRecipe.isRecipe) {
            throw ExtractException(
                "no_recipe_in_text",
                "No recipe in the caption, and Gemini couldn't watch this YouTube video. " +
                    "You can paste the recipe text instead.",
                detail = e.detail,
            )
        }
        log("keeping the caption recipe")
        captionRecipe
    }

    /** Fallback when the link can't be read: the user pastes the caption / recipe text. */
    suspend fun extractText(text: String): RecipeDto {
        val trimmed = text.trim()
        if (trimmed.length > MAX_TEXT) {
            throw ExtractException("text_too_long", "That text is too long (max 20,000 characters).")
        }
        if (trimmed.length < MIN_TEXT) {
            throw ExtractException("no_recipe_in_text", "Couldn't find a recipe in that text.")
        }
        val src = SourceContent(platform = "other", url = "", title = null, description = trimmed, author = null, thumbnail = null)
        val recipe = timed("text pass") { ai.extractFromText(src) }
        if (!recipe.isRecipe) throw ExtractException("no_recipe_in_text", "Couldn't find a recipe in that text.")
        return recipe.toRecipeDto(null)
    }

    /**
     * Sites change often and break yt-dlp until it's updated. On a `fetch_failed`, update yt-dlp once
     * and, if a newer version was installed, try once more. Never loops.
     */
    private suspend fun readInfo(url: String): SourceContent = try {
        reader.info(url)
    } catch (e: ExtractException) {
        if (e.code != "fetch_failed") throw e
        log("yt-dlp couldn't read the post; updating yt-dlp once")
        val updated = try {
            timed("yt-dlp update") { reader.update() }
        } catch (u: ExtractException) {
            false
        }
        if (!updated) throw e
        log("yt-dlp updated, retrying once")
        reader.info(url)
    }

    private suspend fun <T> timed(step: String, block: suspend () -> T): T {
        val t0 = now()
        try {
            return block()
        } finally {
            log("$step: ${now() - t0} ms")
        }
    }

    private fun now() = System.currentTimeMillis()

    companion object {
        private const val TAG = "Extract"
        private const val MIN_TEXT = 10 // same limits as the backend's ExtractTextRequest
        private const val MAX_TEXT = 20_000

        /** Same rule as `_good_enough` in main.py. */
        fun goodEnough(r: ExtractedRecipe): Boolean =
            r.isRecipe && r.ingredients.size >= 2 && r.confidence != "low"
    }
}
