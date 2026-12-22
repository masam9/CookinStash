package com.sabri.recipes.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.sabri.recipes.R
import com.sabri.recipes.data.backup.BackupCover
import com.sabri.recipes.data.backup.BackupFlow
import com.sabri.recipes.data.backup.BackupState
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookTextButton
import com.sabri.recipes.ui.components.MainButton
import com.sabri.recipes.ui.components.RecipeTin
import com.sabri.recipes.ui.components.RollingText
import com.sabri.recipes.ui.components.SecondaryButton
import com.sabri.recipes.ui.components.tinRoom
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** What the backup card's buttons do. */
internal class BackupActions(
    /** "Export recipes": opens the "save to" picker. */
    val export: () -> Unit,
    /** "Import recipes" and "Pick another file": opens the "open" picker. */
    val import: () -> Unit,
    val confirm: () -> Unit,
    val cancel: () -> Unit,
    val done: () -> Unit,
    val retryExport: () -> Unit,
)

/**
 * The "Export recipes" and "Import recipes" buttons of the Backup section, and the card they grow into.
 * Opens Android's pickers; cancelling one does nothing. The work runs in the app (Backup), so closing
 * settings doesn't stop it, and opening them again shows the card where it is. [viewport] is the
 * settings' scroll, for the card's one scroll per flow.
 */
@Composable
internal fun BackupSection(viewport: SheetViewport?) {
    val backup = appContainer().backup
    val state by backup.state.collectAsState()
    val libraryIsEmpty by remember(backup) { backup.libraryIsEmpty }.collectAsState(initial = false)
    val sheet = LocalSettingsSheet.current
    val exportPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(ZipType)) { uri ->
        if (uri != null) backup.export(uri)
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) backup.import(uri)
    }
    BackupCard(
        state = state,
        libraryIsEmpty = libraryIsEmpty,
        viewport = viewport,
        requested = sheet?.backupRequested == true,
        onRequestHandled = { sheet?.backupRequestHandled() },
        actions = remember(backup, exportPicker, importPicker) {
            BackupActions(
                // Without an app that can pick files there's nothing to open: then nothing happens.
                export = { runCatching { exportPicker.launch(backup.suggestedFileName()) } },
                // Any file: picking a photo or another zip shows "This file isn't a CookinStash backup."
                import = { runCatching { importPicker.launch(arrayOf("*/*")) } },
                confirm = backup::confirm,
                cancel = backup::cancel,
                done = backup::done,
                retryExport = backup::retryExport,
            )
        },
    )
}

/** What the "save to" picker creates. */
private const val ZipType = "application/zip"

/**
 * The two buttons, and the card that grows out of the tapped one (docs/design/MOTION.md, "Backup card
 * and the recipe tin"). The card shows [state] only; [requested]: settings were opened from Home's
 * "Import a backup", so the card is already at Checking and the settings are scrolled to it.
 */
