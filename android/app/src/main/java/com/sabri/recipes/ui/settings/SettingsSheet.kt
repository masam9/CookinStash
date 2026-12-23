package com.sabri.recipes.ui.settings

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sabri.recipes.R
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.components.AnimatedDialog
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookIconButton
import com.sabri.recipes.ui.components.DialogButton
import com.sabri.recipes.ui.components.DialogCard
import com.sabri.recipes.ui.components.LocalThemeReveal
import com.sabri.recipes.ui.components.findActivity
import com.sabri.recipes.ui.home.homeGlassEdge
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * Whether the settings sheet is open. Home and Add recipe open it ([LocalSettingsSheet]); the sheet
 * itself closes it. Kept across rotation.
 */
@Stable
class SettingsSheetState(open: Boolean = false) {
    var isOpen by mutableStateOf(open)
        private set

    /**
     * Settings were opened from Home's "Import a backup": the Backup card shows Checking right away and
     * the settings open already scrolled to it. Cleared once the card has it, or when the sheet closes.
     */
    var backupRequested by mutableStateOf(false)
        private set

    /** The sheet is on screen: open, or still sliding away. */
    var onScreen by mutableStateOf(open)
        internal set

    fun open() {
        isOpen = true
    }

    /** Opens settings at the Backup card (after Home's "Import a backup" picked a file). */
    fun openAtBackup() {
        backupRequested = true
        isOpen = true
    }

    fun backupRequestHandled() {
        backupRequested = false
    }

    fun close() {
        isOpen = false
        backupRequested = false
    }

    companion object {
        val Saver = Saver<SettingsSheetState, Boolean>(save = { it.isOpen }, restore = { SettingsSheetState(it) })
    }
}

@Composable
fun rememberSettingsSheetState(): SettingsSheetState = rememberSaveable(saver = SettingsSheetState.Saver) { SettingsSheetState() }

/** The app's settings sheet, for the screens that open it. */
val LocalSettingsSheet = staticCompositionLocalOf<SettingsSheetState?> { null }

/**
 * The settings' [scroll], and where its visible part is ([coordinates], set when it's placed): the
 * Backup card scrolls the settings once per flow, only as far as its tallest card needs.
 */
@Stable
internal class SheetViewport(val scroll: ScrollState) {
    var coordinates: LayoutCoordinates? = null

    /** The visible part's height (px). */
    var height by mutableIntStateOf(0)

    /**
     * While 0 or more, the settings are never shorter than needed to stay scrolled this far (or as far
     * as they are, if that's further): a shorter step of the Backup card doesn't pull the page down.
     * -1 lets go (the card closed).
     */
    var hold by mutableIntStateOf(-1)

    fun placed(coordinates: LayoutCoordinates) {
        this.coordinates = coordinates
        height = coordinates.size.height
    }
}

/** The scrolled content, at least as tall as [SheetViewport.hold] needs. */
internal fun Modifier.holdScroll(viewport: SheetViewport): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val hold = viewport.hold
    val least = if (hold < 0) 0 else maxOf(hold, viewport.scroll.value) + viewport.height
    layout(placeable.width, maxOf(placeable.height, least)) { placeable.place(0, 0) }
}

/** The sheet's top edge sits this far below the status bar. */
private val SheetTopGap = 8.dp
private val SheetCorner = 28.dp

/**
 * Settings as a frosted glass sheet over the current screen ([content], the app's screens), not a
 * screen change. See docs/design/MOTION.md, "Settings sheet".
 *
 * Opening: the sheet comes up from below the screen with a spring that bounces a little ([Motion.sheet]),
 * while the screen behind shrinks to 92 %, rounds its corners, blurs and dims ([Motion.SheetBehindIn]).
 * Closing (Back in the sheet, the system back, a tap above the sheet, or swiping it down): the sheet
 * slides off and the screen behind comes back ([Motion.SheetClose]). While swiping, the screen behind
 * follows the sheet. With a typed key or model that isn't saved, closing asks first ([SettingsDraft]).
 * Numbers that don't need Android are in [SettingsSheetMotion].
 */
