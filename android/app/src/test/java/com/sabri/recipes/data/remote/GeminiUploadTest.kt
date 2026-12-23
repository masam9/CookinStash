package com.sabri.recipes.data.remote

import com.sabri.recipes.data.Secret
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.data.model.SourceContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** What happens to a big video at Google when the import is interrupted. */
class GeminiUploadTest {
    private lateinit var server: MockWebServer
    private lateinit var video: File
    private val src = SourceContent("tiktok", "https://www.tiktok.com/@chef/video/1", "Pasta", "Pasta", "chef", null)

    /** "POST /upload/v1beta/files" and so on, in the order they came in. */
    private val requests: MutableList<String> = CopyOnWriteArrayList()
    private val deleted = CountDownLatch(1)
    private val uploadBodyStarted = CompletableDeferred<Unit>()
    private var uploadAnswer = MockResponse().setBody("""{"file":{"name":"files/abc","uri":"https://g/files/abc","state":"PROCESSING"}}""")
    private var fileAnswer = MockResponse().setBody("""{"name":"files/abc","uri":"https://g/files/abc","state":"PROCESSING"}""")

    private val http = OkHttpClient.Builder()
        .readTimeout(10, TimeUnit.SECONDS)
        .eventListener(object : EventListener() {
            override fun requestBodyStart(call: Call) {
                if (call.request().url.encodedPath == "/session") uploadBodyStarted.complete(Unit)
            }
        })
        .build()

    @Before fun setUp() {
        video = File.createTempFile("video", ".mp4").apply { writeBytes(ByteArray(4_000_000)) }
        server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests += "${request.method} ${request.path}"
                return when {
                    request.method == "DELETE" -> MockResponse().setBody("{}").also { deleted.countDown() }
                    request.path == "/upload/v1beta/files" -> MockResponse().setHeader("X-Goog-Upload-URL", server.url("/session"))
                    request.path == "/session" -> uploadAnswer
                    request.path!!.startsWith("/v1beta/files/") -> fileAnswer
                    else -> MockResponse().setResponseCode(500)
                }
            }
        }
        server.start()
    }

    @After fun tearDown() {
        http.dispatcher.cancelAll()
        server.shutdown()
        video.delete()
    }

    private fun client(http: OkHttpClient = this.http, onUploadStarting: () -> Unit = {}) = GeminiClient(
        apiKey = { Secret.Value("test-key") }, model = { "gemini-test" }, baseUrl = server.url("/"), http = http,
        pollIntervalMs = 5, inlineMaxBytes = 1000, onUploadStarting = onUploadStarting,
    )

    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking<Unit> { withTimeout(8_000, block) }

    private suspend fun assertNothingOpen() {
        // The canceled call closes its connection on OkHttp's own thread.
        withTimeout(2_000) { while (http.dispatcher.runningCallsCount() > 0) yield() }
        assertEquals("a response or connection is still in use", http.connectionPool.idleConnectionCount(), http.connectionPool.connectionCount())
    }

    @Test fun cancelledDuringTheUploadReturnsQuicklyAndClosesTheConnection() = test {
        // The server never answers the upload, so only a real cancel ends it.
        uploadAnswer = MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
        val job = launch { client().extractFromVideoFile(src, video) }
        uploadBodyStarted.await()

        val t0 = System.nanoTime()
        job.cancelAndJoin()

        assertTrue("took ${(System.nanoTime() - t0) / 1_000_000} ms", System.nanoTime() - t0 < 2_000_000_000)
        assertTrue(job.isCancelled)
        assertNothingOpen()
        assertFalse("nothing to delete yet", requests.any { it.startsWith("DELETE") })
    }

    @Test fun cancelledWhileGoogleProcessesTheVideoDeletesIt() = test {
        val job = launch { client().extractFromVideoFile(src, video) }
        while ("GET /v1beta/files/abc" !in requests) yield()

        job.cancelAndJoin()

        assertTrue(deleted.await(2, TimeUnit.SECONDS))
        assertEquals("DELETE /v1beta/files/abc", requests.last())
        assertNothingOpen()
    }

    @Test fun cancelledJustWhenTheUploadIsAnsweredStillDeletesIt() = test {
        // This test's thread is held until OkHttp is completely done with the answer. So the answer is
        // there, but the import gets the cancel before it can go on.
        val answered = CountDownLatch(1)
        val job = launch { client().extractFromVideoFile(src, video) }
        uploadBodyStarted.await()
        http.dispatcher.idleCallback = Runnable { answered.countDown() }
        assertTrue(answered.await(5, TimeUnit.SECONDS))
        assertEquals("POST /session", requests.last())

        job.cancelAndJoin()

        assertTrue("the file stays at Google", deleted.await(2, TimeUnit.SECONDS))
        assertEquals("DELETE /v1beta/files/abc", requests.last())
        assertNothingOpen()
    }

    @Test fun anUploadAnswerThatCantBeReadIsStillDeleted() = test {
        uploadAnswer = MockResponse().setBody("""{"file":{"name":"files/abc","state":{"new":"shape"}}}""")
        expect("llm_error", "Video upload failed (unexpected answer).") { client().extractFromVideoFile(src, video) }
        assertTrue(deleted.await(2, TimeUnit.SECONDS))
    }

    @Test fun rememberedRightBeforeTheUploadStarts() = test {
        val atStart = mutableListOf<List<String>>()
        fileAnswer = MockResponse().setBody("""{"name":"files/abc","state":"FAILED"}""")
        expect("llm_error", "The AI couldn't process this video.") {
            client(onUploadStarting = { atStart += requests.toList() }).extractFromVideoFile(src, video)
        }
        assertEquals("once, before the first request", listOf(emptyList<String>()), atStart)
    }

    @Test fun smallVideosAreNotRemembered() = test {
        video.writeBytes(ByteArray(500))
        var starts = 0
        expect("llm_error", "AI service error (500). Try again.") {
            client(onUploadStarting = { starts++ }).extractFromVideoFile(src, video)
        }
        assertEquals(0, starts)
    }

    // ── the error texts stay ───────────────────────────────────────────────────

    @Test fun noAnswerInTimeIsTookTooLong() = test {
        uploadAnswer = MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
        val impatient = http.newBuilder().readTimeout(200, TimeUnit.MILLISECONDS).build()
        expect("network", "Gemini took too long to answer. Try again.") { client(impatient).extractFromVideoFile(src, video) }
        assertNothingOpen()
    }

    @Test fun noConnectionIsCantReachGemini() = test {
        val c = client()
        server.shutdown()
        expect("network", "Can't reach Gemini. Check your internet connection.") { c.extractFromText(src) }
    }

    @Test fun manyImportsAtOnceDontWaitForEachOther() = test {
        // OkHttp's own limit is 5 requests per host at a time; a hanging one mustn't hold up the rest.
        uploadAnswer = MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE)
        val c = client(GeminiClient.defaultHttpClient())
        val hanging = List(8) { async { c.extractFromVideoFile(src, video) } }
        while (requests.count { it == "POST /session" } < 8) yield()
        hanging.forEach { it.cancel() }
    }

    private suspend fun expect(code: String, message: String, block: suspend () -> Unit) {
        try {
            block()
        } catch (e: ExtractException) {
            assertEquals(code, e.code)
            assertEquals(message, e.message)
            return
        }
        fail("expected $code")
    }
}
