package com.sabri.recipes.ui.cards

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sabri.recipes.ui.Routes
import com.sabri.recipes.ui.components.riseIn
import com.sabri.recipes.ui.components.rememberPress
import com.sabri.recipes.ui.components.squish
import com.sabri.recipes.ui.home.AddButtonFace
import com.sabri.recipes.ui.home.BottomBarLayout
import com.sabri.recipes.ui.home.CategoryButton
import com.sabri.recipes.ui.home.homeGlassEdge
import com.sabri.recipes.ui.settings.SettingsSheetMotion
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * Which glass card is open over Home, and where the parts of Home are that the cards need: the
 * buttons they grow out of, the chip row and the bottom bar. Home reports those ([report]) and opens
 * the cards; [HomeCardsHost] draws them. The open card is kept across rotation and process death.
 */
@Stable
class HomeCardsState internal constructor(open: HomeCard?) {
    /** The open card, or null. */
    var open by mutableStateOf(open)
        private set

    /** The card on screen: the open one, or the one still closing. Null when there's none. */
    var shown by mutableStateOf(open)
        internal set

    /** When the card was opened (uptime ms), so its content arrives timed from the tap. 0: it was already open. */
    internal var openedAt = 0L

    fun open(card: HomeCard) {
        if (open == card) return
        openedAt = SystemClock.uptimeMillis()
        open = card
    }

    fun close() {
        open = null
    }

    /** Whether Home shows the green + (not in an empty library, where the card grows from "Add your first recipe"). */
    internal var addButtonShown by mutableStateOf(true)

    /** The parts of Home a card needs to know about. */
    enum class Part { ADD_BUTTON, ADD_FROM, BAR, TAG_BUTTON, CHIP_ROW }

    private val parts = arrayOfNulls<LayoutCoordinates>(Part.entries.size)

    /** Changes when a part moves while a card is on screen, so the card follows it. */
    private var moved by mutableIntStateOf(0)

    /** Home tells where [part] is now. */
    fun report(part: Part, coordinates: LayoutCoordinates) {
        parts[part.ordinal] = coordinates
        if (shown != null) moved++
    }

    /**
     * Where [part] is in [host]'s coordinates, or null when it isn't on screen. A layout or drawing
     * that asks runs again when the part moves.
     */
    internal fun rectOf(part: Part, host: LayoutCoordinates?): Rect? {
        follow()
        val coordinates = parts[part.ordinal] ?: return null
        if (host == null || !host.isAttached || !coordinates.isAttached) return null
        return host.localBoundingBoxOf(coordinates, clipBounds = false)
    }

    private fun follow(): Int = moved

    /**
     * The card whose button the host draws on top of everything (sharp, above the card), so Home hides
     * its own: only while Home is the screen showing ([topRoute]), and the Add card's only while the +
     * is there.
     */
    fun standIn(topRoute: String?): HomeCard? =
        shown?.takeIf { isHome(topRoute) && (it != HomeCard.ADD || addButtonShown) }

    companion object {
        val Saver = Saver<HomeCardsState, String>(
            save = { it.open?.name.orEmpty() },
            restore = { name -> HomeCardsState(HomeCard.entries.firstOrNull { it.name == name }) },
        )
    }
}

@Composable
fun rememberHomeCardsState(): HomeCardsState = rememberSaveable(saver = HomeCardsState.Saver) { HomeCardsState(null) }

/** Home's glass cards, for Home. */
val LocalHomeCards = staticCompositionLocalOf<HomeCardsState?> { null }

/** Tells [state] where this is, as [part]. */
fun Modifier.reportTo(state: HomeCardsState?, part: HomeCardsState.Part): Modifier =
    if (state == null) this else onGloballyPositioned { state.report(part, it) }

/** True when [topRoute] is Home. Unknown (null, before the first screen is there) counts as Home. */
internal fun isHome(topRoute: String?): Boolean = topRoute == null || topRoute == Routes.HOME

/** When a card was opened, so its blocks rise in one after another, timed from the tap. */
class CardArrival internal constructor(internal val openedAt: Long)

