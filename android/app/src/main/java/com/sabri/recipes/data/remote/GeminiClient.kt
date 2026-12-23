package com.sabri.recipes.data.remote

import android.util.Log
import com.sabri.recipes.data.await
import com.sabri.recipes.data.Secret
import com.sabri.recipes.data.model.AppJson
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.data.model.IngredientDto
import com.sabri.recipes.data.model.RecipeDto
import com.sabri.recipes.data.model.SourceContent
import com.sabri.recipes.data.model.SourceDto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okio.BufferedSink
import java.io.File
import java.io.IOException
import java.io.InterruptedIOException
import java.io.OutputStream
import java.time.OffsetDateTime
import java.util.Base64
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** What the model returns (port of `ExtractedRecipe` in the old backend's schemas.py). */
@Serializable
data class ExtractedRecipe(
    @SerialName("is_recipe") val isRecipe: Boolean = false,
    val title: String = "",
    val servings: Int? = null,
    @SerialName("prep_minutes") val prepMinutes: Int? = null,
    @SerialName("cook_minutes") val cookMinutes: Int? = null,
    val ingredients: List<IngredientDto> = emptyList(),
    val steps: List<String> = emptyList(),
    val confidence: String = "low",
    val warnings: List<String> = emptyList(),
) {
    fun toRecipeDto(source: SourceDto?) = RecipeDto(
        source = source, title = title, servings = servings, prepMinutes = prepMinutes,
        cookMinutes = cookMinutes, ingredients = ingredients, steps = steps,
        confidence = confidence, warnings = warnings,
    )
}

/** The three ways of asking the AI for a recipe (port of the entry points in llm.py). */
interface RecipeAi {
    /** Cheap first pass: caption/description only. */
    suspend fun extractFromText(src: SourceContent): ExtractedRecipe

    /** Gemini watches public YouTube videos directly from the URL. */
    suspend fun extractFromYoutube(src: SourceContent): ExtractedRecipe

    /** A downloaded video (TikTok/Instagram): sent inline when small, via the Files API otherwise. */
    suspend fun extractFromVideoFile(src: SourceContent, file: File): ExtractedRecipe
}

/**
 * Gemini REST client (generateContent + Files API), using the user's own API key.
 *
 * [apiKey] and [model] are read for every request so a change in Settings applies immediately.
 * The key is only ever sent in the `x-goog-api-key` header and never logged.
 */
class GeminiClient(
    private val apiKey: () -> Secret,
    private val model: () -> String,
    private val baseUrl: HttpUrl = "https://generativelanguage.googleapis.com/".toHttpUrl(),
    private val http: OkHttpClient = defaultHttpClient(),
    private val pollIntervalMs: Long = 2_000,
    private val processingTimeoutMs: Long = 120_000,
    private val inlineMaxBytes: Long = INLINE_MAX_BYTES,
    /** Called when a retired model was replaced: (old model id, new model id). */
    private val onModelSwitched: (old: String, new: String) -> Unit = { _, _ -> },
    /** Waits before trying a busy request again (see [BusyRetry]); the tests record it instead. */
    private val retryWait: suspend (Long) -> Unit = { delay(it) },
    /** Called on an IO thread right before a big video is uploaded, for [UploadCleanup]. */
    private val onUploadStarting: () -> Unit = {},
) : RecipeAi, UploadedFiles {

    /**
     * Always the first call of an extraction, so this is where a retired model is noticed and
     * replaced (see [generateWithFallback]). The later video passes use the model that worked here.
     */
    override suspend fun extractFromText(src: SourceContent): ExtractedRecipe =
        generateWithFallback(listOf(textPart(contextText(src))))

    override suspend fun extractFromYoutube(src: SourceContent): ExtractedRecipe {
        val video = buildJsonObject { putJsonObject("fileData") { put("fileUri", src.url) } }
        return generate(listOf(video, textPart(contextText(src))))
    }

    override suspend fun extractFromVideoFile(src: SourceContent, file: File): ExtractedRecipe {
        val mime = videoMimeType(file)
        if (file.length() <= inlineMaxBytes) {
            Log.i(TAG, "sending video inline (${file.length() / 1024} KB)")
            return generate(listOf(INLINE_PLACEHOLDER_PART, textPart(contextText(src))), inline = file to mime)
        }
        Log.i(TAG, "uploading video via Files API (${file.length() / 1024} KB)")
        val key = requireKey()
        withContext(Dispatchers.IO) { onUploadStarting() }
        // Set on OkHttp's thread as soon as the answer is read, before the import goes on. A cancel while
        // it's still being read can miss it; UploadCleanup deletes that file at a later start.
        val name = AtomicReference<String?>()
        try {
            var f = upload(key, file, mime, onName = name::set)
            val deadline = System.currentTimeMillis() + processingTimeoutMs
            while (f.state == "PROCESSING") {
                if (System.currentTimeMillis() > deadline) {
                    throw ExtractException("llm_error", "Video processing took too long.")
                }
                delay(pollIntervalMs)
                f = getFile(key, f.name)
            }
            if (f.state == "FAILED") throw ExtractException("llm_error", "The AI couldn't process this video.")
            val video = buildJsonObject {
                putJsonObject("fileData") {
                    put("mimeType", f.mimeType ?: mime)
                    put("fileUri", f.uri)
                }
            }
            return generate(listOf(video, textPart(contextText(src))))
        } finally {
            // Always remove the uploaded copy, even when the extraction was cancelled.
            name.get()?.let { n -> withContext(NonCancellable) { runCatching { deleteFile(key, n) } } }
        }
    }

    // ── generateContent ────────────────────────────────────────────────────────

    /**
     * [generate], plus the automatic model switch: when Google says the model is retired or
     * unavailable (`bad_model`), pick the newest stable Flash model the key can use, report it via
     * [onModelSwitched] and retry once. One replacement at most, never a loop; every other error
     * (busy, key, network, location, …) is thrown as it is.
     */
    private suspend fun generateWithFallback(parts: List<JsonObject>): ExtractedRecipe {
        val failed = currentModel()
        try {
            return generate(parts, modelName = failed)
        } catch (e: ExtractException) {
            if (e.code != "bad_model") throw e
            val models = try {
                GeminiModels.list(requireKey(), baseUrl)
            } catch (listError: Exception) {
                if (listError is CancellationException) throw listError
                Log.w(TAG, "couldn't load the model list for a replacement: ${listError.message}")
                emptyList()
            }
            val replacement = ModelPicker.newestStableFlash(models, exclude = failed) ?: throw e
            Log.i(TAG, "model $failed is unavailable, switching to ${replacement.id}")
            onModelSwitched(failed, replacement.id)
            return generate(parts, modelName = replacement.id)
        }
    }

    private fun currentModel() = model().trim().removePrefix("models/")

    private suspend fun generate(
        parts: List<JsonObject>,
        inline: Pair<File, String>? = null,
        modelName: String = currentModel(),
    ): ExtractedRecipe = try {
        generateOnce(parts, inline, modelName, lowThinking = modelName in LOW_THINKING_MODELS)
    } catch (e: ExtractException) {
        // Safety net: if Google ever rejects the thinking setting, ask again without it.
        if (modelName !in LOW_THINKING_MODELS || e.code != "llm_error" || e.detail?.contains("thinking", ignoreCase = true) != true) throw e
        Log.w(TAG, "thinking setting rejected, retrying without it")
        generateOnce(parts, inline, modelName, lowThinking = false)
    }

    private suspend fun generateOnce(
        parts: List<JsonObject>,
        inline: Pair<File, String>?,
        modelName: String,
        lowThinking: Boolean,
    ): ExtractedRecipe {
        val key = requireKey()
        val body = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") { addJsonObject { put("text", GeminiPrompt.SYSTEM) } }
            }
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    put("parts", JsonArray(parts))
                }
            }
            putJsonObject("generationConfig") {
                put("responseMimeType", "application/json")
                put("responseJsonSchema", RESPONSE_SCHEMA)
                // Pulling a recipe out of a caption is a simple task: less thinking = faster, less quota.
                if (lowThinking) putJsonObject("thinkingConfig") { put("thinkingLevel", "LOW") }
            }
        }
        val url = baseUrl.newBuilder()
            .addPathSegments("v1beta/models")
            .addPathSegment("$modelName:generateContent")
            .build()
        val json = AppJson.encodeToString(JsonObject.serializer(), body)
        // When Gemini is busy, the same request is sent again after a short wait, at most
        // BusyRetry.MAX_ATTEMPTS times. Every other answer is thrown at once, like a busy one after
        // the last attempt (with that answer's details).
        var attempt = 1
        while (true) {
            // A fresh body for every attempt; InlineVideoBody reads the video file again when it's sent.
            val requestBody = if (inline == null) json.toRequestBody(JSON) else InlineVideoBody(json, inline.first, inline.second)
            val request = Request.Builder().url(url).header("x-goog-api-key", key).post(requestBody).build()
            val failed = when (val answer = execute(request) { it.text() }) {
                is Answer.Ok -> return parseRecipe(answer.value)
                is Answer.Failed -> answer
            }
            val wait = BusyRetry.waitBeforeRetry(failed.code, failed.body, attempt + 1)
                ?: throw mapError(failed.code, failed.body, modelName)
            attempt++
            Log.w(
                TAG,
                "HTTP ${failed.code} ${googleError(failed.body).first.ifEmpty { "-" }}: busy, " +
                    "trying again in $wait ms (attempt $attempt of ${BusyRetry.MAX_ATTEMPTS})",
            )
            retryWait(wait)
        }
    }

    private fun parseRecipe(responseText: String): ExtractedRecipe {
        val root = runCatching { AppJson.parseToJsonElement(responseText).jsonObject }.getOrNull()
            ?: throw ExtractException("llm_error", "The AI returned an unexpected answer. Try again.")
        val candidate = (root["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
        val parts = ((candidate?.get("content") as? JsonObject)?.get("parts") as? JsonArray).orEmpty()
        val answer = parts.mapNotNull { p ->
            val o = p as? JsonObject ?: return@mapNotNull null
            if ((o["thought"] as? JsonPrimitive)?.booleanOrNull == true) null
            else (o["text"] as? JsonPrimitive)?.contentOrNull
        }.joinToString("")
        if (answer.isBlank()) {
            throw ExtractException("llm_error", "The AI returned no result (possibly blocked by safety filters).")
        }
        return runCatching { AppJson.decodeFromString(ExtractedRecipe.serializer(), answer) }.getOrElse {
            throw ExtractException("llm_error", "The AI returned an unexpected answer. Try again.")
        }
    }

    // ── Files API (resumable upload) ───────────────────────────────────────────

    @Serializable
    private data class GeminiFile(
        val name: String,
        val uri: String = "",
        val mimeType: String? = null,
        val state: String = "PROCESSING",
    )

    @Serializable
    private data class UploadResponse(val file: GeminiFile)

    /** [onName] gets the file's name at Google as early as possible, on OkHttp's thread. */
    private suspend fun upload(key: String, file: File, mime: String, onName: (String) -> Unit): GeminiFile {
        val start = Request.Builder()
            .url(baseUrl.newBuilder().addPathSegments("upload/v1beta/files").build())
            .header("x-goog-api-key", key)
            .header("X-Goog-Upload-Protocol", "resumable")
            .header("X-Goog-Upload-Command", "start")
            .header("X-Goog-Upload-Header-Content-Length", file.length().toString())
            .header("X-Goog-Upload-Header-Content-Type", mime)
            .post("""{"file": {"display_name": "${UploadCleanup.UPLOAD_NAME}"}}""".toRequestBody(JSON))
            .build()
        val uploadUrl = call(start) { it.header("X-Goog-Upload-URL") }
            ?: throw ExtractException("llm_error", "Video upload failed (no upload URL).")
        val send = Request.Builder()
            .url(uploadUrl)
            .header("x-goog-api-key", key)
            .header("X-Goog-Upload-Offset", "0")
            .header("X-Goog-Upload-Command", "upload, finalize")
            .post(file.asRequestBody(mime.toMediaType()))
            .build()
        // The name is read on its own, so the file can be deleted even if the rest makes no sense.
        val text = call(send) { response -> response.text().also { text -> uploadedName(text)?.let(onName) } }
        return runCatching { AppJson.decodeFromString(UploadResponse.serializer(), text).file }.getOrElse {
            throw ExtractException("llm_error", "Video upload failed (unexpected answer).")
        }
    }

    private fun uploadedName(answer: String): String? = runCatching {
        ((AppJson.parseToJsonElement(answer).jsonObject["file"] as? JsonObject)?.get("name") as? JsonPrimitive)?.contentOrNull
    }.getOrNull()

    private suspend fun getFile(key: String, name: String): GeminiFile {
        val req = Request.Builder().url(fileUrl(name)).header("x-goog-api-key", key).get().build()
        val text = call(req) { it.text() }
        return runCatching { AppJson.decodeFromString(GeminiFile.serializer(), text) }.getOrElse {
            throw ExtractException("llm_error", "Couldn't check the uploaded video.")
        }
    }

    private suspend fun deleteFile(key: String, name: String) {
        val req = Request.Builder().url(fileUrl(name)).header("x-goog-api-key", key).delete().build()
        call(req) { }
    }

    @Serializable
    private data class ListedFile(val name: String? = null, val displayName: String? = null, val createTime: String? = null)

    @Serializable
    private data class ListResponse(val files: List<ListedFile> = emptyList(), val nextPageToken: String? = null)

    /** `GET v1beta/files`: the files behind this key, up to 100 per page. */
    override suspend fun uploadedFiles(pageToken: String?): UploadedFilesPage {
        val url = baseUrl.newBuilder().addPathSegments("v1beta/files").addQueryParameter("pageSize", "100")
        if (pageToken != null) url.addQueryParameter("pageToken", pageToken)
        val text = call(Request.Builder().url(url.build()).header("x-goog-api-key", requireKey()).get().build()) { it.text() }
        val list = runCatching { AppJson.decodeFromString(ListResponse.serializer(), text) }.getOrElse {
            throw ExtractException("llm_error", "Couldn't list the uploaded files.")
        }
        val files = list.files.mapNotNull { f ->
            val created = f.createTime?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }
            f.name?.takeIf { it.startsWith("files/") }?.let { UploadedFile(it, f.displayName, created) }
        }
        return UploadedFilesPage(files, list.nextPageToken?.ifEmpty { null })
    }

    override suspend fun deleteUploadedFile(name: String) = deleteFile(requireKey(), name)

    /** `files/abc123` → https://…/v1beta/files/abc123 */
    private fun fileUrl(name: String) = baseUrl.newBuilder().addPathSegment("v1beta").addPathSegments(name).build()

    // ── HTTP + errors ──────────────────────────────────────────────────────────

    private fun requireKey(): String {
        val key = when (val secret = apiKey()) {
            is Secret.Value -> secret.text.filterNot { it.isWhitespace() }
            Secret.None -> ""
            Secret.Unreadable -> throw ExtractException(
                "key_unreadable",
                "Couldn't read your saved Gemini key. Try again, or enter it again in Settings.",
            )
        }
        return key.ifEmpty { throw ExtractException("no_api_key", "Add your Gemini API key in Settings.") }
    }

    /** Google's answer: what I read from it, or the HTTP code and Google's error body. */
    private sealed interface Answer<out T> {
        class Ok<T>(val value: T) : Answer<T>
        class Failed(val code: Int, val body: String) : Answer<Nothing>
    }

    private fun Response.text(): String = body?.string().orEmpty()

    /** [execute], but a failed answer throws a mapped [ExtractException]. */
    private suspend fun <T> call(request: Request, modelName: String = model(), read: (Response) -> T): T =
        when (val answer = execute(request, read)) {
            is Answer.Ok -> answer.value
            is Answer.Failed -> throw mapError(answer.code, answer.body, modelName)
        }

    /**
     * Executes [request]. [read] takes what's needed out of a successful answer (on OkHttp's thread);
     * afterwards the response is closed, whatever happens. A network error throws a mapped
     * [ExtractException]. Cancelling the coroutine stops the request at once.
     */
    private suspend fun <T> execute(request: Request, read: (Response) -> T): Answer<T> {
        val answer = try {
            http.newCall(request).await { response ->
                if (response.isSuccessful) Answer.Ok(read(response)) else Answer.Failed(response.code, response.text())
            }
        } catch (e: IOException) {
            // The exception text names the host at most; the key is only in a header and never in it.
            val detail = listOfNotNull(e.javaClass.simpleName, e.message).joinToString(": ")
            Log.w(TAG, "request failed: $detail")
            throw if (e is InterruptedIOException) {
                // Connected fine, but no answer in time (slow model or a big video), not "no internet".
                ExtractException("network", "Gemini took too long to answer. Try again.", detail)
            } else {
                ExtractException("network", "Can't reach Gemini. Check your internet connection.", detail)
            }
        }
        if (answer is Answer.Failed) {
            // Only Google's answer is logged: never the key, the request headers or the request body.
            val (status, message) = googleError(answer.body)
            Log.w(TAG, "HTTP ${answer.code} ${status.ifEmpty { "-" }}: ${message.ifEmpty { "(no message)" }}")
        }
        return answer
    }

    companion object {
        private const val TAG = "Gemini"
        private val JSON: MediaType = "application/json".toMediaType()

        /** Videos up to this size are sent inline (base64 grows them by a third, staying under ~20 MB). */
        const val INLINE_MAX_BYTES = 15L * 1000 * 1000

        private val RESPONSE_SCHEMA: JsonElement by lazy { AppJson.parseToJsonElement(GeminiPrompt.RESPONSE_SCHEMA) }

        /**
         * Models that think by default and document `thinkingLevel: LOW` as their lowest level.
         * Only listed models get the setting, because other models reject or ignore it.
         */
        private val LOW_THINKING_MODELS = setOf("gemini-3.8-flash")

        private const val INLINE_MARKER = "__INLINE_VIDEO_DATA__"
        private val INLINE_PLACEHOLDER_PART = buildJsonObject {
            putJsonObject("inlineData") {
                put("mimeType", INLINE_MARKER)
                put("data", INLINE_MARKER)
            }
        }

        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS) // uploads
            // OkHttp's own limit for one host is 5: a few hanging imports would hold up all the others.
            .dispatcher(Dispatcher().apply { maxRequestsPerHost = maxRequests })
            .build()

        private fun textPart(text: String) = buildJsonObject { put("text", text) }

        /** Port of `_context_text`. */
        internal fun contextText(src: SourceContent): String = buildList {
            add("Platform: ${src.platform}")
            src.author?.let { add("Author: $it") }
            src.title?.let { add("Title: $it") }
            add("Caption / description:\n${src.description.ifEmpty { "(empty)" }}")
        }.joinToString("\n\n")

        internal fun videoMimeType(file: File): String = when (file.extension.lowercase()) {
            "webm" -> "video/webm"
            "mov" -> "video/quicktime"
            "3gp" -> "video/3gpp"
            else -> "video/mp4"
        }

        /** With "models/" in Google's message, these mean: this model can't be used (any more). */
        private val MODEL_GONE = listOf(
            "not found", "is not supported", "no longer available", "deprecated", "retired", "shut down",
        )

        /** `error.status` and `error.message` from Google's error body (empty strings when missing). */
        internal fun googleError(body: String): Pair<String, String> {
            val error = runCatching {
                AppJson.parseToJsonElement(body).jsonObject["error"] as? JsonObject
            }.getOrNull()
            fun field(name: String) = (error?.get(name) as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            return field("status") to field("message")
        }

        /**
         * Maps a failed Gemini response to a short message for the user. Decided on Google's
         * `error.status` and stable parts of `error.message`, not on the HTTP code alone, so e.g. a
         * 404 about a video isn't reported as "model not found". Google's own text always goes into
         * [ExtractException.detail].
         */
        internal fun mapError(code: Int, body: String, modelName: String): ExtractException {
            val (status, message) = googleError(body)
            val detail = listOf("HTTP $code", status, message).filter { it.isNotEmpty() }.joinToString(" · ")
            val msg = message.lowercase()
            val keyProblem = "api key" in msg || "api_key" in body.lowercase()
            val modelProblem = "models/" in msg && MODEL_GONE.any { it in msg }
            val locationProblem = status.equals("FAILED_PRECONDITION", ignoreCase = true) &&
                ("location" in msg || "not supported" in msg)
            fun error(errorCode: String, text: String) = ExtractException(errorCode, text, detail)
            return when {
                code == 429 && BusyRetry.isDailyQuota(body) ->
                    error("busy", "You've used up today's free Gemini requests. Try again tomorrow.")
                code == 429 -> error("busy", "AI rate limit reached (free tier). Wait a minute and try again.")
                code == 503 || status.equals("UNAVAILABLE", ignoreCase = true) ->
                    error("busy", "Gemini is overloaded right now. Try again in a moment.")
                keyProblem && code in setOf(400, 401, 403) -> error("bad_api_key", "The Gemini API key was rejected.")
                locationProblem -> error("location_unsupported", "Gemini isn't available in your current country or region.")
                code == 404 && modelProblem -> error(
                    "bad_model",
                    "Gemini model \"$modelName\" isn't available anymore. " +
                        "Pick another model in Settings (tip: \"Load all models for my key\").",
                )
                code == 404 -> error("llm_error", "Gemini couldn't complete the request (404). See details below.")
                code == 401 || code == 403 -> error("llm_error", "Gemini refused the request ($code). See details below.")
                code >= 500 -> error("llm_error", "AI service error ($code). Try again.")
                else -> error("llm_error", "AI request failed ($code): ${message.ifEmpty { "unknown error" }}")
            }
        }
    }

    /**
     * Request body with the video base64-encoded straight from disk into the JSON, so a 15 MB video
     * never sits in memory as a 20 MB string.
     */
    private class InlineVideoBody(json: String, private val file: File, private val mime: String) : RequestBody() {
        private val beforeMime: String
        private val betweenMimeAndData: String
        private val afterData: String

        init {
            val mimeAt = json.indexOf(INLINE_MARKER)
            val dataAt = json.indexOf(INLINE_MARKER, mimeAt + INLINE_MARKER.length)
            check(mimeAt >= 0 && dataAt > mimeAt)
            beforeMime = json.substring(0, mimeAt)
            betweenMimeAndData = json.substring(mimeAt + INLINE_MARKER.length, dataAt)
            afterData = json.substring(dataAt + INLINE_MARKER.length)
        }

        override fun contentType() = JSON

        override fun contentLength(): Long {
            val base64Length = (file.length() + 2) / 3 * 4
            return beforeMime.utf8Size() + mime.utf8Size() + betweenMimeAndData.utf8Size() + base64Length +
                afterData.utf8Size()
        }

        override fun writeTo(sink: BufferedSink) {
            sink.writeUtf8(beforeMime).writeUtf8(mime).writeUtf8(betweenMimeAndData)
            val notClosing = object : OutputStream() {
                override fun write(b: Int) { sink.writeByte(b) }
                override fun write(b: ByteArray, off: Int, len: Int) { sink.write(b, off, len) }
            }
            Base64.getEncoder().wrap(notClosing).use { encoder -> file.inputStream().use { it.copyTo(encoder) } }
            sink.writeUtf8(afterData)
        }

        private fun String.utf8Size(): Long = toByteArray(Charsets.UTF_8).size.toLong()
    }
}
