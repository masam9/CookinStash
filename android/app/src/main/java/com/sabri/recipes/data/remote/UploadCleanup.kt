package com.sabri.recipes.data.remote

import android.content.Context
import com.sabri.recipes.data.Secret
import com.sabri.recipes.data.model.ExtractException
import kotlinx.coroutines.CancellationException

/**
 * Remembers when the last big video upload to Google started: only the time, nothing about the video.
 *
 * It isn't forgotten when an import has deleted its video, because an earlier import may have left one
 * behind and both share this one time. [UploadCleanup] forgets it once it has looked.
 */
class UploadNote(private val read: () -> Long?, private val write: (Long?) -> Unit) {
    @Synchronized fun startedAt(): Long? = read()

    @Synchronized fun started(at: Long) = write(at)

    /** Forgets the time, unless a new upload has started since it was [seen]. */
    @Synchronized fun forget(seen: Long) {
        if (read() == seen) write(null)
    }

    companion object {
        private const val KEY = "started_at"

        /** In its own small preferences file, written right away: the app may be killed during the upload. */
        fun on(context: Context): UploadNote {
            val prefs by lazy { context.getSharedPreferences("gemini_uploads", Context.MODE_PRIVATE) }
            return UploadNote(
                read = { if (prefs.contains(KEY)) prefs.getLong(KEY, 0) else null },
                write = { at -> prefs.edit().run { if (at == null) remove(KEY) else putLong(KEY, at) }.commit() },
            )
        }
    }
}

/** One of the files behind the user's key. [createdAtMs] is null when Google sent no time I can read. */
data class UploadedFile(val name: String, val displayName: String?, val createdAtMs: Long?)

/** One page of them. [nextPageToken] is null on the last one. */
data class UploadedFilesPage(val files: List<UploadedFile>, val nextPageToken: String?)

/** The part of the Files API that [UploadCleanup] needs. */
interface UploadedFiles {
    suspend fun uploadedFiles(pageToken: String?): UploadedFilesPage
    suspend fun deleteUploadedFile(name: String)
}

/**
 * At app start: deletes videos that an interrupted import left at Google. Without an upload in the last
 * two days it asks Google nothing at all, and small videos never are such an upload.
 *
 * Never throws (except cancellation). [log] gets counts and error codes, never the key or a file name.
 */
class UploadCleanup(
    private val note: UploadNote,
    private val apiKey: () -> Secret,
    private val files: () -> UploadedFiles,
    private val now: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit,
) {
    suspend fun run() {
        val seen = note.startedAt() ?: return
        val age = now() - seen
        if (age < HOUR_MS) return // that import may still be running; the next start looks again
        if (age > GOOGLE_KEEPS_MS) return note.forget(seen)
        if (apiKey() !is Secret.Value) return // none, or the phone can't read it right now
        try {
            if (deleteLeftovers(seen)) note.forget(seen)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log("couldn't clean up at Google, trying again at the next start (${why(e)})")
        }
    }

    /** Returns true when nothing of mine is left there. */
    private suspend fun deleteLeftovers(seen: Long): Boolean {
        val files = files()
        val mine = mutableListOf<UploadedFile>()
        var token: String? = null
        var pages = 0
        do {
            if (pages++ == MAX_PAGES) return false
            val page = files.uploadedFiles(token)
            mine += page.files.filter { it.displayName == UPLOAD_NAME && it.createdAtMs != null }
            token = page.nextPageToken
        } while (token != null)

        val old = mine.filter { now() - it.createdAtMs!! > HOUR_MS }
        var deleted = 0
        for (file in old) {
            // An import has started an upload meanwhile: leave everything for the next start.
            if (note.startedAt() != seen) break
            try {
                files.deleteUploadedFile(file.name)
                deleted++
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log("couldn't delete a leftover video at Google (${why(e)})")
            }
        }
        if (deleted > 0) log("deleted $deleted leftover videos at Google")
        return deleted == mine.size
    }

    private fun why(e: Exception) = (e as? ExtractException)?.code ?: e.javaClass.simpleName

    companion object {
        /** The display name of every video the app uploads. */
        const val UPLOAD_NAME = "recipe-video"
        private const val HOUR_MS = 60L * 60 * 1000

        /** Google deletes uploaded files by itself after this. */
        private const val GOOGLE_KEEPS_MS = 48 * HOUR_MS
        private const val MAX_PAGES = 50
    }
}
