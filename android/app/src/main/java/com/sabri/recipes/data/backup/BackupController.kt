package com.sabri.recipes.data.backup

import android.content.Context
import android.net.Uri
import com.sabri.recipes.data.PictureStore
import com.sabri.recipes.data.db.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/**
 * Export and import of the backup file. Created once in RecipeApp; runs in the app's scope, so the work
 * goes on when the settings sheet closes or the phone rotates. The UI only shows [state].
 */
class BackupController(
    private val context: Context,
    private val db: AppDatabase,
    private val pictures: PictureStore,
    private val scope: CoroutineScope,
) : Backup {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    override val state: StateFlow<BackupState> = _state.asStateFlow()

    override val libraryIsEmpty: Flow<Boolean> =
        db.recipeDao().observeRecipes(categoryId = null, query = "").map { it.isEmpty() }

    override fun suggestedFileName(): String = "CookinStash-backup-${LocalDate.now()}.zip"

    override fun export(target: Uri) = Unit

    override fun import(source: Uri) = Unit

    override fun confirm() = Unit

    override fun cancel() = Unit

    override fun done() = Unit

    override fun retryExport() = Unit

    /** Deletes what an earlier export or import left behind (the app was killed). Called at app start. */
    suspend fun clearLeftovers() = Unit
}
