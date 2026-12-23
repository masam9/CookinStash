package com.sabri.recipes.ui.add

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.work.WorkInfo
import com.sabri.recipes.R
import com.sabri.recipes.RecipeApp
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.domain.ImportStage
import com.sabri.recipes.domain.UrlParser
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.cards.CardArrival
import com.sabri.recipes.ui.cards.CardTitle
import com.sabri.recipes.ui.cards.arrive
import com.sabri.recipes.ui.components.ActionRow
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookTopBar
import com.sabri.recipes.ui.components.EggGrowth
import com.sabri.recipes.ui.components.FriedEgg
import com.sabri.recipes.ui.components.LabeledField
import com.sabri.recipes.ui.components.MainButton
import com.sabri.recipes.ui.components.NoticeCard
import com.sabri.recipes.ui.components.rememberPress
import com.sabri.recipes.ui.components.squish
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import com.sabri.recipes.work.ExtractWork
import com.sabri.recipes.work.ExtractWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

sealed interface AddState {
    data object Idle : AddState
    /**
     * [stage] is null for pasted text, which has no steps to show. [slow] is true once the first stage
     * has been running for more than [SLOW_AFTER_MS]; it ends with that stage.
     */
    data class Working(val stage: ImportStage?, val slow: Boolean = false) : AddState {
        /** The worker reported [next]. It can report the same stage again; then nothing changes. */
        fun reached(next: ImportStage) = if (next == stage) this else Working(next)

        /** [SLOW_AFTER_MS] have passed since the start. */
        fun afterAMinute() = if (stage == ImportStage.READING) copy(slow = true) else this
    }
    data class Done(val recipeId: Long) : AddState
    data class Failed(val code: String, val message: String, val detail: String? = null) : AddState
}

/** When reading the post and getting the video takes longer than this, the waiting screen says so. */
internal const val SLOW_AFTER_MS = 60_000L

class AddViewModel(private val app: RecipeApp) : ViewModel() {
    private val repo: RecipeRepository = app.repository
    val state = MutableStateFlow<AddState>(AddState.Idle)
    private var job: Job? = null

