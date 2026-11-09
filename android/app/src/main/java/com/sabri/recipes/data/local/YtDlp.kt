package com.sabri.recipes.data.local

import android.content.Context
import android.util.Log
import com.sabri.recipes.data.model.SourceContent
import com.sabri.recipes.data.remote.ExtractException
import com.sabri.recipes.domain.UrlParser
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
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
}

/**
 * yt-dlp running on the phone through youtubedl-android (bundled Python, no ffmpeg).
 *
 * Extractions run in parallel; anything that replaces the yt-dlp binary (see [exclusive]) waits until
 * no extraction is running, so an update never swaps the file underneath a running process.
 */
class YtDlp(private val context: Context) : PostReader {
    private val initLock = Mutex()
    @Volatile private var ready = false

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
    internal suspend fun <T> exclusive(block: suspend () -> T): T {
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

    override suspend fun info(url: String): SourceContent = shared {
        val request = YoutubeDLRequest(url)
            .addOption("--dump-json")
            .addOption("--no-playlist")
            .addOption("--playlist-items", "1") // a playlist link: first entry only
            .addOption("--socket-timeout", "20")
            .addOption("--no-warnings")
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
            .addOption("--no-playlist")
            .addOption("--socket-timeout", "20")
            .addOption("--no-warnings")
            .addOption("--no-mtime")
            .addOption("-o", File(dir, "video.%(ext)s").absolutePath)
        exec(request, "Couldn't download the video")
        dir.listFiles()?.firstOrNull { it.isFile && !it.name.endsWith(".part") && it.length() > 0 }
            ?: throw ExtractException("fetch_failed", "Couldn't download the video (too large or unavailable).")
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