/**
 * Block [index] of a card rises in while fading in ([Motion.SheetRise], [Motion.SheetRiseDp]), the
 * first [Motion.CardRiseStart] after the tap, the next ones [Motion.CardRiseStep] apart. Nothing
 * without an [arrival]: the Add screen, a card that was already open, "Remove animations".
 */
@Composable
fun Modifier.arrive(arrival: CardArrival?, index: Int): Modifier {
    if (arrival == null) return this
    val wait = remember { CardMotion.riseWait(index, SystemClock.uptimeMillis() - arrival.openedAt) } ?: return this
    return riseIn(wait, Motion.SheetRiseDp.dp, Motion.SheetRise)
}

/** A card's title. TalkBack moves to it when the card opens ([focus]). */
@Composable
fun CardTitle(text: String, focus: FocusRequester, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.headlineSmall) {
    Text(text, modifier.semantics { heading() }.focusRequester(focus).focusable(), style = style)
}

/**
 * The Add card's ViewModels, cleared when the card closes, the way leaving the Add screen clears its
 * own: a link import goes on in the background and notifies when it's done; pasted text stops. They
 * survive rotation.
 */
internal class CardViewModels : ViewModel(), ViewModelStoreOwner {
    override val viewModelStore = ViewModelStore()

    override fun onCleared() = viewModelStore.clear()
}

/** A card's soft shadow. */
private val CardShadow = 12.dp

/**
 * Home's glass cards over the app's screens ([content]): Add recipe pops up out of the green + and
 * Categories drops down out of the tag button. Not screens: overlays like the settings sheet. See
 * docs/design/MOTION.md, "Add card" and "Categories card".
 *
 * Opening: the card grows from 12 % out of its button with the sheet's spring ([Motion.sheet]) and
 * fades in ([Motion.CardFadeIn]); its blocks rise in one after another ([arrive]). The screen behind
 * blurs and dims ([Motion.CardBehindIn]): all of it for Add, only below the chip row for Categories.
 * The button stays sharp on top of everything and changes (the + turns into an ×, the tag button
 * gets the honey highlight). Closing (the button again, a tap outside the card, back): the card
 * shrinks back into its button ([Motion.CardClose]) while it fades out, and the screen comes back.
 * With "Remove animations" the card only fades, and nothing scales, bounces or arrives one by one.
 *
 * [topRoute] is the screen on top: only Home has the cards' buttons. [card] draws a card's content
 * (with its [CardTitle] getting the focus requester).
 */
