package com.sabri.recipes.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sabri.recipes.R
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.db.RecipeWithDetails
import com.sabri.recipes.domain.RecipeSummary
import com.sabri.recipes.ui.Leaving
import com.sabri.recipes.ui.LocalScreenScope
import com.sabri.recipes.ui.PictureOrigin
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.components.CookFab
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookIconButton
import com.sabri.recipes.ui.components.CookTextButton
import com.sabri.recipes.ui.components.MainButton
import com.sabri.recipes.ui.components.NoticeCard
import com.sabri.recipes.ui.components.RecipePicture
import com.sabri.recipes.ui.components.crossfadeSource
import com.sabri.recipes.ui.components.dropIn
import com.sabri.recipes.ui.components.fieldColors
import com.sabri.recipes.ui.components.popIn
import com.sabri.recipes.ui.components.rememberListCrossfade
import com.sabri.recipes.ui.components.rememberPress
import com.sabri.recipes.ui.components.riseIn
import com.sabri.recipes.ui.components.squish
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import com.sabri.recipes.ui.theme.ScrollLatch
import kotlin.math.hypot
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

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

@Composable
fun HomeScreen(
    onAdd: () -> Unit,
    onOpen: (id: Long, picture: PictureOrigin?) -> Unit,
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
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val list = recipes
    // Nothing saved at all (not just nothing matching the search or filter).
    val libraryEmpty = list != null && list.isEmpty() && query.isEmpty() && selected == null
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    val grid = rememberLazyGridState()
    val crossfade = rememberListCrossfade()
    // While the list crossfades (filter) or fades through (grid toggle), cards don't move on their own.
    var swapping by remember { mutableStateOf(false) }
    // The cards of a new layout fade in and settle from 96 % after the old one has faded out.
    val cardsIn = remember { Animatable(1f) }

    // The "Add recipe" button shrinks after scrolling down 48 dp and grows after scrolling up 48 dp
    // or at the top. Small moves back and forth change nothing.
    var fabExpanded by remember { mutableStateOf(true) }
    val latch = remember { ScrollLatch(with(density) { Motion.FabScrollDp.dp.toPx() }) }
    val scrollWatcher = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                latch.onScroll(available.y)?.let { fabExpanded = it }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(grid) {
        snapshotFlow { grid.canScrollBackward }.collect { canScrollUp ->
            if (!canScrollUp) latch.atTop()?.let { fabExpanded = it }
        }
    }

    // The notice stays in the list while it fades out after OK, then the gap closes.
    var notice by remember { mutableStateOf(modelNotice) }
    var noticeLeaving by remember { mutableStateOf(false) }
    LaunchedEffect(modelNotice) {
        if (modelNotice != null) {
            notice = modelNotice
            noticeLeaving = false
        } else if (notice != null) {
            noticeLeaving = true
            if (Motion.extras(reduce)) delay(Motion.Short.toLong())
            notice = null
            noticeLeaving = false
        }
    }

    /** The bottom of the chips row in the grid (px), so the crossfade leaves the chips' own motion alone. */
    fun chipsBottom(): Float =
        grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "chips" }?.let { (it.offset.y + it.size.height).toFloat() } ?: 0f

    fun filter(category: Long?) {
        if (!Motion.extras(reduce)) {
            vm.selectedCategory.value = category
            return
        }
        scope.launch {
            swapping = true
            try {
                if (crossfade.capture(chipsBottom())) {
                    vm.selectedCategory.value = category
                    // Wait for the new result (a database query), then crossfade to it.
                    withTimeoutOrNull(Motion.Screen.toLong()) { vm.recipes.drop(1).first() }
                    withFrameNanos { }
                    crossfade.fadeOut(Motion.Dialog)
                } else {
                    vm.selectedCategory.value = category
                }
            } finally {
                swapping = false
            }
        }
    }

    fun toggleView() {
        if (!Motion.extras(reduce)) {
            app.settings.setHomeCompact(!compact)
            return
        }
        scope.launch {
            swapping = true
            try {
                if (crossfade.capture()) {
                    // Fade-through: the old layout fades out, then the new one fades in.
                    cardsIn.snapTo(0f)
                    app.settings.setHomeCompact(!compact)
                    withFrameNanos { }
                    launch { crossfade.fadeOut(Motion.Fade) }
                    delay(Motion.Fade.toLong())
                    cardsIn.animateTo(1f, Motion.tween(Motion.Dialog, Motion.Enter))
                } else {
                    app.settings.setHomeCompact(!compact)
                }
            } finally {
                cardsIn.snapTo(1f)
                swapping = false
            }
        }
    }

    // After a delete the rest slides up; otherwise cards don't move by themselves.
    val cardPlacement: FiniteAnimationSpec<IntOffset>? = if (swapping) null else Motion.tween(Motion.Screen, Motion.Standard)
    // The card whose picture is opening into the recipe screen: hidden here while Home fades out.
    var opened by remember { mutableStateOf<Long?>(null) }
    val leavingHome = LocalScreenScope.current?.transition?.targetState == EnterExitState.PostExit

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
                    modifier = Modifier.padding(bottom = bottomInset),
                )
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (compact) 2 else 1),
                state = grid,
                modifier = Modifier.fillMaxSize().crossfadeSource(crossfade).nestedScroll(scrollWatcher),
                contentPadding = PaddingValues(start = SidePadding, end = SidePadding, bottom = 96.dp + bottomInset),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                fullWidth("header") {
                    Header(
                        compact = compact,
                        onToggleView = ::toggleView,
                        onCategories = onCategories,
                        onSettings = onSettings,
                    )
                }
                notice?.let { text ->
                    fullWidth("notice") {
                        val gone by animateFloatAsState(if (noticeLeaving) 1f else 0f, Motion.tween(Motion.Short, Motion.Exit), label = "notice")
                        NoticeCard(
                            text = text,
                            modifier = Modifier.padding(top = 14.dp)
                                .dropIn()
                                .graphicsLayer { alpha = 1f - gone },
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
                            onSelect = ::filter,
                        )
                    }
                }
                when {
                    list == null -> Unit
                    libraryEmpty -> fullWidth("empty") { EmptyLibrary(onAdd) }
                    list.isEmpty() -> fullWidth("no-match") {
                        Text(
                            "No recipes match.",
                            Modifier.fillMaxWidth().padding(top = 64.dp),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> items(list, key = { it.recipe.id }) { item ->
                        val id = item.recipe.id
                        RecipeCard(
                            item = item,
                            compact = compact,
                            leaving = id in Leaving.recipes,
                            hidePicture = leavingHome && opened == id,
                            appear = { cardsIn.value },
                            onClick = { picture ->
                                opened = id.takeIf { picture != null }
                                onOpen(id, picture)
                            },
                            modifier = Modifier
                                .animateItem(fadeInSpec = null, placementSpec = cardPlacement, fadeOutSpec = null)
                                .padding(bottom = if (compact) 8.dp else 12.dp),
                        )
                    }
                }
            }
            // The status bar gets the background color, so nothing scrolls under the clock.
            Box(
                Modifier.fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.background),
            )
        }
    }
}

