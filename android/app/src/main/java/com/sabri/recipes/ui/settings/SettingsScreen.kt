package com.sabri.recipes.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.sabri.recipes.data.Settings
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.data.remote.GeminiModels
import com.sabri.recipes.ui.appContainer
import kotlinx.coroutines.launch

/** Shown in the model picker before "Load my models" is tapped. Any model id can also be typed. */
private val SUGGESTED_MODELS = listOf(
    GeminiModels.Model("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite (default, fast)"),
    GeminiModels.Model("gemini-3.8-flash", "Gemini 3.8 Flash (smarter, but slower)"),
    GeminiModels.Model("gemini-flash-latest", "Gemini Flash · latest (experimental, can change without notice)"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val settings = appContainer().settings
    val ytDlp = appContainer().ytDlp
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val uriHandler = LocalUriHandler.current

    var apiKey by remember { mutableStateOf(settings.geminiApiKey) }
    var showKey by remember { mutableStateOf(false) }
    var model by remember { mutableStateOf(settings.geminiModel) }
    var modelMenuOpen by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf(SUGGESTED_MODELS) }
    var loadingModels by remember { mutableStateOf(false) }
    var modelStatus by remember { mutableStateOf<String?>(null) }
    var ytDlpVersion by remember { mutableStateOf<String?>(null) }
    var updating by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        ytDlpVersion = runCatching { ytDlp.version() }.getOrElse { "unknown" }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ── Gemini ──────────────────────────────────────────────
            Text("Gemini AI", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = apiKey,
                onValueChange = {
                    // Models loaded for the previous key may not apply to this one: reset the list.
                    if (it != apiKey) { models = SUGGESTED_MODELS; modelStatus = null }
                    apiKey = it
                },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Gemini API key") },
                isError = apiKey.isBlank(),
                placeholder = { Text("AIza…") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                trailingIcon = {
                    TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Hide" else "Show") }
                },
                supportingText = {
                    Text(
                        if (apiKey.isBlank()) "Add your Gemini API key to extract recipes."
                        else "Saved encrypted on this phone. Only sent to Google.",
                    )
                },
            )
            TextButton(onClick = { uriHandler.openUri("https://aistudio.google.com/apikey") }) {
                Text("Get a free key at aistudio.google.com/apikey")
            }

            ExposedDropdownMenuBox(expanded = modelMenuOpen, onExpandedChange = { modelMenuOpen = it }) {
                OutlinedTextField(
                    value = model,
                    onValueChange = { model = it },
                    modifier = Modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
                    label = { Text("Gemini model") },
                    placeholder = { Text(Settings.DEFAULT_MODEL) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = modelMenuOpen) },
                    supportingText = {
                        Text(modelStatus ?: "Pick one, or type any model id. Empty = the default (${Settings.DEFAULT_MODEL}).")
                    },
                )
                ExposedDropdownMenu(expanded = modelMenuOpen, onDismissRequest = { modelMenuOpen = false }) {
                    models.forEach { m ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(m.displayName)
                                    if (m.displayName != m.id) {
                                        Text(m.id, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            },
                            onClick = { model = m.id; modelMenuOpen = false },
                        )
                    }
                }
            }
            // The model that will really be used (also shows a model the app switched to by itself).
            Text(
                model.trim().removePrefix("models/").let {
                    if (it.isEmpty()) "Using: ${Settings.DEFAULT_MODEL} (default)" else "Using: $it"
                },
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(
                onClick = {
                    loadingModels = true
                    modelStatus = null
                    val keyUsed = apiKey
                    scope.launch {
                        try {
                            val loaded = GeminiModels.list(keyUsed.filterNot { it.isWhitespace() })
                            if (apiKey != keyUsed) return@launch // key edited while loading: drop stale result
                            if (loaded.isEmpty()) {
                                modelStatus = "No Gemini models found for this key."
                            } else {
                                models = loaded
                                modelStatus = "${loaded.size} models available for your key. Tap the field to pick one."
                                modelMenuOpen = true
                            }
                        } catch (t: Throwable) {
                            if (apiKey == keyUsed) modelStatus = ExtractException.from(t).message
                        } finally {
                            loadingModels = false
                        }
                    }
                },
                enabled = apiKey.isNotBlank() && !loadingModels,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (loadingModels) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text("Load all models for my key")
            }

            Button(
                onClick = {
                    settings.geminiApiKey = apiKey
                    settings.geminiModel = model
                    onBack()
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }

            HorizontalDivider(Modifier.padding(vertical = 4.dp))

            // ── yt-dlp (reads the posts) ───────────────────────────
            Text("Video reader", style = MaterialTheme.typography.titleMedium)
            Text(
                "yt-dlp version: ${ytDlpVersion ?: "…"}\nUpdates itself once a day on Wi-Fi. " +
                    "Update now if Instagram or TikTok links stop working.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(
                onClick = {
                    updating = true
                    scope.launch {
                        val message = try {
                            if (ytDlp.update()) "yt-dlp updated." else "yt-dlp is already up to date."
                        } catch (t: Throwable) {
                            ExtractException.from(t).message
                        } finally {
                            updating = false
                        }
                        ytDlpVersion = runCatching { ytDlp.version() }.getOrElse { "unknown" }
                        snackbar.showSnackbar("$message Version: $ytDlpVersion")
                    }
                },
                enabled = !updating,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (updating) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text("Update now")
            }
        }
    }
}
