package com.sabri.recipes.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE

class ImportLeftoversTest {
    private val now = 1_800_000_000_000L

    /** A folder and, after it, what's in it, each with how long ago it changed. */
    private fun folder(name: String, vararg agesMs: Long) = CacheEntry(name, isFolder = true, agesMs.map { now - it })

    private fun chosen(vararg entries: CacheEntry) = entries.filter { isImportLeftover(it, now) }.map { it.name }

    @Test fun anOldImportFolderIsALeftover() {
        assertEquals(listOf("extract-old"), chosen(folder("extract-old", 2 * HOUR, 2 * HOUR), folder("extract-new", 10 * MINUTE, 10 * MINUTE)))
        assertEquals("also an empty one", listOf("extract-empty"), chosen(folder("extract-empty", 2 * HOUR)))
        assertEquals("exactly an hour isn't more than an hour", emptyList<String>(), chosen(folder("extract-hour", HOUR)))
    }

    @Test fun anOldFolderWithANewFileStays() {
        assertEquals(emptyList<String>(), chosen(folder("extract-busy", 2 * HOUR, 3 * HOUR, 5 * MINUTE)))
    }

    @Test fun everythingElseStays() {
        assertEquals(
            emptyList<String>(),
            chosen(
                folder("image_cache", 9 * HOUR),
                folder("my-extract-1", 9 * HOUR),
                folder("extract", 9 * HOUR),
                CacheEntry("extract-x", isFolder = false, listOf(now - 9 * HOUR)),
            ),
        )
    }

    @Test fun aTimeInTheFutureOrAnUnknownOneStays() {
        assertEquals(emptyList<String>(), chosen(folder("extract-1", -HOUR), folder("extract-2", 2 * HOUR, -1)))
        // 0 is what Java says when it can't read the time.
        assertEquals(emptyList<String>(), chosen(CacheEntry("extract-3", isFolder = true, listOf(now - 2 * HOUR, 0L))))
    }

    @Test fun deletesThemFromARealFolder() {
        val cache = Files.createTempDirectory("cache").toFile()
        try {
            fun make(path: String, ageMs: Long, folder: Boolean = false) = File(cache, path).apply {
                if (folder) mkdirs() else { parentFile!!.mkdirs(); writeText("video") }
                setLastModified(now - ageMs)
            }
            make("extract-old/video.mp4", 2 * HOUR)
            make("extract-old/sub/x.part", 2 * HOUR)
            make("extract-old/sub", 2 * HOUR, folder = true)
            make("extract-old", 2 * HOUR, folder = true)
            make("extract-busy/video.mp4.part", 5 * MINUTE)
            make("extract-busy", 2 * HOUR, folder = true)
            make("extract-x", 2 * HOUR)
            make("pictures/extract-inner/a", 2 * HOUR)
            make("pictures/extract-inner", 2 * HOUR, folder = true)
            make("pictures", 2 * HOUR, folder = true)

            assertEquals(1, deleteImportLeftovers(cache, now))

            assertFalse(File(cache, "extract-old").exists())
            assertEquals(setOf("extract-busy", "extract-x", "pictures"), cache.list()!!.toSet())
            assertTrue(File(cache, "pictures/extract-inner/a").exists())
            assertEquals("a missing cache folder is fine", 0, deleteImportLeftovers(File(cache, "missing"), now))
        } finally {
            cache.deleteRecursively()
        }
    }
}