@Composable
internal fun BackupCard(
    state: BackupState,
    libraryIsEmpty: Boolean,
    viewport: SheetViewport?,
    requested: Boolean,
    onRequestHandled: () -> Unit,
    actions: BackupActions,
    modifier: Modifier = Modifier,
) {
    val reduce = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    // From Home, the import may not have reached Checking yet when settings open.
    val effective = if (requested && state == BackupState.Idle) BackupState.Checking else state
    LaunchedEffect(requested, state) { if (requested && state != BackupState.Idle) onRequestHandled() }
    val cancel = {
        onRequestHandled()
        actions.cancel()
    }

    val startsOpen = effective != BackupState.Idle
    // Whether the card is (or is becoming) open. A running card shows at once, without growing: settings
    // were opened again while it works, or from Home's "Import a backup".
    var cardOpen by remember { mutableStateOf(startsOpen) }
    // The step the card shows: it lags behind the state only while the card is still opening, and keeps
    // the last step while it folds back.
    var shown by remember { mutableStateOf(effective.takeIf { startsOpen }) }
    var flow by remember { mutableStateOf(BackupMotion.flowOf(effective) ?: BackupFlow.EXPORT) }
    // A new number for every flow that starts here: a fresh tin, and one scroll.
    var run by remember { mutableIntStateOf(0) }
    var instantScroll by remember { mutableStateOf(false) }
    // 0 = the button, 1 = the card.
    val grow = remember { Animatable(if (startsOpen) 1f else 0f) }
    val buttonsAlpha = remember { Animatable(if (startsOpen) 0f else 1f) }
    val cardAlpha = remember { Animatable(if (startsOpen) 1f else 0f) }
    val contentAlpha = remember { Animatable(if (startsOpen) 1f else 0f) }
    val motion = remember { arrayOfNulls<Job>(1) }

    LaunchedEffect(requested) {
        if (requested) {
            instantScroll = true
            run++
        }
    }

    LaunchedEffect(effective, reduce) {
        val newFlow = BackupMotion.flowOf(effective)
        when {
            newFlow == null -> {
                if (!cardOpen) return@LaunchedEffect
                // "Done" or "Cancel": the card folds back into its button.
                cardOpen = false
                motion[0]?.cancel()
                motion[0] = scope.launch {
                    if (!Motion.extras(reduce)) {
                        grow.snapTo(0f)
                        buttonsAlpha.snapTo(1f)
                        cardAlpha.snapTo(0f)
                        contentAlpha.snapTo(0f)
                    } else {
                        listOf(
                            launch { contentAlpha.animateTo(0f, Motion.tween(Motion.Fade, LinearEasing)) },
                            launch { cardAlpha.animateTo(0f, Motion.tween(Motion.Fade, LinearEasing, Motion.Screen - Motion.Fade)) },
                            launch { buttonsAlpha.animateTo(1f, Motion.tween(Motion.Dialog, LinearEasing, Motion.Dialog)) },
                            launch { grow.animateTo(0f, Motion.tween(Motion.Screen, Motion.Standard)) },
                        ).joinAll()
                    }
                    if (!cardOpen) shown = null
                }
            }
            !cardOpen || newFlow != flow -> {
                // A new flow: the card grows out of the tapped button. Its first step shows while it grows.
                cardOpen = true
                flow = newFlow
                shown = effective
                instantScroll = false
                run++
                motion[0]?.cancel()
                motion[0] = scope.launch {
                    if (!Motion.extras(reduce)) {
                        grow.snapTo(1f)
                        buttonsAlpha.snapTo(0f)
                        cardAlpha.snapTo(1f)
                        contentAlpha.snapTo(1f)
                        return@launch
                    }
                    launch { buttonsAlpha.animateTo(0f, Motion.tween(Motion.Fade, LinearEasing)) }
                    launch { cardAlpha.animateTo(1f, Motion.tween(Motion.Fade, LinearEasing)) }
                    launch { contentAlpha.animateTo(1f, Motion.tween(Motion.Dialog, LinearEasing, Motion.Fade)) }
                    grow.animateTo(1f, Motion.tween(Motion.Resize, Motion.Standard))
                }
            }
            else -> {
                // The only wait: the card finishes opening before the next step shows, so it never flashes.
                motion[0]?.join()
                shown = effective
            }
        }
    }

    // ── One scroll per flow ──────────────────────────────────────────────────────────────────────
    val zone = remember { ZoneInfo() }
    val density = LocalDensity.current
    LaunchedEffect(run) {
        if (run == 0 || viewport == null) return@LaunchedEffect
        // The tallest card of the flow is measured in the first layout of the flow.
        withFrameNanos { }
        val coordinates = viewport.coordinates?.takeIf { it.isAttached } ?: return@LaunchedEffect
        val card = zone.coordinates?.takeIf { it.isAttached } ?: return@LaunchedEffect
        val needed = with(density) {
            BackupMotion.scrollNeeded(
                top = coordinates.localPositionOf(card, Offset.Zero).y,
                tallest = zone.tallest.toFloat(),
                viewport = coordinates.size.height.toFloat(),
                margin = ScrollMargin.toPx(),
                topMargin = ScrollTopMargin.toPx(),
            )
        }
        val scroll = viewport.scroll
        val target = scroll.value + needed.roundToInt()
        // The settings stay this far up until the card closes, whatever the steps' heights; and the
        // page can go that far now, before the card has grown.
        if (!cardOpen) return@LaunchedEffect
        viewport.hold = target
        if (needed <= 0f) return@LaunchedEffect
        // The hold is laid out in the next frame.
        withTimeoutOrNull(Motion.Fade.toLong()) { snapshotFlow { scroll.maxValue }.first { it >= target } }
        if (instantScroll || !Motion.extras(reduce)) {
            scroll.scrollTo(target)
        } else {
            // Up together with the card as it grows; never back down while it's open.
            scroll.animateScrollTo(target, Motion.tween(Motion.Resize, Motion.Standard))
        }
    }

    // While the card is open, a shorter step never pulls the page down; once it closes, the page may
    // settle (the hold is let go when the card starts folding).
    LaunchedEffect(cardOpen, viewport) {
        if (viewport == null) return@LaunchedEffect
        viewport.hold = if (cardOpen) maxOf(viewport.hold, viewport.scroll.value) else -1
    }

    // ── The card's content ───────────────────────────────────────────────────────────────────────
    val buttonsShown by remember { derivedStateOf { !cardOpen || grow.value < 1f || buttonsAlpha.value > 0f } }
    val covers = remember(run) { CoverMemory() }
    val showing = shown
    val cornerPx = with(density) { CardCorner.toPx() }
    val colors = MaterialTheme.colorScheme

    Layout(
        contents = listOf(
            {
                if (buttonsShown) {
                    // Under the card while it's open: TalkBack doesn't see them then, and a tap does nothing.
                    val hidden = if (cardOpen) Modifier.clearAndSetSemantics { } else Modifier
                    SecondaryButton(
                        BackupTexts.Export,
                        onClick = { if (!cardOpen) actions.export() },
                        enabled = !libraryIsEmpty,
                        icon = R.drawable.ic_export,
                        modifier = Modifier.layoutId(ExportId).then(hidden),
                    )
                    if (libraryIsEmpty) {
                        Text(
                            BackupTexts.NothingToBackUp,
                            Modifier.layoutId(HelperId).then(hidden),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                    SecondaryButton(
                        BackupTexts.Import,
                        onClick = { if (!cardOpen) actions.import() },
                        icon = R.drawable.ic_import,
                        modifier = Modifier.layoutId(ImportId).then(hidden),
                    )
                }
            },
            {
                if (showing != null) {
                    Box(Modifier.layoutId(BackId).background(colors.background))
                    val folding = if (!cardOpen) Modifier.clearAndSetSemantics { } else Modifier
                    Column(Modifier.layoutId(ContentId).then(folding), horizontalAlignment = Alignment.CenterHorizontally) {
                        key(run) {
                            val cards = covers.update(showing)
                            RecipeTin(BackupMotion.scene(showing, cards.size), cards, Modifier.padding(top = TinTop))
                        }
                        BackupPanels(showing, actions.copy(cancel = cancel))
                    }
                    // The border goes from the button's to the card's as it grows.
                    Box(
                        Modifier.layoutId(EdgeId).border(
                            1.dp,
                            lerp(colors.outline, colors.outlineVariant, grow.value.coerceIn(0f, 1f)),
                            RoundedCornerShape(CardCorner),
                        ),
                    )
                }
            },
            {
                // Every step of the flow, measured but never shown: the settings scroll once, for the tallest.
                if (cardOpen) {
                    BackupMotion.probes(flow).forEach { probe ->
                        Column(Modifier.clearAndSetSemantics { }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(Modifier.padding(top = TinTop).tinRoom()) { Spacer(Modifier.fillMaxWidth().height(1.dp)) }
                            BackupPanels(probe, actions)
                        }
                    }
                }
            },
        ),
        modifier = modifier.onPlaced { zone.coordinates = it },
    ) { (buttons, card, probes), constraints ->
        val width = constraints.maxWidth
        val full = Constraints.fixedWidth(width)
        val export = buttons.firstOrNull { it.layoutId == ExportId }?.measure(full)
        val helper = buttons.firstOrNull { it.layoutId == HelperId }?.measure(Constraints(maxWidth = width))
        val import = buttons.firstOrNull { it.layoutId == ImportId }?.measure(full)
        val helperTop = (export?.height ?: 0) + HelperGap.roundToPx()
        val importTop = (if (helper != null) helperTop + helper.height else export?.height ?: 0) + ButtonGap.roundToPx()
        val buttonsHeight = importTop + (import?.height ?: 0)

        val content = card.firstOrNull { it.layoutId == ContentId }?.measure(full)
        zone.tallest = probes.maxOfOrNull { it.measure(full).height } ?: 0
        val g = grow.value
        val fromImport = flow == BackupFlow.IMPORT
        val fromTop = if (fromImport) importTop else 0
        val fromHeight = (if (fromImport) import?.height else export?.height) ?: MinButton.roundToPx()
        val cardHeight = content?.height ?: 0
        val frameTop = lerpPx(fromTop, 0, g)
        val frameHeight = lerpPx(fromHeight, cardHeight, g).coerceAtLeast(0)
        val height = if (content == null) buttonsHeight else lerpPx(buttonsHeight, cardHeight, g).coerceAtLeast(0)
        val back = card.firstOrNull { it.layoutId == BackId }?.measure(Constraints.fixed(width, frameHeight))
        val edge = card.firstOrNull { it.layoutId == EdgeId }?.measure(Constraints.fixed(width, frameHeight))
        val frame = FrameShape(frameHeight.toFloat(), cornerPx)

        layout(width, height) {
            export?.placeWithLayer(0, 0) { alpha = buttonsAlpha.value }
            helper?.placeWithLayer(0, helperTop) { alpha = buttonsAlpha.value }
            import?.placeWithLayer(0, importTop) { alpha = buttonsAlpha.value }
            back?.placeWithLayer(0, frameTop) {
                alpha = cardAlpha.value
                clip = true
                shape = frame
            }
            content?.placeWithLayer(0, frameTop) {
                alpha = cardAlpha.value * contentAlpha.value
                clip = true
                shape = frame
            }
            edge?.placeWithLayer(0, frameTop) { alpha = cardAlpha.value }
        }
    }
}

private const val ExportId = "export"
private const val HelperId = "helper"
private const val ImportId = "import"
private const val BackId = "back"
private const val ContentId = "content"
private const val EdgeId = "edge"

private val ButtonGap = 12.dp
private val HelperGap = 6.dp
private val MinButton = 48.dp
private val CardCorner = 24.dp
private val TinTop = 4.dp
private val PanelSide = 18.dp
private val PanelBottom = 12.dp

/** Below the tallest card, when the settings scroll for it… */
private val ScrollMargin = 24.dp

/** …but never so far that its top goes above this. */
private val ScrollTopMargin = 16.dp

private fun lerpPx(from: Int, to: Int, t: Float): Int = (from + (to - from) * t).roundToInt()

private fun BackupActions.copy(cancel: () -> Unit) = BackupActions(export, import, confirm, cancel, done, retryExport)

/** Where the zone is, and how tall the tallest card of the flow is (px). Read by the one scroll. */
private class ZoneInfo {
    var coordinates: LayoutCoordinates? = null
    var tallest = 0
}

/** The recipes of the flow's little cards: the newest the state named (Saved names none, so it keeps Packing's). */
private class CoverMemory {
    private var covers: List<BackupCover> = emptyList()

    fun update(state: BackupState): List<BackupCover> {
        val now = when (state) {
            is BackupState.Packing -> state.covers
            is BackupState.Asking -> state.covers
            is BackupState.Adding -> state.covers
            is BackupState.Added -> state.covers
            else -> null
        }
        if (!now.isNullOrEmpty()) covers = now
        return covers
    }
}

/**
 * The card's outline at [height] px with [corner] px corners, whatever the size of what's clipped:
 * the card's content is laid out at its full height and only shows as far as the card has grown.
 */
private class FrameShape(private val height: Float, private val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(0f, 0f, size.width, height, CornerRadius(corner)))
}

// ── The texts of each step ───────────────────────────────────────────────────────────────────────

/**
 * The texts and buttons under the tin. A new step fades through: the old texts are gone after
 * [Motion.Fade], then the new ones rise [Motion.BackupTextRiseDp] while they fade in; the card's height
 * follows ([Motion.Resize]). A new count is the same step: only the counter rolls.
 */
@Composable
private fun BackupPanels(state: BackupState, actions: BackupActions) {
    val reduce = LocalReduceMotion.current
    val rise = with(LocalDensity.current) { Motion.BackupTextRiseDp.dp.roundToPx() }
    AnimatedContent(
        targetState = state,
        modifier = Modifier.fillMaxWidth(),
        contentKey = BackupMotion::panelOf,
        contentAlignment = Alignment.TopCenter,
        transitionSpec = {
            if (!Motion.extras(reduce)) {
                EnterTransition.None togetherWith ExitTransition.None using SizeTransform(clip = false) { _, _ -> snap() }
            } else {
                (
                    fadeIn(Motion.tween(Motion.Dialog, LinearEasing, Motion.Fade)) +
                        slideInVertically(Motion.tween(Motion.SheetRise, Motion.Enter, Motion.Fade)) { rise }
                    ) togetherWith fadeOut(Motion.tween(Motion.Fade, LinearEasing)) using
                    SizeTransform(clip = false) { _, _ -> Motion.tween(Motion.Resize, Motion.Standard) }
            }
        },
        label = "backupStep",
    ) { step ->
        Column(
            Modifier.fillMaxWidth().padding(start = PanelSide, end = PanelSide, bottom = PanelBottom),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (step) {
                BackupState.Idle -> Unit
                is BackupState.Packing -> Progress(BackupTexts.Packing, step.done, step.total, actions.cancel)
                is BackupState.Saved -> Saved(step, actions)
                BackupState.Checking -> Checking(actions)
                is BackupState.Asking -> Asking(step, actions)
                is BackupState.Adding -> Progress(BackupTexts.Adding, step.done, step.total, cancel = null)
                is BackupState.Added -> Added(step, actions)
                BackupState.NothingNew -> NothingNew(actions)
                is BackupState.Failed -> Failed(step, actions)
            }
        }
    }
}

/** The title of a step. TalkBack reads it when the step changes (a polite live region), never the counter. */
@Composable
private fun StepTitle(text: String, style: TextStyle, modifier: Modifier = Modifier, bold: Boolean = false, center: Boolean = true) {
    Text(
        text,
        modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = style,
        fontWeight = if (bold) FontWeight.Bold else null,
        textAlign = if (center) TextAlign.Center else null,
    )
}

@Composable
private fun Note(text: String, modifier: Modifier = Modifier, center: Boolean = true) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = if (center) TextAlign.Center else null,
    )
}

