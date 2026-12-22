package com.sabri.recipes.work

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import com.sabri.recipes.RecipeApp
import com.sabri.recipes.data.PictureAttempts
import com.sabri.recipes.data.PictureStore
import com.sabri.recipes.data.db.PictureSource
import com.sabri.recipes.domain.UrlParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Gets the pictures of recipes that don't have one on the phone yet: older recipes from before
 * pictures were kept, and ones whose download failed during the import. Runs once per app start,
 * when there's internet.
 */
class PictureSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as RecipeApp
        return try {
            val recipes = app.database.recipeDao().pictureSources()
            val sync = PictureSync(
                store = app.pictures,
                attempts = PictureAttempts(File(app.noBackupFilesDir, "picture_attempts.json")),
                fromCache = { id, url -> copyFromImageCache(app, id, url) },
                freshLink = { sourceUrl -> app.ytDlp.infoWithoutGeneric(sourceUrl).thumbnail },
            )
            sync.run(recipes) { isStopped }
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "picture sync failed (${e.javaClass.simpleName})")
            Result.retry()
        }
    }

    /** Coil keeps network pictures in its disk cache under their link. Copies one if it's still there. */
    @OptIn(ExperimentalCoilApi::class)
    private suspend fun copyFromImageCache(app: RecipeApp, id: Long, url: String): Boolean {
        val snapshot = withContext(Dispatchers.IO) { app.imageLoader.diskCache?.openSnapshot(url) } ?: return false
        return snapshot.use { app.pictures.importFrom(id, it.data.toFile()) }
    }

    companion object {
        private const val TAG = "PictureSync"
        private const val WORK_NAME = "picture-sync"

        /** Queues one run. A run that's already queued or running is kept. */
        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<PictureSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
        }
    }
}

/**
 * One run of the picture sync, one recipe after the other. For every recipe without a picture file
 * that isn't resting (see [PictureAttempts]), it tries in order:
 * 1. Coil's disk cache ([fromCache]): saves pictures whose link is already dead but which were shown before.
 * 2. The saved link.
 * 3. A fresh link from the post ([freshLink], yt-dlp reading the post only): at most [maxLookups] per
 *    run, [lookupGapMs] apart, so Instagram doesn't rate-limit the user. The new link is never saved.
 *    Only for posts on YouTube, TikTok and Instagram ([UrlParser.platformOf]): links can come from an
 *    imported backup file, and yt-dlp must never be sent to a server a file chose.
 * Recipes with nothing to try (typed in by hand, or a post on another site without a picture link) are
 * skipped.
 */
class PictureSync(
    private val store: PictureStore,
    private val attempts: PictureAttempts,
    private val fromCache: suspend (id: Long, url: String) -> Boolean,
    private val freshLink: suspend (sourceUrl: String) -> String?,
    private val maxLookups: Int = 20,
    private val lookupGapMs: Long = 2_000,
) {
    /** What a run did, for the log and the tests. */
    data class Outcome(val saved: Int, val failed: Int, val lookups: Int)

    suspend fun run(recipes: List<PictureSource>, isStopped: () -> Boolean): Outcome {
        val ids = recipes.mapTo(HashSet()) { it.id }
        store.deleteOrphans(ids)
        attempts.keepOnly(ids)

        var saved = 0
        var failed = 0
        var lookups = 0
        for (recipe in recipes) {
            if (isStopped()) break
            if (store.fileFor(recipe.id) != null) continue
            val link = recipe.thumbnailUrl?.takeIf { PictureStore.isWebLink(it) }
            val post = recipe.sourceUrl?.takeIf { UrlParser.platformOf(it) in LOOKUP_PLATFORMS }
            if (link == null && post == null) continue
            if (!attempts.shouldTry(recipe.id)) continue

            var got = link != null && quietly { fromCache(recipe.id, link) }
            if (!got && link != null) got = store.download(recipe.id, link)
            var triedAll = true
            if (!got && post != null) {
                if (lookups >= maxLookups) {
                    triedAll = false // the rest waits for the next start, without counting as a failure
                } else {
                    if (lookups > 0) delay(lookupGapMs)
                    lookups++
                    val fresh = quietlyOrNull { freshLink(post) }
                    if (fresh != null && PictureStore.isWebLink(fresh)) got = store.download(recipe.id, fresh)
                }
            }
            when {
                got -> { attempts.succeeded(recipe.id); saved++ }
                triedAll -> { attempts.failed(recipe.id); failed++ }
            }
        }
        if (saved > 0 || failed > 0) Log.i(TAG, "pictures: $saved saved, $failed not found, $lookups posts read")
        return Outcome(saved, failed, lookups)
    }

    private suspend fun quietly(block: suspend () -> Boolean): Boolean = quietlyOrNull(block) ?: false

    private suspend fun <T> quietlyOrNull(block: suspend () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private companion object {
        const val TAG = "PictureSync"

        /** The only sites whose posts yt-dlp reads for a fresh picture link. */
        val LOOKUP_PLATFORMS = setOf("youtube", "tiktok", "instagram")
    }
}
