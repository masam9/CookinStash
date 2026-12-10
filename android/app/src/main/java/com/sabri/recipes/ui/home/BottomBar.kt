package com.sabri.recipes.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.sabri.recipes.R
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookIconButton
import com.sabri.recipes.ui.components.rememberPress
import com.sabri.recipes.ui.components.squish
import com.sabri.recipes.ui.home.BottomBarLayout.Mode
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import kotlin.math.roundToInt

/**
 * Home's floating glass bar and the green add button next to it (issue #55). Search, the view switch
 * and settings live in the bar; categories stay at the top of Home. Every size, place and opacity
 * comes from [BottomBarLayout] and moves with one spring per change (docs/design/MOTION.md, "Bottom
 * bar"); with "Remove animations" on, changes are instant.
 *
 * The bar blurs what's behind it ([hazeState], set as the source on Home's list) under a translucent
 * surface tint, so the list shows through it like frosted glass, light or dark with the theme.
 */
@Composable
internal fun BottomBar(
    mode: Mode,
    empty: Boolean,
    compact: Boolean,
    query: String,
    hazeState: HazeState,
    onQuery: (String) -> Unit,
    onOpenSearch: () -> Unit,
    onCloseSearch: () -> Unit,
    onToggleView: () -> Unit,
    onSettings: () -> Unit,
    onAdd: () -> Unit,
    modifier: Modifier = Modifier,
    addHidden: Boolean = false,
    addModifier: Modifier = Modifier,
) {
    val reduce = LocalReduceMotion.current
    val colors = MaterialTheme.colorScheme

    // The highlight slides fast between search and settings, so settings can open right away.
    val previous = remember { arrayOf(mode) }
    val settingsSlide = mode == Mode.SETTINGS || previous[0] == Mode.SETTINGS
    SideEffect { previous[0] = mode }

    @Composable
    fun size(target: Float, label: String, fast: Boolean = false): State<Float> {
        val spec: AnimationSpec<Float> = when {
            reduce -> snap()
            fast -> Motion.tween(Motion.BarSettingsSlide, Motion.Standard)
            else -> Motion.bar()
        }
        return animateFloatAsState(target, spec, label = label)
    }

    @Composable
    fun fade(target: Float, label: String): State<Float> {
        val spec: AnimationSpec<Float> = if (reduce) snap() else Motion.tween(Motion.BarFade)
        return animateFloatAsState(target, spec, label = label)
    }

    BoxWithConstraints(modifier.fillMaxWidth().height(BottomBarLayout.Height.dp)) {
        val v = BottomBarLayout.of(mode, empty, maxWidth.value)
        val groupLeft by size(v.groupLeft, "groupLeft")
        val barWidth by size(v.barWidth, "barWidth")
        val searchWidth by size(v.searchWidth, "searchWidth")
        val searchAlpha by fade(v.searchAlpha, "searchAlpha")
        val labelAlpha by fade(v.labelAlpha, "labelAlpha")
        val fieldAlpha by fade(v.fieldAlpha, "fieldAlpha")
        val viewX by size(v.viewX, "viewX")
        val viewWidth by size(v.viewWidth, "viewWidth")
        val viewAlpha by fade(v.viewAlpha, "viewAlpha")
        val settingsX by size(v.settingsX, "settingsX")
        val settingsWidth by size(v.settingsWidth, "settingsWidth")
        val settingsAlpha by fade(v.settingsAlpha, "settingsAlpha")
        val highlightX by size(v.highlightX, "highlightX", fast = settingsSlide)
        val highlightWidth by size(v.highlightWidth, "highlightWidth", fast = settingsSlide)
        val highlightAlpha by fade(v.highlightAlpha, "highlightAlpha")
        val highlightField by fade(v.highlightField, "highlightField")
        val closeX by size(v.closeX, "closeX")
        val closeAlpha by fade(v.closeAlpha, "closeAlpha")
        val closeScale by size(v.closeScale, "closeScale")
        val buttonX by size(v.buttonX, "buttonX")
        val buttonSize by size(v.buttonSize, "buttonSize")
        val buttonCorner by size(v.buttonCorner, "buttonCorner")
        val buttonAlpha by fade(v.buttonAlpha, "buttonAlpha")
        val buttonScale by size(v.buttonScale, "buttonScale")

        val searching = mode == Mode.SEARCH
        val barShape = RoundedCornerShape(50)
        val glass = homeGlass()

        // ── The bar ───────────────────────────────────────────────────────────
        Box(
            Modifier
                .offset { IntOffset(groupLeft.dp.roundToPx(), 0) }
                .width(barWidth.dp)
                .height(BottomBarLayout.Height.dp)
                .shadow(HomeGlassShadow, barShape)
                .clip(barShape)
                .hazeEffect(hazeState, glass)
                .border(1.dp, homeGlassEdge(), barShape),
        ) {
            val inset = BottomBarLayout.Padding.dp
            // The highlight: honey behind search or settings, the field's color while searching.
            Box(
                Modifier
                    .offset { IntOffset(highlightX.dp.roundToPx(), inset.roundToPx()) }
                    .width(highlightWidth.dp)
                    .height(BottomBarLayout.Item.dp)
                    .graphicsLayer { alpha = highlightAlpha }
                    .background(lerp(colors.tertiaryContainer, colors.surfaceContainerLowest, highlightField), CircleShape),
            )

            // Search: the "Search" button at rest, a real text field while searching.
            Box(
                Modifier
                    .offset { IntOffset(inset.roundToPx(), inset.roundToPx()) }
                    .width(searchWidth.dp)
                    .height(BottomBarLayout.Item.dp)
                    .graphicsLayer { alpha = searchAlpha }
                    .clipToBounds(),
            ) {
                if (labelAlpha > 0f || !searching) {
                    SearchLabel(
                        alpha = { labelAlpha },
                        enabled = v.searchTappable,
                        onClick = onOpenSearch,
                    )
                }
                if (searching || fieldAlpha > 0f) {
                    SearchInput(query = query, alpha = { fieldAlpha }, active = searching, onQuery = onQuery)
                }
            }

            // The view switch: the icon shows what it switches to.
            BarSlot(x = { viewX }, width = viewWidth, alpha = { viewAlpha }, shown = v.viewTappable, onClick = onToggleView) {
                CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
                    Crossfade(compact, animationSpec = Motion.tween(Motion.Medium), label = "view") { isCompact ->
                        if (isCompact) CookIcon(R.drawable.ic_view_cards, "Switch to big cards")
                        else CookIcon(R.drawable.ic_view_grid, "Switch to compact grid")
                    }
                }
            }

            // Settings: the only part that's always there (also as the round button of an empty library).
            BarSlot(x = { settingsX }, width = settingsWidth, alpha = { settingsAlpha }, shown = v.settingsTappable, onClick = onSettings) {
                CookIcon(
                    R.drawable.ic_tune,
                    "Settings",
                    tint = if (v.settingsActive) colors.onTertiaryContainer else colors.onSurface,
                )
            }

            // Close search, where the green button shrank away.
            BarSlot(
                x = { closeX },
                width = BottomBarLayout.Item,
                alpha = { closeAlpha },
                shown = v.closeTappable,
                onClick = onCloseSearch,
                scale = { closeScale },
            ) {
                CookIcon(R.drawable.ic_close, "Close search", tint = colors.onSurface)
            }
        }

        // ── The green add button ──────────────────────────────────────────────
        // While the Add card is open ([addHidden]), the card's host draws this button over the card
        // (turned into an ×), so this one hides.
        val buttonShown = !searching && !empty
        val press = rememberPress()
        AddButtonFace(
            corner = buttonCorner.dp,
            modifier = Modifier
                .offset { IntOffset(buttonX.dp.roundToPx(), ((BottomBarLayout.Height - buttonSize) / 2).dp.roundToPx()) }
                .size(buttonSize.dp)
                .then(addModifier)
                .graphicsLayer {
                    alpha = if (addHidden) 0f else buttonAlpha
                    scaleX = buttonScale
                    scaleY = buttonScale
                }
                .then(if (buttonShown) Modifier.squish(press) else Modifier)
                .then(
                    if (buttonShown && !addHidden) {
                        Modifier
                            .clickable(interactionSource = press, indication = null, role = Role.Button, onClick = onAdd)
                            .semantics { contentDescription = "Add recipe" }
                    } else {
                        Modifier.clearAndSetSemantics {}
                    },
                ),
        )
    }
}

