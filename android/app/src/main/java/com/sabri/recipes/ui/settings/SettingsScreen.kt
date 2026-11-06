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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import com.sabri.recipes.data.remote.ExtractApi
import com.sabri.recipes.data.remote.GeminiModels
import com.sabri.recipes.ui.appContainer
import kotlinx.coroutines.launch

/** Shown in the model picker before "Load my models" is tapped. Any model id can also be typed. */
private val SUGGESTED_MODELS = listOf(
    GeminiModels.Model("gemini-2.5-flash", "Gemini 2.5 Flash (default)"),
    GeminiModels.Model("gemini-2.5-flash-lite", "Gemini 2.5 Flash-Lite"),
    GeminiModels.Model("gemini-2.5-pro", "Gemini 2.5 Pro"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val settings = appContainer().settings
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    var url by remember { mutableStateOf(settings.serverUrl) }
    var token by remember { mutableStateOf(settings.appToken) }
    var apiKey by remember { mutableStateOf(settings.geminiApiKey) }
    var showKey by remember { mutableStateOf(false) }
    var model by remember { mutableStateOf(settings.geminiModel) }
    var modelMenuOpen by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf(SUGGESTED_MODELS) }
    var loadingModels by remember { mutableStateOf(false) }
    var modelStatus by remember { mutableStateOf<String?>(null) }

    Scaffold(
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
                placeholder = { Text("AIza…") },
                singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                trailingIcon = {
                    TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Hide" else "Show") }
                },
                supportingText = {
                    Text(
                        if (apiKey.isBlank()) "Empty: the server uses its own key (backend/.env)."
                        else "Saved on this phone and sent to your recipe server with each request.",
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
                        Text(modelStatus ?: "Pick one, or type any model id. Empty = server default.")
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
                            if (apiKey == keyUsed) modelStatus = ExtractApi.toUserError(t).message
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

            HorizontalDivider(Modifier.padding(vertical = 4.dp))

            // ── Recipe server ───────────────────────────────────────
            Text("Recipe server", style = MaterialTheme.typography.titleMedium)
            val cleaned = Settings.normalizeUrl(url)
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Recipe server address") },
                singleLine = true,
                isError = cleaned == null,
                supportingText = {
                    Text(if (cleaned == null) "Not a valid address" else "Will use: $cleaned")
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
            )
            Text(
                "Phone plugged in by USB: 127.0.0.1:8000\nSame Wi-Fi: <your laptop's IP>:8000\nEmulator: 10.0.2.2:8000",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedTextField(token, { token = it }, Modifier.fillMaxWidth(), label = { Text("App token (optional)") }, singleLine = true)
            Button(
                onClick = {
                    settings.serverUrl = cleaned!!
                    settings.appToken = token
                    settings.geminiApiKey = apiKey
                    settings.geminiModel = model
                    onBack()
                },
                enabled = cleaned != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Save") }
        }
    }
}
