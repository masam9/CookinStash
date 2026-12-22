package com.sabri.recipes.ui.settings

import com.sabri.recipes.data.backup.BackupFlow
import com.sabri.recipes.data.backup.BackupProblem
import com.sabri.recipes.data.backup.BackupState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The fake the card is checked with plays every state in the order the real one does, so every panel
 * and every text gets a title (and with it, something TalkBack reads).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FakeBackupTest {

    @Test
    fun exportPlaysPackingUpToSavedAndDoneGoesBack() = runTest {
        val fake = FakeBackup(this, recipes = 4)
        val seen = mutableListOf<BackupState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { fake.state.toList(seen) }
        fake.startExport()
        advanceUntilIdle()
        assertEquals(listOf(0, 1, 2, 3, 4), seen.filterIsInstance<BackupState.Packing>().map { it.done })
        assertTrue(seen.last() is BackupState.Saved)
        fake.done()
        assertEquals(BackupState.Idle, fake.state.value)
        seen.forEach { if (it != BackupState.Idle) assertNotNull(BackupTexts.title(it)) }
    }

    @Test
    fun importPlaysCheckingAskingAddingAdded() = runTest {
        val fake = FakeBackup(this)
        val seen = mutableListOf<BackupState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { fake.state.toList(seen) }
        fake.startImport()
        advanceUntilIdle()
        assertTrue(fake.state.value is BackupState.Asking)
        fake.confirm()
        advanceUntilIdle()
        val panels = seen.map(BackupMotion::panelOf).distinct()
        assertEquals(listOf(Panel.IDLE, Panel.CHECKING, Panel.ASKING, Panel.ADDING, Panel.ADDED), panels)
        seen.forEach { if (it != BackupState.Idle) assertNotNull(BackupTexts.title(it)) }
    }

    @Test
    fun onlyOneRunsAtATime() = runTest {
        val fake = FakeBackup(this)
        fake.startExport()
        fake.startImport()
        assertTrue(fake.state.value is BackupState.Packing)
        fake.cancel()
        assertEquals(BackupState.Idle, fake.state.value)
    }

    @Test
    fun aFailedExportCanBeTriedAgain() = runTest {
        val fake = FakeBackup(this, recipes = 4)
        fake.exportProblem = BackupProblem.EXPORT_FAILED
        fake.startExport()
        advanceUntilIdle()
        assertEquals(BackupState.Failed(BackupProblem.EXPORT_FAILED, BackupFlow.EXPORT), fake.state.value)
        fake.exportProblem = null
        fake.retryExport()
        advanceUntilIdle()
        assertTrue(fake.state.value is BackupState.Saved)
    }

    @Test
    fun everyImportResultEndsWhereItShould() = runTest {
        for (result in FakeBackup.ImportResult.entries) {
            val fake = FakeBackup(this)
            fake.importResult = result
            fake.startImport()
            advanceUntilIdle()
            val end = fake.state.value
            when (result) {
                FakeBackup.ImportResult.NEW -> assertTrue(end is BackupState.Asking)
                FakeBackup.ImportResult.NOTHING_NEW -> assertEquals(BackupState.NothingNew, end)
                else -> assertEquals(BackupFlow.IMPORT, (end as BackupState.Failed).flow)
            }
        }
    }
}