@Composable
fun SettingsSheetHost(state: SettingsSheetState, content: @Composable () -> Unit) {
    val reduce = LocalReduceMotion.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val colors = MaterialTheme.colorScheme
    val settings = appContainer().settings
    val draft: SettingsDraft = viewModel { SettingsDraft() }

    // It lives here, not in the sheet: the window has to stay secure a moment longer than the key shows.
    val view = LocalView.current
    val keyVisibility = remember(view) {
        KeyVisibility { secure ->
            val flag = WindowManager.LayoutParams.FLAG_SECURE
            view.context.findActivity()?.window?.setFlags(if (secure) flag else 0, flag)
        }
    }
    val reveal = LocalThemeReveal.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(keyVisibility, keyVisibility.wanted) {
        keyVisibility.follow(
            frame = { withFrameNanos { } },
            settled = {
                snapshotFlow { reveal?.snapshot }.first { it == null }
                lifecycle.currentStateFlow.first { it.isAtLeast(Lifecycle.State.RESUMED) }
            },
        )
    }
    // The app goes to the background: when I come back, I have to tap Show again.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { keyVisibility.hide() }

    fun startDraft() = draft.start { settings.geminiKey to settings.geminiModel }

    /** Every way to close the sheet by hand, except Save. Asks first when a typed key or model would be lost. */
    fun requestClose() {
        if (draft.mayClose()) state.close()
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(colors.background)) {
        // The sheet's offset from its open place (px): 0 = open, [closed] = below the screen.
        val closed = constraints.maxHeight.toFloat()
        var offset by remember { mutableFloatStateOf(if (state.isOpen) 0f else closed) }
        // How far the screen behind has gone back (0 = normal, 1 = small, round, blurred and dim).
        var behind by remember { mutableFloatStateOf(if (state.isOpen) 1f else 0f) }
        // The sheet is drawn while it's open or still sliding away.
        var shown by remember {
            if (state.isOpen) startDraft() // the app was killed with the sheet open
            mutableStateOf(state.isOpen)
        }
        LaunchedEffect(shown) { state.onScreen = shown }
        val running = remember { arrayOfNulls<Job>(1) }
        val maxOver = with(density) { SettingsSheetMotion.OverDragMaxDp.dp.toPx() }

        /** Up into place: with the bouncy spring, or quickly with "Remove animations". */
        fun settleOpen(velocity: Float = 0f) {
            running[0]?.cancel()
            running[0] = scope.launch {
                val sheetSpec: AnimationSpec<Float> = if (Motion.extras(reduce)) Motion.sheet() else Motion.tween(Motion.Short)
                val sheet = launch { animate(offset, 0f, velocity, sheetSpec) { value, _ -> offset = value } }
                val back = launch {
                    if (!Motion.extras(reduce)) {
                        behind = 1f // no animated blur
                    } else {
                        animate(behind, 1f, 0f, Motion.tween(Motion.SheetBehindIn, Motion.Enter)) { value, _ -> behind = value }
                    }
                }
                joinAll(sheet, back)
            }
        }

        /** Down off the screen, and the screen behind comes back; then the sheet is gone. */
        fun settleClosed() {
            running[0]?.cancel()
            running[0] = scope.launch {
                val sheetSpec: AnimationSpec<Float> =
                    if (Motion.extras(reduce)) Motion.tween(Motion.SheetClose, Motion.Exit) else Motion.tween(Motion.Short)
                val sheet = launch { animate(offset, closed, 0f, sheetSpec) { value, _ -> offset = value } }
                val back = launch {
                    if (!Motion.extras(reduce)) {
                        behind = 0f
                    } else {
                        animate(behind, 0f, 0f, Motion.tween(Motion.SheetClose, Motion.Exit)) { value, _ -> behind = value }
                    }
                }
                joinAll(sheet, back)
                shown = false
                draft.forget()
                keyVisibility.hide()
            }
        }

        /**
         * The finger moved the sheet by [delta]: it follows 1:1, and the screen behind with it. Not
         * while it's closing: the close always finishes (issue #76).
         */
        fun dragBy(delta: Float) {
            if (!state.isOpen) return
            running[0]?.cancel()
            offset = SettingsSheetMotion.dragTo(offset, delta, maxOver)
            behind = SettingsSheetMotion.openFraction(offset, closed)
        }

        /** Let go at [velocity] (px/s, down is positive): close, spring back up, or finish a close that's running. */
        fun release(velocity: Float) {
            when (SettingsSheetMotion.releaseAction(state.isOpen, offset / density.density, velocity / density.density)) {
                // With a question to answer, the sheet springs back up behind it.
                SettingsSheetMotion.Release.CLOSE -> if (draft.mayClose()) state.close() else settleOpen()
                SettingsSheetMotion.Release.SPRING_BACK -> settleOpen(velocity)
                SettingsSheetMotion.Release.FINISH_CLOSING -> settleClosed()
            }
        }

        LaunchedEffect(state.isOpen) {
            if (state.isOpen) {
                startDraft() // before the sheet shows, so its fields are never empty for a moment
                if (!shown) {
                    offset = closed
                    behind = 0f
                    shown = true
                }
                settleOpen()
            } else {
                draft.end()
                if (shown) {
                    // The keyboard goes with the sheet.
                    focusManager.clearFocus()
                    keyboard?.hide()
                    settleClosed()
                } else {
                    draft.forget() // rotated while it was closing
                }
            }
        }

        // ── The screen behind ────────────────────────────────────────────
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val look = SettingsSheetMotion.behind(behind)
                    scaleX = look.scale
                    scaleY = look.scale
                    transformOrigin = TransformOrigin(0.5f, 0.3f)
                    val corner = look.cornerDp.dp.toPx()
                    clip = corner > 0f
                    shape = RoundedCornerShape(corner)
                    val blur = look.blurDp.dp.toPx()
                    renderEffect = if (blur > 0f) BlurEffect(blur, blur, TileMode.Decal) else null
                }
                // While the sheet is there, TalkBack only sees the sheet.
                .then(if (shown) Modifier.clearAndSetSemantics {} else Modifier),
        ) { content() }

        if (shown) {
            // The newest back handler, so back closes the sheet before anything on the screen behind.
            if (state.isOpen) BackHandler { requestClose() }

            // ── The dimmed area: a tap closes the sheet ──────────────────
            val scrim = colors.scrim
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind { drawRect(scrim, alpha = SettingsSheetMotion.behind(behind).scrim) }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "Close settings",
                        onClick = { requestClose() },
                    )
                    .semantics { contentDescription = "Close settings" },
            )

            Sheet(
                isOpen = state.isOpen,
                draft = draft,
                keyVisibility = keyVisibility,
                offset = { offset },
                onClose = { requestClose() },
                onSaved = { state.close() },
                onDrag = ::dragBy,
                onRelease = ::release,
            )

            // The same question as in Edit. Back or a tap outside the dialog means "Keep editing".
            AnimatedDialog(value = if (draft.asking) Unit else null, onDismissRequest = draft::keepEditing) {
                DialogCard(
                    title = "Discard changes?",
                    text = { Text("Your changes to the Gemini key or model won't be saved.") },
                    confirmButton = {
                        // It can still be tapped while the dialog fades out; after "Keep editing" that does nothing.
                        DialogButton("Discard", onClick = { if (draft.asking) state.close() })
                    },
                    dismissButton = { DialogButton("Keep editing", onClick = draft::keepEditing) },
                )
            }
        }
    }
}

