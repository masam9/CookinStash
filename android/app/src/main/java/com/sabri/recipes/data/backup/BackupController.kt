package com.sabri.recipes.data.backup

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import androidx.room.withTransaction
import com.sabri.recipes.data.PictureStore
import com.sabri.recipes.data.db.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

/**
 * Export and import of the backup file. Created once in RecipeApp; runs in the app's scope, so the work
 * goes on when the settings sheet closes or the phone rotates. The UI only shows [state].
 *
 * This is only the phone's side: the content resolver for the picked files, Room for the one
 * transaction, the picture store, and `noBackupFilesDir` for the working folders. The work itself
 * (checking, the plan, the states, cancelling and cleaning up) is in [BackupEngine].
 */
class BackupController(
    context: Context,
    private val db: AppDatabase,
    private val pictures: PictureStore,
    scope: CoroutineScope,
) : Backup {
    private val resolver = context.contentResolver

    private val engine = BackupEngine(
        io = object : BackupIo<Uri> {
            override suspend fun <R> inTransaction(block: suspend (BackupLibrary) -> R): R =
                db.withTransaction { block(RoomBackupLibrary(db.recipeDao(), db.categoryDao())) }

            override fun pictureFile(id: Long): File? = pictures.fileFor(id)

            override suspend fun putPicture(id: Long, file: File): Boolean {
                // Only the size, without loading the pixels: a picture too large to draw is left out.
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path, bounds) }
                BackupLimits.pictureSizeProblem(bounds.outWidth, bounds.outHeight)?.let { problem ->
                    Log.i(TAG, "a picture was left out: $problem")
                    return false
                }
                return pictures.importFrom(id, file)
            }

            // "wt": the picked file is emptied first, so nothing of an earlier try is left at its end.
            override fun openTarget(target: Uri): OutputStream =
                resolver.openOutputStream(target, "wt") ?: throw FileNotFoundException("no output stream")

            override fun deleteTarget(target: Uri) {
                DocumentsContract.deleteDocument(resolver, target)
            }

            // The file's size from its provider; unknown counts as not empty, so it's never deleted.
            override fun isEmptyTarget(target: Uri): Boolean =
                resolver.query(target, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                    val i = c.getColumnIndex(OpenableColumns.SIZE)
                    c.moveToFirst() && i >= 0 && !c.isNull(i) && c.getLong(i) == 0L
                } ?: false

            override fun openSource(source: Uri): InputStream =
                resolver.openInputStream(source) ?: throw FileNotFoundException("no input stream")
        },
        folders = BackupFolders(context.noBackupFilesDir),
        scope = scope,
        log = { Log.i(TAG, it) },
    )

    override val state: StateFlow<BackupState> = engine.state

    override val libraryIsEmpty: Flow<Boolean> = db.recipeDao().observeIsEmpty()

    override fun suggestedFileName(): String = "CookinStash-backup-${LocalDate.now()}.zip"

    override fun export(target: Uri) = engine.export(target)

    override fun import(source: Uri) = engine.import(source)

    override fun confirm() = engine.confirm()

    override fun cancel() = engine.cancel()

    override fun done() = engine.done()

    override fun retryExport() = engine.retryExport()

    /** Deletes what an earlier export or import left behind (the app was killed). Called at app start. */
    suspend fun clearLeftovers() = engine.clearLeftovers()

    private companion object {
        const val TAG = "Backup"
    }
}
