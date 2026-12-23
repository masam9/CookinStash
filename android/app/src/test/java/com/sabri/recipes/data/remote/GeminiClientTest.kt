package com.sabri.recipes.data.remote

import com.sabri.recipes.data.Secret
import com.sabri.recipes.data.model.AppJson
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.data.model.SourceContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.Base64

class GeminiClientTest {
    private lateinit var server: MockWebServer
    private var key: Secret = Secret.Value("test-key")

    private val src = SourceContent(
        platform = "tiktok", url = "https://www.tiktok.com/@chef/video/1", title = "Pasta",
        description = "Pasta for 2: 200g spaghetti, 2 cloves garlic", author = "chef", thumbnail = null,
    )

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
    }

    @After fun tearDown() = server.shutdown()

    private var model = "gemini-test"
    private val switches = mutableListOf<Pair<String, String>>()
    // The waits before busy retries; recorded instead of waited.
    private val waits = mutableListOf<Long>()

    private fun client(
        inlineMaxBytes: Long = GeminiClient.INLINE_MAX_BYTES,
        retryWait: suspend (Long) -> Unit = { waits += it },
    ) = GeminiClient(
        apiKey = { key },
        model = { model },
        baseUrl = server.url("/"),
        pollIntervalMs = 1,
        inlineMaxBytes = inlineMaxBytes,
        onModelSwitched = { old, new -> switches += old to new },
        retryWait = retryWait,
    )

    private fun retired(name: String = "gemini-test") = MockResponse().setResponseCode(404).setBody(
        """{"error":{"code":404,"message":"This model models/$name is no longer available to new users. Please update your code to use models/gemini-9.9-flash.","status":"NOT_FOUND"}}""",
    )

    private fun modelList(vararg ids: String) = MockResponse().setBody(
        ids.joinToString(",", """{"models":[""", "]}") {
            """{"name":"models/$it","displayName":"$it","supportedGenerationMethods":["generateContent"]}"""
        },
    )

    private fun answer(recipeJson: String = RECIPE_JSON) = MockResponse().setBody(
        """{"candidates":[{"content":{"role":"model","parts":[{"text":${JsonPrimitive(recipeJson)}}]},"finishReason":"STOP"}]}""",
    )

    private fun RecordedRequest.json(): JsonObject = AppJson.parseToJsonElement(body.readUtf8()).jsonObject

    // ── request shape ──────────────────────────────────────────────────────────

    @Test fun textRequestHasKeyHeaderPromptAndSchema() = runBlocking {
        server.enqueue(answer())
        client().extractFromText(src)

        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/v1beta/models/gemini-test:generateContent", req.path)
        assertEquals("test-key", req.getHeader("x-goog-api-key"))
        assertFalse("key must not be in the URL", req.path!!.contains("test-key"))

        val body = req.json()
        val system = body["systemInstruction"]!!.jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertEquals(GeminiPrompt.SYSTEM, system)
        val config = body["generationConfig"]!!.jsonObject
        assertEquals("application/json", config["responseMimeType"]!!.jsonPrimitive.content)
        val schema = config["responseJsonSchema"]!!.jsonObject
        assertEquals(
            setOf("is_recipe", "title", "servings", "prep_minutes", "cook_minutes", "ingredients", "steps", "confidence", "warnings"),
            schema["properties"]!!.jsonObject.keys,
        )
        val text = body["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject["text"]!!.jsonPrimitive.content
        assertTrue(text.startsWith("Platform: tiktok\n\nAuthor: chef\n\nTitle: Pasta\n\nCaption / description:\n"))
    }

    @Test fun parsesTheRecipe() = runBlocking {
        server.enqueue(answer())
        val r = client().extractFromText(src)
        assertTrue(r.isRecipe)
        assertEquals("Garlic spaghetti", r.title)
        assertEquals(2, r.servings)
        assertEquals(2, r.ingredients.size)
        assertEquals(200.0, r.ingredients[0].quantity!!, 1e-9)
        assertEquals("g", r.ingredients[0].unit)
        assertEquals("high", r.confidence)
    }

    @Test fun youtubeSendsTheUrlAsFileData() = runBlocking {
        server.enqueue(answer())
        client().extractFromYoutube(src.copy(platform = "youtube", url = "https://youtu.be/abc"))
        val parts = server.takeRequest().json()["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray
        assertEquals("https://youtu.be/abc", parts[0].jsonObject["fileData"]!!.jsonObject["fileUri"]!!.jsonPrimitive.content)
    }

    @Test fun smallVideoIsSentInline() = runBlocking {
        val video = File.createTempFile("video", ".mp4").apply { writeBytes(ByteArray(1000) { it.toByte() }); deleteOnExit() }
        server.enqueue(answer())
        client().extractFromVideoFile(src, video)

        val req = server.takeRequest()
        assertEquals("/v1beta/models/gemini-test:generateContent", req.path)
        val inline = req.json()["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject["inlineData"]!!.jsonObject
        assertEquals("video/mp4", inline["mimeType"]!!.jsonPrimitive.content)
        assertEquals(Base64.getEncoder().encodeToString(video.readBytes()), inline["data"]!!.jsonPrimitive.content)
        assertEquals(1, server.requestCount)
    }

    @Test fun bigVideoUsesFilesApiAndIsDeleted() = runBlocking {
        val video = File.createTempFile("video", ".mp4").apply { writeBytes(ByteArray(2000)); deleteOnExit() }
        val uploadUrl = server.url("/upload-session/xyz").toString()
        server.enqueue(MockResponse().setHeader("X-Goog-Upload-URL", uploadUrl))
        server.enqueue(MockResponse().setBody("""{"file":{"name":"files/abc","uri":"https://g/files/abc","mimeType":"video/mp4","state":"PROCESSING"}}"""))
        server.enqueue(MockResponse().setBody("""{"name":"files/abc","uri":"https://g/files/abc","mimeType":"video/mp4","state":"ACTIVE"}"""))
        server.enqueue(answer())
        server.enqueue(MockResponse().setBody("{}"))

        val r = client(inlineMaxBytes = 1000).extractFromVideoFile(src, video)
        assertTrue(r.isRecipe)

        val start = server.takeRequest()
        assertEquals("/upload/v1beta/files", start.path)
        assertEquals("resumable", start.getHeader("X-Goog-Upload-Protocol"))
        assertEquals("start", start.getHeader("X-Goog-Upload-Command"))
        assertEquals("2000", start.getHeader("X-Goog-Upload-Header-Content-Length"))
        assertEquals("test-key", start.getHeader("x-goog-api-key"))

        val upload = server.takeRequest()
        assertEquals("/upload-session/xyz", upload.path)
        assertEquals("upload, finalize", upload.getHeader("X-Goog-Upload-Command"))
        assertEquals(2000L, upload.bodySize)

        val poll = server.takeRequest()
        assertEquals("GET", poll.method)
        assertEquals("/v1beta/files/abc", poll.path)

        val generate = server.takeRequest()
        val fileData = generate.json()["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject["fileData"]!!.jsonObject
        assertEquals("https://g/files/abc", fileData["fileUri"]!!.jsonPrimitive.content)

        val delete = server.takeRequest()
        assertEquals("DELETE", delete.method)
        assertEquals("/v1beta/files/abc", delete.path)
    }

    @Test fun uploadedVideoIsDeletedEvenWhenGenerationFails() = runBlocking {
        val video = File.createTempFile("video", ".mp4").apply { writeBytes(ByteArray(2000)); deleteOnExit() }
        server.enqueue(MockResponse().setHeader("X-Goog-Upload-URL", server.url("/upload-session/xyz").toString()))
        server.enqueue(MockResponse().setBody("""{"file":{"name":"files/abc","uri":"https://g/files/abc","state":"ACTIVE"}}"""))
        server.enqueue(MockResponse().setResponseCode(500))
        server.enqueue(MockResponse().setBody("{}"))

        expectCode("llm_error") { client(inlineMaxBytes = 1000).extractFromVideoFile(src, video) }
        repeat(3) { server.takeRequest() }
        assertEquals("DELETE", server.takeRequest().method)
    }

    // ── errors ─────────────────────────────────────────────────────────────────

    @Test fun rateLimitIsBusy() = errorTest(429, """{"error":{"code":429,"message":"Resource exhausted","status":"RESOURCE_EXHAUSTED"}}""", "busy")

    @Test fun forbiddenWithoutKeyProblemIsLlmError() =
        errorTest(403, """{"error":{"code":403,"message":"Permission denied","status":"PERMISSION_DENIED"}}""", "llm_error")

    @Test fun forbiddenKeyProblemIsBadKey() = errorTest(
        403,
        """{"error":{"code":403,"message":"Method doesn't allow unregistered callers (callers without established identity). Please use API Key or other form of API consumer identity to call this API.","status":"PERMISSION_DENIED"}}""",
        "bad_api_key",
    )

    @Test fun overloadedIsBusy() =
        errorTest(503, """{"error":{"code":503,"message":"The model is overloaded. Please try again later.","status":"UNAVAILABLE"}}""", "busy")

    @Test fun locationIsLocationUnsupported() = errorTest(
        400,
        """{"error":{"code":400,"message":"User location is not supported for the API use.","status":"FAILED_PRECONDITION"}}""",
        "location_unsupported",
    )

    @Test fun modelNotFoundIsBadModelWithDetail() = runBlocking {
        val body = """{"error":{"code":404,"message":"models/gemini-test is not found for API version v1beta, or is not supported for generateContent.","status":"NOT_FOUND"}}"""
        val e = errorTestReturning(404, body, "bad_model")
        assertTrue(e.message, "gemini-test" in e.message)
        assertEquals(
            "HTTP 404 · NOT_FOUND · models/gemini-test is not found for API version v1beta, or is not supported for generateContent.",
            e.detail,
        )
    }

    @Test fun otherNotFoundIsLlmErrorWithDetail() = runBlocking {
        val e = errorTestReturning(
            404,
            """{"error":{"code":404,"message":"Requested entity was not found.","status":"NOT_FOUND"}}""",
            "llm_error",
        )
        assertEquals("HTTP 404 · NOT_FOUND · Requested entity was not found.", e.detail)
    }

    // ── retired model → automatic fallback ─────────────────────────────────────

    @Test fun retiredModelIsBadModel() {
        val body = """{"error":{"code":404,"message":"This model models/gemini-2.5-flash is no longer available to new users. Please update your code to use models/gemini-3.8-flash","status":"NOT_FOUND"}}"""
        assertEquals("bad_model", GeminiClient.mapError(404, body, "gemini-2.5-flash").code)
        for (word in listOf("deprecated", "retired", "shut down")) {
            val other = """{"error":{"code":404,"message":"models/gemini-2.5-flash has been $word.","status":"NOT_FOUND"}}"""
            assertEquals(word, "bad_model", GeminiClient.mapError(404, other, "gemini-2.5-flash").code)
        }
    }

    @Test fun retiredModelSwitchesToNewestStableFlashLiteAndRetriesOnce() = runBlocking {
        server.enqueue(retired())
        server.enqueue(modelList("gemini-test", "gemini-3.8-flash", "gemini-3.10-flash", "gemini-4.0-flash-preview", "gemini-3.10-flash-lite"))
        server.enqueue(answer())

        val recipe = client().extractFromText(src)

        assertTrue(recipe.isRecipe)
        assertEquals(listOf("gemini-test" to "gemini-3.10-flash-lite"), switches)
        assertEquals(3, server.requestCount)
        assertTrue(server.takeRequest().path!!.endsWith("/v1beta/models/gemini-test:generateContent"))
        val list = server.takeRequest()
        assertTrue(list.path!!, list.path!!.startsWith("/v1beta/models?"))
        assertEquals("test-key", list.getHeader("x-goog-api-key"))
        assertTrue(server.takeRequest().path!!.endsWith("/v1beta/models/gemini-3.10-flash-lite:generateContent"))
    }

    @Test fun replacementFailingTooIsBadModelWithoutAThirdTry() = runBlocking {
        server.enqueue(retired())
        server.enqueue(modelList("gemini-3.8-flash", "gemini-3.6-flash"))
        server.enqueue(retired("gemini-3.8-flash"))

        expectCode("bad_model") { client().extractFromText(src) }

        assertEquals(3, server.requestCount) // generate, list, generate; nothing after that
        assertEquals(1, switches.size)
    }

    @Test fun noSuitableReplacementIsBadModel() = runBlocking {
        server.enqueue(retired())
        server.enqueue(modelList("gemini-test", "gemini-4.0-flash-preview", "gemini-3.8-pro"))

        expectCode("bad_model") { client().extractFromText(src) }

        assertEquals(2, server.requestCount)
        assertTrue(switches.isEmpty())
    }

    @Test fun otherErrorsNeverTriggerTheFallback() = runBlocking {
        val errors = listOf(
            "llm_error" to MockResponse().setResponseCode(404).setBody("""{"error":{"code":404,"message":"Requested entity was not found.","status":"NOT_FOUND"}}"""),
            "bad_api_key" to MockResponse().setResponseCode(400).setBody("""{"error":{"code":400,"message":"API key not valid.","status":"INVALID_ARGUMENT"}}"""),
        )
        for ((code, response) in errors) {
            server.enqueue(response)
            expectCode(code) { client().extractFromText(src) }
        }
        assertEquals(errors.size, server.requestCount) // one request each: no model list, no retry
        // Busy is tried 3 times (see the retry tests), but never looks for another model.
        repeat(3) { server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":{"code":429,"message":"Resource exhausted","status":"RESOURCE_EXHAUSTED"}}""")) }
        expectCode("busy") { client().extractFromText(src) }
        assertEquals(errors.size + 3, server.requestCount)
        assertTrue(switches.isEmpty())
    }

    @Test fun videoPassesNeverTriggerTheFallback() = runBlocking {
        server.enqueue(retired())
        expectCode("bad_model") { client().extractFromYoutube(src) }
        assertEquals(1, server.requestCount)
    }

    // ── thinking ───────────────────────────────────────────────────────────────

    @Test fun lowThinkingIsOnlySentToModelsThatDocumentIt() = runBlocking {
        server.enqueue(answer())
        client().extractFromText(src)
        val other = server.takeRequest().json()["generationConfig"]!!.jsonObject
        assertFalse("thinkingConfig" in other)

        model = "gemini-3.8-flash"
        server.enqueue(answer())
        client().extractFromText(src)
        val config = server.takeRequest().json()["generationConfig"]!!.jsonObject
        assertEquals("LOW", config["thinkingConfig"]!!.jsonObject["thinkingLevel"]!!.jsonPrimitive.content)
    }

    @Test fun rejectedThinkingSettingIsRetriedWithoutIt() = runBlocking {
        model = "gemini-3.8-flash"
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"code":400,"message":"Thinking level LOW is not supported.","status":"INVALID_ARGUMENT"}}"""))
        server.enqueue(answer())

        assertTrue(client().extractFromText(src).isRecipe)

        server.takeRequest()
        assertFalse("thinkingConfig" in server.takeRequest().json()["generationConfig"]!!.jsonObject)
    }

    @Test fun detailIsAlwaysFilledFromGooglesBody() {
        val cases = listOf(
            429 to "RESOURCE_EXHAUSTED", 400 to "INVALID_ARGUMENT", 400 to "FAILED_PRECONDITION",
            403 to "PERMISSION_DENIED", 404 to "NOT_FOUND", 500 to "INTERNAL", 503 to "UNAVAILABLE",
        )
        for ((code, status) in cases) {
            val e = GeminiClient.mapError(code, """{"error":{"code":$code,"message":"boom $code","status":"$status"}}""", "m")
            assertEquals("HTTP $code · $status · boom $code", e.detail)
        }
        // Parts Google didn't send are skipped.
        assertEquals("HTTP 500", GeminiClient.mapError(500, "not json", "m").detail)
        assertEquals("HTTP 404 · gone", GeminiClient.mapError(404, """{"error":{"message":"gone"}}""", "m").detail)
    }

    @Test fun invalidKeyIsBadKey() = errorTest(
        400,
        """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT","details":[{"reason":"API_KEY_INVALID"}]}}""",
        "bad_api_key",
    )

    @Test fun unknownModelIsBadModel() = errorTest(404, """{"error":{"code":404,"message":"models/gemini-test is not found","status":"NOT_FOUND"}}""", "bad_model")

    @Test fun serverErrorIsLlmError() = errorTest(500, """{"error":{"code":500,"message":"Internal","status":"INTERNAL"}}""", "llm_error")

    @Test fun otherBadRequestIsLlmError() = errorTest(400, """{"error":{"code":400,"message":"Bad schema","status":"INVALID_ARGUMENT"}}""", "llm_error")

    @Test fun emptyCandidatesIsLlmError() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"candidates":[]}"""))
        expectCode("llm_error") { client().extractFromText(src) }
    }

    @Test fun blockedPromptIsLlmError() = runBlocking {
        server.enqueue(MockResponse().setBody("""{"promptFeedback":{"blockReason":"SAFETY"}}"""))
        expectCode("llm_error") { client().extractFromText(src) }
    }

    @Test fun noKeyFailsWithoutCallingGoogle() = runBlocking {
        for (none in listOf(Secret.None, Secret.Value("  "))) {
            key = none
            val e = errorOf { client().extractFromText(src) }
            assertEquals("no_api_key", e.code)
            assertEquals("Add your Gemini API key in Settings.", e.message)
        }
        assertEquals(0, server.requestCount)
    }

    @Test fun anUnreadableKeyIsNotAMissingOne() = runBlocking {
        key = Secret.Unreadable
        val e = errorOf { client().extractFromText(src) }
        assertEquals("key_unreadable", e.code)
        assertEquals("Couldn't read your saved Gemini key. Try again, or enter it again in Settings.", e.message)
        assertEquals(0, server.requestCount)
        // It was only for a moment: Retry works.
        key = Secret.Value("test-key")
        server.enqueue(answer())
        client().extractFromText(src)
        assertEquals("test-key", server.takeRequest().getHeader("x-goog-api-key"))
    }

    private suspend fun errorOf(block: suspend () -> Unit): ExtractException = try {
        block()
        throw AssertionError("no error")
    } catch (e: ExtractException) {
        e
    }

    @Test fun unreachableIsNetwork() = runBlocking {
        val c = client()
        server.shutdown()
        expectCode("network") { c.extractFromText(src) }
    }

    // ── trying again when busy ─────────────────────────────────────────────────

    private fun busy503(n: Int = 1) = MockResponse().setResponseCode(503)
        .setBody("""{"error":{"code":503,"message":"The model is overloaded ($n). Please try again later.","status":"UNAVAILABLE"}}""")

    private fun busy429() = MockResponse().setResponseCode(429)
        .setBody("""{"error":{"code":429,"message":"Resource has been exhausted (e.g. check quota).","status":"RESOURCE_EXHAUSTED"}}""")

    private fun dailyQuota() = MockResponse().setResponseCode(429).setBody(
        """{"error":{"code":429,"message":"You exceeded your current quota. Please retry in 4.2s.","status":"RESOURCE_EXHAUSTED",
           "details":[
             {"@type":"type.googleapis.com/google.rpc.QuotaFailure","violations":[{"quotaMetric":"generativelanguage.googleapis.com/generate_content_free_tier_requests","quotaId":"GenerateRequestsPerDayPerProjectPerModel-FreeTier","quotaDimensions":{"model":"gemini-test"}}]},
             {"@type":"type.googleapis.com/google.rpc.RetryInfo","retryDelay":"4s"}]}}""",
    )

    @Test fun overloadedThenFineReturnsTheRecipe() = runBlocking {
        server.enqueue(busy503())
        server.enqueue(answer())
        assertTrue(client().extractFromText(src).isRecipe)
        assertEquals(2, server.requestCount)
        assertEquals(listOf(2_000L), waits)
    }

    @Test fun rateLimitedTwiceThenFineReturnsTheRecipe() = runBlocking {
        server.enqueue(busy429())
        server.enqueue(busy429())
        server.enqueue(answer())
        assertTrue(client().extractFromText(src).isRecipe)
        assertEquals(3, server.requestCount)
        assertEquals(listOf(2_000L, 5_000L), waits)
    }

    @Test fun busyThreeTimesGivesUpWithTheLastAnswer() = runBlocking {
        server.enqueue(busy503(1))
        server.enqueue(busy503(2))
        server.enqueue(busy503(3))
        server.enqueue(answer()) // must never be asked for
        try {
            client().extractFromText(src)
            fail("expected busy")
        } catch (e: ExtractException) {
            assertEquals("busy", e.code)
            assertEquals("Gemini is overloaded right now. Try again in a moment.", e.message)
            assertEquals("HTTP 503 · UNAVAILABLE · The model is overloaded (3). Please try again later.", e.detail)
        }
        assertEquals(3, server.requestCount)
        assertEquals(listOf(2_000L, 5_000L), waits)
    }

    @Test fun usedUpDailyQuotaIsNotRetriedAndSaysSo() = runBlocking {
        server.enqueue(dailyQuota())
        server.enqueue(answer())
        try {
            client().extractFromText(src)
            fail("expected busy")
        } catch (e: ExtractException) {
            assertEquals("busy", e.code)
            assertEquals("You've used up today's free Gemini requests. Try again tomorrow.", e.message)
            assertTrue(e.detail!!.startsWith("HTTP 429 · RESOURCE_EXHAUSTED · You exceeded your current quota"))
        }
        assertEquals(1, server.requestCount)
        assertTrue(waits.isEmpty())
    }

    @Test fun keyAndModelErrorsAreNotRetried() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}"""))
        expectCode("bad_api_key") { client().extractFromYoutube(src) }
        assertEquals(1, server.requestCount)

        server.enqueue(retired())
        expectCode("bad_model") { client().extractFromYoutube(src) }
        assertEquals(2, server.requestCount)
        assertTrue(waits.isEmpty())
    }

    @Test fun anInlineVideoIsSentInFullAgain() = runBlocking {
        val video = File.createTempFile("video", ".mp4").apply { writeBytes(ByteArray(1000) { (it * 7).toByte() }); deleteOnExit() }
        server.enqueue(busy503())
        server.enqueue(answer())
        assertTrue(client().extractFromVideoFile(src, video).isRecipe)

        val expected = Base64.getEncoder().encodeToString(video.readBytes())
        repeat(2) {
            val req = server.takeRequest()
            val inline = req.json()["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray[0].jsonObject["inlineData"]!!.jsonObject
            assertEquals(expected, inline["data"]!!.jsonPrimitive.content)
        }
        assertEquals(listOf(2_000L), waits)
    }

    @Test fun cancellingDuringTheWaitSendsNothingMore() = runBlocking {
        server.enqueue(busy503())
        server.enqueue(answer())
        val waiting = CompletableDeferred<Unit>()
        val job = launch {
            client(retryWait = { waiting.complete(Unit); awaitCancellation() }).extractFromText(src)
        }
        waiting.await()
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
        assertEquals(1, server.requestCount)
    }

    private fun errorTest(code: Int, body: String, expected: String) {
        runBlocking { errorTestReturning(code, body, expected) }
    }

    private suspend fun errorTestReturning(code: Int, body: String, expected: String): ExtractException {
        // A busy answer is tried 3 times; every attempt gets the same answer here.
        repeat(if (expected == "busy") BusyRetry.MAX_ATTEMPTS else 1) {
            server.enqueue(MockResponse().setResponseCode(code).setBody(body))
        }
        server.enqueue(modelList()) // a bad_model looks for a replacement; there is none here
        try {
            client().extractFromText(src)
            fail("expected ExtractException $expected")
            throw AssertionError()
        } catch (e: ExtractException) {
            assertEquals(expected, e.code)
            assertNotNull("detail is filled when Google sends an error body", e.detail)
            return e
        }
    }

    private suspend fun expectCode(code: String, block: suspend () -> Unit) {
        try {
            block()
            fail("expected ExtractException $code")
        } catch (e: ExtractException) {
            assertEquals(code, e.code)
        }
    }

    private companion object {
        val RECIPE_JSON = """
            {"is_recipe": true, "title": "Garlic spaghetti", "servings": 2, "prep_minutes": 5, "cook_minutes": 10,
             "ingredients": [
               {"section": null, "quantity": 200, "unit": "g", "name": "spaghetti", "note": null},
               {"section": null, "quantity": 2, "unit": "clove", "name": "garlic", "note": "minced"}
             ],
             "steps": ["Boil the pasta.", "Fry the garlic."], "confidence": "high", "warnings": []}
        """.trimIndent()
    }
}
