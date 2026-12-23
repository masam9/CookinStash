package com.sabri.recipes.data.local

import android.content.Context
import android.net.ConnectivityManager
import android.util.Log
import com.sabri.recipes.data.model.SourceContent
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.domain.UrlParser
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File

/** Reads a social post: its caption/metadata, and (when needed) a small copy of the video. */
interface PostReader {
    /** Metadata only, no download (port of `fetch_source`). Throws [ExtractException] `fetch_failed`. */
    suspend fun info(url: String): SourceContent

    /** Downloads one mp4 that has video *and* audio into [dir] (port of `download_video`). */
    suspend fun downloadVideo(url: String, dir: File): File

    /**
     * Updates the reader (yt-dlp) to the newest stable release. Returns true if a newer version was
     * installed, false if it was already up to date. Throws [ExtractException] `update_failed`.
     */
    suspend fun update(): Boolean
}

/**
 * yt-dlp running on the phone through youtubedl-android (bundled Python, no ffmpeg).
 *
 * Extractions run in parallel; [update] (which replaces the yt-dlp binary) waits until no extraction
 * is running and holds new ones back meanwhile, so the file is never swapped underneath a running
 * process (Seal had a "bad local file header" bug from exactly that).
 */
class YtDlp(private val context: Context) : PostReader {
    private val initLock = Mutex()
    @Volatile private var ready = false

    private val prefs = context.getSharedPreferences("ytdlp", Context.MODE_PRIVATE)
    @Volatile private var cachedVersion: String? = null

    // Simple read/write lock: extractions take one permit, exclusive work takes them all.
    private val users = Semaphore(MAX_PARALLEL)
    private val exclusiveLock = Mutex()

    /** Unpacks Python + yt-dlp on first use (a few seconds). Safe to call repeatedly; used for warm-up. */
    suspend fun init() {
        if (ready) return
        initLock.withLock {
            if (ready) return
            val started = System.currentTimeMillis()
            withContext(Dispatchers.IO) {
                try {
                    YoutubeDL.getInstance().init(context.applicationContext)
                } catch (e: YoutubeDLException) {
                    throw ExtractException("ytdlp_init", "Couldn't start the video reader. Try restarting the app.")
                }
            }
            ready = true
            Log.i(TAG, "yt-dlp ready in ${System.currentTimeMillis() - started} ms")
        }
    }

    /** Runs [block] while no exclusive operation (update) is in progress. */
    private suspend fun <T> shared(block: suspend () -> T): T {
        init()
        return users.withPermit { block() }
    }

    /** Runs [block] once every running extraction has finished, blocking new ones meanwhile. */
    private suspend fun <T> exclusive(block: suspend () -> T): T {
        init()
        return exclusiveLock.withLock {
            var held = 0
            try {
                repeat(MAX_PARALLEL) { users.acquire(); held++ }
                block()
            } finally {
                repeat(held) { users.release() }
            }
        }
    }

    override suspend fun info(url: String): SourceContent = readInfo(url, generic = true)

    /**
     * Like [info], for the picture sync, which runs by itself with links that may come from a backup
     * file: only with the site's own extractor, never yt-dlp's generic one. So a link, or a redirect
     * page on a real host (`l.instagram.com/?u=…`), can't send yt-dlp to another server.
     */
    suspend fun infoWithoutGeneric(url: String): SourceContent = readInfo(url, generic = false)

    private suspend fun readInfo(url: String, generic: Boolean): SourceContent = shared {
        val request = YoutubeDLRequest(url)
            .addOption("--dump-json")
            .addOption("--no-playlist")
            .addOption("--playlist-items", "1") // a playlist link: first entry only
            .addOption("--socket-timeout", "20")
            .addOption("--no-warnings")
        // yt-dlp's README: "--ies default,-generic" uses every extractor but the generic one.
        if (!generic) request.addOption("--use-extractors", "default,-generic")
        val out = exec(request, "Couldn't read that post")
        val line = out.lineSequence().firstOrNull { it.trimStart().startsWith("{") }
            ?: throw ExtractException("fetch_failed", "Couldn't read that post.")
        val info = runCatching { json.parseToJsonElement(line).jsonObject }.getOrNull()
            ?: throw ExtractException("fetch_failed", "Couldn't read that post.")

        val finalUrl = info.str("webpage_url") ?: url
        SourceContent(
            platform = UrlParser.platformOf(finalUrl) ?: "other",
            url = finalUrl,
            title = info.str("title"),
            description = info.str("description").orEmpty(),
            author = info.str("uploader") ?: info.str("channel") ?: info.str("uploader_id"),
            thumbnail = info.str("thumbnail"),
        )
    }

