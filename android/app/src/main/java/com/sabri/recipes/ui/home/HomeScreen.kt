package com.sabri.recipes.ui.home

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sabri.recipes.R
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.db.RecipeWithDetails
import com.sabri.recipes.domain.RecipeSummary
import com.sabri.recipes.ui.Leaving
import com.sabri.recipes.ui.SharedKeys
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.components.CookFab
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookIconButton
import com.sabri.recipes.ui.components.CookTextButton
import com.sabri.recipes.ui.components.MainButton
import com.sabri.recipes.ui.components.NoticeCard
import com.sabri.recipes.ui.components.RecipePicture
import com.sabri.recipes.ui.components.dropIn
import com.sabri.recipes.ui.components.fieldColors
import com.sabri.recipes.ui.components.popIn
import com.sabri.recipes.ui.components.rememberPress
import com.sabri.recipes.ui.components.riseIn
import com.sabri.recipes.ui.components.squish
import com.sabri.recipes.ui.sharedPicture
import com.sabri.recipes.ui.sharedScreenBounds
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlin.math.hypot

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(repo: RecipeRepository) : ViewModel() {
    val query = MutableStateFlow("")
    val selectedCategory = MutableStateFlow<Long?>(null)

    val categories = repo.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recipes = combine(query, selectedCategory) { q, c -> q to c }
        .flatMapLatest { (q, c) -> repo.observeRecipes(c, q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

private val SidePadding = 20.dp

/**
 * After a category is chosen, the cards that newly appear rise in one after another. Only cards
 * composed right after the tap take part, so cards scrolled into view later just show.
 */
private class RiseAfterFilter {
    private var changedAt = Long.MIN_VALUE
    private var next = 0

    fun start() {
        changedAt = SystemClock.uptimeMillis()
        next = 0
    }

    /** The stagger index of a card composed now, or null if it isn't part of a rise. */
    fun claim(): Int? =
        if (changedAt != Long.MIN_VALUE && SystemClock.uptimeMillis() - changedAt <= Motion.Medium) next++ else null
}

@Composable
fun HomeScreen(
    onAdd: () -> Unit,
    onOpen: (id: Long, loadedPicture: String?) -> Unit,
    onCategories: () -> Unit,
    onSettings: () -> Unit,
) {
    val app = appContainer()
    val vm: HomeViewModel = viewModel { HomeViewModel(app.repository) }
    val query by vm.query.collectAsState()
    val selected by vm.selectedCategory.collectAsState()
    val categories by vm.categories.collectAsState()
    val recipes by vm.recipes.collectAsState()
    val compact by app.settings.homeCompact.collectAsState()
    val modelNotice by app.settings.modelSwitchNotice.collectAsState()
    val reduce = LocalReduceMotion.current

    val list = recipes
    // Nothing saved at all (not just nothing matching the search or filter).
    val libraryEmpty = list != null && list.isEmpty() && query.isEmpty() && selected == null
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val grid = rememberLazyGridState()
    val rise = remember { RiseAfterFilter() }
    // The "Add recipe" button shrinks to its icon while scrolling down and comes back scrolling up.
    var scrollingUp by remember { mutableStateOf(true) }
    val scrollWatcher = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -1f) scrollingUp = false else if (available.y > 1f) scrollingUp = true
                return Offset.Zero
            }
        }
    }
    val fabExpanded = scrollingUp || !grid.canScrollBackward

    // The notice stays in the list while it folds up after OK, then the gap closes.
    var notice by remember { mutableStateOf(modelNotice) }
    var noticeFolding by remember { mutableStateOf(false) }
    LaunchedEffect(modelNotice) {
        if (modelNotice != null) {
            notice = modelNotice
            noticeFolding = false
        } else if (notice != null) {
            noticeFolding = true
            if (Motion.extras(reduce)) delay(Motion.Medium.toLong())
            notice = null
            noticeFolding = false
        }
    }

    // Cards move to their new place on a layout change; after a delete the rest settle with a pop.
    val cardPlacement: FiniteAnimationSpec<IntOffset> =
        if (Leaving.recipes.isNotEmpty()) Motion.pop() else Motion.tween(Motion.Long, Motion.Standard)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (list != null && !libraryEmpty) {
                CookFab(
                    text = "Add recipe",
                    icon = R.drawable.ic_add,
                    onClick = onAdd,
                    expanded = fabExpanded,
                    modifier = Modifier.padding(bottom = bottomInset).sharedScreenBounds(SharedKeys.ADD, isScreen = false),
                )
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (compact) 2 else 1),
            state = grid,
            modifier = Modifier.padding(padding).fillMaxSize().nestedScroll(scrollWatcher),
            contentPadding = PaddingValues(start = SidePadding, end = SidePadding, bottom = 96.dp + bottomInset),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            fullWidth("header") {
                Header(
                    compact = compact,
                    onToggleView = { app.settings.setHomeCompact(!compact) },
                    onCategories = onCategories,
                    onSettings = onSettings,
                )
            }
            notice?.let { text ->
                fullWidth("notice") {
                    val fold by animateFloatAsState(if (noticeFolding) 1f else 0f, Motion.tween(Motion.Medium, Motion.Exit), label = "fold")
                    NoticeCard(
                        text = text,
                        modifier = Modifier.padding(top = 14.dp)
                            .dropIn()
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(0.5f, 0f)
                                scaleY = 1f - fold
                                alpha = 1f - fold
                            },
                        action = {
                            CookTextButton(
                                "OK",
                                onClick = { app.settings.setModelSwitchNotice(null) },
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        },
                    )
                }
            }
            if (!libraryEmpty) {
                fullWidth("search") { SearchField(query, onChange = { vm.query.value = it }) }
                fullWidth("chips") {
                    CategoryChips(
                        categories = categories.map { it.id to "${it.emoji} ${it.name}".trim() },
                        selected = selected,
                        onSelect = {
                            rise.start()
                            vm.selectedCategory.value = it
                        },
                    )
                }
            }
            when {
                list == null -> Unit
                libraryEmpty -> fullWidth("empty") { EmptyLibrary(onAdd) }
                list.isEmpty() -> fullWidth("no-match") {
                    Text(
                        "No recipes match.",
                        Modifier.fillMaxWidth().padding(top = 64.dp).riseIn(),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> items(list, key = { it.recipe.id }) { item ->
                    val riseIndex = remember { rise.claim() }
                    RecipeCard(
                        item = item,
                        compact = compact,
                        leaving = item.recipe.id in Leaving.recipes,
                        riseDelay = riseIndex?.let { Motion.staggerDelay(it, reduce, Motion.StaggerCards) },
                        onClick = { loadedPicture -> onOpen(item.recipe.id, loadedPicture) },
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = Motion.tween(Motion.Medium),
                                placementSpec = cardPlacement,
                                fadeOutSpec = Motion.tween(Motion.Short),
                            )
                            .padding(bottom = if (compact) 8.dp else 12.dp),
                    )
                }
            }
        }
    }
}