/**
 * The glass sheet: a drag handle, the header, and the settings, which scroll. While it's closing
 * ([isOpen] false), the finger doesn't move it: the header doesn't drag, and the settings just scroll.
 */
@Composable
private fun Sheet(
    isOpen: Boolean,
    draft: SettingsDraft,
    keyVisibility: KeyVisibility,
    offset: () -> Float,
    onClose: () -> Unit,
    onSaved: () -> Unit,
    onDrag: (Float) -> Unit,
    onRelease: (Float) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val reduce = LocalReduceMotion.current
    val snackbar = remember { SnackbarHostState() }
    val edge = homeGlassEdge()
    val shape = RoundedCornerShape(topStart = SheetCorner, topEnd = SheetCorner)
    val title = remember { FocusRequester() }
    val dragState = rememberDraggableState(onDrag)
    // Read by the scroll connection below, which is kept across recompositions.
    val open by rememberUpdatedState(isOpen)
    // The content scrolls first. Only at its top does pulling further down move the sheet, and pushing
    // up while the sheet is pulled down moves the sheet back first. Only real finger scrolling counts:
    // a fling or the field scrolling into view above the keyboard never moves the sheet.
    val scrolling = remember(onDrag, onRelease) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!open || source != NestedScrollSource.UserInput || available.y >= 0f) return Offset.Zero
                val pulled = offset()
                if (pulled <= 0f) return Offset.Zero
                val used = maxOf(available.y, -pulled)
                onDrag(used)
                return Offset(0f, used)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (!open || source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
                onDrag(available.y)
                return Offset(0f, available.y)
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!open || offset() <= 0f) return Velocity.Zero
                onRelease(available.y)
                return available
            }
        }
    }

    // TalkBack: the sheet is its own pane, and focus moves to its header.
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { title.requestFocus() }
    }

    // Every text and icon without its own color gets onSurface, as the old screen's Scaffold gave it.
    CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars.only(WindowInsetsSides.Top))
                .padding(top = SheetTopGap)
                .offset { IntOffset(0, offset().roundToInt()) }
                .semantics { paneTitle = "Settings" }
                // Taps on the sheet's own empty space don't reach the dimmed area behind it.
                .pointerInput(Unit) { detectTapGestures { } }
                .clip(shape)
                .background(colors.surface.copy(alpha = SettingsSheetMotion.SheetGlassAlpha))
                .drawWithContent {
                    drawContent()
                    // A thin light edge along the rounded top only.
                    val outline = shape.createOutline(size, layoutDirection, this)
                    clipRect(bottom = SheetCorner.toPx()) { drawOutline(outline, edge, style = Stroke(1.dp.toPx())) }
                },
        ) {
            // The handle and the header always move the sheet, except while it's closing.
            Column(
                Modifier.fillMaxWidth().draggable(
                    dragState,
                    Orientation.Vertical,
                    enabled = isOpen,
                    onDragStopped = { velocity -> onRelease(velocity) },
                ),
            ) {
                Box(Modifier.fillMaxWidth().height(24.dp).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
                    Box(
                        Modifier.size(width = 36.dp, height = 4.dp)
                            .background(colors.onSurfaceVariant.copy(alpha = 0.4f), RoundedCornerShape(2.dp)),
                    )
                }
                Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    CookIconButton(onClick = onClose) { CookIcon(R.drawable.ic_back, "Back") }
                    Text(
                        "Settings",
                        Modifier.padding(start = 4.dp).semantics { heading() }.focusRequester(title).focusable(),
                        style = MaterialTheme.typography.headlineSmall,
                    )
                }
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    // Above the navigation bar, and above the keyboard while it's open.
                    .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom)),
            ) {
                val scroll = rememberScrollState()
                val viewport = remember(scroll) { SheetViewport(scroll) }
                SettingsContent(
                    draft = draft,
                    keyVisibility = keyVisibility,
                    onDone = onSaved,
                    snackbar = snackbar,
                    arriving = Motion.extras(reduce),
                    viewport = viewport,
                    modifier = Modifier
                        .fillMaxSize()
                        // The visible part, for the Backup card's scroll.
                        .onPlaced(viewport::placed)
                        .nestedScroll(scrolling)
                        .verticalScroll(scroll)
                        .holdScroll(viewport)
                        .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
                )
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}