@Composable
private fun CancelButton(onClick: () -> Unit, top: Dp) {
    CookTextButton(BackupTexts.Cancel, onClick, Modifier.padding(top = top).fillMaxWidth().heightIn(min = MinButton))
}

/** Packing or adding: the title, the rolling counter, a thin bar, and Cancel when there's still something to cancel. */
@Composable
private fun Progress(title: String, done: Int, total: Int, cancel: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepTitle(title, MaterialTheme.typography.bodyLarge, Modifier.weight(1f), bold = true, center = false)
        // An export shows its card before it knows how many recipes there are: no "0 of 0" then.
        if (total > 0) Counter(done, total)
    }
    // Empty until the total is known, so the bar never flashes full and runs back.
    val fraction = if (total <= 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
    val shownFraction by animateFloatAsState(fraction, Motion.tween(Motion.Medium, Motion.Standard), label = "backupBar")
    val track = MaterialTheme.colorScheme.outlineVariant
    val bar = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(3.dp)
    Box(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .height(6.dp)
            .clip(shape)
            .background(track)
            .semantics { progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f) },
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(shownFraction).background(bar, shape))
    }
    if (cancel != null) CancelButton(cancel, top = 8.dp) else Spacer(Modifier.height(8.dp))
}

/** "28 of 42": the number rolls like the app's other counters; TalkBack reads it as one, when asked. */
@Composable
private fun Counter(done: Int, total: Int) {
    var last by remember { mutableIntStateOf(done) }
    val roll = Motion.rollDirection(last, done)
    LaunchedEffect(done) { last = done }
    val style = MaterialTheme.typography.bodyMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.padding(start = 12.dp).clearAndSetSemantics { contentDescription = BackupTexts.counter(done, total) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RollingText("$done", roll, style, color = color)
        Text(" " + BackupTexts.ofTotal(total), style = style, color = color)
    }
}

