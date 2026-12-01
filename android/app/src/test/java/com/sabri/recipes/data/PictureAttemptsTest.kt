package com.sabri.recipes.data

import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PictureAttemptsTest {
    private lateinit var dir: File
    private lateinit var file: File
    private var clock = 1_000_000_000L
    private val day = 24 * 60 * 60 * 1000L

    @Before fun setUp() {
        dir = Files.createTempDirectory("attempts-test").toFile()
        file = File(dir, "picture_attempts.json")
    }

    @After fun tearDown() {
        dir.deleteRecursively()
    }

    private fun attempts() = PictureAttempts(file, now = { clock })

    @Test fun aNewRecipeIsTried() {
        assertTrue(attempts().shouldTry(1))
    }

    @Test fun restsOneThreeAndSevenDaysThenGivesUpAfterFourFailures() {
        val a = attempts()
        for (rest in listOf(1, 3, 7)) {
            a.failed(1)
            clock += rest * day - 1
            assertFalse("still resting after a ${rest}-day rest minus 1 ms", a.shouldTry(1))
            clock += 1
            assertTrue("tried again after $rest days", a.shouldTry(1))
        }
        a.failed(1) // the 4th
        clock += 365 * day
        assertFalse(a.shouldTry(1))
    }

    @Test fun successClearsTheEntry() {
        val a = attempts()
        a.failed(1)
        a.failed(1)
        a.succeeded(1)
        assertTrue(a.shouldTry(1))
        a.failed(1) // counts from 1 again: a 1-day rest
        clock += day
        assertTrue(a.shouldTry(1))
    }

    @Test fun deletedRecipesAreForgotten() {
        val a = attempts()
        repeat(4) { a.failed(1) }
        a.failed(2)
        a.keepOnly(setOf(2))
        assertTrue(a.shouldTry(1))
        assertFalse(a.shouldTry(2))
    }

    @Test fun theRecordIsKeptBetweenRuns() {
        attempts().failed(1)
        assertFalse(attempts().shouldTry(1))
        assertTrue(attempts().shouldTry(2))
    }

    @Test fun aBrokenFileMeansAnEmptyRecord() {
        file.writeText("{ this is not json")
        val a = attempts()
        assertTrue(a.shouldTry(1))
        a.failed(1) // and it can be written again
        assertFalse(attempts().shouldTry(1))
    }
}
