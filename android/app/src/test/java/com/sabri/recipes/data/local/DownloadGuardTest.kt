package com.sabri.recipes.data.local

import com.sabri.recipes.data.model.ExtractException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.nio.file.Files

private const val KB = 1024L
private const val MB = 1024L * 1024

/** No real waiting: [wait] moves the fake clock on, and the folder's size is a function of that clock. */
private class FakeDownload(private val finishesAtMs: Long = Long.MAX_VALUE, private val sizeAt: (Long) -> Long) {
    var clock = 5_000L // not 0, so a mix-up of "time" and "time since the start" shows
    private val startedAt = clock
    private val finished = CompletableDeferred<Unit>()
    val log = mutableListOf<String>()
    var checks = 0
    var ended = false

    val elapsed get() = clock - startedAt

    suspend fun run(): String = guardDownload(
        maxBytes = 80 * MB,
        folderSize = { checks++; sizeAt(elapsed) },
        now = { clock },
        wait = { ms ->
            assertTrue("checks every few seconds, not in a tight loop: $ms", ms in 1_000..10_000)
            clock += ms
            if (elapsed >= finishesAtMs) finished.complete(Unit)
            repeat(5) { yield() }
        },
        log = { log += it },
        download = {
            try {
                finished.await()
                "video"
            } finally {
                ended = true
            }
        },
    )
}

class DownloadGuardTest {
    /** Never hangs the build: a guard that doesn't stop the download ends here. */
    private fun test(block: suspend () -> Unit) = runBlocking<Unit> { withTimeout(1_500) { block() } }

    private suspend fun assertStopped(d: FakeDownload, afterMs: LongRange, rule: String) {
        try {
            d.run()
            fail("not stopped")
        } catch (e: ExtractException) {
            assertEquals("fetch_failed", e.code)
        }
        assertTrue("stopped after ${d.elapsed} ms", d.elapsed in afterMs)
        assertTrue("yt-dlp has ended before the error is thrown", d.ended)
        assertEquals(1, d.log.size)
        assertTrue(d.log[0], rule in d.log[0])
    }

    @Test fun slowButMovingFinishes() = test {
        val d = FakeDownload(finishesAtMs = 5 * 60_000) { it / 1000 * 60 * KB }
        assertEquals("video", d.run())
        assertEquals(emptyList<String>(), d.log)
    }

    @Test fun justAboveTheLimitFinishes() = test {
        // 2 KB per second is 120 KB per minute.
        assertEquals("video", FakeDownload(finishesAtMs = 9 * 60_000) { it / 1000 * 2 * KB }.run())
    }

    @Test fun nothingArrivesIsStuck() = test {
        assertStopped(FakeDownload { 0L }, 60_000L..66_000L, "stuck")
    }

    @Test fun stopsMovingLaterIsStuck() = test {
        assertStopped(FakeDownload { minOf(it, 120_000L) / 1000 * 60 * KB }, 180_000L..186_000L, "stuck")
    }

    @Test fun aFewKilobytesPerMinuteIsStuck() = test {
        assertStopped(FakeDownload { it / 1000 * KB / 10 }, 60_000L..66_000L, "stuck")
    }

    @Test fun aPauseShorterThanAMinuteIsFine() = test {
        val d = FakeDownload(finishesAtMs = 150_000) { t -> if (t < 60_000) t / 1000 * 60 * KB else if (t < 110_000) 3_600 * KB else 5_000 * KB }
        assertEquals("video", d.run())
    }

    @Test fun growsPastTheLimitWithoutAKnownSize() = test {
        // 1 MB per second: past 80 MB after 80 seconds.
        assertStopped(FakeDownload { it / 1000 * MB }, 80_000L..86_000L, "too big")
    }

    @Test fun stillMovingAfterTenMinutesIsTooLong() = test {
        assertStopped(FakeDownload { it / 1000 * 60 * KB }, 600_000L..606_000L, "too long")
    }

    @Test fun joiningFragmentsMakesTheFolderSmallerForAMoment() = test {
        // 60 KB per second, but at 2:00 the folder drops by 10 MB and needs over a minute to pass its old size.
        val d = FakeDownload(finishesAtMs = 4 * 60_000) { t ->
            val moved = t / 1000 * 200 * KB
            if (t in 120_000 until 150_000) moved - 10 * MB else moved
        }
        assertEquals("video", d.run())
        assertEquals(emptyList<String>(), d.log)
    }