/** A full-width row of the grid; it moves to its new place when something above it comes or goes. */
private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) {
        Box(Modifier.animateItem(fadeInSpec = null, placementSpec = Motion.tween(Motion.Screen, Motion.Standard), fadeOutSpec = null)) {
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
                Crossfade(compact, animationSpec = Motion.tween(Motion.Medium), label = "view") { isCompact ->
                    if (isCompact) CookIcon(R.drawable.ic_view_cards, "Switch to big cards")
                    else CookIcon(R.drawable.ic_view_grid, "Switch to compact grid")
                }
            }
            CookIconButton(onClick = onCategories) { CookIcon(R.drawable.ic_tag, "Categories") }
            CookIconButton(onClick = onSettings) { CookIcon(R.drawable.ic_tune, "Settings") }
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
 * Tapping it passes where its loaded picture is, so the recipe screen can grow it from there. A
 * deleted recipe's card shrinks to 90 % and fades out. [appear] (0 → 1) fades the cards of a new
 * layout in after a grid toggle.
 */
@Composable
private fun RecipeCard(
    item: RecipeWithDetails,
    compact: Boolean,
    leaving: Boolean,
    hidePicture: Boolean,
    appear: () -> Float,
    onClick: (picture: PictureOrigin?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val r = item.recipe
    val reduce = LocalReduceMotion.current
    val density = LocalDensity.current
    var pictureLoaded by remember(r.thumbnailUrl) { mutableStateOf(false) }
    val pictureSpot = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val pictureShape = if (compact) MaterialTheme.shapes.medium else MaterialTheme.shapes.large
    val corner = with(density) { (if (compact) 16.dp else 20.dp).toPx() }

    val gone = remember { Animatable(0f) }
    LaunchedEffect(leaving) {
        if (!leaving) {
            gone.snapTo(0f)
        } else if (!Motion.extras(reduce)) {
            gone.snapTo(1f)
        } else {
            delay(Motion.RecipeOpen.toLong()) // first let the picture shrink back from the recipe screen
            gone.animateTo(1f, Motion.tween(Motion.Dialog, Motion.Exit))
        }
    }

    Column(
        modifier.fillMaxWidth()
            .graphicsLayer {
                val a = appear()
                val scale = (1f - 0.1f * gone.value) * (0.96f + 0.04f * a)
                scaleX = scale
                scaleY = scale
                alpha = (1f - gone.value) * a
            }
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button) {
                val spot = pictureSpot[0]?.takeIf { it.isAttached }
                val url = r.thumbnailUrl
                onClick(if (pictureLoaded && url != null && spot != null) PictureOrigin(url, spot.boundsInRoot(), corner) else null)
            },
    ) {
        RecipePicture(
            url = r.thumbnailUrl,
            title = r.title,
            modifier = Modifier.fillMaxWidth()
                .height(if (compact) 118.dp else 188.dp)
                .onPlaced { pictureSpot[0] = it }
                .graphicsLayer { alpha = if (hidePicture) 0f else 1f },
            shape = pictureShape,
            onLoaded = { pictureLoaded = true },
        )
        Column(Modifier.padding(start = 6.dp, end = 6.dp, top = if (compact) 8.dp else 10.dp, bottom = 10.dp)) {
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
            modifier = Modifier.padding(top = 10.dp).riseIn(Motion.Short + 2 * Motion.StaggerMillis),
        )
    }
}

/** Lets a full-width child reach past the parent's [side] padding on both sides. */
private fun Modifier.bleed(side: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val extra = (side * 2).roundToPx()
    val width = constraints.maxWidth + extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}
