package com.sabri.recipes.data.backup

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * What the backup needs from the phone. BackupController gives the real one (content resolver, Room,
 * PictureStore); the tests give one in memory. [T] is where a file is: a Uri in the app.
 */
interface BackupIo<T> {
    /** Runs [block] in one database transaction: if it throws, nothing it did stays. */
    suspend fun <R> inTransaction(block: suspend (BackupLibrary) -> R): R

    /** The stored picture of recipe [id] (PictureStore.fileFor), if there is one. */
    fun pictureFile(id: Long): File?

    /** Copies [file] as the picture of recipe [id] (PictureStore.importFrom). */
    suspend fun putPicture(id: Long, file: File): Boolean

    /** Opens the file the "save to" picker made, emptied first. Blocking. */
    fun openTarget(target: T): OutputStream

    /** Deletes the file the "save to" picker made. Blocking; may throw. */
    fun deleteTarget(target: T)

    /** True when the picked file has no bytes (false when that can't be told). Blocking; may throw. */
    fun isEmptyTarget(target: T): Boolean = false

    /** Opens the file the "open" picker returned. Blocking. */
    fun openSource(source: T): InputStream
}

/**
 * The two folders the backup works in, inside the app's no-backup folder: `backup-export/` (the zip
 * before it's copied to the picked place) and `backup-import/` (pictures put aside while checking).
 * Every file and folder in them gets a name made up here.
 */
class BackupFolders(root: File) {
    val exportDir = File(root, "backup-export")
    val importDir = File(root, "backup-import")

    fun newExportFile(): File {
        exportDir.mkdirs()
        return File(exportDir, "${UUID.randomUUID()}.zip")
    }

    fun newImportDir(): File {
        val dir = File(importDir, UUID.randomUUID().toString())
        if (!dir.mkdirs()) throw IOException("couldn't make the import folder")
        return dir
    }

    /** Deletes everything in both folders except [inUse]. Returns how many it deleted. */
    fun clearLeftovers(inUse: Set<File>): Int {
        var deleted = 0
        for (dir in listOf(exportDir, importDir)) {
            dir.listFiles()?.forEach { f -> if (f !in inUse && f.deleteRecursively()) deleted++ }
        }
        return deleted
    }
}

/**
 * The backup's work and its [state]. Runs in [scope] (the app's), so closing the settings or rotating
 * doesn't stop it. One export or import at a time: starting one while Packing, Checking, Asking or
 * Adding does nothing; from a finished card a new start replaces it.
 *
 * Export: read the library, build the zip in [BackupFolders.exportDir], read it back with the
 * import's own checker (if it wouldn't import, it isn't saved), copy it to the picked place, delete
 * the local one. On Cancel the file at the picked place is deleted; on an error it's emptied, kept for
 * "Try again", and deleted when the card is left.
 *
 * Import: check the file (read once, pictures put aside in [BackupFolders.importDir]), make the plan,
 * ask. On "Add": the plan again and every insert in one transaction, and only after the commit the
 * pictures go into the picture store. What was put aside is deleted after adding, on Cancel, on every
 * error, and by [clearLeftovers] at app start.
 *
 * [log] gets one short line with counts or an error class, never titles, links or file names.
 */