@Composable
fun HomeCardsHost(
    state: HomeCardsState,
    topRoute: String?,
    card: @Composable (card: HomeCard, arrival: CardArrival?, title: FocusRequester) -> Unit,
    content: @Composable () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val colors = MaterialTheme.colorScheme
    val viewModels: CardViewModels = viewModel { CardViewModels() }
    val onHome = isHome(topRoute)
    // The host's own coordinates; Home's parts are read in them.
    val host = remember { arrayOfNulls<LayoutCoordinates>(1) }

    val startsOpen = state.open != null
    val scale = remember { Animatable(if (startsOpen) 1f else CardMotion.StartScale) }
    val alpha = remember { Animatable(if (startsOpen) 1f else 0f) }
    // How far the screen behind has gone back: 0 = sharp, 1 = blurred and dimmed.
    val behind = remember { Animatable(if (startsOpen) 1f else 0f) }
    // The button: 0 = as on Home, 1 = the × (Add) or the honey highlight (Categories).
    val button = remember { Animatable(if (startsOpen) 1f else 0f) }

    LaunchedEffect(state.open, reduce) {
        val extras = Motion.extras(reduce)
        val target = state.open
        if (target != null) {
            if (state.shown != target) {
                // A fresh opening. The other card may still be closing: it's gone at once.
                if (state.shown != null) viewModels.viewModelStore.clear()
                scale.snapTo(if (extras) CardMotion.StartScale else 1f)
                alpha.snapTo(0f)
                button.snapTo(0f)
                state.shown = target
                // Home's search field, for example: the keyboard goes.
                focusManager.clearFocus()
                keyboard?.hide()
            }
            coroutineScope {
                launch { if (extras) scale.animateTo(1f, Motion.sheet()) else scale.snapTo(1f) }
                launch { alpha.animateTo(1f, if (extras) Motion.tween(Motion.CardFadeIn, LinearEasing) else Motion.tween(Motion.Short)) }
                // No animated blur with "Remove animations".
                launch { if (extras) behind.animateTo(1f, Motion.tween(Motion.CardBehindIn, Motion.Enter)) else behind.snapTo(1f) }
                launch { if (extras) button.animateTo(1f, buttonSpec(target)) else button.snapTo(1f) }
            }
        } else {
            val closing = state.shown ?: run {
                // Nothing on screen, e.g. after a rotation in the middle of closing: let go of the old card's import too.
                viewModels.viewModelStore.clear()
                return@LaunchedEffect
            }
            // The keyboard goes with the card.
            focusManager.clearFocus()
            keyboard?.hide()
            coroutineScope {
                launch { if (extras) scale.animateTo(CardMotion.StartScale, Motion.tween(Motion.CardClose, Motion.Exit)) }
                launch {
                    alpha.animateTo(
                        0f,
                        if (extras) Motion.tween(Motion.CardFadeOut, LinearEasing, delayMillis = Motion.CardFadeOutDelay)
                        else Motion.tween(Motion.Short),
                    )
                }
                launch { if (extras) behind.animateTo(0f, Motion.tween(Motion.CardClose, Motion.Enter)) else behind.snapTo(0f) }
                launch { if (extras) button.animateTo(0f, buttonSpec(closing)) else button.snapTo(0f) }
            }
            state.shown = null
            viewModels.viewModelStore.clear()
        }
    }

    // A card that was open on Home while another screen opened closes.
    LaunchedEffect(onHome) {
        if (!onHome) state.close()
    }

    val blurLayer = rememberGraphicsLayer()
    val scrim = colors.scrim
    Box(Modifier.fillMaxSize().onGloballyPositioned { host[0] = it }) {
        // ── The screen behind: blurred and dimmed under the card ────────────────
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    val shown = state.shown
                    val open = behind.value
                    if (shown == null || !onHome || open <= 0f) {
                        drawContent()
                        return@drawWithContent
                    }
                    val look = CardMotion.behind(shown, open)
                    // Categories: the chip row (and everything above it) stays sharp.
                    val top = if (shown == HomeCard.CATEGORIES) {
                        (state.rectOf(HomeCardsState.Part.CHIP_ROW, host[0])?.bottom ?: 0f).coerceIn(0f, size.height)
                    } else 0f
                    if (top > 0f) clipRect(bottom = top) { this@drawWithContent.drawContent() }
                    val blur = look.blurDp.dp.toPx()
                    blurLayer.renderEffect = if (blur > 0f) BlurEffect(blur, blur, TileMode.Clamp) else null
                    blurLayer.record { this@drawWithContent.drawContent() }
                    clipRect(top = top) { drawLayer(blurLayer) }
                    drawRect(scrim, topLeft = Offset(0f, top), size = Size(size.width, size.height - top), alpha = look.scrim)
                }
                // While a card is open, TalkBack only sees the card, its button and the dimmed area.
                .then(if (state.open != null && onHome) Modifier.clearAndSetSemantics {} else Modifier),
        ) { content() }

        val shown = state.shown
        if (shown != null) key(shown) {
            val open = state.open == shown
            if (open) {
                // The newest back handler, so back closes the card before anything on Home.
                BackHandler { state.close() }
                if (onHome) Outside(state, shown, host, onClose = { state.close() })
            }

            val title = remember { FocusRequester() }
            val arrival = remember { if (Motion.extras(reduce) && state.openedAt > 0L) CardArrival(state.openedAt) else null }
            // TalkBack: the card is its own pane, and focus moves to its title.
            LaunchedEffect(Unit) {
                withFrameNanos { }
                runCatching { title.requestFocus() }
            }
            val bounds = remember { arrayOfNulls<Rect>(1) }
            val statusBars = WindowInsets.statusBars
            val ime = WindowInsets.ime
            Layout(
                content = {
                    GlassCard(
                        paneTitle = if (shown == HomeCard.ADD) "Add recipe" else "Categories",
                        scale = { scale.value },
                        alpha = { alpha.value },
                        origin = {
                            val from = buttonRect(state, shown, host[0])
                            val at = bounds[0]
                            if (from == null || at == null) TransformOrigin.Center
                            else CardGeometry.origin(at, from).let { TransformOrigin(it.x, it.y) }
                        },
                    ) {
                        CompositionLocalProvider(LocalViewModelStoreOwner provides viewModels) {
                            card(shown, arrival, title)
                        }
                    }
                },
            ) { measurables, constraints ->
                val width = constraints.maxWidth.toFloat()
                val height = constraints.maxHeight.toFloat()
                val slot = when (shown) {
                    HomeCard.ADD -> state.rectOf(HomeCardsState.Part.ADD_BUTTON, host[0])?.let {
                        CardGeometry.addSlot(it, width, height, statusBars.getTop(this).toFloat(), ime.getBottom(this).toFloat(), density)
                    }
                    HomeCard.CATEGORIES -> state.rectOf(HomeCardsState.Part.CHIP_ROW, host[0])?.let { row ->
                        val barTop = state.rectOf(HomeCardsState.Part.BAR, host[0])?.top ?: height
                        CardGeometry.categoriesSlot(row.bottom, barTop, width, density)
                    }
                }
                if (slot == null) {
                    // Home isn't laid out yet (the first frame after a rotation): the card comes next frame.
                    bounds[0] = null
                    return@Layout layout(constraints.maxWidth, constraints.maxHeight) {}
                }
                val cardWidth = (slot.right - slot.left).roundToInt().coerceAtLeast(0)
                val placeable = measurables.first().measure(
                    Constraints(minWidth = cardWidth, maxWidth = cardWidth, minHeight = 0, maxHeight = slot.maxHeight.toInt()),
                )
                val at = CardGeometry.place(slot, placeable.height.toFloat())
                bounds[0] = at
                layout(constraints.maxWidth, constraints.maxHeight) {
                    placeable.place(at.left.roundToInt(), at.top.roundToInt())
                }
            }

            // ── The button, sharp on top of everything ──────────────────────────
            when (state.standIn(topRoute)) {
                HomeCard.ADD -> {
                    val press = rememberPress()
                    AddButtonFace(
                        corner = BottomBarLayout.ButtonCorner.dp,
                        turn = { CardMotion.ButtonTurn * button.value },
                        modifier = Modifier
                            .at { state.rectOf(HomeCardsState.Part.ADD_BUTTON, host[0]) }
                            .graphicsLayer {
                                val s = CardMotion.buttonScale(button.value)
                                scaleX = s
                                scaleY = s
                            }
                            .squish(press)
                            .clickable(interactionSource = press, indication = null, role = Role.Button) {
                                if (state.open == HomeCard.ADD) state.close() else state.open(HomeCard.ADD)
                            }
                            // Says what a tap does now.
                            .semantics { contentDescription = if (open) "Close" else "Add recipe" },
                    )
                }
                HomeCard.CATEGORIES -> CategoryButton(
                    onClick = { if (state.open == HomeCard.CATEGORIES) state.close() else state.open(HomeCard.CATEGORIES) },
                    contentDescription = if (open) "Close categories" else "Categories",
                    highlight = { button.value },
                    modifier = Modifier.at { state.rectOf(HomeCardsState.Part.TAG_BUTTON, host[0]) },
                )
                null -> Unit
            }
        }
    }
}