    @Test fun aSmallerFolderIsNeverProgress() = test {
        // Goes up and down below its highest value: nothing new arrives.
        val d = FakeDownload { t -> if (t < 30_000) 20 * MB else if (t / 3_000 % 2 == 0L) 5 * MB else 19 * MB }
        assertStopped(d, 60_000L..99_000L, "stuck")
    }

    @Test fun aFailedDownloadKeepsItsOwnError() = test {
        try {
            guardDownload(80 * MB, { 0L }, { 0L }, { awaitCancellation() }, { fail(it) }) {
                throw ExtractException("fetch_failed", "Couldn't download the video: private")
            }
            fail("no error")
        } catch (e: ExtractException) {
            assertEquals("Couldn't download the video: private", e.message)
        }
    }

    @Test fun aRealCancelStaysACancel() = test {
        val started = CompletableDeferred<Unit>()
        val result = CompletableDeferred<Throwable?>()
        val log = mutableListOf<String>()
        coroutineScope {
            val job = async(start = CoroutineStart.UNDISPATCHED) {
                try {
                    guardDownload(80 * MB, { 0L }, { 0L }, { awaitCancellation() }, { log += it }) {
                        started.complete(Unit)
                        awaitCancellation()
                    }
                    result.complete(null)
                } catch (e: Throwable) {
                    result.complete(e)
                }
            }
            started.await()
            job.cancel()
            job.join()
        }
        val e = result.await()
        assertTrue("was $e", e is CancellationException)
        assertEquals(emptyList<String>(), log)
    }

    @Test fun cancelledWhileTheGuardIsStoppingItStaysACancel() = test {
        val stopping = CompletableDeferred<Unit>()
        val end = CompletableDeferred<Unit>()
        val result = CompletableDeferred<Throwable?>()
        var clock = 0L
        coroutineScope {
            val job = async {
                try {
                    guardDownload(80 * MB, { 0L }, { clock }, { clock += it; yield() }, {}) {
                        try {
                            awaitCancellation()
                        } finally {
                            stopping.complete(Unit)
                            withContext(NonCancellable) { withTimeoutOrNull(2_000) { end.await() } } // yt-dlp takes a moment to end
                        }
                    }
                } catch (e: Throwable) {
                    result.complete(e)
                }
            }
            stopping.await()
            job.cancel()
            repeat(5) { yield() }
            assertFalse("waits until yt-dlp has ended", job.isCompleted)
            end.complete(Unit)
            job.join()
        }
        val e = result.await()
        assertTrue("was $e", e is CancellationException)
    }

    // ── the decision alone ─────────────────────────────────────────────────────

    @Test fun decision() {
        fun judge(vararg s: Pair<Long, Long>) = judgeDownload(s.map { DownloadSample(it.first, it.second) }, maxBytes = 80 * MB)
        assertEquals(DownloadVerdict.KEEP_GOING, judge(0L to 0L))
        assertEquals(DownloadVerdict.KEEP_GOING, judge(0L to 0L, 59_999L to 0L))
        assertEquals(DownloadVerdict.STUCK, judge(0L to 0L, 60_000L to 100 * KB - 1))
        assertEquals(DownloadVerdict.KEEP_GOING, judge(0L to 0L, 60_000L to 100 * KB))
        // Only the last 60 seconds count, not what came before.
        assertEquals(DownloadVerdict.STUCK, judge(0L to 0L, 30_000L to 9 * MB, 90_000L to 9 * MB))
        assertEquals(DownloadVerdict.KEEP_GOING, judge(0L to 0L, 57_000L to 80 * MB))
        assertEquals(DownloadVerdict.TOO_BIG, judge(0L to 0L, 57_000L to 80 * MB + 1))
        assertEquals(DownloadVerdict.TOO_LONG, judge(0L to 0L, 550_000L to 10 * MB, 600_000L to 20 * MB))
    }

    // ── the folder's size ──────────────────────────────────────────────────────

    @Test fun folderSizeAddsUpEveryFile() {
        val dir = Files.createTempDirectory("guard").toFile()
        try {
            assertEquals(0L, folderSize(File(dir, "missing")))
            File(dir, "video.mp4.part").writeBytes(ByteArray(300))
            File(dir, "video.mp4.part-Frag1").writeBytes(ByteArray(40))
            File(dir, "sub").mkdirs()
            File(dir, "sub/x").writeBytes(ByteArray(2))
            assertEquals(342L, folderSize(dir))
        } finally {
            dir.deleteRecursively()
        }
    }
}
