package com.sabri.recipes.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * The recipe pictures kept on the phone: one file per recipe, named after its id (`pictures/42`),
 * holding the picture exactly as it was downloaded. The links in the database are never changed, so a
 * missing file can always be fetched again.
 *
 * Nothing in here throws (except cancellation): every failure returns false and logs one short line
 * with the host only, never the full link, because signed picture links contain tokens.
 */
class PictureStore(
    private val dir: File,
    private val http: OkHttpClient,
    private val now: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) {
    private val savedIds = MutableStateFlow<Set<Long>>(emptySet())
    private val loadStarted = AtomicBoolean(false)
    private val stateLock = Mutex()
    private var loaded = false // guarded by stateLock

    // One writer per recipe at a time, so an import and the sync never write the same file together.
    private val idLocks = ConcurrentHashMap<Long, Mutex>()

    /** The ids that have a picture file. The folder is read once, on first use, off the main thread. */
    val saved: StateFlow<Set<Long>>
        get() {
            if (loadStarted.compareAndSet(false, true)) scope.launch { ensureLoaded() }
            return savedIds
        }

    /** The picture file of recipe [id], if there is one. */
    fun fileFor(id: Long): File? = file(id).takeIf { it.isFile }

    /**
     * What to show for recipe [id]: its saved file when there is one, else its link ([thumbnailUrl]),
     * else null (the letter tile). The same string everywhere for the same recipe, so the card, the
     * flying picture and the recipe header share one Coil memory cache entry.
     */
    fun pictureModel(id: Long, thumbnailUrl: String?, saved: Set<Long>): String? =
        if (id in saved) fileUri(file(id)) else thumbnailUrl

    /** Downloads [url] and keeps it as the picture of recipe [id]. */
    suspend fun download(id: Long, url: String): Boolean {
        val link = url.toHttpUrlOrNull() // only http and https
        if (link == null) return failed(id, "not a web link", null)
        val host = link.host
        return withId(id) {
            try {
                val error = http.newCall(Request.Builder().url(link).build()).await { response ->
                    when {
                        !response.isSuccessful -> "HTTP ${response.code}"
                        response.body == null -> "no body"
                        response.body!!.contentLength() > MAX_BYTES -> "larger than 10 MB"
                        else -> write(id, response.body!!.byteStream())
                    }
                }
                if (error != null) failed(id, error, host) else stored(id, "downloaded", host)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed(id, e.javaClass.simpleName, host)
            }
        }
    }

    /** Copies [source] (a picture Coil still has cached) as the picture of recipe [id]. Same checks as [download]. */
    suspend fun importFrom(id: Long, source: File): Boolean = withId(id) {
        try {
            val error = withContext(Dispatchers.IO) {
                when {
                    !source.isFile -> "no cached copy"
                    source.length() > MAX_BYTES -> "larger than 10 MB"
                    else -> source.inputStream().use { write(id, it) }
                }
            }
            if (error != null) failed(id, error, null) else stored(id, "copied from the image cache", null)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed(id, e.javaClass.simpleName, null)
        }
    }

    /** Deletes the picture of recipe [id] (and a half-written one). */
    suspend fun delete(id: Long) {
        withId(id) {
            try {
                withContext(Dispatchers.IO) {
                    file(id).delete()
                    tmp(id).delete()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "picture $id: couldn't delete (${e.javaClass.simpleName})")
            }
        }
        mark(id, present = false)
    }

    /**
     * Deletes pictures of recipes that are gone (not in [existingIds]), half-written `*.tmp` files and
     * anything else in the folder. Files from the last hour are left alone: they may belong to an
     * import that's finishing right now, whose recipe wasn't in [existingIds] yet.
     */
    suspend fun deleteOrphans(existingIds: Set<Long>) {
        ensureLoaded()
        val removed = try {
            withContext(Dispatchers.IO) {
                val cutoff = now() - RECENT_MS
                val removed = mutableSetOf<Long>()
                dir.listFiles()?.forEach { f ->
                    if (!f.isFile || f.lastModified() > cutoff) return@forEach
                    val id = f.name.toLongOrNull()
                    if (id == null || id !in existingIds) {
                        if (f.delete() && id != null) removed += id
                    }
                }
                removed
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "couldn't clean up pictures (${e.javaClass.simpleName})")
            emptySet()
        }
        if (removed.isNotEmpty()) {
            Log.i(TAG, "deleted ${removed.size} pictures of deleted recipes")
            stateLock.withLock { savedIds.update { it - removed } }
        }
    }

    /**
     * Writes [input] to `42.tmp`, checks it and renames it to `42`, so a half-written file is never
     * shown. Returns null when stored, else why not. Blocking: call it on an IO thread.
     */
    private fun write(id: Long, input: InputStream): String? {
        dir.mkdirs()
        val tmp = tmp(id)
        try {
            val head = ByteArray(PictureFormat.HEAD_BYTES)
            var headSize = 0
            var total = 0L
            tmp.outputStream().use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > MAX_BYTES) return "larger than 10 MB"
                    if (headSize < head.size) {
                        val take = minOf(n, head.size - headSize)
                        System.arraycopy(buffer, 0, head, headSize, take)
                        headSize += take
                    }
                    out.write(buffer, 0, n)
                }
            }
            if (total == 0L) return "empty"
            if (!PictureFormat.isPicture(head.copyOf(headSize))) return "not a picture"
            if (!tmp.renameTo(file(id))) return "couldn't store it"
            return null
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    private suspend fun <T> withId(id: Long, block: suspend () -> T): T =
        idLocks.getOrPut(id) { Mutex() }.withLock { block() }

    private suspend fun ensureLoaded() {
        stateLock.withLock {
            if (loaded) return
            val ids = try {
                withContext(Dispatchers.IO) {
                    dir.listFiles()?.mapNotNullTo(HashSet()) { f -> f.name.toLongOrNull()?.takeIf { f.isFile } }.orEmpty()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "couldn't read the pictures folder (${e.javaClass.simpleName})")
                emptySet()
            }
            savedIds.update { it + ids }
            loaded = true
        }
    }

    private suspend fun mark(id: Long, present: Boolean) {
        ensureLoaded()
        stateLock.withLock { savedIds.update { if (present) it + id else it - id } }
    }

    private suspend fun stored(id: Long, how: String, host: String?): Boolean {
        mark(id, present = true)
        Log.i(TAG, "picture $id: $how" + (host?.let { " ($it)" } ?: ""))
        return true
    }

    private fun failed(id: Long, why: String, host: String?): Boolean {
        Log.w(TAG, "picture $id: $why" + (host?.let { " ($it)" } ?: ""))
        return false
    }

    private fun file(id: Long) = File(dir, id.toString())
    private fun tmp(id: Long) = File(dir, "$id.tmp")

    companion object {
        private const val TAG = "Pictures"
        const val MAX_BYTES = 10L * 1024 * 1024
        private const val RECENT_MS = 60 * 60 * 1000L

        /** About 10 s to connect and 20 s between bytes; follows redirects (picture links often have some). */
        fun httpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()

        /** True for http and https links. */
        fun isWebLink(url: String?): Boolean = url?.toHttpUrlOrNull() != null

        /**
         * The same string as `Uri.fromFile(file).toString()` for the app's own folders (their paths have
         * no characters that need escaping), without android.net.Uri so it works in unit tests.
         */
        internal fun fileUri(file: File): String = "file://" + file.absolutePath
    }
}

