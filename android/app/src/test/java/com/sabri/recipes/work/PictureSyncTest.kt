package com.sabri.recipes.work

import com.sabri.recipes.data.PictureAttempts
import com.sabri.recipes.data.PictureStore
import com.sabri.recipes.data.db.PictureSource
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class PictureSyncTest {
    private lateinit var server: MockWebServer
    private lateinit var root: File
    private lateinit var store: PictureStore
    private lateinit var attempts: PictureAttempts
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3, 4)

    @Before fun setUp() {
        server = MockWebServer().apply { start() }
        root = Files.createTempDirectory("sync-test").toFile()
        store = PictureStore(File(root, "pictures"), OkHttpClient())
        attempts = PictureAttempts(File(root, "picture_attempts.json"))
    }

    @After fun tearDown() {
        server.shutdown()
        root.deleteRecursively()
    }

    private fun picture() = MockResponse().setHeader("Content-Type", "image/jpeg").setBody(Buffer().write(jpeg))

    @Test fun triesTheCacheThenTheLinkThenThePost() = runTest {
        val cached = File(root, "cached").apply { writeBytes(jpeg) }
        server.enqueue(MockResponse().setResponseCode(403)) // recipe 2: its saved link is dead
        server.enqueue(picture()) // recipe 2: the fresh link from the post works
        server.enqueue(picture()) // recipe 3: its saved link works
        val lookedUp = mutableListOf<String>()
        val sync = PictureSync(
            store, attempts,
            fromCache = { id, _ -> id == 1L && store.importFrom(id, cached) },
            freshLink = { post -> lookedUp += post; server.url("/fresh.jpg").toString() },
        )
        val outcome = sync.run(
            listOf(
                PictureSource(1, server.url("/one.jpg").toString(), "https://instagram.com/p/1"),
                PictureSource(2, server.url("/two.jpg").toString(), "https://instagram.com/p/2"),
                PictureSource(3, server.url("/three.jpg").toString(), "https://instagram.com/p/3"),
            ),
        ) { false }
        assertEquals(PictureSync.Outcome(saved = 3, failed = 0, lookups = 1), outcome)
        assertEquals(listOf("https://instagram.com/p/2"), lookedUp)
        listOf(1L, 2L, 3L).forEach { assertNotNull(store.fileFor(it)) }
    }

    @Test fun readsAtMost20PostsPerRunAndTheRestIsNoFailure() = runTest {
        val recipes = (1L..25L).map { PictureSource(it, thumbnailUrl = null, sourceUrl = "https://instagram.com/p/$it") }
        val sync = PictureSync(store, attempts, fromCache = { _, _ -> false }, freshLink = { null })
        val outcome = sync.run(recipes) { false }
        assertEquals(PictureSync.Outcome(saved = 0, failed = 20, lookups = 20), outcome)
        assertFalse(attempts.shouldTry(20)) // resting
        assertTrue(attempts.shouldTry(21)) // not tried yet: next start
    }

    @Test fun skipsRecipesTypedInByHandAndRestingOnes() = runTest {
        attempts.failed(2)
        var lookups = 0
        val sync = PictureSync(store, attempts, fromCache = { _, _ -> false }, freshLink = { lookups++; null })
        val outcome = sync.run(
            listOf(PictureSource(1, null, null), PictureSource(2, null, "https://tiktok.com/v/2")),
        ) { false }
        assertEquals(PictureSync.Outcome(saved = 0, failed = 0, lookups = 0), outcome)
        assertEquals(0, lookups)
    }

    @Test fun readsOnlyPostsOnYouTubeTikTokAndInstagram() = runTest {
        // An imported backup brings links from the file: yt-dlp only ever gets the three real sites.
        val lookedUp = mutableListOf<String>()
        val sync = PictureSync(store, attempts, fromCache = { _, _ -> false }, freshLink = { lookedUp += it; null })
        val posts = listOf(
            "https://www.youtube.com/watch?v=1", "https://vm.tiktok.com/2/", "https://www.instagram.com/p/3/",
            "https://example.com/recipe", "https://youtube.com.evil.tld/watch?v=5", "https://youtube.com@evil.tld/6",
            "https://notinstagram.com/p/7", "file:///data/data/com.sabri.recipes/files/8", "javascript:alert(9)",
        )
        val outcome = sync.run(posts.mapIndexed { i, post -> PictureSource(i + 1L, null, post) }) { false }
        assertEquals(posts.take(3), lookedUp)
        assertEquals(PictureSync.Outcome(saved = 0, failed = 3, lookups = 3), outcome)
        assertTrue(attempts.shouldTry(4)) // nothing to try for the others, so they don't count as failed
    }

    @Test fun stillDownloadsTheSavedPictureLinkOfAnOtherLink() = runTest {
        server.enqueue(picture())
        var lookups = 0
        val sync = PictureSync(store, attempts, fromCache = { _, _ -> false }, freshLink = { lookups++; null })
        val outcome = sync.run(listOf(PictureSource(1, server.url("/one.jpg").toString(), "https://example.com/recipe"))) { false }
        assertEquals(PictureSync.Outcome(saved = 1, failed = 0, lookups = 0), outcome)
        assertEquals(0, lookups)
    }

    @Test fun stopsWhenTheWorkerIsStopped() = runTest {
        var lookups = 0
        val sync = PictureSync(store, attempts, fromCache = { _, _ -> false }, freshLink = { lookups++; null })
        sync.run((1L..5L).map { PictureSource(it, null, "https://tiktok.com/v/$it") }) { lookups >= 2 }
        assertEquals(2, lookups)
    }
}
