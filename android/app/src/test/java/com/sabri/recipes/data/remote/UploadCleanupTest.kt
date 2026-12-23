package com.sabri.recipes.data.remote

import com.sabri.recipes.data.Secret
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

/** The clean-up at Google, through the real client against a fake server. */
class UploadCleanupTest {
    private lateinit var server: MockWebServer
    private val now = Instant.parse("2026-12-23T12:00:00Z").toEpochMilli()
    private var stored: Long? = null
    private val note = UploadNote({ stored }, { stored = it })
    private var key: Secret = Secret.Value("test-key")
    private val log = mutableListOf<String>()

    private val requests: MutableList<RecordedRequest> = CopyOnWriteArrayList()
    private var pages: Map<String?, String> = mapOf(null to "{}")
    private var deleteCode = 200
    private var onList: () -> Unit = {}
    private var listFails = false

    @Before fun setUp() {
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += request
                if (request.method == "DELETE") return MockResponse().setResponseCode(deleteCode).setBody("{}")
                if (listFails) return MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST)
                onList()
                return MockResponse().setBody(pages.getValue(request.requestUrl!!.queryParameter("pageToken")))
            }
        }
        server.start()
    }

    @After fun tearDown() = server.shutdown()

    private fun clean() = runBlocking {
        val client = GeminiClient(apiKey = { key }, model = { "gemini-test" }, baseUrl = server.url("/"))
        UploadCleanup(note, apiKey = { key }, files = { client }, now = { now }, log = { log += it }).run()
    }

    private fun deleted() = requests.filter { it.method == "DELETE" }.map { it.path }
    private fun file(id: String, ageMs: Long?, displayName: String? = "recipe-video") = buildString {
        append("""{"name":"files/$id","mimeType":"video/mp4","state":"ACTIVE"""")
        if (displayName != null) append(""","displayName":"$displayName"""")
        if (ageMs != null) append(""","createTime":"${Instant.ofEpochMilli(now - ageMs)}"""")
        append("}")
    }
    private fun page(vararg files: String, next: String? = null) =
        """{"files":[${files.joinToString(",")}]${if (next != null) ""","nextPageToken":"$next"""" else ""}}"""

    // ── whether to ask Google at all ───────────────────────────────────────────

    @Test fun noStoredTimeSendsNothing() {
        clean()
        assertEquals(0, requests.size)
        assertNull(stored)
        assertEquals(emptyList<String>(), log)
    }

    @Test fun lessThanAnHourAgoSendsNothingAndKeepsTheTime() {
        for (age in listOf(0L, 10 * MINUTE, HOUR - 1, -3 * HOUR)) { // the last one: the phone's clock was changed
            stored = now - age
            clean()
            assertEquals(now - age, stored)
        }
        assertEquals(0, requests.size)
    }

    @Test fun moreThanTwoDaysAgoSendsNothingAndForgets() {
        stored = now - 48 * HOUR - 1
        clean()
        assertEquals(0, requests.size)
        assertNull(stored)
    }

    @Test fun withoutAKeySendsNothingAndKeepsTheTime() {
        for (none in listOf(Secret.None, Secret.Unreadable)) {
            key = none
            stored = now - 2 * HOUR
            clean()
            assertEquals(0, requests.size)
            assertEquals(now - 2 * HOUR, stored)
        }
    }

    @Test fun aKeyThatCantBeReadHalfwayKeepsTheTime() {
        stored = now - 2 * HOUR
        pages = mapOf(null to page(file("mine", 2 * HOUR)))
        onList = { key = Secret.Unreadable }
        clean()
        assertEquals(1, requests.size)
        assertEquals(now - 2 * HOUR, stored)
        assertFalse(log.any { "test-key" in it })
    }

    // ── which files ────────────────────────────────────────────────────────────

    @Test fun onlyMyOldVideosAreDeleted() {
        stored = now - 2 * HOUR
        pages = mapOf(
            null to page(
                file("mine-old", 2 * HOUR),
                file("mine-new", 10 * MINUTE),
                file("mine-no-time", null),
                file("other", 5 * HOUR, displayName = "holiday"),
            ),
        )
        clean()
        assertEquals(listOf("/v1beta/files/mine-old"), deleted())
    }

    @Test fun nothingElseMatches() {
        stored = now - 2 * HOUR
        pages = mapOf(
            null to page(
                file("a", 5 * HOUR, displayName = "Recipe-Video"),
                file("b", 5 * HOUR, displayName = "recipe-video "),
                file("c", 5 * HOUR, displayName = "my recipe-video"),
                file("d", 5 * HOUR, displayName = null),
                file("e", HOUR), // exactly an hour isn't more than an hour
                file("f", -5 * HOUR),
                """{"name":"files/g","displayName":"recipe-video","createTime":"yesterday"}""",
                """{"displayName":"recipe-video","createTime":"2026-12-23T01:00:00Z"}""",
            ),
        )
        clean()
        assertEquals(emptyList<String>(), deleted())
    }

    @Test fun googlesTimeFormatsAreRead() {
        stored = now - 2 * HOUR
        pages = mapOf(
            null to page(
                """{"name":"files/nanos","displayName":"recipe-video","createTime":"2026-12-23T09:15:30.123456789Z"}""",
                """{"name":"files/offset","displayName":"recipe-video","createTime":"2026-12-23T12:15:30+03:00"}""",
            ),
        )
        clean()
        assertEquals(listOf("/v1beta/files/nanos", "/v1beta/files/offset"), deleted())
    }

    @Test fun everyPageIsChecked() {
        stored = now - 2 * HOUR
        pages = mapOf(
            null to page(file("one", 2 * HOUR), next = "p 2"),
            "p 2" to page(file("two", 3 * HOUR)),
        )
        clean()
        assertEquals(listOf("/v1beta/files/one", "/v1beta/files/two"), deleted())
        assertNull(stored)
        val lists = requests.filter { it.method == "GET" }
        assertEquals("/v1beta/files", lists[0].requestUrl!!.encodedPath)
        assertEquals("100", lists[0].requestUrl!!.queryParameter("pageSize"))
        for (r in requests) {
            assertEquals("test-key", r.getHeader("x-goog-api-key"))
            assertFalse("the key is only in the header", "test-key" in r.path!!)
        }
    }

    @Test fun pagesThatNeverEndStop() {
        stored = now - 2 * HOUR
        pages = mapOf(null to page(next = "again"), "again" to page(next = "again"))
        clean()
        assertTrue("${requests.size}", requests.size in 2..100)
        assertEquals("not everything was checked", now - 2 * HOUR, stored)
    }

    // ── when the time is forgotten ─────────────────────────────────────────────

    @Test fun forgetsTheTimeWhenDone() {
        stored = now - 2 * HOUR
        clean() // an empty list has no "files" at all
        assertEquals(1, requests.size)
        assertNull(stored)
        clean()
        assertEquals("no second request", 1, requests.size)
    }

    @Test fun aVideoThatIsStillTooNewKeepsTheTime() {
        // A long upload: started 70 minutes ago, but the file is only there since 50 minutes.
        stored = now - 70 * MINUTE
        pages = mapOf(null to page(file("mine", 50 * MINUTE)))
        clean()
        assertEquals(emptyList<String>(), deleted())
        assertEquals("the next start checks again", now - 70 * MINUTE, stored)
    }

    @Test fun aFailedRequestKeepsTheTime() {
        stored = now - 2 * HOUR
        listFails = true
        clean()
        assertEquals(now - 2 * HOUR, stored)
        assertFalse(log.any { "test-key" in it })
    }

    @Test fun anAnswerThatCantBeReadKeepsTheTime() {
        stored = now - 2 * HOUR
        pages = mapOf(null to "<html>")
        clean()
        assertEquals(now - 2 * HOUR, stored)
    }

    @Test fun aFailedDeleteKeepsTheTimeAndGoesOn() {
        stored = now - 2 * HOUR
        deleteCode = 500
        pages = mapOf(null to page(file("one", 2 * HOUR), file("two", 2 * HOUR)))
        clean()
        assertEquals(2, deleted().size)
        assertEquals(now - 2 * HOUR, stored)
    }

    @Test fun aNewUploadDuringTheCleanUpKeepsItsTime() {
        stored = now - 2 * HOUR
        pages = mapOf(null to page(file("mine", 2 * HOUR)))
        onList = { note.started(now) }
        clean()
        assertEquals(now, stored)
        assertEquals("an import is running, so nothing is deleted now", emptyList<String>(), deleted())
    }
}