/**
 * Runs the call and hands the response to [block] on OkHttp's thread. Cancelling the coroutine
 * cancels the call, which also stops a body that's still being read.
 */
private suspend fun <T> Call.await(block: (Response) -> T): T = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)
        override fun onResponse(call: Call, response: Response) {
            val result = runCatching { response.use(block) }
            result.fold({ cont.resume(it) }, { cont.resumeWithException(it) })
        }
    })
}

/** Recognizes picture files by their first bytes, so an error page is never kept as a picture. */
object PictureFormat {
    const val HEAD_BYTES = 16

    private val heifBrands = setOf("heic", "heix", "mif1", "avif")

    fun isPicture(head: ByteArray): Boolean = isJpeg(head) || isPng(head) || isGif(head) || isWebp(head) || isHeif(head)

    private fun isJpeg(b: ByteArray) = b.startsWith(0, 0xFF, 0xD8, 0xFF)
    private fun isPng(b: ByteArray) = b.startsWith(0, 0x89, 0x50, 0x4E, 0x47)
    private fun isGif(b: ByteArray) = b.ascii(0, 4) == "GIF8"
    private fun isWebp(b: ByteArray) = b.ascii(0, 4) == "RIFF" && b.ascii(8, 4) == "WEBP"
    private fun isHeif(b: ByteArray) = b.ascii(4, 4) == "ftyp" && b.ascii(8, 4) in heifBrands

    private fun ByteArray.startsWith(offset: Int, vararg bytes: Int): Boolean =
        size >= offset + bytes.size && bytes.indices.all { this[offset + it] == bytes[it].toByte() }

    private fun ByteArray.ascii(offset: Int, length: Int): String? =
        if (size < offset + length) null else String(this, offset, length, Charsets.US_ASCII)
}
