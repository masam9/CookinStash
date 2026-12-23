package com.sabri.recipes.data.local

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class ProcessEndTest {
    private val marker = "/data/cache/extract-1"

    @Test fun findsOnlyProcessesThatUseTheFolder() {
        val proc = Files.createTempDirectory("proc").toFile()
        try {
            fun process(name: String, cmdline: String?) = File(proc, name).run {
                mkdirs()
                if (cmdline != null) File(this, "cmdline").writeText(cmdline)
            }
            process("10", "python\u0000yt-dlp\u0000-o\u0000$marker/video.%(ext)s\u0000")
            process("11", "python\u0000yt-dlp\u0000-o\u0000/data/cache/extract-2/video.%(ext)s\u0000")
            process("12", "") // already dead, only waiting to be cleaned up
            process("13", null) // gone while looking
            process("self", "python\u0000$marker/x")
            assertEquals(listOf(10), processesWith("$marker/", proc))
            assertEquals(emptyList<Int>(), processesWith("$marker/", File(proc, "missing")))
        } finally {
            proc.deleteRecursively()
        }
    }

    private class Fake(private val diesAfterMs: Long, private val diesWhenKilled: Boolean = true) {
        var waited = 0L
        val killed = mutableListOf<Int>()
        suspend fun run() = awaitProcessEnd(
            find = { if (waited >= diesAfterMs || (killed.isNotEmpty() && diesWhenKilled)) emptyList() else listOf(7) },
            kill = { killed += it },
            wait = { waited += it },
        )
    }

    @Test fun goneAtOnceDoesntWait() = runBlocking {
        val f = Fake(diesAfterMs = 0)
        assertTrue(f.run())
        assertEquals(0L, f.waited)
    }

    @Test fun waitsForItToEnd() = runBlocking {
        val f = Fake(diesAfterMs = 500)
        assertTrue(f.run())
        assertEquals(emptyList<Int>(), f.killed)
        assertTrue("${f.waited}", f.waited in 500..700)
    }

    @Test fun killsOneThatDoesntEnd() = runBlocking {
        val f = Fake(diesAfterMs = Long.MAX_VALUE)
        assertTrue(f.run())
        assertEquals(7, f.killed.first())
        assertTrue("${f.waited}", f.waited <= 5_000)
    }

    @Test fun neverWaitsForever() = runBlocking {
        val f = Fake(diesAfterMs = Long.MAX_VALUE, diesWhenKilled = false)
        assertFalse(f.run())
        assertTrue("${f.waited}", f.waited <= 10_000)
    }
}
