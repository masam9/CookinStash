package com.sabri.recipes.data.remote

import com.sabri.recipes.data.model.AppJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlin.math.roundToLong

/**
 * When Gemini answers "busy" (429, or 503 / UNAVAILABLE), the same request is tried again after a
 * short wait, at most [MAX_ATTEMPTS] times in total. A used-up daily quota is never retried: waiting
 * seconds can't fix it, even though Google sends a short RetryInfo with it too.
 *
 * Decided on Google's structured `error.details` only (QuotaFailure and RetryInfo), never on the
 * human-readable message.
 */
internal object BusyRetry {
    const val MAX_ATTEMPTS = 3

    /** A RetryInfo longer than this is too long to sit on the loading screen: the error shows at once. */
    private const val MAX_RETRY_DELAY_MS = 30_000L

    /** Added to Google's RetryInfo, so the next attempt doesn't arrive a moment too early. */
    private const val EXTRA_MS = 500L

    /** Without a RetryInfo: before attempt 2 and before attempt 3. */
    private val DEFAULT_WAITS = mapOf(2 to 2_000L, 3 to 5_000L)

    /** How long to wait before attempt [nextAttempt] (2 or 3), or null if this answer must not be retried. */
    fun waitBeforeRetry(code: Int, body: String, nextAttempt: Int): Long? {
        if (nextAttempt > MAX_ATTEMPTS) return null
        if (!isBusy(code, body)) return null
        val details = details(body)
        if (isDailyQuota(details)) return null
        val retryDelay = details.retryDelayMs ?: return DEFAULT_WAITS[nextAttempt]
        return if (retryDelay > MAX_RETRY_DELAY_MS) null else retryDelay + EXTRA_MS
    }

    /** The answers mapError reports as `busy`: any 429, and 503 or status UNAVAILABLE. */
    fun isBusy(code: Int, body: String): Boolean =
        code == 429 || code == 503 || GeminiClient.googleError(body).first.equals("UNAVAILABLE", ignoreCase = true)

    /** True when Google says a daily quota is used up (a QuotaFailure `quotaId` containing "PerDay"). */
    fun isDailyQuota(body: String): Boolean = isDailyQuota(details(body))

    private fun isDailyQuota(details: Details): Boolean = details.quotaIds.any { it.contains("PerDay", ignoreCase = true) }

    private class Details(val quotaIds: List<String>, val retryDelayMs: Long?)

    /** `error.details[]`: every QuotaFailure `quotaId` and the RetryInfo `retryDelay`. Broken JSON means none. */
    private fun details(body: String): Details {
        val list = runCatching {
            (AppJson.parseToJsonElement(body).jsonObject["error"] as? JsonObject)?.get("details") as? JsonArray
        }.getOrNull().orEmpty()
        val quotaIds = mutableListOf<String>()
        var retryDelayMs: Long? = null
        for (item in list) {
            val detail = item as? JsonObject ?: continue
            val type = (detail["@type"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            when {
                type.endsWith("google.rpc.QuotaFailure") ->
                    (detail["violations"] as? JsonArray).orEmpty().forEach { v ->
                        ((v as? JsonObject)?.get("quotaId") as? JsonPrimitive)?.contentOrNull?.let { quotaIds += it }
                    }
                type.endsWith("google.rpc.RetryInfo") ->
                    retryDelayMs = (detail["retryDelay"] as? JsonPrimitive)?.contentOrNull?.let(::durationMs) ?: retryDelayMs
            }
        }
        return Details(quotaIds, retryDelayMs)
    }

    private val DURATION = Regex("""^\s*(\d+(?:\.\d+)?)s\s*$""")

    /** A protobuf duration string like "17s" or "17.5s" in milliseconds, or null if it isn't one. */
    internal fun durationMs(value: String): Long? {
        val seconds = DURATION.matchEntire(value)?.groupValues?.get(1)?.toDoubleOrNull() ?: return null
        return (seconds * 1000).roundToLong()
    }
}