/** The + turns with the sheet's spring; the tag button's highlight comes and goes like settings' in the bar. */
private fun buttonSpec(card: HomeCard): AnimationSpec<Float> = when (card) {
    HomeCard.ADD -> Motion.sheet()
    HomeCard.CATEGORIES -> Motion.tween(Motion.BarSettingsSlide, Motion.Standard)
}

/** The button [card] grows out of, in [host]'s coordinates. */
private fun buttonRect(state: HomeCardsState, card: HomeCard, host: LayoutCoordinates?): Rect? = when (card) {
    HomeCard.ADD ->
        if (state.addButtonShown) state.rectOf(HomeCardsState.Part.ADD_BUTTON, host)
        else state.rectOf(HomeCardsState.Part.ADD_FROM, host) ?: state.rectOf(HomeCardsState.Part.ADD_BUTTON, host)
    HomeCard.CATEGORIES -> state.rectOf(HomeCardsState.Part.TAG_BUTTON, host)
}

/**
 * Everything around the card, while it's open: a tap there closes it. The dimmed part (all of the
 * screen for Add, below the chip row for Categories) is "Close" for TalkBack; the sharp part above
 * the chip row only takes taps, so nothing on Home behind it reacts.
 */
@Composable
private fun Outside(state: HomeCardsState, card: HomeCard, host: Array<LayoutCoordinates?>, onClose: () -> Unit) {
    fun Modifier.closes(): Modifier = clickable(
        interactionSource = null,
        indication = null,
        onClickLabel = "Close",
        onClick = onClose,
    )

    val dimmedTop: () -> Float? = {
        if (card == HomeCard.CATEGORIES) state.rectOf(HomeCardsState.Part.CHIP_ROW, host[0])?.bottom else 0f
    }
    Box(
        Modifier
            .band(top = dimmedTop, bottom = { Float.MAX_VALUE })
            .closes()
            .semantics { contentDescription = "Close" },
    )
    if (card == HomeCard.CATEGORIES) {
        Box(Modifier.band(top = { 0f }, bottom = dimmedTop).closes().clearAndSetSemantics {})
    }
}