    /**
     * Links run in [ExtractWorker], so the import survives leaving the app; this screen just watches
     * the result (and the stage the worker reports) while it's open.
     */
    fun importLink(text: String) = launchImport(AddState.Working(ImportStage.READING)) {
        repo.existingFor(text) ?: run {
            val slow = viewModelScope.launch {
                delay(SLOW_AFTER_MS)
                (state.value as? AddState.Working)?.let { state.value = it.afterAMinute() }
            }
            val info = try {
                val run = ExtractWork.enqueue(app, text)
                ExtractWork.awaitResult(app, run) { stage ->
                    (state.value as? AddState.Working)?.let { state.value = it.reached(stage) }
                }
            } finally {
                slow.cancel()
            }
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
    fun importText(text: String, url: String?) = launchImport(AddState.Working(stage = null)) { repo.importFromText(text, url) }

    private fun launchImport(working: AddState.Working, block: suspend () -> Long) {
        if (state.value is AddState.Working) return
        job = viewModelScope.launch {
            state.value = working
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

/**
 * The Add recipe screen, for a link shared from another app and for the "Couldn't get the recipe"
 * notification: there's no + to grow out of then, and Home may not even be there. On Home, the Add
 * card ([AddRecipeCard]) has the same content.
 */
@Composable
fun AddRecipeScreen(
    initialText: String?,
    autoStart: Boolean,
    onBack: () -> Unit,
    onImported: (Long) -> Unit,
    onManual: () -> Unit,
    onSettings: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { CookTopBar("Add recipe", onBack) },
    ) { padding ->
        AddRecipeContent(
            initialText = initialText,
            autoStart = autoStart,
            onImported = onImported,
            onManual = onManual,
            onSettings = onSettings,
            inCard = false,
            modifier = Modifier.padding(padding).fillMaxSize(),
        )
    }
}

/**
 * The Add card over Home (HomeCardsHost): its title, then the same content as the Add screen. All of
 * it scrolls when the card can't grow any further (a small screen, the keyboard, a large font).
 * [title] gets the focus when the card opens; [arrival] makes the blocks rise in one after another.
 */
@Composable
fun AddRecipeCard(
    title: FocusRequester,
    arrival: CardArrival?,
    onImported: (Long) -> Unit,
    onManual: () -> Unit,
    onSettings: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        CardTitle("Add recipe", title, Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp).arrive(arrival, 0))
        AddRecipeContent(
            initialText = null,
            autoStart = false,
            onImported = onImported,
            onManual = onManual,
            onSettings = onSettings,
            inCard = true,
            arrival = arrival,
        )
    }
}

/**
 * Everything Add recipe has: the link (with the clipboard suggestion), pasting the recipe text,
 * errors, the waiting egg, and typing it in. On the screen ([inCard] false) it fills the screen and
 * scrolls itself; in the card it's as tall as it needs and the card scrolls.
 */
@Composable
private fun AddRecipeContent(
    initialText: String?,
    autoStart: Boolean,
    onImported: (Long) -> Unit,
    onManual: () -> Unit,
    onSettings: () -> Unit,
    inCard: Boolean,
    modifier: Modifier = Modifier,
    arrival: CardArrival? = null,
) {
    val app = appContainer()
    val vm: AddViewModel = viewModel { AddViewModel(app) }
    val state by vm.state.collectAsState()
    val context = LocalContext.current

    var link by rememberSaveable { mutableStateOf(initialText.orEmpty()) }
    var fromClipboard by rememberSaveable { mutableStateOf(false) }
    var pasteMode by rememberSaveable { mutableStateOf(false) }
    var caption by rememberSaveable { mutableStateOf("") }

    // Shared from another app: start right away. (Opened from a "Couldn't get the recipe"
    // notification: the link is only filled in.)
    LaunchedEffect(initialText) {
        if (autoStart && !initialText.isNullOrBlank()) vm.importLink(initialText)
    }
    // Opened manually: offer a link from the clipboard.
    LaunchedEffect(Unit) {
        if (link.isBlank()) clipboardUrl(context)?.let { link = it; fromClipboard = true }
    }
    val reduce = LocalReduceMotion.current
    // The last import step shown, so the waiting view still has it while it finishes or fades out.
    val lastWorking = remember { arrayOfNulls<AddState.Working>(1) }
    (state as? AddState.Working)?.let { lastWorking[0] = it }
    // Same for the error card while it fades out.
    val lastFailure = remember { arrayOfNulls<AddState.Failed>(1) }
    (state as? AddState.Failed)?.let { lastFailure[0] = it }

    LaunchedEffect(state) {
        (state as? AddState.Done)?.let { done ->
            // The app replaced a retired AI model during this import: say so once. A toast, because
            // it stays visible while the recipe screen opens.
            app.settings.modelSwitchNotice.value?.let { notice ->
                Toast.makeText(context, notice, Toast.LENGTH_LONG).show()
                app.settings.setModelSwitchNotice(null)
            }
            // Let the last stage mark pop and the egg hop before the recipe opens.
            if (Motion.extras(reduce)) delay(Motion.Screen.toLong())
            onImported(done.recipeId)
        }
    }

    // Waiting (the egg) and the form replace each other: everything changes, so it's a simple
    // fade-through. In the card, the card's height follows over the same time.
    val waiting = state is AddState.Working || state is AddState.Done
    AnimatedContent(
        targetState = waiting,
        modifier = modifier,
        transitionSpec = {
            fadeIn(Motion.tween(Motion.Dialog, Motion.Enter, delayMillis = Motion.Fade)) togetherWith
                fadeOut(Motion.tween(Motion.Fade, Motion.Exit)) using
                SizeTransform { _, _ -> Motion.tween(Motion.Screen, Motion.Standard) }
        },
        contentAlignment = Alignment.TopCenter,
        label = "add",
    ) { showWaiting ->
        Column(
            (if (inCard) Modifier.fillMaxWidth() else Modifier.fillMaxSize().verticalScroll(rememberScrollState()))
                .padding(start = 20.dp, end = 20.dp, top = if (inCard) 12.dp else 8.dp, bottom = if (inCard) 20.dp else 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (showWaiting) {
                val saved = state is AddState.Done
                val stage = lastWorking[0]?.stage
                if (stage == null) WorkingOnText(saved) else WorkingOnLink(link, stage, saved, slow = lastWorking[0]?.slow == true)
                return@Column
            }
            val failure = state as? AddState.Failed
            val retry = { if (pasteMode) vm.importText(caption, UrlParser.findUrl(link)) else vm.importLink(link) }

            // A link, or the pasted text: a fade-through while the height changes (in the card, the
            // card grows to fit the text field, and shrinks back for "Use a link instead").
            AnimatedContent(
                targetState = pasteMode,
                transitionSpec = {
                    fadeIn(Motion.tween(Motion.Dialog, Motion.Enter, delayMillis = Motion.Fade)) togetherWith
                        fadeOut(Motion.tween(Motion.Fade, Motion.Exit)) using
                        SizeTransform { _, _ -> Motion.tween(Motion.Screen, Motion.Standard) }
                },
                contentAlignment = Alignment.TopCenter,
                label = "mode",
            ) { paste ->
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (!paste) {
                        Text(
                            "Paste a link from Instagram, TikTok or YouTube.",
                            Modifier.arrive(arrival, 1),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        LabeledField(
                            label = "Link",
                            value = link,
                            onValueChange = { link = it; fromClipboard = false; if (state is AddState.Failed) vm.reset() },
                            modifier = Modifier.arrive(arrival, 2),
                            helper = if (fromClipboard) "Found in your clipboard." else null,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                        )
                        MainButton(
                            "Get recipe",
                            onClick = { vm.importLink(link) },
                            modifier = Modifier.arrive(arrival, 3),
                            enabled = UrlParser.findUrl(link) != null,
                        )
                    } else {
                        Text(
                            "Paste the recipe text, for example the caption of the post. The ingredients are pulled out for you.",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        LabeledField(
                            label = "Recipe text",
                            value = caption,
                            onValueChange = { caption = it },
                            singleLine = false,
                            minLines = 8,
                        )
                        MainButton(
                            "Extract ingredients",
                            onClick = { vm.importText(caption, UrlParser.findUrl(link)) },
                            enabled = caption.isNotBlank(),
                        )
                    }
                }
            }

            val second = failure?.let { secondAction(it.code) }
            Column {
                // Errors are the calm kind of motion: the card slides down and pushes the rest
                // down; it leaves by fading while the gap closes. No shake, no pop.
                val errorShown = remember { MutableTransitionState(false) }
                errorShown.targetState = failure != null
                AnimatedVisibility(
                    visibleState = errorShown,
                    enter = expandVertically(Motion.tween(Motion.Medium, Motion.Standard), expandFrom = Alignment.Top) +
                        slideInVertically(Motion.tween(Motion.Medium, Motion.Enter)) { -it / 4 } +
                        fadeIn(Motion.tween(Motion.Medium)),
                    exit = fadeOut(Motion.tween(Motion.Short)) +
                        shrinkVertically(Motion.tween(Motion.Medium, Motion.Standard), shrinkTowards = Alignment.Top),
                    label = "error",
                ) {
                    lastFailure[0]?.let { f ->
                        Box(Modifier.padding(bottom = 16.dp)) {
                            ErrorCard(
                                failure = f,
                                second = secondAction(f.code),
                                onRetry = retry,
                                onPaste = { pasteMode = true; vm.reset() },
                                onSettings = onSettings,
                            )
                        }
                    }
                }

                Column(Modifier.padding(top = 8.dp)) {
                    Text(
                        "Other ways to add",
                        Modifier.padding(bottom = 4.dp).arrive(arrival, 4),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (pasteMode) {
                        ActionRow(R.drawable.ic_link, "Use a link instead", Modifier.arrive(arrival, 5)) { pasteMode = false; vm.reset() }
                    } else if (second != SecondAction.PASTE) {
                        // When the error card already offers "Paste text", the row would say the same.
                        ActionRow(R.drawable.ic_notes, "Paste recipe text", Modifier.arrive(arrival, 5)) { pasteMode = true; vm.reset() }
                    }
                    ActionRow(R.drawable.ic_edit, "Type it myself", Modifier.arrive(arrival, 6), onManual)
                }
            }
        }
    }
}

/** Link import: headline, the link, the three steps, and that the app may be left. */
@Composable
private fun WorkingOnLink(sharedText: String, stage: ImportStage, saved: Boolean, slow: Boolean) {
    val url = UrlParser.findUrl(sharedText)
    Column(
        Modifier.fillMaxWidth().padding(top = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // The egg grows one step per finished stage and is only full once the recipe is saved.
        FriedEgg(EggGrowth.forLink(stage, saved), wobbling = !saved, hop = saved, modifier = Modifier.size(88.dp))
        Text("Reading your recipe", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        if (url != null) {
            Text(
                "${UrlParser.platformLabel(UrlParser.platformOf(url))} · ${UrlParser.shortLink(url)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
    Column {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                fun status(of: ImportStage) = if (saved) ImportStage.Status.DONE else of.statusWhile(stage)
                StageRow("Got the video", status(ImportStage.READING))
                StageRow("Gemini is watching it", status(ImportStage.GEMINI))
                StageRow("Writing down ingredients and steps", status(ImportStage.SAVING))
            }
        }
        SlowLine(slow && !saved)
        NoticeCard("You can leave the app. You get a notification when the recipe is ready.", icon = R.drawable.ic_bell)
    }
    Text(
        "This can take up to a minute.",
        Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

/**
 * The gap under the steps, with one more line in it when the first step takes long. The line fades in
 * while the rest moves down for it, and fades out while the gap closes: the same calm way as the error
 * card. The live region is on the gap, which is always there, so TalkBack reads the line once when it
 * appears; while it leaves, the text has no semantics anymore, so it isn't read again.
 */
@Composable
private fun SlowLine(shown: Boolean) {
    Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        Spacer(Modifier.height(16.dp))
        AnimatedVisibility(
            visible = shown,
            enter = expandVertically(Motion.tween(Motion.Medium, Motion.Standard), expandFrom = Alignment.Top) +
                fadeIn(Motion.tween(Motion.Medium)),
            exit = fadeOut(Motion.tween(Motion.Short)) +
                shrinkVertically(Motion.tween(Motion.Medium, Motion.Standard), shrinkTowards = Alignment.Top),
            label = "slow",
        ) {
            Text(
                "This is taking longer than usual. Slow internet can be the reason.",
                Modifier.fillMaxWidth().padding(bottom = 16.dp)
                    .then(if (shown) Modifier else Modifier.clearAndSetSemantics {}),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/**
 * One step: filled circle with a check when done (it pops in), a small spinner and bold text while
 * running (a still ring with "Remove animations" on), an empty circle while waiting.
 */
@Composable
private fun StageRow(label: String, status: ImportStage.Status) {
    val reduce = LocalReduceMotion.current
    val markScale = remember { mutableFloatStateOf(1f) }
    val lastStatus = remember { arrayOf(status) }
    remember(status) {
        if (status == ImportStage.Status.DONE && lastStatus[0] != ImportStage.Status.DONE && Motion.extras(reduce)) markScale.floatValue = 0.4f
        lastStatus[0] = status
    }
    LaunchedEffect(status) {
        if (markScale.floatValue < 1f) animate(markScale.floatValue, 1f, animationSpec = Motion.pop()) { v, _ -> markScale.floatValue = v }
    }
    Row(
        Modifier.fillMaxWidth()
            .heightIn(min = 52.dp)
            .semantics(mergeDescendants = true) {
                stateDescription = when (status) {
                    ImportStage.Status.DONE -> "Done"
                    ImportStage.Status.CURRENT -> "In progress"
                    ImportStage.Status.WAITING -> "Not started"
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            when (status) {
                ImportStage.Status.DONE -> Box(
                    Modifier.size(24.dp)
                        .graphicsLayer {
                            scaleX = markScale.floatValue
                            scaleY = markScale.floatValue
                        }
                        .background(MaterialTheme.colorScheme.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { CookIcon(R.drawable.ic_check, null, tint = MaterialTheme.colorScheme.onPrimary, size = 16.dp) }
                ImportStage.Status.CURRENT -> if (Motion.loops(reduce)) {
                    CircularProgressIndicator(
                        Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp,
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                        strokeCap = StrokeCap.Round,
                    )
                } else {
                    CircularProgressIndicator(
                        progress = { 0.3f },
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.primary,
                        strokeWidth = 3.dp,
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                        strokeCap = StrokeCap.Round,
                    )
                }
                ImportStage.Status.WAITING -> Box(
                    Modifier.size(24.dp).border(2.dp, MaterialTheme.colorScheme.outline, CircleShape),
                )
            }
        }
        Text(
            label,
            Modifier.weight(1f).padding(vertical = 12.dp),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (status == ImportStage.Status.CURRENT) FontWeight.Bold else FontWeight.Normal,
            color = if (status == ImportStage.Status.WAITING) MaterialTheme.colorScheme.onSurfaceVariant
            else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Pasted text: no steps, so the egg wobbles without growing; it fills out and hops once saved. */
@Composable
private fun WorkingOnText(saved: Boolean) {
    Column(
        Modifier.fillMaxWidth().padding(top = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        FriedEgg(EggGrowth.forText(saved), wobbling = !saved, hop = saved, modifier = Modifier.size(72.dp))
        Text("Reading the recipe…", style = MaterialTheme.typography.bodyLarge)
    }
}

private enum class SecondAction { SETTINGS, PASTE }

/** Same rules as before: Settings for key and model errors, nothing for no connection, else Paste text. */
private fun secondAction(code: String): SecondAction? = when (code) {
    "no_api_key", "key_unreadable", "bad_api_key", "bad_model" -> SecondAction.SETTINGS
    "network" -> null // pasting text needs the internet too; Retry is the way out
    // location_unsupported: Settings can't help; pasted text also goes to Gemini, but may be worth a try.
    else -> SecondAction.PASTE
}

@Composable
private fun ErrorCard(
    failure: AddState.Failed,
    second: SecondAction?,
    onRetry: () -> Unit,
    onPaste: () -> Unit,
    onSettings: () -> Unit,
) {
    val container = MaterialTheme.colorScheme.errorContainer
    val content = MaterialTheme.colorScheme.onErrorContainer
    Surface(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        shape = MaterialTheme.shapes.medium,
        color = container,
        contentColor = content,
    ) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CookIcon(R.drawable.ic_error, null)
                Text(failure.message, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val retryPress = rememberPress()
                Button(
                    onClick = onRetry,
                    modifier = Modifier.squish(retryPress).heightIn(min = 44.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = content, contentColor = container),
                    interactionSource = retryPress,
                ) { Text("Retry", style = MaterialTheme.typography.labelLarge) }
                if (second != null) {
                    val secondPress = rememberPress()
                    OutlinedButton(
                        onClick = if (second == SecondAction.SETTINGS) onSettings else onPaste,
                        modifier = Modifier.squish(secondPress)
                            .heightIn(min = 44.dp),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, content),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = content),
                        interactionSource = secondPress,
                    ) {
                        Text(if (second == SecondAction.SETTINGS) "Settings" else "Paste text", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (failure.detail != null) ErrorDetails(failure.detail) else Spacer(Modifier.size(10.dp))
        }
    }
}

/** Collapsed "Details" under an error: Google's exact message, in small monospace text, with Copy. */
@Composable
private fun ErrorDetails(detail: String) {
    val context = LocalContext.current
    var expanded by rememberSaveable(detail) { mutableStateOf(false) }
    Column(horizontalAlignment = Alignment.Start) {
        TextButton(
            onClick = { expanded = !expanded },
            contentPadding = PaddingValues(horizontal = 0.dp),
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
        ) {
            Text(if (expanded) "Hide details" else "Details", style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(4.dp))
            CookIcon(if (expanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down, null, size = 18.dp)
        }
        if (expanded) {
            SelectionContainer {
                Text(detail, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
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
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onErrorContainer),
            ) { Text("Copy", style = MaterialTheme.typography.labelLarge) }
        }
    }
}

private fun clipboardUrl(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val text = cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
    return UrlParser.findUrl(text)?.takeIf { UrlParser.platformOf(it) != "other" }
}
