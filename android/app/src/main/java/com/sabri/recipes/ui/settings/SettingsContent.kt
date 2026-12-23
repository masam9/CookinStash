package com.sabri.recipes.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.sabri.recipes.R
import com.sabri.recipes.data.Settings
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.data.remote.GeminiModels
import com.sabri.recipes.domain.GeminiFields
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookIconButton
import com.sabri.recipes.ui.components.CookTextButton
import com.sabri.recipes.ui.components.EggGrowth
import com.sabri.recipes.ui.components.FriedEgg
import com.sabri.recipes.ui.components.LabeledField
import com.sabri.recipes.ui.components.LinkButton
import com.sabri.recipes.ui.components.MainButton
import com.sabri.recipes.ui.components.SecondaryButton
import com.sabri.recipes.ui.components.SectionHeading
import com.sabri.recipes.ui.components.popIn
import com.sabri.recipes.ui.components.riseIn
import com.sabri.recipes.ui.theme.Motion
import kotlinx.coroutines.launch

/** Shown in the model picker before "Load my models" is tapped. Any model id can also be typed. */
private val SUGGESTED_MODELS = listOf(
    GeminiModels.Model("gemini-3.5-flash-lite", "Gemini 3.5 Flash-Lite (default, fast)"),
    GeminiModels.Model("gemini-3.8-flash", "Gemini 3.8 Flash (smarter, but slower)"),
    GeminiModels.Model("gemini-flash-latest", "Gemini Flash · latest (experimental, can change without notice)"),
)