/** Takes the full width, from [top] to [bottom] (px, clamped to the screen); nothing while [top] is unknown. */
private fun Modifier.band(top: () -> Float?, bottom: () -> Float?): Modifier = layout { measurable, constraints ->
    val from = top()?.coerceIn(0f, constraints.maxHeight.toFloat())
    val to = bottom()?.coerceIn(0f, constraints.maxHeight.toFloat())
    if (from == null || to == null || to <= from) return@layout layout(0, 0) {}
    val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, (to - from).roundToInt()))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, from.roundToInt()) }
}

/** Sits exactly on [rect] (px in the host); nothing while it's unknown. */
private fun Modifier.at(rect: () -> Rect?): Modifier = layout { measurable, constraints ->
    val r = rect() ?: return@layout layout(0, 0) {}
    val placeable = measurable.measure(Constraints.fixed(r.width.roundToInt().coerceAtLeast(0), r.height.roundToInt().coerceAtLeast(0)))
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(r.left.roundToInt(), r.top.roundToInt()) }
}

/**
 * The card itself: the settings sheet's glass (surface at [SettingsSheetMotion.SheetGlassAlpha], the
 * thin light edge), 28 dp corners and a soft shadow, growing from [origin].
 */
@Composable
private fun GlassCard(
    paneTitle: String,
    scale: () -> Float,
    alpha: () -> Float,
    origin: () -> TransformOrigin,
    content: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.extraLarge
    // Every text and icon without its own color gets onSurface, as on a screen.
    CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
        Box(
            Modifier
                .graphicsLayer {
                    scaleX = scale()
                    scaleY = scale()
                    this.alpha = alpha()
                    transformOrigin = origin()
                    shadowElevation = CardShadow.toPx()
                    this.shape = shape
                    clip = true
                }
                .background(colors.surface.copy(alpha = SettingsSheetMotion.SheetGlassAlpha))
                .border(1.dp, homeGlassEdge(), shape)
                // Taps on the card's own empty space don't reach the dimmed area behind it.
                .pointerInput(Unit) { detectTapGestures { } }
                .semantics { this.paneTitle = paneTitle },
        ) { content() }
    }
}
