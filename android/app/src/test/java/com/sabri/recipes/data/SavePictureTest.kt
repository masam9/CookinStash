package com.sabri.recipes.data

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What RecipeRepository.save() does after inserting: the picture never costs the recipe. */
class SavePictureTest {
    private val link = "https://cdn.example.com/p.jpg"

    @Test fun returnsTheIdWhenTheDownloadThrows() = runTest {
        val id = saveThenKeepPicture(insert = { 42L }, thumbnail = link, download = { _, _ -> error("boom") })
        assertEquals(42L, id)
    }

    @Test fun returnsTheIdWhenTheDownloadTakesTooLong() = runTest {
        val id = saveThenKeepPicture(insert = { 42L }, thumbnail = link, download = { _, _ -> awaitCancellation() })
        assertEquals(42L, id)
    }

    @Test fun returnsTheIdWhenTheDownloadFails() = runTest {
        assertEquals(42L, saveThenKeepPicture(insert = { 42L }, thumbnail = link, download = { _, _ -> false }))
    }

    @Test fun downloadsTheThumbnailForTheNewId() = runTest {
        val calls = mutableListOf<Pair<Long, String>>()
        saveThenKeepPicture(insert = { 7L }, thumbnail = link, download = { id, url -> calls += id to url; true })
        assertEquals(listOf(7L to link), calls)
    }

    @Test fun noDownloadWithoutAWebLink() = runTest {
        val calls = mutableListOf<String>()
        for (thumbnail in listOf(null, "", "content://x/1", "not a link")) {
            saveThenKeepPicture(insert = { 7L }, thumbnail = thumbnail, download = { _, url -> calls += url; true })
        }
        assertTrue(calls.isEmpty())
    }
}
