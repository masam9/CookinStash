package com.sabri.recipes

import android.app.Application
import com.sabri.recipes.data.LocalExtractor
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.Settings
import com.sabri.recipes.data.db.AppDatabase
import com.sabri.recipes.data.local.YtDlp
import com.sabri.recipes.data.remote.GeminiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Manual dependency container; screens grab what they need from here. */
class RecipeApp : Application() {
    /** Lives as long as the process; for background work that isn't tied to a screen. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings by lazy { Settings(this) }
    val database by lazy { AppDatabase.build(this) }
    val ytDlp by lazy { YtDlp(this) }
    val gemini by lazy { GeminiClient(apiKey = { settings.geminiApiKey }, model = { settings.effectiveModel }) }
    val extractor by lazy { LocalExtractor(ytDlp, gemini, cacheDir) }
    val repository by lazy { RecipeRepository(database, extractor) }

    override fun onCreate() {
        super.onCreate()
        // Unpacking Python + yt-dlp takes a few seconds the first time; do it before the first share.
        // Then keep yt-dlp current (at most daily, Wi-Fi only); sites change and break older versions.
        appScope.launch {
            runCatching { ytDlp.init() }
            ytDlp.autoUpdateIfDue()
        }
    }
}