@Composable
private fun Saved(state: BackupState.Saved, actions: BackupActions) {
    StepTitle(BackupTexts.Saved, MaterialTheme.typography.headlineSmall)
    Text(
        BackupTexts.savedSummary(state.recipes, state.pictures),
        Modifier.padding(top = 2.dp),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
    )
    BackupTexts.missing(state.missing)?.let { Note(it, Modifier.padding(top = 10.dp)) }
    Note(BackupTexts.NoPassword, Modifier.padding(top = 8.dp))
    MainButton(BackupTexts.Done, actions.done, Modifier.padding(top = 16.dp, bottom = 6.dp))
}

@Composable
private fun Checking(actions: BackupActions) {
    StepTitle(BackupTexts.Checking, MaterialTheme.typography.bodyLarge, bold = true)
    Note(BackupTexts.NothingAddedYet)
    CancelButton(actions.cancel, top = 8.dp)
}

@Composable
private fun Asking(state: BackupState.Asking, actions: BackupActions) {
    val plan = state.plan
    StepTitle(BackupTexts.askTitle(plan.newRecipes), MaterialTheme.typography.headlineSmall, Modifier.padding(bottom = 10.dp))
    PlanLine(R.drawable.ic_add, BackupTexts.newRecipes(plan.newRecipes, plan.newWithPictures))
    BackupTexts.skipped(plan.skipped)?.let { PlanLine(R.drawable.ic_check, it) }
    BackupTexts.newCategories(plan.newCategories)?.let { PlanLine(R.drawable.ic_tag, it) }
    Note(BackupTexts.OwnStay, Modifier.fillMaxWidth().padding(top = 10.dp), center = false)
    MainButton(BackupTexts.addButton(plan.newRecipes), actions.confirm, Modifier.padding(top = 16.dp))
    CancelButton(actions.cancel, top = 4.dp)
}

