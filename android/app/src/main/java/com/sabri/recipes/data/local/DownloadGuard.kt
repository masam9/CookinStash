package com.sabri.recipes.data.local

import com.sabri.recipes.data.model.ExtractException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.File

/** Less than this in the last [STUCK_AFTER_MS]: the download is stuck. Slower than any usable connection. */
internal const val STUCK_BYTES = 100L * 1024
internal const val STUCK_AFTER_MS = 60_000L

/** The longest a download may take, however well it's moving. */
internal const val MAX_DOWNLOAD_MS = 10L * 60 * 1000

/** How often the folder is looked at. */
internal const val CHECK_EVERY_MS = 3_000L

/** One look at the folder at [atMs]. [bytes] is the most that was in it so far, not what's in it now. */
internal data class DownloadSample(val atMs: Long, val bytes: Long)

/** What to do with a running download. [why] goes to the log. */
internal enum class DownloadVerdict(val why: String) {
    KEEP_GOING(""),
    STUCK("stuck, less than ${STUCK_BYTES / 1024} KB in the last ${STUCK_AFTER_MS / 1000} seconds"),
    TOO_BIG("too big"),
    TOO_LONG("too long, still running after ${MAX_DOWNLOAD_MS / 60_000} minutes"),
}

/**
 * Decides from all the [samples] so far: the first one is the start of the download, the last one is
 * now. A slow download that keeps moving goes on.
 */
internal fun judgeDownload(samples: List<DownloadSample>, maxBytes: Long): DownloadVerdict {
    val now = samples.last()
    val aMinuteAgo = samples.lastOrNull { it.atMs <= now.atMs - STUCK_AFTER_MS }
    return when {
        now.bytes > maxBytes -> DownloadVerdict.TOO_BIG
        now.atMs - samples.first().atMs >= MAX_DOWNLOAD_MS -> DownloadVerdict.TOO_LONG
        aMinuteAgo != null && now.bytes - aMinuteAgo.bytes < STUCK_BYTES -> DownloadVerdict.STUCK
        else -> DownloadVerdict.KEEP_GOING
    }
}

/**
 * Runs [download] and watches [folderSize] meanwhile. When [judgeDownload] says stop, the download is
 * cancelled, and once it has really ended this throws the same `fetch_failed` as a failed download.
 * If the caller is cancelled, that stays a cancel.
 *
 * [now] only has to count up; [wait] is `delay` in the app.
 */
internal suspend fun <T> guardDownload(
    maxBytes: Long,
    folderSize: suspend () -> Long,
    now: () -> Long,
    wait: suspend (Long) -> Unit,
    log: (String) -> Unit,
    download: suspend () -> T,
): T = coroutineScope {
    val running = async { download() }
    var stopped: DownloadVerdict? = null
    val watcher = launch {
        val samples = mutableListOf(DownloadSample(now(), 0L))
        while (true) {
            wait(CHECK_EVERY_MS)
            // The folder gets smaller for a moment when yt-dlp joins fragments, so only a new highest
            // value counts as progress.
            samples += DownloadSample(now(), maxOf(samples.last().bytes, folderSize()))
            val verdict = judgeDownload(samples, maxBytes)
            if (verdict != DownloadVerdict.KEEP_GOING) {
                log("stopping the download: ${verdict.why} (${samples.last().bytes / 1024} KB)")
                stopped = verdict
                running.cancel()
                break
            }
        }
    }
    try {
        // Comes back only once the download has completely ended, also after running.cancel().
        running.await()
    } catch (e: CancellationException) {
        ensureActive() // the import itself was cancelled
        val why = stopped?.why ?: throw e
        throw ExtractException("fetch_failed", "Couldn't download the video: $why.")
    } finally {
        watcher.cancel()
    }
}

/** All files in [dir] together: yt-dlp writes `.part` files and sometimes fragments. 0 if it isn't there. */
internal fun folderSize(dir: File): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