/**
 * The green add button's look: its color, rounded [corner]s, shadow and the + ([turn] degrees, while
 * it turns into an ×). Shared with the button drawn over the Add card (HomeCardsHost), so the two
 * look exactly the same.
 */
@Composable
internal fun AddButtonFace(corner: Dp, modifier: Modifier = Modifier, turn: (() -> Float)? = null) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(corner)
    Box(modifier.shadow(6.dp, shape).background(colors.primary, shape), contentAlignment = Alignment.Center) {
        CookIcon(
            R.drawable.ic_add,
            null,
            if (turn != null) Modifier.graphicsLayer { rotationZ = turn() } else Modifier,
            tint = colors.onPrimary,
            size = 28.dp,
        )
    }
}

/**
 * One 48 dp slot in the bar at [x] (from the bar's left edge), holding [icon]. Only a [shown] slot is a
 * button. A hidden one keeps drawing its icon, so it fades exactly the same, but has nothing that takes
 * a tap: some hidden slots sit right on a visible one (the close button is on settings at rest), and
 * even a disabled button would catch the tap there. Hidden slots aren't read out either.
 */
@Composable
private fun BarSlot(
    x: () -> Float,
    width: Float,
    alpha: () -> Float,
    shown: Boolean,
    onClick: () -> Unit,
    scale: () -> Float = { 1f },
    icon: @Composable () -> Unit,
) {
    Box(
        Modifier
            .offset { IntOffset(x().dp.roundToPx(), BottomBarLayout.Padding.dp.roundToPx()) }
            .width(width.dp)
            .height(BottomBarLayout.Item.dp)
            .graphicsLayer {
                this.alpha = alpha()
                scaleX = scale()
                scaleY = scale()
            }
            .clipToBounds()
            .then(if (shown) Modifier else Modifier.clearAndSetSemantics {}),
        contentAlignment = Alignment.Center,
    ) {
        if (shown) {
            CookIconButton(onClick = onClick) { icon() }
        } else {
            Box(Modifier.size(BottomBarLayout.Item.dp), contentAlignment = Alignment.Center) { icon() }
        }
    }
}