/** One line of what an import would do: an icon (never the only hint) and the words. */
@Composable
private fun PlanLine(@DrawableRes icon: Int, text: String) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 30.dp).padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CookIcon(icon, null, tint = MaterialTheme.colorScheme.primary, size = 20.dp)
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Added(state: BackupState.Added, actions: BackupActions) {
    StepTitle(BackupTexts.added(state.added), MaterialTheme.typography.headlineSmall)
    BackupTexts.addedSkipped(state.skipped)?.let { Note(it, Modifier.padding(top = 6.dp)) }
    MainButton(BackupTexts.Done, actions.done, Modifier.padding(top = 18.dp, bottom = 6.dp))
}

@Composable
private fun NothingNew(actions: BackupActions) {
    StepTitle(BackupTexts.NothingNew, MaterialTheme.typography.bodyLarge, bold = true)
    MainButton(BackupTexts.Done, actions.done, Modifier.padding(top = 16.dp, bottom = 6.dp))
}

/** The app's error look: errorContainer, the error icon and words, so it never shows by color alone. */
@Composable
private fun Failed(state: BackupState.Failed, actions: BackupActions) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(colors.errorContainer)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CookIcon(R.drawable.ic_error, null, tint = colors.onErrorContainer)
        Column(Modifier.weight(1f)) {
            Text(
                BackupTexts.problem(state.problem),
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = colors.onErrorContainer,
            )
            Text(
                BackupTexts.afterProblem(state.flow),
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onErrorContainer,
            )
        }
    }
    MainButton(
        BackupTexts.retry(state.flow),
        if (state.flow == BackupFlow.EXPORT) actions.retryExport else actions.import,
        Modifier.padding(top = 16.dp),
    )
    CancelButton(actions.cancel, top = 4.dp)
}
