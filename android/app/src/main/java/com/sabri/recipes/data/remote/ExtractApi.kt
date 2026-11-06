package com.sabri.recipes.data.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import retrofit2.http.Body
import retrofit2.http.POST
import java.io.IOException
import java.util.concurrent.TimeUnit

@Serializable
data class ExtractRequest(val url: String)

@Serializable
data class ExtractTextRequest(val text: String)

@Serializable
data class SourceDto(
    val platform: String,
    val url: String,
    val author: String? = null,
    val thumbnail: String? = null,
)

@Serializable
data class IngredientDto(
    val section: String? = null,
    val quantity: Double? = null,
    val unit: String? = null,
    val name: String,
    val note: String? = null,
)

@Serializable
data class RecipeDto(
    val source: SourceDto? = null,
    val title: String,
    val servings: Int? = null,
    @SerialName("prep_minutes") val prepMinutes: Int? = null,
    @SerialName("cook_minutes") val cookMinutes: Int? = null,
    val ingredients: List<IngredientDto> = emptyList(),
    val steps: List<String> = emptyList(),
    val confidence: String = "medium",
    val warnings: List<String> = emptyList(),
)

interface ExtractService {
    @POST("extract")
    suspend fun extract(@Body body: ExtractRequest): RecipeDto

    @POST("extract-text")
    suspend fun extractText(@Body body: ExtractTextRequest): RecipeDto
}

/** Error shown to the user, with a machine code from the backend (`detail.code`). */
class ExtractException(val code: String, override val message: String) : Exception(message)

object ExtractApi {
    val json = Json { ignoreUnknownKeys = true; explicitNulls = false }

    fun create(baseUrl: String, token: String, geminiKey: String = "", geminiModel: String = ""): ExtractService {
        val client = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS) // video transcription can be slow
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                if (token.isNotBlank()) req.header("X-App-Token", token)
                if (geminiKey.isNotBlank()) req.header("X-Gemini-Key", geminiKey)
                if (geminiModel.isNotBlank()) req.header("X-Gemini-Model", geminiModel)
                chain.proceed(req.build())
            }
            .build()
        return Retrofit.Builder()
            .baseUrl(if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/")
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(ExtractService::class.java)
    }

    /** Turn network/HTTP failures into a readable [ExtractException]. */
    fun toUserError(t: Throwable): ExtractException = when (t) {
        is ExtractException -> t
        is HttpException -> {
            val body = runCatching { t.response()?.errorBody()?.string() }.getOrNull()
            val detail = runCatching { json.parseToJsonElement(body ?: "") as JsonObject }.getOrNull()?.get("detail")
            val (code, msg) = parseDetail(detail)
            ExtractException(code ?: "http_${t.code()}", msg ?: "Server error (${t.code()}).")
        }
        is IOException -> ExtractException(
            "network",
            "Can't reach the recipe server. Check your connection and the server address in Settings.",
        )
        else -> ExtractException("unknown", t.message ?: "Something went wrong.")
    }

    private fun parseDetail(detail: JsonElement?): Pair<String?, String?> = when (detail) {
        is JsonObject -> (detail["code"] as? JsonPrimitive)?.contentOrNull to
            (detail["message"] as? JsonPrimitive)?.contentOrNull
        is JsonPrimitive -> null to detail.contentOrNull
        else -> null to null
    }
}
