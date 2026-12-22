package com.sabri.recipes.data.backup

import com.sabri.recipes.data.backup.BackupTestData.JPEG
import com.sabri.recipes.data.backup.BackupTestData.NOW
import com.sabri.recipes.data.backup.BackupTestData.PNG
import com.sabri.recipes.data.backup.BackupTestData.recipe
import com.sabri.recipes.data.db.CategoryEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.nio.file.Files

@OptIn(ExperimentalCoroutinesApi::class) // the test dispatchers and advanceUntilIdle
class BackupEngineTest {
    private lateinit var root: File

    @Before fun setUp() {
        root = Files.createTempDirectory("backup-engine").toFile()
    }

    @After fun tearDown() {
        root.deleteRecursively()
    }

    /** The phone's side, in memory: documents the pickers hand out, and the picture store. */
    private inner class FakeIo(val lib: FakeLibrary, name: String) : BackupIo<String> {
        val pictures = File(root, "$name-pictures").apply { mkdirs() }
        val documents = mutableMapOf<String, ByteArrayOutputStream>()
        val deleted = mutableListOf<String>()
        val sources = mutableMapOf<String, ByteArray>()
        var onOpenTarget: () -> Unit = {}
        var onOpenSource: () -> Unit = {}
        var targetError: IOException? = null

        override suspend fun <R> inTransaction(block: suspend (BackupLibrary) -> R): R = lib.transaction(block)
        override fun pictureFile(id: Long): File? = File(pictures, id.toString()).takeIf { it.isFile }
        override suspend fun putPicture(id: Long, file: File): Boolean {
            file.copyTo(File(pictures, id.toString()), overwrite = true)
            return true
        }
        override fun openTarget(target: String): OutputStream {
            onOpenTarget()
            targetError?.let { throw it }
            return ByteArrayOutputStream().also { documents[target] = it }
        }
        override fun deleteTarget(target: String) {
            deleted += target
            documents.remove(target)
        }
        override fun openSource(source: String): InputStream {
            onOpenSource()
            return ByteArrayInputStream(sources.getValue(source))
        }
    }

    private val logs = mutableListOf<String>()