/**
 * What's in the settings sheet ([SettingsSheetHost]): appearance, Gemini, backup and the video reader.
 * [modifier] makes it scroll; [viewport] is that scroll, for the Backup card. Messages show in
 * [snackbar]. The Gemini fields are in [draft]; Save writes what changed and closes the sheet ([onDone]),
 * or says that it didn't work. While [arriving], the sections rise in one after another and the color
 * circles pop in ([sheetRise], [sheetPop]). The key is in plain text while [keyVisibility] says so.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsContent(
    draft: SettingsDraft,
    keyVisibility: KeyVisibility,
    onDone: () -> Unit,
    snackbar: SnackbarHostState,
    arriving: Boolean,
    modifier: Modifier = Modifier,
    viewport: SheetViewport? = null,
) {
    val settings = appContainer().settings
    val ytDlp = appContainer().ytDlp
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current

    val appColor by settings.appColor.collectAsState()
    val appMode by settings.appMode.collectAsState()
    var modelMenuOpen by remember { mutableStateOf(false) }
    var models by remember { mutableStateOf(SUGGESTED_MODELS) }
    var loadingModels by remember { mutableStateOf(false) }
    var modelStatus by remember { mutableStateOf<String?>(null) }
    var ytDlpVersion by remember { mutableStateOf<String?>(null) }
    var updating by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        ytDlpVersion = runCatching { ytDlp.version() }.getOrElse { "unknown" }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Sections 0 to 2: the heading, the mode and the colors.
        AppearanceSection(
            color = appColor,
            mode = appMode,
            onColor = settings::setAppColor,
            onMode = settings::setAppMode,
            arriving = arriving,
        )

        // ── Gemini ──────────────────────────────────────────────
        Section(arriving, 3) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SectionHeading("Gemini AI")
        }
        Section(arriving, 4) {
            LabeledField(
                label = "Gemini API key",
                value = draft.apiKey,
                onValueChange = {
                    // Models loaded for the previous key may not apply to this one: reset the list.
                    if (it != draft.apiKey) { models = SUGGESTED_MODELS; modelStatus = null }
                    draft.apiKey = it
                },
                helper = when {
                    draft.apiKey.isNotBlank() && draft.keySaved -> "Saved encrypted on this phone. Only sent to Google."
                    draft.apiKey.isNotBlank() -> "Not saved yet. Only sent to Google."
                    draft.keyUnreadable -> "Couldn't read your saved key. Close and open the app to try again, or enter the key again."
                    else -> "Add your Gemini API key to extract recipes."
                },
                placeholder = "AIza…",
                isError = draft.apiKey.isBlank(),
                visualTransformation = if (keyVisibility.visible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                trailingIcon = {
                    CookTextButton(if (keyVisibility.visible) "Hide" else "Show", onClick = keyVisibility::toggle)
                },
            )
            LinkButton(
                "Get a free key at aistudio.google.com",
                R.drawable.ic_open_external,
                onClick = { uriHandler.openUri("https://aistudio.google.com/apikey") },
            )
        }
        Section(arriving, 5) {
            // The model that will really be used (also shows a model the app switched to by itself).
            val using = GeminiFields.cleanModel(draft.model).let {
                if (it.isEmpty()) "Using: ${Settings.DEFAULT_MODEL} (default)." else "Using: $it."
            }
            ExposedDropdownMenuBox(expanded = modelMenuOpen, onExpandedChange = { modelMenuOpen = it }) {
                LabeledField(
                    label = "Gemini model",
                    value = draft.model,
                    onValueChange = { draft.model = it },
                    placeholder = Settings.DEFAULT_MODEL,
                    helper = "$using ${modelStatus ?: "Pick one, or type any model id."}",
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                    fieldModifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable),
                    trailingIcon = {
                        CookIconButton(onClick = { modelMenuOpen = !modelMenuOpen }) {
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
                            onClick = { draft.model = m.id; modelMenuOpen = false },
                        )
                    }
                }
            }
            SecondaryButton(
                text = "Load all models for my key",
                onClick = {
                    loadingModels = true
                    modelStatus = null
                    val keyUsed = draft.apiKey
                    scope.launch {
                        try {
                            val loaded = GeminiModels.list(GeminiFields.cleanKey(keyUsed))
                            if (draft.apiKey != keyUsed) return@launch // key edited while loading: drop stale result
                            if (loaded.isEmpty()) {
                                modelStatus = "No Gemini models found for this key."
                            } else {
                                models = loaded
                                modelStatus = "${loaded.size} models available for your key. Tap the field to pick one."
                                modelMenuOpen = true
                            }
                        } catch (t: Throwable) {
                            if (draft.apiKey == keyUsed) modelStatus = ExtractException.from(t).message
                        } finally {
                            loadingModels = false
                        }
                    }
                },
                enabled = draft.apiKey.isNotBlank() && !loadingModels,
                content = if (loadingModels) {
                    { FriedEgg(EggGrowth.Text, wobbling = true, modifier = Modifier.size(24.dp)) }
                } else null,
            )
            MainButton(
                "Save",
                onClick = {
                    if (draft.save(settings::saveGeminiKey) { settings.geminiModel = it }) {
                        onDone()
                    } else if (draft.active) {
                        scope.launch {
                            snackbar.currentSnackbarData?.dismiss() // tapped again: say it again
                            snackbar.showSnackbar("Couldn't save your key. Please try again.")
                        }
                    }
                },
            )
        }

        // ── Backup (export and import, the card grows out of the button) ──
        Section(arriving, 6) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
            SectionHeading(BackupTexts.Heading)
            Text(
                BackupTexts.Intro,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BackupSection(viewport)
        }

        // ── yt-dlp (reads the posts) ───────────────────────────
        Section(arriving, 7) {
            HorizontalDivider(Modifier.padding(vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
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
                    { FriedEgg(EggGrowth.Text, wobbling = true, modifier = Modifier.size(24.dp)) }
                } else null,
            )
        }
    }
}

/**
 * One section of the settings sheet, spaced like the rest. While [arriving], it rises in as section
 * [index] ([sheetRise]).
 */
@Composable
internal fun Section(arriving: Boolean, index: Int, content: @Composable () -> Unit) {
    Column(Modifier.sheetRise(arriving, index), verticalArrangement = Arrangement.spacedBy(12.dp)) { content() }
}

/** Section [index] of the sheet rising [Motion.SheetRiseDp] while it fades in, one after another. */
@Composable
internal fun Modifier.sheetRise(arriving: Boolean, index: Int): Modifier =
    if (!arriving) this
    else riseIn(Motion.SheetRiseStart + index * Motion.SheetRiseStep, Motion.SheetRiseDp.dp, Motion.SheetRise)

/** Color circle [index] popping in ([Motion.pop]), one after another. */
@Composable
internal fun Modifier.sheetPop(arriving: Boolean, index: Int): Modifier =
    if (!arriving) this else popIn(Motion.SheetPopStart + index * Motion.SheetPopStep)
