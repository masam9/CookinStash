package com.sabri.recipes.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.sabri.recipes.R
import com.sabri.recipes.data.Settings
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.data.remote.GeminiModels
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookTopBar
import com.sabri.recipes.ui.components.LabeledField
import com.sabri.recipes.ui.components.LinkButton
import com.sabri.recipes.ui.components.MainButton
import com.sabri.recipes.ui.components.SecondaryButton
import com.sabri.recipes.ui.components.SectionHeading
import com.sabri.recipes.ui.theme.wallpaperColorsSupported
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

    val wallpaperColors by settings.useWallpaperColors.collectAsState()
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
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = { CookTopBar("Settings", onBack) },
    ) { padding ->
        Column(
            Modifier.padding(padding).verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ── Appearance (dynamic colors exist from Android 12 on) ─────────
            if (wallpaperColorsSupported) {
                SectionHeading("Appearance")
                Row(
                    Modifier.fillMaxWidth()
                        .toggleable(value = wallpaperColors, role = Role.Switch, onValueChange = settings::setUseWallpaperColors)
                        .heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Use my wallpaper colors", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Off: the CookinStash green and yellow. On: colors from your wallpaper (Android 12 and newer).",
                            Modifier.padding(top = 2.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = wallpaperColors, onCheckedChange = null)
                }
                HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }

            // ── Gemini ──────────────────────────────────────────────
            SectionHeading("Gemini AI")
            LabeledField(
                label = "Gemini API key",
                value = apiKey,
                onValueChange = {
                    // Models loaded for the previous key may not apply to this one: reset the list.
                    if (it != apiKey) { models = SUGGESTED_MODELS; modelStatus = null }
                    apiKey = it
                },
                helper = if (apiKey.isBlank()) "Add your Gemini API key to extract recipes."
                else "Saved encrypted on this phone. Only sent to Google.",
                placeholder = "AIza…",
                isError = apiKey.isBlank(),
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                trailingIcon = {
                    TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "Hide" else "Show") }
                },
            )
            LinkButton(
                "Get a free key at aistudio.google.com",
                R.drawable.ic_open_external,
                onClick = { uriHandler.openUri("https://aistudio.google.com/apikey") },
            )

            // The model that will really be used (also shows a model the app switched to by itself).
            val using = model.trim().removePrefix("models/").let {
                if (it.isEmpty()) "Using: ${Settings.DEFAULT_MODEL} (default)." else "Using: $it."
            }
            ExposedDropdownMenuBox(expanded = modelMenuOpen, onExpandedChange = { modelMenuOpen = it }) {
                LabeledField(
                    label = "Gemini model",
                    value = model,
                    onValueChange = { model = it },
                    placeholder = Settings.DEFAULT_MODEL,
                    helper = "$using ${modelStatus ?: "Pick one, or type any model id."}",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                    fieldModifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable),
                    trailingIcon = {
                        IconButton(onClick = { modelMenuOpen = !modelMenuOpen }) {
                            CookIcon(
                                if (modelMenuOpen) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down,
                                if (modelMenuOpen) "Hide models" else "Show models",
                            )
                        }
                    },
                )
                ExposedDropdownMenu(expanded = modelMenuOpen, onDismissRequest = { modelMenuOpen = false }) {
                    models.forEach { m ->
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(m.displayName, style = MaterialTheme.typography.bodyLarge)
                                    if (m.displayName != m.id) {
                                        Text(m.id, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            },
                            onClick = { model = m.id; modelMenuOpen = false },
                        )
                    }
                }
            }
            SecondaryButton(
                text = "Load all models for my key",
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
                content = if (loadingModels) {
                    { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current) }
                } else null,
            )
            MainButton(
                "Save",
                onClick = {
                    settings.geminiApiKey = apiKey
                    settings.geminiModel = model
                    onBack()
                },
            )

            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)

            // ── yt-dlp (reads the posts) ───────────────────────────
            SectionHeading("Video reader")
            Text(
                "yt-dlp version ${ytDlpVersion ?: "…"}. Updates itself once a day on Wi-Fi. " +
                    "Update now if Instagram or TikTok links stop working.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SecondaryButton(
                text = "Update now",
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
                content = if (updating) {
                    { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = LocalContentColor.current) }
                } else null,
            )
        }
    }
}
