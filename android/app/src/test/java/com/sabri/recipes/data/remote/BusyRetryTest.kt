package com.sabri.recipes.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BusyRetryTest {

    private val overloaded = """{"error":{"code":503,"message":"The model is overloaded.","status":"UNAVAILABLE"}}"""
    private val bare429 = """{"error":{"code":429,"message":"Resource has been exhausted (e.g. check quota).","status":"RESOURCE_EXHAUSTED"}}"""

    private fun quota(quotaId: String?, retryDelay: String?): String {
        val details = listOfNotNull(
            quotaId?.let {
                """{"@type":"type.googleapis.com/google.rpc.QuotaFailure","violations":[{"quotaMetric":"m","quotaId":"$it","quotaDimensions":{"model":"gemini-test"}}]}"""
            },
            retryDelay?.let { """{"@type":"type.googleapis.com/google.rpc.RetryInfo","retryDelay":"$it"}""" },
        ).joinToString(",")
        return """{"error":{"code":429,"message":"You exceeded your current quota. Please retry in 3s.","status":"RESOURCE_EXHAUSTED","details":[$details]}}"""
    }

    private fun waits(code: Int, body: String) = (2..4).map { BusyRetry.waitBeforeRetry(code, body, it) }

    @Test fun overloadedWaits2Then5SecondsThenGivesUp() {
        assertEquals(listOf(2_000L, 5_000L, null), waits(503, overloaded))
    }

    @Test fun aBare429WaitsTheSame() {
        assertEquals(listOf(2_000L, 5_000L, null), waits(429, bare429))
    }

    @Test fun googlesRetryDelayIsUsedWithHalfASecondMore() {
        assertEquals(17_500L, BusyRetry.waitBeforeRetry(429, quota(null, "17s"), 2))
        assertEquals(18_000L, BusyRetry.waitBeforeRetry(429, quota(null, "17.5s"), 2))
        assertEquals(18_000L, BusyRetry.waitBeforeRetry(429, quota(null, "17.5s"), 3))
        assertNull(BusyRetry.waitBeforeRetry(429, quota(null, "17s"), 4))
    }

    @Test fun aRetryDelayOver30SecondsIsNotWaitedFor() {
        assertNull(BusyRetry.waitBeforeRetry(429, quota(null, "45s"), 2))
        assertEquals(30_500L, BusyRetry.waitBeforeRetry(429, quota(null, "30s"), 2))
    }

    @Test fun aUsedUpDailyQuotaIsNeverRetried() {
        val daily = quota("GenerateRequestsPerDayPerProjectPerModel-FreeTier", "3s")
        assertEquals(listOf(null, null, null), waits(429, daily))
        assertNull(BusyRetry.waitBeforeRetry(429, quota("generaterequestsperdayperproject", null), 2))
    }

    @Test fun aPerMinuteQuotaIsRetried() {
        val perMinute = quota("GenerateRequestsPerMinutePerProjectPerModel-FreeTier", "17s")
        assertEquals(17_500L, BusyRetry.waitBeforeRetry(429, perMinute, 2))
        assertEquals(listOf(2_000L, 5_000L, null), waits(429, quota("GenerateRequestsPerMinutePerProjectPerModel-FreeTier", null)))
    }

    @Test fun otherErrorsAreNeverRetried() {
        val bodies = mapOf(
            400 to "INVALID_ARGUMENT", 401 to "UNAUTHENTICATED", 403 to "PERMISSION_DENIED",
            404 to "NOT_FOUND", 500 to "INTERNAL",
        )
        for ((code, status) in bodies) {
            assertEquals("HTTP $code", listOf(null, null, null), waits(code, """{"error":{"code":$code,"message":"no","status":"$status"}}"""))
        }
    }

    @Test fun brokenAnswersDontCrashAndCountAsNoDetails() {
        assertEquals(listOf(2_000L, 5_000L, null), waits(503, "not json {"))
        assertEquals(listOf(2_000L, 5_000L, null), waits(429, ""))
        assertEquals(2_000L, BusyRetry.waitBeforeRetry(429, quota(null, "abc"), 2))
        assertEquals(2_000L, BusyRetry.waitBeforeRetry(429, """{"error":{"code":429,"details":"oops"}}""", 2))
        assertEquals(2_000L, BusyRetry.waitBeforeRetry(429, """{"error":{"code":429,"details":[1,"x",{"@type":7}]}}""", 2))
        assertNull(BusyRetry.waitBeforeRetry(500, "", 2))
    }

    @Test fun durationsAreSecondsWithAFraction() {
        assertEquals(17_000L, BusyRetry.durationMs("17s"))
        assertEquals(17_590L, BusyRetry.durationMs("17.59s"))
        assertEquals(0L, BusyRetry.durationMs("0s"))
        listOf("abc", "17", "s", "-3s", "17ms", "1.s", "").forEach { assertNull(it, BusyRetry.durationMs(it)) }
    }

    @Test fun theDailyQuotaGetsItsOwnMessage() {
        val daily = GeminiClient.mapError(429, quota("GenerateRequestsPerDayPerProjectPerModel-FreeTier", "3s"), "m")
        assertEquals("busy", daily.code)
        assertEquals("You've used up today's free Gemini requests. Try again tomorrow.", daily.message)
        val perMinute = GeminiClient.mapError(429, quota("GenerateRequestsPerMinutePerProjectPerModel-FreeTier", "17s"), "m")
        assertEquals("busy", perMinute.code)
        assertEquals("AI rate limit reached (free tier). Wait a minute and try again.", perMinute.message)
        assertEquals("Gemini is overloaded right now. Try again in a moment.", GeminiClient.mapError(503, overloaded, "m").message)
    }
}