/** A full-width row of the grid; it moves to its new place when something above it comes or goes. */
private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) {
        Box(Modifier.animateItem(fadeInSpec = null, placementSpec = Motion.tween(Motion.Long, Motion.Standard), fadeOutSpec = null)) {
            content()
        }
    }
}

@Composable
private fun Header(compact: Boolean, onToggleView: () -> Unit, onCategories: () -> Unit, onSettings: () -> Unit) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp)) {
        // The icons sit 8 dp from the edge, closer than the content's 20 dp.
        Row(Modifier.fillMaxWidth().offset(x = 12.dp), horizontalArrangement = Arrangement.End) {
            CookIconButton(onClick = onToggleView) {
                if (compact) CookIcon(R.drawable.ic_view_cards, "Switch to big cards")
                else CookIcon(R.drawable.ic_view_grid, "Switch to compact grid")
            }
            CookIconButton(onClick = onCategories, modifier = Modifier.sharedScreenBounds(SharedKeys.CATEGORIES, isScreen = false)) {
                CookIcon(R.drawable.ic_tag, "Categories")
            }
            CookIconButton(onClick = onSettings, modifier = Modifier.sharedScreenBounds(SharedKeys.SETTINGS, isScreen = false)) {
                CookIcon(R.drawable.ic_tune, "Settings")
            }
        }
        Text("My recipes", style = MaterialTheme.typography.displaySmall)
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        placeholder = { Text("Search recipes or ingredients") },
        leadingIcon = { CookIcon(R.drawable.ic_search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingIcon = if (query.isEmpty()) null else {
            { CookIconButton(onClick = { onChange("") }) { CookIcon(R.drawable.ic_close, "Clear search") } }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        colors = fieldColors(),
    )
}

/** Category filter. The selected chip is yellow, bold and has a check mark, so color isn't the only sign. */
@Composable
private fun CategoryChips(categories: List<Pair<Long, String>>, selected: Long?, onSelect: (Long?) -> Unit) {
    LazyRow(
        // Bleed to the screen edges, so chips scroll out under the side padding.
        modifier = Modifier.bleed(SidePadding).padding(top = 6.dp, bottom = 10.dp),
        contentPadding = PaddingValues(horizontal = SidePadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") { CategoryChip("All", selected == null) { onSelect(null) } }
        items(categories, key = { it.first }) { (id, label) ->
            CategoryChip(label, selected == id) { onSelect(if (selected == id) null else id) }
        }
    }
}

/**
 * One filter chip. Selecting it spreads the yellow out from its middle and pops the check mark in;
 * unselecting shrinks the yellow back into the middle. 44 dp high, 48 dp touch area.
 */
@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val reduce = LocalReduceMotion.current
    val press = rememberPress()
    val honey = MaterialTheme.colorScheme.tertiaryContainer
    val fill by animateFloatAsState(
        if (selected) 1f else 0f,
        Motion.tween(if (selected) Motion.Medium else Motion.Short, Motion.Standard),
        label = "fill",
    )
    val border by animateColorAsState(
        if (selected) honey else MaterialTheme.colorScheme.outline,
        Motion.tween(Motion.Short),
        label = "border",
    )
    val content by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface,
        Motion.tween(Motion.Short),
        label = "content",
    )
    val shape = MaterialTheme.shapes.extraSmall
    Row(
        Modifier
            .squish(press)
            .minimumInteractiveComponentSize()
            .heightIn(min = 44.dp)
            .clip(shape)
            .drawBehind {
                if (fill > 0f) drawCircle(honey, radius = fill * hypot(size.width, size.height) / 2f, center = center)
            }
            .border(1.dp, border, shape)
            .selectable(selected = selected, interactionSource = press, indication = ripple(), role = Role.Checkbox, onClick = onClick)
            .padding(start = 12.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnimatedVisibility(
            visible = selected,
            enter = expandHorizontally(Motion.tween(Motion.Short)) + scaleIn(Motion.popOrTween(reduce)),
            exit = shrinkHorizontally(Motion.tween(Motion.Short)) + fadeOut(Motion.tween(Motion.Short)),
            label = "check",
        ) {
            Row {
                CookIcon(R.drawable.ic_check, null, tint = content, size = 18.dp)
                Spacer(Modifier.width(6.dp))
            }
        }
        Text(
            label,
            Modifier.padding(start = 4.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = content,
        )
    }
}

/**
 * The whole card is one tap target with a rounded ripple. The text sits a few dp inside the card, so
 * the rounded bottom corners never cut into it (they did when the text went right to the edge).
 *
 * Motion: the picture travels into the recipe screen (or, before it has loaded, the whole card grows
 * into it). Switching between big cards and the grid, the card moves (animateItem) while its picture
 * is scaled from its old size to its new one, so it looks like it resizes on the way. A deleted
 * recipe's card shrinks toward its center and drops out.
 */
@Composable
private fun RecipeCard(
    item: RecipeWithDetails,
    compact: Boolean,
    leaving: Boolean,
    riseDelay: Int?,
    onClick: (loadedPicture: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val r = item.recipe
    val reduce = LocalReduceMotion.current
    var pictureLoaded by remember(r.thumbnailUrl) { mutableStateOf(false) }
    val pictureHeight = if (compact) 118.dp else 188.dp

    // Size change between big cards and the grid: draw the picture at its old size first, then
    // scale it to the new one. Only drawing changes, so it stays smooth with many cards.
    val pictureSize = remember { IntArray(2) }
    val resize = remember { mutableFloatStateOf(1f) }
    val resizeFrom = remember(compact) {
        val from = if (pictureSize[0] > 0 && Motion.extras(reduce)) IntSize(pictureSize[0], pictureSize[1]) else null
        if (from != null) resize.floatValue = 0f
        from
    }
    LaunchedEffect(compact) {
        if (resizeFrom != null) {
            animate(resize.floatValue, 1f, animationSpec = Motion.tween(Motion.Long, Motion.Standard)) { v, _ -> resize.floatValue = v }
        }
    }

    val gone = remember { Animatable(0f) }
    LaunchedEffect(leaving) {
        if (!leaving) {
            gone.snapTo(0f)
        } else if (!Motion.extras(reduce)) {
            gone.snapTo(1f)
        } else {
            delay(Motion.Screen.toLong()) // first let the picture travel back from the recipe screen
            gone.animateTo(1f, Motion.tween(Motion.Medium, Motion.Exit))
        }
    }

    val cardShape = MaterialTheme.shapes.medium
    Column(
        modifier.fillMaxWidth()
            .graphicsLayer {
                val g = gone.value
                scaleX = 1f - 0.4f * g
                scaleY = 1f - 0.4f * g
                alpha = 1f - g
                translationY = g * 24.dp.toPx()
            }
            .then(if (riseDelay != null) Modifier.riseIn(riseDelay) else Modifier)
            .sharedScreenBounds(SharedKeys.card(r.id), isScreen = false)
            // Clip like Modifier.clip, except while resizing: then the picture may be bigger than the card.
            .graphicsLayer {
                shape = cardShape
                clip = resize.floatValue >= 1f
            }
            .clickable(role = Role.Button) { onClick(r.thumbnailUrl?.takeIf { pictureLoaded }) },
    ) {
        RecipePicture(
            url = r.thumbnailUrl,
            title = r.title,
            modifier = Modifier.sharedPicture(SharedKeys.picture(r.id))
                .fillMaxWidth()
                .height(pictureHeight)
                .onSizeChanged {
                    pictureSize[0] = it.width
                    pictureSize[1] = it.height
                }
                .graphicsLayer {
                    val from = resizeFrom
                    val t = resize.floatValue
                    if (from != null && t < 1f && size.width > 0f && size.height > 0f) {
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = lerp(from.width / size.width, 1f, t)
                        scaleY = lerp(from.height / size.height, 1f, t)
                    } else {
                        scaleX = 1f
                        scaleY = 1f
                    }
                },
            shape = if (compact) MaterialTheme.shapes.medium else MaterialTheme.shapes.large,
            onLoaded = { pictureLoaded = true },
        )
        Column(
            Modifier
                .graphicsLayer {
                    // The text follows the bottom of the resizing picture.
                    val from = resizeFrom
                    val t = resize.floatValue
                    translationY = if (from != null && t < 1f) lerp(from.height - pictureHeight.toPx(), 0f, t) else 0f
                }
                .padding(start = 6.dp, end = 6.dp, top = if (compact) 8.dp else 10.dp, bottom = 10.dp),
        ) {
            Text(
                r.title,
                style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                RecipeSummary.cardLine(r.prepMinutes, r.cookMinutes, item.ingredients.size, r.platform, compact),
                Modifier.padding(top = if (compact) 2.dp else 4.dp),
                style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Empty library: the icon circle pops in, the text and the button rise in after it. */
@Composable
private fun EmptyLibrary(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.popIn().size(88.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            CookIcon(R.drawable.ic_book, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, size = 40.dp)
        }
        Text(
            "No recipes yet",
            Modifier.riseIn(Motion.Short),
            style = MaterialTheme.typography.headlineMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            "Share a cooking video from Instagram, TikTok or YouTube to CookinStash, or paste a link.",
            Modifier.riseIn(Motion.Short + Motion.StaggerMillis),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        MainButton(
            "Add your first recipe",
            onClick = onAdd,
            modifier = Modifier.padding(top = 10.dp)
                .riseIn(Motion.Short + 2 * Motion.StaggerMillis)
                .sharedScreenBounds(SharedKeys.ADD, isScreen = false),
        )
    }
}

private fun lerp(from: Float, to: Float, fraction: Float) = from + (to - from) * fraction

/** Lets a full-width child reach past the parent's [side] padding on both sides. */
private fun Modifier.bleed(side: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val extra = (side * 2).roundToPx()
    val width = constraints.maxWidth + extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}