/** The search part at rest: the search icon and "Search" on the honey highlight. */
@Composable
private fun SearchLabel(alpha: () -> Float, enabled: Boolean, onClick: () -> Unit) {
    val press = rememberPress()
    val color = MaterialTheme.colorScheme.onTertiaryContainer
    Row(
        Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha() }
            .then(
                if (enabled) {
                    Modifier
                        .clip(CircleShape)
                        .squish(press)
                        .clickable(interactionSource = press, indication = null, role = Role.Button, onClick = onClick)
                        .semantics(mergeDescendants = true) {
                            role = Role.Button
                            contentDescription = "Search recipes"
                        }
                } else {
                    Modifier.clearAndSetSemantics {}
                },
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CookIcon(R.drawable.ic_search, null, tint = color)
        Text(
            "Search",
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
        )
    }
}

/** The search field while searching: it gets the focus and the keyboard, and filters as you type. */
@Composable
private fun SearchInput(query: String, alpha: () -> Float, active: Boolean, onQuery: (String) -> Unit) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(active) {
        if (active) {
            runCatching { focus.requestFocus() }
            keyboard?.show()
        }
    }
    Row(
        Modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha() }
            .then(if (active) Modifier else Modifier.clearAndSetSemantics {})
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CookIcon(R.drawable.ic_search, null, tint = colors.onSurfaceVariant)
        BasicTextField(
            value = query,
            onValueChange = onQuery,
            enabled = active,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            modifier = Modifier.weight(1f).focusRequester(focus),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            "Search recipes or ingredients",
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    field()
                }
            },
        )
    }
}
