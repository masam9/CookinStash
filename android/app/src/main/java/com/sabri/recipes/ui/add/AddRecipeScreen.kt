package com.sabri.recipes.ui.add

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.WorkInfo
import com.sabri.recipes.RecipeApp
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.domain.UrlParser
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.work.ExtractWork
import com.sabri.recipes.work.ExtractWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

sealed interface AddState {
    data object Idle : AddState
    data object Working : AddState
    data class Done(val recipeId: Long) : AddState
    data class Failed(val code: String, val message: String, val detail: String? = null) : AddState
}

class AddViewModel(private val app: RecipeApp) : ViewModel() {
    private val repo: RecipeRepository = app.repository
    val state = MutableStateFlow<AddState>(AddState.Idle)
    private var job: Job? = null

    /**
     * Links run in [ExtractWorker], so the import survives leaving the app; this screen just watches
     * the result while it's open.
     */
    fun importLink(text: String) = launchImport {
        repo.existingFor(text) ?: run {
            val run = ExtractWork.enqueue(app, text)
            val info = ExtractWork.awaitResult(app, run)
            val id = info.outputData.getLong(ExtractWorker.KEY_RECIPE_ID, 0L)
            if (info.state == WorkInfo.State.SUCCEEDED && id > 0) {
                id
            } else {
                throw ExtractException(
                    info.outputData.getString(ExtractWorker.KEY_ERROR_CODE) ?: "cancelled",
                    info.outputData.getString(ExtractWorker.KEY_ERROR_MESSAGE) ?: "The import was stopped. Try again.",
                    info.outputData.getString(ExtractWorker.KEY_ERROR_DETAIL),
                )
            }
        }
    }

    /** Pasted text is quick, so it runs right here. */
    fun importText(text: String, url: String?) = launchImport { repo.importFromText(text, url) }

    private fun launchImport(block: suspend () -> Long) {
        if (state.value == AddState.Working) return
        job = viewModelScope.launch {
            state.value = AddState.Working
            state.value = try {
                AddState.Done(block())
            } catch (e: CancellationException) {
                throw e
            } catch (t: Throwable) {
                val e = ExtractException.from(t)
                AddState.Failed(e.code, e.message, e.detail)
            }
        }
    }

    fun reset() { state.value = AddState.Idle }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRecipeScreen(
    initialText: String?,
    autoStart: Boolean,
    onBack: () -> Unit,
    onImported: (Long) -> Unit,
    onManual: () -> Unit,
    onSettings: () -> Unit,
) {
    val app = appContainer()
    val vm: AddViewModel = viewModel { AddViewModel(app) }
    val state by vm.state.collectAsState()
    val context = LocalContext.current

    var link by rememberSaveable { mutableStateOf(initialText.orEmpty()) }
    var pasteMode by rememberSaveable { mutableStateOf(false) }
    var caption by rememberSaveable { mutableStateOf("") }

    // Shared from another app: start right away. (Opened from a "Couldn't get the recipe"
    // notification: the link is only filled in.)
    LaunchedEffect(initialText) {
        if (autoStart && !initialText.isNullOrBlank()) vm.importLink(initialText)
    }
    // Opened manually: offer a link from the clipboard.
    LaunchedEffect(Unit) {
        if (link.isBlank()) clipboardUrl(context)?.let { link = it }
    }
    LaunchedEffect(state) {
        (state as? AddState.Done)?.let { done ->
            // The app replaced a retired AI model during this import: say so once. A toast, because
            // it stays visible while the recipe screen opens.
            app.settings.modelSwitchNotice.value?.let { notice ->
                Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
                app.settings.setModelSwitchNotice(null)
            }
            onImported(done.recipeId)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add recipe") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state == AddState.Working) {
                Working(pasteMode)
                return@Column
            }

            if (!pasteMode) {
                Text("Paste a link from Instagram, TikTok or YouTube.", style = MaterialTheme.typography.bodyLarge)
                OutlinedTextField(
                    value = link,
                    onValueChange = { link = it; if (state is AddState.Failed) vm.reset() },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Link") },
                    singleLine = true,
                )
                Button(
                    onClick = { vm.importLink(link) },
                    enabled = UrlParser.findUrl(link) != null,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Get recipe") }
            } else {
                Text("Paste the recipe text (e.g. the post caption). The ingredients will be pulled out for you.")
                OutlinedTextField(
                    value = caption,
                    onValueChange = { caption = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp),
                    label = { Text("Recipe text") },
                )
                Button(
                    onClick = { vm.importText(caption, UrlParser.findUrl(link)) },
                    enabled = caption.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Extract ingredients") }
            }

            (state as? AddState.Failed)?.let { f ->
                ErrorCard(
                    failure = f,
                    onRetry = { if (pasteMode) vm.importText(caption, UrlParser.findUrl(link)) else vm.importLink(link) },
                    onPaste = { pasteMode = true; vm.reset() },
                    onSettings = onSettings,
                )
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { pasteMode = !pasteMode; vm.reset() }) {
                    Text(if (pasteMode) "Use a link instead" else "Paste recipe text")
                }
                TextButton(onClick = onManual) { Text("Type it myself") }
            }
        }
    }
}

@Composable
private fun Working(fromText: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(top = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator()
        Text(if (fromText) "Reading the recipe…" else "Reading the post and finding the ingredients…")
        Text("This can take a few seconds.", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ErrorCard(failure: AddState.Failed, onRetry: () -> Unit, onPaste: () -> Unit, onSettings: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(failure.message, color = MaterialTheme.colorScheme.onErrorContainer)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRetry) { Text("Retry") }
                when (failure.code) {
                    "no_api_key", "bad_api_key", "bad_model" -> OutlinedButton(onClick = onSettings) { Text("Settings") }
                    "network" -> Unit // pasting text needs the internet too; Retry is the way out
                    // location_unsupported: Settings can't help; pasted text also goes to Gemini, but may be worth a try.
                    else -> OutlinedButton(onClick = onPaste) { Text("Paste text") }
                }
            }
            failure.detail?.let { ErrorDetails(it) }
        }
    }
}

/** Collapsed "Details" under an error: Google's exact message, in small monospace text, with Copy. */
@Composable
private fun ErrorDetails(detail: String) {
    val context = LocalContext.current
    var expanded by rememberSaveable(detail) { mutableStateOf(false) }
    val color = MaterialTheme.colorScheme.onErrorContainer
    Column {
        TextButton(onClick = { expanded = !expanded }, contentPadding = PaddingValues(horizontal = 0.dp)) {
            Text(if (expanded) "Hide details" else "Details", color = color, style = MaterialTheme.typography.labelMedium)
        }
        if (expanded) {
            SelectionContainer {
                Text(
                    detail,
                    color = color,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
            }
            TextButton(
                onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("CookinStash error", detail))
                    // Android 13+ shows its own "copied" confirmation.
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                    }
                },
                contentPadding = PaddingValues(horizontal = 0.dp),
            ) { Text("Copy", color = color, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

private fun clipboardUrl(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
    return UrlParser.findUrl(text)?.takeIf { UrlParser.platformOf(it) != "other" }
}
