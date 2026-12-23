package com.sabri.recipes

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.util.Log
import com.sabri.recipes.data.CheckedIngredients
import com.sabri.recipes.data.LocalExtractor
import com.sabri.recipes.data.PictureStore
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.Settings
import com.sabri.recipes.data.backup.BackupController
import com.sabri.recipes.data.db.AppDatabase
import com.sabri.recipes.data.deleteImportLeftovers
import com.sabri.recipes.data.local.YtDlp
import com.sabri.recipes.data.remote.GeminiClient
import com.sabri.recipes.data.remote.UploadCleanup
import com.sabri.recipes.data.remote.UploadNote
import com.sabri.recipes.ui.home.HomeTitleMemory
import com.sabri.recipes.work.Notifications
import com.sabri.recipes.work.PictureSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/** Manual dependency container; screens grab what they need from here. */
class RecipeApp : Application() {
    /** Lives as long as the process; for background work that isn't tied to a screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings by lazy { Settings(this) }
    val database by lazy { AppDatabase.build(this) }
    val ytDlp by lazy { YtDlp(this) }
    /** When the last big video upload to Google started (see UploadCleanup). */
    private val uploadNote by lazy { UploadNote.on(this) }
    val gemini by lazy {
        GeminiClient(
            apiKey = { settings.geminiApiKey },
            model = { settings.effectiveModel },
            // Google retired the model in use: keep the replacement, and tell the user once.
            onModelSwitched = { old, new ->
                settings.geminiModel = new
                settings.setModelSwitchNotice("Gemini $old was retired, so CookinStash switched to $new.")
            },
            onUploadStarting = { uploadNote.started(System.currentTimeMillis()) },
        )
    }
    val extractor by lazy { LocalExtractor(ytDlp, gemini, cacheDir) }
    /** Recipe pictures kept on the phone, one file per recipe (see PictureStore). */
    val pictures by lazy { PictureStore(File(filesDir, "pictures"), PictureStore.httpClient()) }
    val repository by lazy { RecipeRepository(database, extractor, pictures, CheckedIngredients(this)) }
    /** Export and import of the backup file (see BackupController). */
    val backup by lazy { BackupController(this, database, pictures, appScope) }
    /** What Home's title remembers while the app runs. */
    internal val homeTitle = HomeTitleMemory()

    @Volatile private var startedActivities = 0

    /** True while one of the app's screens is visible. */
    val isInForeground: Boolean get() = startedActivities > 0

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannels(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) { startedActivities++ }
            override fun onActivityStopped(activity: Activity) { startedActivities-- }
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
        // Unpacking Python + yt-dlp takes a few seconds the first time; do it before the first share.
        // Then keep yt-dlp current (at most daily, Wi-Fi only); sites change and break older versions.
        appScope.launch {
            runCatching { ytDlp.init() }
            ytDlp.autoUpdateIfDue()
        }
        // An export or import that was cut off (the app was killed) may have left files behind.
        appScope.launch { runCatching { backup.clearLeftovers() } }
        // The same for the videos of imports that were cut off.
        appScope.launch(Dispatchers.IO) {
            runCatching {
                val deleted = deleteImportLeftovers(cacheDir)
                if (deleted > 0) Log.i("Extract", "deleted $deleted leftover import folders")
            }
        }
        // And for a video that an interrupted import left at Google. Usually there was no upload, and
        // then this sends nothing.
        appScope.launch(Dispatchers.IO) {
            runCatching {
                UploadCleanup(
                    note = uploadNote,
                    hasKey = { settings.geminiApiKey.isNotBlank() },
                    files = { gemini },
                    log = { Log.i("Gemini", it) },
                ).run()
            }
        }
        // Fetch the pictures of recipes that don't have one on the phone yet (needs internet, runs once).
        appScope.launch { runCatching { PictureSyncWorker.enqueue(this@RecipeApp) } }
    }
}
