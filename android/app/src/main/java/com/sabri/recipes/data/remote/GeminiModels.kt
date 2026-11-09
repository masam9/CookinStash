package com.sabri.recipes.data.remote

import com.sabri.recipes.data.model.AppJson
import com.sabri.recipes.data.model.ExtractException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Lists the Gemini models an API key can use, straight from Google. */
object GeminiModels {
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models"

    @Serializable
    private data class ModelDto(
        val name: String,
        val displayName: String? = null,
        val supportedGenerationMethods: List<String> = emptyList(),
    )

    @Serializable
    private data class ListResponse(val models: List<ModelDto> = emptyList(), val nextPageToken: String? = null)

    data class Model(val id: String, val displayName: String)

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /** Throws [ExtractException] with a readable message if the key is wrong or Google can't be reached. */
    suspend fun list(apiKey: String): List<Model> = withContext(Dispatchers.IO) {
        val out = mutableListOf<Model>()
        var pageToken: String? = null
        do {
            val url = BASE.toHttpUrl().newBuilder()
                .addQueryParameter("pageSize", "1000")
                .apply { pageToken?.let { addQueryParameter("pageToken", it) } }
                .build()
            val req = Request.Builder().url(url).header("x-goog-api-key", apiKey).build()
            val body = try {
                client.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    when {
                        resp.isSuccessful -> text
                        resp.code == 400 || resp.code == 401 || resp.code == 403 ->
                            throw ExtractException("bad_api_key", "Google rejected this API key.")
                        else -> throw ExtractException("http_${resp.code}", "Couldn't load models (${resp.code}).")
                    }
                }
            } catch (e: IOException) {
                throw ExtractException("network", "Can't reach Google. Check your internet connection.")
            }
            val page = AppJson.decodeFromString(ListResponse.serializer(), body)
            page.models
                .filter { "generateContent" in it.supportedGenerationMethods && "gemini" in it.name }
                .mapTo(out) { Model(it.name.removePrefix("models/"), it.displayName ?: it.name.removePrefix("models/")) }
            pageToken = page.nextPageToken?.takeIf { it.isNotBlank() }
        } while (pageToken != null)
        out.distinctBy { it.id }.sortedBy { it.id }
    }
}
