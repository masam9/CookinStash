package com.sabri.recipes.domain

import com.sabri.recipes.domain.ImportStage.Status.CURRENT
import com.sabri.recipes.domain.ImportStage.Status.DONE
import com.sabri.recipes.domain.ImportStage.Status.WAITING
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CookbookDomainTest {

    @Test fun stageNumbersRoundTrip() {
        ImportStage.entries.forEach { assertEquals(it, ImportStage.fromNumber(it.number)) }
        assertEquals(listOf(1, 2, 3), ImportStage.entries.map { it.number })
        assertNull(ImportStage.fromNumber(0)) // no progress reported yet
        assertNull(ImportStage.fromNumber(4))
    }

    @Test fun stageStatusWhileAnotherRuns() {
        assertEquals(listOf(CURRENT, WAITING, WAITING), ImportStage.entries.map { it.statusWhile(ImportStage.READING) })
        assertEquals(listOf(DONE, CURRENT, WAITING), ImportStage.entries.map { it.statusWhile(ImportStage.GEMINI) })
        assertEquals(listOf(DONE, DONE, CURRENT), ImportStage.entries.map { it.statusWhile(ImportStage.SAVING) })
    }

    @Test fun stageReporterNeverGoesBack() = runBlocking<Unit> {
        val seen = mutableListOf<ImportStage>()
        val reporter = StageReporter { seen += it }
        reporter.reach(ImportStage.READING)
        reporter.reach(ImportStage.SAVING)
        reporter.reach(ImportStage.GEMINI) // reached late, from the download: ignored
        reporter.reach(ImportStage.SAVING)
        assertEquals(listOf(ImportStage.READING, ImportStage.SAVING), seen)
    }

    @Test fun stageReporterReportsEachStageOnceFromTwoPlaces() = runBlocking<Unit> {
        val seen = mutableListOf<ImportStage>()
        val reporter = StageReporter { seen += it }
        List(10) { async { reporter.reach(ImportStage.GEMINI) } }.awaitAll()
        assertEquals(listOf(ImportStage.GEMINI), seen)
    }

    @Test fun totalTime() {
        assertEquals(25, RecipeSummary.totalMinutes(10, 15))
        assertEquals(10, RecipeSummary.totalMinutes(10, null))
        assertEquals(15, RecipeSummary.totalMinutes(null, 15))
        assertNull(RecipeSummary.totalMinutes(null, null))
    }

    @Test fun cardLines() {
        assertEquals("25 min · 8 ingredients · TikTok", RecipeSummary.cardLine(10, 15, 8, "tiktok", compact = false))
        assertEquals("25 min · TikTok", RecipeSummary.cardLine(10, 15, 8, "tiktok", compact = true))
        assertEquals("1 ingredient · Instagram", RecipeSummary.cardLine(null, null, 1, "instagram", compact = false))
        assertEquals("Manual", RecipeSummary.cardLine(null, null, 0, null, compact = false))
    }

    @Test fun detailLine() {
        assertEquals("Prep 10 min · Cook 15 min · @chef", RecipeSummary.detailLine(10, 15, "@chef"))
        assertEquals("Cook 15 min", RecipeSummary.detailLine(null, 15, " "))
        assertEquals("", RecipeSummary.detailLine(null, null, null))
    }

    @Test fun shortLink() {
        assertEquals("tiktok.com/@cook/video/7301", UrlParser.shortLink("https://www.tiktok.com/@cook/video/7301?is_from_webapp=1"))
        assertEquals("instagram.com/reel/abc", UrlParser.shortLink("https://www.instagram.com/reel/abc/"))
        assertEquals("youtube.com/shorts/xyz", UrlParser.shortLink("https://m.youtube.com/shorts/xyz"))
    }
}
