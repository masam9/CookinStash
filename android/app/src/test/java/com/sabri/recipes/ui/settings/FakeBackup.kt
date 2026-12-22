package com.sabri.recipes.ui.settings

import android.net.Uri
import com.sabri.recipes.data.backup.Backup
import com.sabri.recipes.data.backup.BackupCover
import com.sabri.recipes.data.backup.BackupFlow
import com.sabri.recipes.data.backup.BackupProblem
import com.sabri.recipes.data.backup.BackupState
import com.sabri.recipes.data.backup.BackupSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * A pretend [Backup] that plays through every state of the card on a timer, so the card can be looked
 * at before the real controller exists. Only for checks; never part of the app.
 *
 * [importResult] picks how an import ends, [exportProblem] makes an export fail. [stepMillis] is the
 * time per counted step.
 */
class FakeBackup(
    private val scope: CoroutineScope,
    private val stepMillis: Long = 120,
    var recipes: Int = 42,
    var covers: List<BackupCover> = List(6) { BackupCover("Recipe ${it + 1}", null) },
) : Backup {
    enum class ImportResult { NEW, NOTHING_NEW, NOT_A_BACKUP, DAMAGED, TOO_NEW, TOO_BIG, NO_SPACE }

    var importResult = ImportResult.NEW
    var exportProblem: BackupProblem? = null
    var plan = BackupSummary(newRecipes = 5, newWithPictures = 5, skipped = 2, newCategories = listOf("Soups"))

    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    override val state: StateFlow<BackupState> = _state.asStateFlow()

    /** Set to true to see the empty library ("Nothing to back up yet."). */
    val empty = MutableStateFlow(false)
    override val libraryIsEmpty: Flow<Boolean> = empty

    private var job: Job? = null

    private val busy: Boolean
        get() = when (_state.value) {
            is BackupState.Packing, BackupState.Checking, is BackupState.Asking, is BackupState.Adding -> true
            else -> false
        }

    override fun suggestedFileName(): String = "CookinStash-backup-2026-12-22.zip"

    override fun export(target: Uri) = startExport()

    override fun import(source: Uri) = startImport()

    /** [export] without a file. */
    fun startExport() {
        if (busy) return
        job?.cancel()
        _state.value = BackupState.Packing(0, recipes, covers.take(6))
        job = scope.launch {
            for (done in 1..recipes) {
                delay(stepMillis)
                val problem = exportProblem
                if (problem != null && done == recipes / 2) {
                    _state.value = BackupState.Failed(problem, BackupFlow.EXPORT)
                    return@launch
                }
                _state.value = BackupState.Packing(done, recipes, covers.take(6))
            }
            _state.value = BackupState.Saved(recipes = recipes, pictures = recipes - 2, missing = 2)
        }
    }

    /** [import] without a file. */
    fun startImport() {
        if (busy) return
        job?.cancel()
        _state.value = BackupState.Checking
        job = scope.launch {
            delay(stepMillis * 10)
            _state.value = when (importResult) {
                ImportResult.NEW -> BackupState.Asking(plan, covers.take(3))
                ImportResult.NOTHING_NEW -> BackupState.NothingNew
                ImportResult.NOT_A_BACKUP -> BackupState.Failed(BackupProblem.NOT_A_BACKUP, BackupFlow.IMPORT)
                ImportResult.DAMAGED -> BackupState.Failed(BackupProblem.DAMAGED, BackupFlow.IMPORT)
                ImportResult.TOO_NEW -> BackupState.Failed(BackupProblem.TOO_NEW, BackupFlow.IMPORT)
                ImportResult.TOO_BIG -> BackupState.Failed(BackupProblem.TOO_BIG, BackupFlow.IMPORT)
                ImportResult.NO_SPACE -> BackupState.Failed(BackupProblem.NO_SPACE, BackupFlow.IMPORT)
            }
        }
    }

    override fun confirm() {
        if (_state.value !is BackupState.Asking) return
        job?.cancel()
        val total = plan.newWithPictures
        val shown = covers.take(5)
        _state.value = BackupState.Adding(0, total, shown)
        job = scope.launch {
            for (done in 1..total) {
                delay(stepMillis * 3)
                _state.value = BackupState.Adding(done, total, shown)
            }
            _state.value = BackupState.Added(added = plan.newRecipes, skipped = plan.skipped, covers = shown)
        }
    }

    override fun cancel() {
        when (_state.value) {
            is BackupState.Packing, BackupState.Checking, is BackupState.Asking, is BackupState.Failed -> {
                job?.cancel()
                _state.value = BackupState.Idle
            }
            else -> Unit
        }
    }

    override fun done() {
        when (_state.value) {
            is BackupState.Saved, is BackupState.Added, BackupState.NothingNew -> _state.value = BackupState.Idle
            else -> Unit
        }
    }

    override fun retryExport() {
        val failed = _state.value as? BackupState.Failed ?: return
        if (failed.flow != BackupFlow.EXPORT) return
        _state.value = BackupState.Idle
        startExport()
    }
}
