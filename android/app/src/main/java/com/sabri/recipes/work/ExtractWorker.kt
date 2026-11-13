package com.sabri.recipes.work

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.await
import androidx.work.workDataOf
import com.sabri.recipes.RecipeApp
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.domain.ImportStage
import com.sabri.recipes.domain.UrlParser
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Imports a shared link in the background, so the extraction keeps running when the user goes back
 * to TikTok/Instagram right after sharing. Shows "Getting recipe…" while it runs and a
 * "Recipe ready" / "Couldn't get the recipe" notification when nobody is watching the result.
 */
class ExtractWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val workName get() = inputData.getString(KEY_NAME).orEmpty()

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo()

    private fun foregroundInfo(): ForegroundInfo {
        val notification = Notifications.progress(applicationContext)
        val id = Notifications.progressId(workName)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notification)
        }
    }

    override suspend fun doWork(): Result {
        val text = inputData.getString(KEY_TEXT) ?: return Result.failure()
        try {
            setForeground(foregroundInfo())
        } catch (e: IllegalStateException) {
            // Android 12+ may refuse a foreground service from the background; the expedited job still runs.
            Log.w(TAG, "running without foreground notification: ${e.message}")
        }
        val app = applicationContext as RecipeApp
        val repo = app.repository
        return try {
            val id = repo.existingFor(text)
                ?: repo.importFromLink(text) { stage -> setProgress(workDataOf(KEY_STAGE to stage.number)) }
            if (shouldNotify(app)) {
                val title = repo.getRecipe(id)?.recipe?.title ?: "your recipe"
                Notifications.ready(applicationContext, workName, id, title)
            }
            Result.success(workDataOf(KEY_RECIPE_ID to id))
        } catch (e: ExtractException) {
            if (shouldNotify(app)) {
                Notifications.failed(applicationContext, workName, UrlParser.findUrl(text), e.message)
            }
            // The detail is for the Details section on the Add screen only, never the notification.
            Result.failure(
                workDataOf(KEY_ERROR_CODE to e.code, KEY_ERROR_MESSAGE to e.message, KEY_ERROR_DETAIL to e.detail),
            )
        }
    }

    /** Notify unless the Add screen is open and watching this very import. */
    private fun shouldNotify(app: RecipeApp) = !app.isInForeground || !ExtractWork.isWatched(workName)

    companion object {
        private const val TAG = "ExtractWorker"
        const val KEY_TEXT = "text"
        const val KEY_NAME = "name"
        const val KEY_RECIPE_ID = "recipe_id"
        const val KEY_ERROR_CODE = "error_code"
        const val KEY_ERROR_MESSAGE = "error_message"
        const val KEY_ERROR_DETAIL = "error_detail"
        /** Progress: the current [com.sabri.recipes.domain.ImportStage.number]. */
        const val KEY_STAGE = "stage"
    }
}

/** Enqueues and observes [ExtractWorker] runs. One run per (cleaned) link, so a double share runs once. */
object ExtractWork {
    private val watched: MutableSet<String> = ConcurrentHashMap.newKeySet()

    /** The run to wait for: its unique [name] (one per link) and its exact [id]. */
    data class Run(val name: String, val id: UUID)

    fun uniqueName(sharedText: String): String =
        "extract:" + (UrlParser.findUrl(sharedText)?.let(UrlParser::cleanUrl) ?: sharedText.trim())

    /** Starts the import, or joins the one already running for the same link. */
    suspend fun enqueue(context: Context, sharedText: String): Run {
        val wm = WorkManager.getInstance(context)
        val name = uniqueName(sharedText)
        val request = OneTimeWorkRequestBuilder<ExtractWorker>()
            .setInputData(workDataOf(ExtractWorker.KEY_TEXT to sharedText, ExtractWorker.KEY_NAME to name))
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .build()
        // KEEP: if this link is already being imported, don't start a second run.
        wm.enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, request).await()
        // Watch the run that's actually going: the one kept by KEEP, otherwise ours. Never an old
        // finished run of the same link (that would show its stale result).
        val running = wm.getWorkInfosForUniqueWork(name).await().firstOrNull { !it.state.isFinished }
        return Run(name, running?.id ?: request.id)
    }

    /**
     * Waits for [run] to finish while marking it as watched (so the worker skips its notification).
     * [onStage] gets each progress stage the worker reports on the way.
     */
    suspend fun awaitResult(context: Context, run: Run, onStage: (ImportStage) -> Unit = {}): WorkInfo {
        watched.add(run.name)
        try {
            return WorkManager.getInstance(context).getWorkInfoByIdFlow(run.id)
                .filterNotNull()
                .onEach { info -> ImportStage.fromNumber(info.progress.getInt(ExtractWorker.KEY_STAGE, 0))?.let(onStage) }
                .first { it.state.isFinished }
        } finally {
            watched.remove(run.name)
        }
    }

    fun isWatched(name: String) = name in watched
}
