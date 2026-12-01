package com.sabri.recipes.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.TimeUnit
import kotlin.random.Random

class PictureStoreTest {
    private lateinit var server: MockWebServer
    private lateinit var filesDir: File
    private lateinit var dir: File
    private var clock = 0L
    private lateinit var store: PictureStore

    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte()) + Random(1).nextBytes(5_000)

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        filesDir = Files.createTempDirectory("pictures-test").toFile()
        dir = File(filesDir, "pictures")
        clock = System.currentTimeMillis()
        val http = OkHttpClient.Builder().connectTimeout(1, TimeUnit.SECONDS).readTimeout(1, TimeUnit.SECONDS).build()
        store = PictureStore(dir, http, now = { clock })
    }

    @After fun tearDown() {
        server.shutdown()
        filesDir.deleteRecursively()
    }

    private fun url(path: String = "/p.jpg") = server.url(path).toString()
    private fun image(bytes: ByteArray, type: String = "image/jpeg") =
        MockResponse().setHeader("Content-Type", type).setBody(Buffer().write(bytes))
    private fun noTmpLeft() = dir.listFiles().orEmpty().none { it.name.endsWith(".tmp") }

    // ── Downloading ──────────────────────────────────────────────────────────

    @Test fun downloadKeepsTheExactBytes() = runBlocking {
        server.enqueue(image(jpeg))
        assertTrue(store.download(42, url()))
        assertArrayEquals(jpeg, File(dir, "42").readBytes())
        assertEquals(File(dir, "42"), store.fileFor(42))
        assertTrue(42L in store.saved.value)
        assertTrue(noTmpLeft())
    }

    @Test fun anHtmlPageIsNotKept() = runBlocking {
        server.enqueue(image("<!DOCTYPE html><html><body>Link expired</body></html>".toByteArray(), "text/html"))
        assertFalse(store.download(42, url()))
        assertNull(store.fileFor(42))
        assertFalse(42L in store.saved.value)
        assertTrue(noTmpLeft())
    }

    @Test fun httpErrorsAndTimeoutsReturnFalse() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(403).setBody(Buffer().write(jpeg)))
        assertFalse(store.download(1, url()))
        server.enqueue(MockResponse().setResponseCode(404))
        assertFalse(store.download(2, url()))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        assertFalse(store.download(3, url()))
        assertTrue(dir.listFiles().orEmpty().isEmpty())
        assertTrue(store.saved.value.isEmpty())
    }

    @Test fun aPictureOver10MbIsAborted() = runBlocking {
        val big = jpeg + ByteArray((PictureStore.MAX_BYTES - jpeg.size + 1).toInt())
        // Without a length up front: stopped while reading.
        server.enqueue(MockResponse().setHeader("Content-Type", "image/jpeg").setChunkedBody(Buffer().write(big), 64 * 1024))
        assertFalse(store.download(1, url()))
        // With a length up front: not even read.
        server.enqueue(image(big))
        assertFalse(store.download(2, url()))
        assertNull(store.fileFor(1))
        assertNull(store.fileFor(2))
        assertTrue(noTmpLeft())
    }

    @Test fun anEmptyBodyIsNotKept() = runBlocking {
        server.enqueue(image(ByteArray(0)))
        assertFalse(store.download(1, url()))
        assertNull(store.fileFor(1))
    }

    @Test fun onlyWebLinksAreDownloaded() = runBlocking {
        assertFalse(store.download(1, "ftp://example.com/p.jpg"))
        assertFalse(store.download(1, "file:///etc/hosts"))
        assertFalse(store.download(1, "not a link"))
        assertEquals(0, server.requestCount)
    }

    @Test fun importCopiesACachedPictureWithTheSameChecks() = runBlocking {
        val cached = File(filesDir, "cached").apply { writeBytes(jpeg) }
        assertTrue(store.importFrom(7, cached))
        assertArrayEquals(jpeg, File(dir, "7").readBytes())
        val page = File(filesDir, "page").apply { writeText("<html></html>") }
        assertFalse(store.importFrom(8, page))
        assertFalse(store.importFrom(9, File(filesDir, "missing")))
        assertEquals(setOf(7L), store.saved.value)
    }

    // ── What's recognized as a picture ───────────────────────────────────────

    @Test fun picturesAreRecognizedByTheirFirstBytes() {
        fun bytes(vararg b: Int) = ByteArray(b.size) { b[it].toByte() }
        fun ascii(s: String) = s.toByteArray(Charsets.US_ASCII)
        val accepted = mapOf(
            "jpeg" to bytes(0xFF, 0xD8, 0xFF, 0xDB, 0, 0),
            "png" to bytes(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A),
            "gif" to ascii("GIF89a\u0001\u0000"),
            "webp" to ascii("RIFF\u0000\u0000\u0000\u0000WEBPVP8 "),
            "heic" to ascii("\u0000\u0000\u0000\u0018ftypheic\u0000\u0000"),
            "heix" to ascii("\u0000\u0000\u0000\u0018ftypheix\u0000\u0000"),
            "mif1" to ascii("\u0000\u0000\u0000\u0018ftypmif1\u0000\u0000"),
            "avif" to ascii("\u0000\u0000\u0000\u001cftypavif\u0000\u0000"),
        )
        accepted.forEach { (name, head) -> assertTrue(name, PictureFormat.isPicture(head)) }
        val rejected = mapOf(
            "html" to ascii("<!DOCTYPE html>"),
            "json" to ascii("{\"error\":\"expired\"}"),
            "empty" to ByteArray(0),
            "random" to bytes(0x12, 0x34, 0x56, 0x78, 0x9A, 0xBC, 0xDE, 0xF0, 1, 2, 3, 4),
            "mp4" to ascii("\u0000\u0000\u0000\u0018ftypisom\u0000\u0000"),
            "riff without webp" to ascii("RIFF\u0000\u0000\u0000\u0000WAVEfmt "),
            "half a jpeg marker" to bytes(0xFF, 0xD8),
        )
        rejected.forEach { (name, head) -> assertFalse(name, PictureFormat.isPicture(head)) }
    }

    // ── Deleting ─────────────────────────────────────────────────────────────

    @Test fun deleteRemovesTheFileAndUpdatesSaved() = runBlocking {
        server.enqueue(image(jpeg))
        assertTrue(store.download(5, url()))
        File(dir, "5.tmp").writeBytes(jpeg) // a leftover half-written one
        store.delete(5)
        assertNull(store.fileFor(5))
        assertFalse(File(dir, "5.tmp").exists())
        assertFalse(5L in store.saved.value)
    }

    @Test fun deleteOrphansRemovesUnknownIdsAndTmpFilesAndKeepsTheRest() = runBlocking {
        dir.mkdirs()
        listOf("1", "2", "3", "4.tmp", "junk").forEach { File(dir, it).writeBytes(jpeg) }
        clock += 2 * 60 * 60 * 1000L // two hours later
        store.deleteOrphans(setOf(1, 2))
        assertEquals(setOf("1", "2"), dir.list().orEmpty().toSet())
        assertEquals(setOf(1L, 2L), store.saved.value)
    }

    @Test fun deleteOrphansLeavesFilesFromTheLastHourAlone() = runBlocking {
        // An import that's finishing right now: its recipe wasn't in the list yet.
        dir.mkdirs()
        listOf("9", "9.tmp").forEach { File(dir, it).writeBytes(jpeg) }
        store.deleteOrphans(setOf(1))
        assertEquals(setOf("9", "9.tmp"), dir.list().orEmpty().toSet())
    }

    // ── What the screens show ────────────────────────────────────────────────

    @Test fun savedListsTheFolderOnFirstUse() = runBlocking {
        dir.mkdirs()
        listOf("3", "8", "8.tmp").forEach { File(dir, it).writeBytes(jpeg) }
        val fresh = PictureStore(dir, OkHttpClient(), now = { clock })
        assertEquals(setOf(3L, 8L), withTimeout(5_000) { fresh.saved.first { it.isNotEmpty() } })
    }

    @Test fun pictureModelPrefersTheFileThenTheLink() {
        val link = "https://cdn.example.com/p.jpg?token=abc"
        assertEquals("file://" + File(dir, "7").absolutePath, store.pictureModel(7, link, setOf(7)))
        assertEquals("file://" + File(dir, "7").absolutePath, store.pictureModel(7, null, setOf(7)))
        assertEquals(link, store.pictureModel(7, link, setOf(8)))
        assertNull(store.pictureModel(7, null, emptySet()))
    }
}