    private fun TestScope.engine(io: FakeIo, folder: String = "app"): BackupEngine<String> = BackupEngine(
        io = io,
        folders = BackupFolders(File(root, folder)),
        // Not backgroundScope: advanceUntilIdle() only runs foreground work.
        scope = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob()),
        ioDispatcher = StandardTestDispatcher(testScheduler),
        now = { NOW },
        log = { logs += it },
    )

    private fun leftovers(folder: String = "app"): List<String> =
        File(root, folder).walkTopDown().filter { it.isFile }.map { it.relativeTo(root).path }.toList()

    private val dinner = CategoryEntity(2, "Dinner", "🍝", 1)
    private val soups = CategoryEntity(9, "Soups", "🍲", 2)

    private fun myLibrary() = FakeLibrary(
        recipes = mutableListOf(
            recipe(1, "Pancakes", categories = listOf(dinner)),
            recipe(2, "Ramen", categories = listOf(soups, dinner)),
            recipe(3, "Toast", sourceUrl = null, thumbnailUrl = null),
            recipe(4, "Lost picture"),
        ),
        categories = mutableListOf(CategoryEntity(1, "Breakfast", "🍳", 0), dinner, soups),
    )

    private fun TestScope.exported(): ByteArray {
        val io = FakeIo(myLibrary(), "mine")
        File(io.pictures, "1").writeBytes(JPEG)
        File(io.pictures, "2").writeBytes(PNG)
        val e = engine(io, "mine-app")
        e.export("doc")
        advanceUntilIdle()
        assertEquals(BackupState.Saved(recipes = 4, pictures = 2, missing = 1), e.state.value)
        return io.documents.getValue("doc").toByteArray()
    }

    @Test fun exportThenImportOnAnotherPhoneBringsEverythingBack() = runTest {
        val file = exported()
        assertEquals(emptyList<String>(), leftovers("mine-app"))

        val io = FakeIo(FakeLibrary(), "new")
        io.sources["picked"] = file
        val e = engine(io)
        val seen = mutableListOf<BackupState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { e.state.collect { seen += it } }
        e.import("picked")
        assertEquals(BackupState.Checking, e.state.value)
        advanceUntilIdle()
        val asking = e.state.value as BackupState.Asking
        assertEquals(BackupSummary(newRecipes = 4, newWithPictures = 2, skipped = 0, newCategories = listOf("Soups")), asking.plan)
        assertEquals(3, asking.covers.size)
        assertTrue(asking.covers.all { c -> c.picture == null || c.picture!!.path.startsWith(File(root, "app").path) })
        assertTrue(io.lib.recipes.isEmpty()) // nothing added before "Add"

        e.confirm()
        advanceUntilIdle()
        val added = e.state.value as BackupState.Added
        assertEquals(4, added.added)
        assertEquals(0, added.skipped)
        assertEquals(4, added.covers.size)
        assertTrue(added.covers.all { c -> c.picture == null || c.picture!!.parentFile == io.pictures })
        assertTrue(seen.any { it is BackupState.Adding && it.done == 2 && it.total == 2 })

        val byTitle = io.lib.recipes.associateBy { it.recipe.title }
        assertEquals(setOf("Pancakes", "Ramen", "Toast", "Lost picture"), byTitle.keys)
        assertArrayEquals(JPEG, File(io.pictures, byTitle.getValue("Pancakes").recipe.id.toString()).readBytes())
        assertArrayEquals(PNG, File(io.pictures, byTitle.getValue("Ramen").recipe.id.toString()).readBytes())
        assertEquals(setOf("Soups", "Dinner"), byTitle.getValue("Ramen").categories.map { it.name }.toSet())
        assertEquals(listOf("Breakfast", "Dinner", "Soups"), io.lib.categories.map { it.name })
        assertEquals(emptyList<String>(), leftovers())

        e.done()
        assertEquals(BackupState.Idle, e.state.value)
    }

    @Test fun importingTheSameFileAgainFindsNothingNew() = runTest {
        val file = exported()
        val io = FakeIo(myLibrary(), "same")
        io.sources["picked"] = file
        val e = engine(io)
        e.import("picked")
        advanceUntilIdle()
        assertEquals(BackupState.NothingNew, e.state.value)
        assertEquals(4, io.lib.recipes.size)
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test fun onlyOneAtATime() = runTest {
        val file = exported()
        val io = FakeIo(FakeLibrary(), "one")
        io.sources["picked"] = file
        val e = engine(io)
        e.import("picked")
        e.export("doc") // ignored: checking
        e.import("picked")
        advanceUntilIdle()
        assertTrue(e.state.value is BackupState.Asking)
        e.export("doc") // ignored: the question is open
        e.import("picked")
        advanceUntilIdle()
        assertTrue(e.state.value is BackupState.Asking)
        assertTrue(io.documents.isEmpty())
        e.confirm()
        advanceUntilIdle()
        assertTrue(e.state.value is BackupState.Added)
        // From a finished card a new start replaces it.
        e.export("doc")
        advanceUntilIdle()
        assertTrue(e.state.value is BackupState.Saved)
    }

    @Test fun cancelWhilePackingDeletesTheHalfFileAndTheLocalZip() = runTest {
        val io = FakeIo(myLibrary(), "pack")
        File(io.pictures, "1").writeBytes(JPEG)
        val e = engine(io)
        io.onOpenTarget = { e.cancel() } // tapped while the file is being copied to the picked place
        e.export("doc")
        advanceUntilIdle()
        assertEquals(BackupState.Idle, e.state.value)
        assertEquals(listOf("doc"), io.deleted)
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test fun cancelWhileCheckingLeavesNothing() = runTest {
        val file = exported()
        val io = FakeIo(FakeLibrary(), "check")
        io.sources["picked"] = file
        val e = engine(io)
        io.onOpenSource = { e.cancel() }
        e.import("picked")
        advanceUntilIdle()
        assertEquals(BackupState.Idle, e.state.value)
        assertTrue(io.lib.recipes.isEmpty())
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test fun cancelAtTheQuestionLeavesNothing() = runTest {
        val file = exported()
        val io = FakeIo(FakeLibrary(), "ask")
        io.sources["picked"] = file
        val e = engine(io)
        e.import("picked")
        advanceUntilIdle()
        assertTrue(e.state.value is BackupState.Asking)
        assertFalse(leftovers().isEmpty()) // the pictures are put aside
        e.cancel()
        advanceUntilIdle()
        assertEquals(BackupState.Idle, e.state.value)
        assertTrue(io.lib.recipes.isEmpty())
        assertEquals(emptyList<String>(), leftovers())
        e.confirm() // too late: nothing happens
        advanceUntilIdle()
        assertTrue(io.lib.recipes.isEmpty())
    }

    @Test fun aBadFileLeavesNothing() = runTest {
        val file = exported()
        val io = FakeIo(FakeLibrary(), "bad")
        io.sources["cut"] = file.copyOf(file.size - 150)
        io.sources["photo"] = JPEG
        val e = engine(io)
        e.import("cut")
        advanceUntilIdle()
        assertEquals(BackupState.Failed(BackupProblem.DAMAGED, BackupFlow.IMPORT), e.state.value)
        assertEquals(emptyList<String>(), leftovers())
        e.import("photo") // "Pick another file"
        advanceUntilIdle()
        assertEquals(BackupState.Failed(BackupProblem.NOT_A_BACKUP, BackupFlow.IMPORT), e.state.value)
        e.cancel()
        assertEquals(BackupState.Idle, e.state.value)
    }

    @Test fun aFailedCommitChangesNothingAndLeavesNothing() = runTest {
        val file = exported()
        val io = FakeIo(FakeLibrary(), "commit")
        io.lib.failOnRecipe = 2
        io.sources["picked"] = file
        val e = engine(io)
        e.import("picked")
        advanceUntilIdle()
        e.confirm()
        advanceUntilIdle()
        val failed = e.state.value as BackupState.Failed
        assertEquals(BackupFlow.IMPORT, failed.flow)
        assertTrue(io.lib.recipes.isEmpty())
        assertEquals(listOf("Breakfast", "Dinner"), io.lib.categories.map { it.name })
        assertTrue(io.pictures.listFiles()!!.isEmpty())
        assertEquals(emptyList<String>(), leftovers())
    }

    @Test fun noSpaceWhileSavingThenTryAgainThenCancel() = runTest {
        val io = FakeIo(myLibrary(), "space")
        File(io.pictures, "1").writeBytes(JPEG)
        val e = engine(io)
        io.targetError = IOException("write failed: ENOSPC (No space left on device)")
        e.export("doc")
        advanceUntilIdle()
        assertEquals(BackupState.Failed(BackupProblem.NO_SPACE, BackupFlow.EXPORT), e.state.value)
        assertEquals(emptyList<String>(), leftovers())

        io.targetError = IOException("broken pipe")
        e.retryExport()
        advanceUntilIdle()
        assertEquals(BackupState.Failed(BackupProblem.EXPORT_FAILED, BackupFlow.EXPORT), e.state.value)

        io.targetError = null
        e.retryExport() // the same place again
        advanceUntilIdle()
        assertEquals(BackupState.Saved(4, 1, 2), e.state.value)
        assertTrue(io.documents.getValue("doc").size() > 0)
        assertTrue(io.deleted.isEmpty())

        io.targetError = IOException("gone")
        e.export("doc2")
        advanceUntilIdle()
        e.cancel() // leaving the failed card deletes the empty file at the picked place
        assertEquals(BackupState.Idle, e.state.value)
        advanceUntilIdle()
        assertEquals(listOf("doc2"), io.deleted)
    }

    @Test fun leftoversAreClearedAtAppStartButNotTheRunningOnes() = runTest {
        File(root, "app/backup-export").mkdirs()
        File(root, "app/backup-export/killed.zip").writeBytes(JPEG)
        File(root, "app/backup-import/killed").mkdirs()
        File(root, "app/backup-import/killed/p0").writeBytes(JPEG)
        File(root, "app/picture_attempts.json").writeText("{}") // not ours
        val file = exported()
        val io = FakeIo(FakeLibrary(), "start")
        io.sources["picked"] = file
        val e = engine(io)
        e.clearLeftovers()
        assertEquals(listOf("app${File.separator}picture_attempts.json"), leftovers())

        e.import("picked")
        advanceUntilIdle()
        assertTrue(e.state.value is BackupState.Asking)
        val aside = leftovers()
        e.clearLeftovers() // the question is open: its pictures stay
        assertEquals(aside, leftovers())
        e.confirm()
        advanceUntilIdle()
        assertTrue(e.state.value is BackupState.Added)
        assertEquals(listOf("app${File.separator}picture_attempts.json"), leftovers())
    }

    @Test fun theLogHasCountsButNoTitlesOrLinks() = runTest {
        val file = exported()
        val io = FakeIo(FakeLibrary(), "log")
        io.sources["picked"] = file
        io.sources["cut"] = file.copyOf(200)
        val e = engine(io)
        e.import("picked")
        advanceUntilIdle()
        e.confirm()
        advanceUntilIdle()
        e.import("cut")
        advanceUntilIdle()
        assertTrue(logs.isNotEmpty())
        for (line in logs) {
            for (bad in listOf("Pancakes", "Ramen", "Toast", "http", "tiktok", "picked", "doc", "pictures/", "backup.json", root.path)) {
                assertFalse("\"$line\" has $bad", line.contains(bad, ignoreCase = true))
            }
        }
    }
}