class BackupEngine<T>(
    private val io: BackupIo<T>,
    private val folders: BackupFolders,
    private val scope: CoroutineScope,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val now: () -> Long = System::currentTimeMillis,
    private val limits: BackupLimits = BackupLimits(),
    private val log: (String) -> Unit = {},
) {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    // Everything below is guarded by [lock]. [run] says which job may still change the state: Cancel
    // moves it on, so a job that's still finishing can't bring its card back.
    private val lock = Any()
    private var run = 0
    private var job: Job? = null
    private var exportTarget: T? = null

    // Picked files this app has started writing to (guarded by lock). Only these, and files that are
    // still empty, may be emptied or deleted: the "save to" picker can hand back a file that was
    // already there when I chose to overwrite it, and until the export writes to it, it's mine.
    private val written = mutableSetOf<T>()
    private var pending: Pending? = null
    private val inUse = mutableSetOf<File>()

    // Making a working folder and clearing leftovers never overlap.
    private val folderLock = Mutex()

    /** A checked file waiting at the question. */
    private class Pending(val content: BackupContent, val dir: File, val plan: ImportPlan)

    fun export(target: T) {
        synchronized(lock) {
            if (isBusy()) {
                // A second tap opened the picker again while one runs: its empty file mustn't stay behind.
                if (target != exportTarget) later { quietly { removeTarget(target) } }
                return
            }
            leaveFinishedCard(next = target)
            exportTarget = target
            val id = ++run
            _state.value = BackupState.Packing(0, 0, emptyList()) // the card opens now; the counts follow
            job = scope.launch { runExport(id, target) }
        }
    }

    fun retryExport() {
        synchronized(lock) {
            val target = exportTarget
            val s = _state.value
            if (s is BackupState.Failed && s.flow == BackupFlow.EXPORT && target != null) export(target)
        }
    }

    fun import(source: T) {
        synchronized(lock) {
            if (isBusy()) return
            leaveFinishedCard(next = null)
            val id = ++run
            _state.value = BackupState.Checking
            job = scope.launch { runImport(id, source) }
        }
    }

    fun confirm() {
        synchronized(lock) {
            if (_state.value !is BackupState.Asking) return
            val p = pending ?: return
            pending = null
            val id = ++run
            _state.value = BackupState.Adding(0, p.plan.newRecipes.size, covers(p.plan.newRecipes, ADDING_COVERS))
            job = scope.launch { runAdd(id, p) }
        }
    }

    /**
     * Decided from the state only, never from whether a job is still running: a job that was cancelled
     * or has just set its last card may still be finishing (blocked in a read or a delete), and [run]
     * already keeps it from changing the state.
     */
    fun cancel() {
        synchronized(lock) {
            when (_state.value) {
                is BackupState.Adding -> return // saved in one step already: nothing left to cancel
                is BackupState.Asking -> { // the import job may still be finishing; its folder is ours now
                    run++
                    pending?.let { p -> later { deleteFolder(p.dir) } }
                    pending = null
                    _state.value = BackupState.Idle
                }
                is BackupState.Packing, BackupState.Checking -> { // the job cleans up after itself
                    run++
                    job?.cancel()
                    _state.value = BackupState.Idle
                }
                else -> {
                    run++
                    leaveFinishedCard(next = null)
                    _state.value = BackupState.Idle
                }
            }
        }
    }

    fun done() {
        synchronized(lock) {
            when (_state.value) {
                is BackupState.Saved, is BackupState.Added, BackupState.NothingNew -> _state.value = BackupState.Idle
                is BackupState.Failed -> cancel()
                else -> Unit
            }
        }
    }

    /** Deletes what an export or import left behind when the app was killed. Keeps the running one's. */
    suspend fun clearLeftovers() = folderLock.withLock {
        val keep = synchronized(lock) { inUse.toSet() }
        val deleted = withContext(ioDispatcher) { folders.clearLeftovers(keep) }
        if (deleted > 0) log("deleted $deleted leftovers of an earlier backup")
    }

    // --- Export --------------------------------------------------------------------------------------

    private suspend fun runExport(id: Int, target: T) {
        var local: File? = null
        try {
            val library = io.inTransaction { it.snapshot() }
            val plan = withContext(ioDispatcher) { BackupExport.plan(library, io::pictureFile, now()) }
            set(id, BackupState.Packing(0, plan.recipes, plan.covers))
            val zip = folderLock.withLock { withContext(ioDispatcher) { folders.newExportFile() }.also(::track) }
            local = zip
            withContext(ioDispatcher) {
                FileOutputStream(zip).buffered().use { out ->
                    BackupWriter.write(plan, out, limits) { done -> set(id, BackupState.Packing(done, plan.recipes, plan.covers)) }
                }
            }
            // If it wouldn't import, it isn't saved.
            val check = withContext(ioDispatcher) { zip.inputStream().buffered().use { BackupReader.check(it, null, now(), limits) } }
            val content = when (check) {
                is BackupCheck.Refused -> throw SelfCheckFailed(check.problem, check.reason)
                is BackupCheck.Ok -> check.content
            }
            if (content.recipes.size != plan.recipes || content.pictures != plan.pictures.size) {
                throw SelfCheckFailed(BackupProblem.EXPORT_FAILED, "counts differ")
            }
            withContext(ioDispatcher) {
                // Marked before opening: "wt" may empty the file even if opening then fails.
                synchronized(lock) { written += target }
                io.openTarget(target).use { out -> zip.inputStream().use { copy(it, out) } }
            }
            set(id, BackupState.Saved(plan.recipes, plan.pictures.size, plan.missing))
            log("export: ${plan.recipes} recipes, ${plan.pictures.size} pictures, ${plan.missing} missing")
        } catch (e: Throwable) {
            if (e is CancellationException || !currentCoroutineContext().isActive) {
                quietly { removeTarget(target) } // no empty or half file stays at the picked place
                log("export cancelled")
                if (e is CancellationException) throw e
                return
            }
            // A half-written file is emptied (it's deleted when the card is left); one I never wrote to
            // stays exactly as it was.
            if (synchronized(lock) { target in written }) quietly { io.openTarget(target).close() }
            val problem = when {
                e.isNoSpace() || (e is SelfCheckFailed && e.problem == BackupProblem.NO_SPACE) -> BackupProblem.NO_SPACE
                // Over a limit (too many recipes, a very long text): "too big", my recipes are fine.
                e is SelfCheckFailed && e.problem == BackupProblem.TOO_BIG -> BackupProblem.TOO_BIG
                else -> BackupProblem.EXPORT_FAILED
            }
            set(id, BackupState.Failed(problem, BackupFlow.EXPORT))
            log("export failed: ${if (e is SelfCheckFailed) "self-check ${e.problem} (${e.message})" else e.javaClass.simpleName}")
        } finally {
            local?.let { f -> quietly { f.delete() }; untrack(f) }
        }
    }

    private class SelfCheckFailed(val problem: BackupProblem, reason: String) : Exception(reason)

    private suspend fun copy(input: InputStream, out: OutputStream) {
        val buffer = ByteArray(64 * 1024)
        while (true) {
            currentCoroutineContext().ensureActive()
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
        }
    }

    // --- Import --------------------------------------------------------------------------------------

    private suspend fun runImport(id: Int, source: T) {
        var dir: File? = null
        var keep = false
        try {
            val folder = folderLock.withLock { withContext(ioDispatcher) { folders.newImportDir() }.also(::track) }
            dir = folder
            val check = withContext(ioDispatcher) {
                io.openSource(source).buffered().use { BackupReader.check(it, folder, now(), limits) }
            }
            when (check) {
                is BackupCheck.Refused -> {
                    set(id, BackupState.Failed(check.problem, BackupFlow.IMPORT))
                    log("import refused: ${check.problem} (${check.reason})")
                }
                is BackupCheck.Ok -> {
                    val content = check.content
                    val plan = io.inTransaction { BackupPlan.make(content, it.existingRecipes(), it.categories()) }
                    log("import checked: ${content.recipes.size} recipes, ${plan.newRecipes.size} new, ${plan.skipped} skipped")
                    if (plan.newRecipes.isEmpty()) {
                        set(id, BackupState.NothingNew)
                    } else {
                        synchronized(lock) {
                            if (id == run) {
                                pending = Pending(content, folder, plan)
                                keep = true
                                _state.value = BackupState.Asking(plan.summary, covers(plan.newRecipes, ASKING_COVERS))
                            }
                        }
                    }
                }
            }
        } catch (e: Throwable) {
            if (e is CancellationException || !currentCoroutineContext().isActive) {
                log("import cancelled")
                if (e is CancellationException) throw e
                return
            }
            set(id, BackupState.Failed(if (e.isNoSpace()) BackupProblem.NO_SPACE else BackupProblem.DAMAGED, BackupFlow.IMPORT))
            log("import failed: ${e.javaClass.simpleName}")
        } finally {
            if (!keep) dir?.let { deleteFolder(it) }
        }
    }

    private suspend fun runAdd(id: Int, p: Pending) {
        try {
            val committed = try {
                io.inTransaction { BackupImporter.commit(p.content, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Rolled back: nothing was changed.
                set(id, BackupState.Failed(if (e.isNoSpace()) BackupProblem.NO_SPACE else BackupProblem.DAMAGED, BackupFlow.IMPORT))
                log("import failed while adding: ${e.javaClass.simpleName}")
                return
            }
            if (committed.added.isEmpty()) { // a recipe saved meanwhile was the only new one
                set(id, BackupState.NothingNew)
                return
            }
            // Saved. Now the pictures, never before the commit: a rolled-back insert's ids are used again.
            // The counter counts recipes, with or without a picture.
            val covers = covers(committed.added.map { it.recipe }, ADDING_COVERS)
            val total = committed.added.size
            set(id, BackupState.Adding(0, total, covers))
            var placed = 0
            committed.added.forEachIndexed { i, added ->
                if (quietlyPut(added)) placed++
                set(id, BackupState.Adding(i + 1, total, covers))
            }
            val stored = committed.added.take(ADDING_COVERS).map { BackupCover(it.recipe.title, io.pictureFile(it.id)) }
            set(id, BackupState.Added(committed.added.size, committed.skipped, stored))
            log("import: ${committed.added.size} added, ${committed.skipped} skipped, $placed pictures")
        } finally {
            deleteFolder(p.dir)
        }
    }

    private suspend fun quietlyPut(added: AddedRecipe): Boolean {
        val picture = added.recipe.picture ?: return false
        return try {
            io.putPicture(added.id, picture)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false // the picture sync gets it from the post later
        }
    }

    // --- Helpers -------------------------------------------------------------------------------------

    /** From the state only (see [cancel]). */
    private fun isBusy(): Boolean = when (_state.value) {
        is BackupState.Packing, BackupState.Checking, is BackupState.Asking, is BackupState.Adding -> true
        else -> false
    }

    /** Leaving a failed export's card: the empty file at the picked place goes, unless it's tried again. */
    private fun leaveFinishedCard(next: T?) {
        val s = _state.value
        val old = exportTarget
        if (s is BackupState.Failed && s.flow == BackupFlow.EXPORT && old != null && old != next) {
            later { quietly { removeTarget(old) } }
        }
        if (old != next) exportTarget = null
    }

    /** Deletes the picked [target] if this app wrote to it or it's empty; a file that was already there stays. Blocking. */
    private fun removeTarget(target: T) {
        val mine = synchronized(lock) { target in written }
        if (mine || io.isEmptyTarget(target)) io.deleteTarget(target)
        synchronized(lock) { written -= target }
    }

    private fun set(id: Int, state: BackupState) = synchronized(lock) {
        if (id == run) _state.value = state
    }

    private fun track(f: File) = synchronized(lock) { inUse += f }

    private fun untrack(f: File) = synchronized(lock) { inUse -= f }

    private suspend fun deleteFolder(dir: File) {
        quietly { dir.deleteRecursively() }
        untrack(dir)
    }

    /** Runs blocking clean-up off the caller's thread, even when its job was cancelled. */
    private fun later(block: suspend () -> Unit) {
        scope.launch(ioDispatcher + NonCancellable) { block() }
    }

    /** Runs [block] on the IO dispatcher, even while cancelled, and ignores any failure. */
    private suspend fun quietly(block: () -> Unit) {
        withContext(NonCancellable + ioDispatcher) {
            try {
                block()
            } catch (e: Exception) {
                // Clean-up is best effort: the next app start tries again.
            }
        }
    }

    private fun covers(recipes: List<ImportRecipe>, max: Int) = recipes.take(max).map { BackupCover(it.title, it.picture) }

    private companion object {
        const val ASKING_COVERS = 3
        const val ADDING_COVERS = 5
    }
}