    override suspend fun downloadVideo(url: String, dir: File): File = shared {
        dir.mkdirs()
        val request = YoutubeDLRequest(url)
            // No ffmpeg in the app, so never merge: only formats that already contain video + audio.
            .addOption("-f", "best[height<=480][ext=mp4]/best[height<=720][ext=mp4]/best[ext=mp4]/best")
            .addOption("--max-filesize", "${MAX_VIDEO_MB}M")
            // Skips live videos. A post that doesn't say whether it's live still passes (yt-dlp's README).
            .addOption("--match-filters", "!is_live")
            .addOption("--no-playlist")
            .addOption("--socket-timeout", "20")
            .addOption("--no-warnings")
            .addOption("--no-mtime")
            .addOption("-o", File(dir, "video.%(ext)s").absolutePath)
        // In here, so that waiting for a yt-dlp update above doesn't count as a stuck download.
        guardDownload(
            maxBytes = MAX_VIDEO_MB * 1024L * 1024,
            folderSize = { withContext(Dispatchers.IO) { folderSize(dir) } },
            // Doesn't jump when the phone's clock is changed, and stands still while the phone sleeps.
            now = { System.nanoTime() / 1_000_000 },
            wait = { delay(it) },
            log = { Log.w(TAG, it) },
        ) {
            try {
                exec(request, "Couldn't download the video")
            } catch (e: CancellationException) {
                withContext(NonCancellable + Dispatchers.IO) { awaitEnd(dir) }
                throw e
            }
        }
        dir.listFiles()?.firstOrNull { it.isFile && !it.name.endsWith(".part") && it.length() > 0 }
            ?: throw ExtractException("fetch_failed", "Couldn't download the video (too large, live or unavailable).")
    }

    /** Waits until the cancelled yt-dlp that writes into [dir] has really ended. */
    private suspend fun awaitEnd(dir: File) {
        val ended = awaitProcessEnd(
            find = { processesWith(dir.absolutePath + "/") },
            kill = { android.os.Process.killProcess(it) },
            wait = { delay(it) },
        )
        if (!ended) Log.w(TAG, "yt-dlp is still running after it was stopped")
    }

    override suspend fun update(): Boolean = exclusive {
        val started = System.currentTimeMillis()
        val status = try {
            runInterruptible(Dispatchers.IO) {
                YoutubeDL.getInstance().updateYoutubeDL(context.applicationContext, YoutubeDL.UpdateChannel.STABLE)
            }
        } catch (e: YoutubeDLException) {
            Log.w(TAG, "yt-dlp update failed", e)
            throw ExtractException("update_failed", "Couldn't update yt-dlp. Check your internet connection.")
        }
        cachedVersion = null
        prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, System.currentTimeMillis()).apply()
        Log.i(TAG, "yt-dlp update: $status in ${System.currentTimeMillis() - started} ms")
        status == YoutubeDL.UpdateStatus.DONE
    }

    /** The installed yt-dlp version, e.g. "2026.10.31" (asks yt-dlp itself, cached until the next update). */
    suspend fun version(): String {
        cachedVersion?.let { return it }
        return shared {
            exec(YoutubeDLRequest(emptyList<String>()).addOption("--version"), "Couldn't read the yt-dlp version")
                .trim().lineSequence().firstOrNull().orEmpty()
        }.also { cachedVersion = it }
    }

    /** At app start: update in the background at most once per 24 h, and only on Wi-Fi / unmetered networks. */
    suspend fun autoUpdateIfDue() {
        val last = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0)
        if (System.currentTimeMillis() - last < AUTO_UPDATE_INTERVAL_MS) return
        val cm = context.getSystemService(ConnectivityManager::class.java)
        if (cm == null || cm.activeNetwork == null || cm.isActiveNetworkMetered) return
        runCatching { update() }
    }

    /**
     * Runs yt-dlp. Blocking, so it runs on the IO pool; cancelling the coroutine interrupts the
     * thread, which makes youtubedl-android kill the yt-dlp process.
     */
    private suspend fun exec(request: YoutubeDLRequest, what: String): String = try {
        runInterruptible(Dispatchers.IO) { YoutubeDL.getInstance().execute(request).out }
    } catch (e: YoutubeDLException) {
        throw ExtractException("fetch_failed", "$what: ${readable(e.message)}")
    } catch (e: YoutubeDL.CanceledException) {
        throw ExtractException("fetch_failed", "$what: cancelled.")
    }

    companion object {
        private const val TAG = "YtDlp"
        private const val MAX_PARALLEL = 4
        private const val KEY_LAST_UPDATE_CHECK = "last_update_check"
        private const val AUTO_UPDATE_INTERVAL_MS = 24L * 60 * 60 * 1000
        const val MAX_VIDEO_MB = 80
        private val json = Json { ignoreUnknownKeys = true }

        private fun JsonObject.str(key: String): String? =
            (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }

        /** yt-dlp prints "ERROR: [Instagram] abc: Requested content is not available…" on stderr. */
        internal fun readable(stderr: String?): String {
            val line = stderr.orEmpty().lineSequence().map { it.trim() }
                .lastOrNull { it.startsWith("ERROR:") }
                ?: stderr.orEmpty().lineSequence().map { it.trim() }.lastOrNull { it.isNotEmpty() }
                ?: return "unknown error"
            return line.removePrefix("ERROR:").trim().take(300)
        }
    }
}
