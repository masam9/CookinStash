package com.sabri.recipes.ui.home

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sabri.recipes.R
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.db.RecipeWithDetails
import com.sabri.recipes.domain.CategoryName
import com.sabri.recipes.domain.RecipeSummary
import com.sabri.recipes.ui.Leaving
import com.sabri.recipes.ui.LocalScreenScope
import com.sabri.recipes.ui.LocalTopRoute
import com.sabri.recipes.ui.PictureOrigin
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.cards.HomeCard
import com.sabri.recipes.ui.cards.HomeCardsState
import com.sabri.recipes.ui.cards.LocalHomeCards
import com.sabri.recipes.ui.cards.reportTo
import com.sabri.recipes.ui.components.CategorySwitch
import com.sabri.recipes.ui.components.ContentSwitch
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookIconButton
import com.sabri.recipes.ui.components.CookTextButton
import com.sabri.recipes.ui.components.MainButton
import com.sabri.recipes.ui.components.NoticeCard
import com.sabri.recipes.ui.components.RecipePicture
import com.sabri.recipes.ui.components.SecondaryButton
import com.sabri.recipes.ui.components.crossfadeSource
import com.sabri.recipes.ui.components.dropIn
import com.sabri.recipes.ui.components.popIn
import com.sabri.recipes.ui.components.preloadRecipePictures
import com.sabri.recipes.ui.components.rememberListCrossfade
import com.sabri.recipes.ui.components.rememberPress
import com.sabri.recipes.ui.components.riseIn
import com.sabri.recipes.ui.components.squish
import com.sabri.recipes.ui.settings.BackupTexts
import com.sabri.recipes.ui.settings.LocalSettingsSheet
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import com.sabri.recipes.ui.theme.RecipeOpening
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalCoroutinesApi::class)
internal class HomeViewModel(repo: RecipeRepository, title: HomeTitleMemory) : ViewModel() {
    val query = MutableStateFlow("")

    private val selected = MutableStateFlow<Long?>(null)
    val selectedCategory: StateFlow<Long?> = selected

    /** The categories there are; null while they load. */
    private var existing: Set<Long>? = null

    // The selected category was deleted: back to All, before Home sees the new categories.
    val categories = repo.observeCategories()
        .onEach { list ->
            existing = list.mapTo(HashSet()) { it.id }
            select(selected.value)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** The list, with what it was loaded for: right after a tap it's still the old one. */
    val recipes = combine(query, selected) { q, c -> ListPlace(c, q) }
        .flatMapLatest { place -> repo.observeRecipes(place.category, place.query).map { HomeList(place, it) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** All recipes, whatever is selected or searched. */
    val total = repo.observeRecipeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    init {
        title.newHome()
        viewModelScope.launch { title.appStartedWith(repo.observeRecipeCount().first()) }
    }

    /** Selects a category (null = All). One that's just been deleted is All too. */
    fun select(category: Long?) {
        selected.value = HomeSelection.stillThere(category, existing)
    }
}

/** Home's [recipes] for [place]. */
internal data class HomeList(val place: ListPlace, val recipes: List<RecipeWithDetails>)

private val SidePadding = 20.dp

/** Space above and below the category row in the list. */
private val CategoryRowTop = 14.dp
private val CategoryRowBottom = 18.dp

/** The category row's usual height (a 48 dp chip or button), until it has been measured. */
private val CategoryRowHeight = 48.dp

/** The pinned row's glass reaches this far below the row. */
private val PinnedGlassBelow = 10.dp

/** The bar sits this far above the navigation bar (or the keyboard). */
private val BarBottom = 28.dp

/** The list's room at the bottom for the bar: its height, the space under it and a little more. */
private val BarSpace = BottomBarLayout.Height.dp + BarBottom + 16.dp

/** The height of a card's picture: big cards, and the compact grid. */
private val CardPictureHeight = 188.dp
private val CompactPictureHeight = 118.dp

/** Switching category: the pictures of this many new rows are loaded into memory before they come in. */
private const val PreloadRows = 3

@Composable
fun HomeScreen(
    onAdd: () -> Unit,
    onOpen: (id: Long, picture: PictureOrigin?) -> Unit,
    onCategories: () -> Unit,
    onSettings: () -> Unit,
) {
    val app = appContainer()
    val vm: HomeViewModel = viewModel { HomeViewModel(app.repository, app.homeTitle) }
    val query by vm.query.collectAsState()
    val selected by vm.selectedCategory.collectAsState()
    val categories by vm.categories.collectAsState()
    val loaded by vm.recipes.collectAsState()
    val total by vm.total.collectAsState()
    val compact by app.settings.homeCompact.collectAsState()
    val modelNotice by app.settings.modelSwitchNotice.collectAsState()
    val savedPictures by app.pictures.saved.collectAsState()
    val reduce = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val list = loaded?.recipes
    val place = loaded?.place
    // Nothing saved at all (not just nothing matching the search or filter). Going back to All from an
    // empty category, the list is still that category's for a moment.
    val libraryEmpty = list != null && list.isEmpty() && query.isEmpty() && selected == null && place == ListPlace(null, "")
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // While searching, the keyboard covers the bottom: the results can still scroll above it and the bar.
    val keyboardInset = WindowInsets.ime.asPaddingValues().calculateBottomPadding()

    val grid = rememberLazyGridState()
    val crossfade = rememberListCrossfade()
    // Tapping a chip: the cards change row by row (CategorySwitch). The old rows slide out as bands of
    // a picture (the real cards are hidden meanwhile), and the new cards come in as new items (a new
    // key generation), each row right after the old row in its place has nearly gone. All timed from
    // the tap (switchClock), also when the new list takes a moment to come from the database.
    var hideCards by remember { mutableStateOf(false) }
    var generation by rememberSaveable { mutableIntStateOf(0) }
    var enterDirection by remember { mutableIntStateOf(1) }
    val filterArrivals = remember { Arrivals() }
    val switchClock = remember { SwitchClock() }
    // Switching between big cards and the grid: cards that only now come on screen rise in.
    val viewArrivals = remember { Arrivals() }
    var switchJob by remember { mutableStateOf<Job?>(null) }
    val shift = with(density) { ContentSwitch.ShiftDp.dp.roundToPx() }

    // The floating glass bar at the bottom (BottomBar): search, the view switch and settings, with the
    // green add button next to it. It keeps its size while scrolling. Saved, so after a rotation with
    // settings open the highlight is still on settings.
    var barMode by rememberSaveable { mutableStateOf(BottomBarLayout.Mode.REST) }
    val hazeState = remember { HazeState() }
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    // The settings sheet closing (however it's closed): the highlight slides back to search right away,
    // and settings can be tapped again. In its settings state the bar ignores taps on settings.
    val settingsSheet = LocalSettingsSheet.current
    val settingsOpen = settingsSheet?.isOpen == true
    LaunchedEffect(settingsOpen) {
        if (!settingsOpen && barMode == BottomBarLayout.Mode.SETTINGS) barMode = BottomBarLayout.Mode.REST
    }
    // The Add and Categories cards open over Home (HomeCardsHost). While one is on screen, its button
    // is drawn on top of the card, so Home hides its own.
    val cards = LocalHomeCards.current
    val standIn = cards?.standIn(LocalTopRoute.current)

    fun openSearch() {
        barMode = BottomBarLayout.Mode.SEARCH
    }

    /** Closing search clears it: the full list comes back, and the keyboard goes away. */
    fun closeSearch() {
        focusManager.clearFocus()
        keyboard?.hide()
        vm.query.value = ""
        barMode = BottomBarLayout.Mode.REST
    }
    BackHandler(enabled = barMode == BottomBarLayout.Mode.SEARCH) { closeSearch() }

    /** Settings opens right on the tap; the highlight slides over to it at the same time. */
    fun openSettings() {
        if (barMode == BottomBarLayout.Mode.SETTINGS) return
        barMode = BottomBarLayout.Mode.SETTINGS
        onSettings()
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

    // The category row pins under the status bar once it reaches it (issue #66). While pinned, the
    // strip over the list (PinnedCategoryRow) shows the row, and the list only keeps its place, so
    // there's only ever one row for taps and TalkBack. Each of the two has its own LazyRow state; the
    // sideways position is copied over when the row pins and back when it unpins.
    val listChips = rememberLazyListState()
    var categoryRowHeight by rememberSaveable { mutableIntStateOf(0) }
    val rowHeight = categoryRowHeight.takeIf { it > 0 } ?: with(density) { CategoryRowHeight.roundToPx() }
    val statusBarHeight = WindowInsets.statusBars.getTop(density)
    val rowTopInItem = with(density) { CategoryRowTop.roundToPx() }
    val chipsIndex = if (notice != null) 2 else 1
    val canPin = list != null && !libraryEmpty
    val pinned by remember(canPin, statusBarHeight, rowTopInItem, chipsIndex) {
        derivedStateOf {
            val visible = grid.layoutInfo.visibleItemsInfo
            val chips = visible.firstOrNull { it.key == "chips" }
            canPin && HomePin.isPinned(
                chipsTop = chips?.let { it.offset.y + rowTopInItem },
                // Before the first layout only the restored scroll position is known.
                chipsAboveScreen = if (visible.isEmpty()) grid.firstVisibleItemIndex > chipsIndex
                else chips == null && visible.first().key.let { it != "header" && it != "notice" },
                statusBarHeight = statusBarHeight,
            )
        }
    }

    /** The bottom of the chips row in the grid (px), so the crossfade leaves the chips' own motion alone. */
    fun chipsBottom(): Float =
        grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "chips" }?.let { (it.offset.y + it.size.height).toFloat() } ?: 0f

    fun chipIndex(category: Long?): Int = if (category == null) 0 else categories.indexOfFirst { it.id == category } + 1

    fun filter(category: Long?) {
        if (category == selected) return
        if (!Motion.extras(reduce)) {
            vm.select(category)
            return
        }
        val direction = Motion.slideDirection(chipIndex(selected), chipIndex(category))
        val wasRunning = crossfade.showing
        switchJob?.cancel()
        switchJob = scope.launch {
            try {
                // Tapping again while it runs: the old switch ends at once, this one starts from what's shown.
                crossfade.clear()
                hideCards = false
                if (wasRunning) repeat(2) { withFrameNanos { } }
                // The rows of cards on screen right now (cards with the same top are one row).
                val cards = grid.layoutInfo.visibleItemsInfo.filter { (it.key as? String)?.startsWith("$generation:") == true }
                val bands = CategorySwitch.bands(cards.map { it.offset.y to it.size.height })
                if (!crossfade.capture(chipsBottom(), bands)) {
                    vm.select(category)
                    return@launch
                }
                hideCards = true
                enterDirection = direction
                switchClock.start()
                vm.select(category)
                val leaving = launch { crossfade.slideOut(direction, shift) }
                // Wait for the new result (a database query).
                val newList = withTimeoutOrNull(Motion.Screen.toLong()) { vm.recipes.drop(1).first() }
                // Meanwhile, load the pictures of the first new rows into memory at the card's size, so
                // each card has its picture in its first frame. Never past the first new row's start.
                val pictureWidth = cards.firstOrNull()?.size?.width ?: 0
                val pictureHeight = with(density) { (if (compact) CompactPictureHeight else CardPictureHeight).roundToPx() }
                val untilFirstRow = CategorySwitch.newStart(0) - switchClock.elapsed()
                if (newList != null && pictureWidth > 0 && untilFirstRow > 0) {
                    val models = newList.recipes.take(PreloadRows * (if (compact) 2 else 1)).mapNotNull {
                        app.pictures.pictureModel(it.recipe.id, it.recipe.thumbnailUrl, savedPictures)
                    }
                    withTimeoutOrNull(untilFirstRow.toLong()) { preloadRecipePictures(app, models, pictureWidth, pictureHeight) }
                }
                filterArrivals.start()
                generation++
                hideCards = false
                leaving.join()
            } finally {
                hideCards = false
            }
        }
    }

    fun toggleView() {
        viewArrivals.start()
        app.settings.setHomeCompact(!compact)
    }

    // Cards move to their new place: after switching the view (with their resize) and after a delete.
    val cardPlacement: FiniteAnimationSpec<IntOffset> = Motion.tween(Motion.Resize, Motion.Standard)
    // The card whose picture is opening into the recipe screen: hidden here while Home fades out.
    // Its own picture is hidden while the flying one is on its way, both ways. Saved, because Home is
    // rebuilt on the way back.
    var opened by rememberSaveable { mutableStateOf<Long?>(null) }
    val homeTransition = LocalScreenScope.current?.transition
    // Going back, this runs on the same clock as the picture shrinking into its card (RecipeClose in
    // RecipeDetailScreen), so it reaches 1 in the very frame the picture lands. The card's picture
    // shows from that frame on, under the flying one until the recipe screen is gone. Waiting for
    // Home's transition to end instead left one frame with neither picture (issue #38).
    val landing = homeTransition?.animateFloat(
        {
            if (opened != null && targetState == EnterExitState.Visible) Motion.tween(Motion.RecipeClose, LinearEasing)
            else snap()
        },
        label = "landing",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    // Read while drawing, so it follows the transition frame by frame without recomposing Home.
    fun pictureHidden(id: Long): Boolean = homeTransition != null && landing != null && RecipeOpening.cardPictureHidden(
        travelling = homeTransition.currentState != homeTransition.targetState,
        opened = opened == id,
        closing = homeTransition.targetState == EnterExitState.Visible,
        landing = landing.value,
    )
    LaunchedEffect(homeTransition?.currentState, homeTransition?.targetState) {
        if (homeTransition?.currentState == EnterExitState.Visible && homeTransition.targetState == EnterExitState.Visible) opened = null
    }

    // The title lives here, not in the list's header, which is thrown away when it scrolls off.
    val title = HomeTitleText.title(selected, categories.map { CategoryName(it.id, it.name) }).orEmpty()
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val fullyVisible = lifecycle.isAtLeast(Lifecycle.State.RESUMED) &&
        homeTransition?.let { it.currentState == EnterExitState.Visible && it.targetState == EnterExitState.Visible } != false &&
        !settingsOpen && settingsSheet?.onScreen != true && cards?.open == null && cards?.shown == null
    val titleState = rememberHomeTitle(
        memory = app.homeTitle,
        title = title,
        line = place?.let { HomeTitleText.line(list?.size, it, total) },
        place = place,
        total = total,
        searching = barMode == BottomBarLayout.Mode.SEARCH || query.isNotBlank(),
        fullyVisible = fullyVisible,
        titleVisible = { titleBottom ->
            val header = grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "header" }
            HomePin.titleVisible(header?.offset?.y, titleBottom, statusBarHeight)
        },
    )

    val chipLabels = categories.map { it.id to "${it.emoji} ${it.name}".trim() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize()) {
            LazyVerticalGrid(
                columns = GridCells.Fixed(if (compact) 2 else 1),
                state = grid,
                // The list is what the glass bar blurs (hazeSource), including the category switch's
                // leaving rows, which are drawn by crossfadeSource inside it.
                modifier = Modifier.fillMaxSize().hazeSource(hazeState).crossfadeSource(crossfade),
                // Room for the bar (and the keyboard while searching), so the last card scrolls fully above it.
                contentPadding = PaddingValues(start = SidePadding, end = SidePadding, bottom = BarSpace + maxOf(bottomInset, keyboardInset)),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                fullWidth("header") {
                    HomeTitle(titleState, title, app.homeTitle.line, app.homeTitle.roll)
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
                    fullWidth("chips") {
                        Box(Modifier.padding(top = CategoryRowTop, bottom = CategoryRowBottom)) {
                            if (pinned) {
                                // The strip over the list shows the row now; this only keeps its place.
                                Spacer(Modifier.fillMaxWidth().height(with(density) { rowHeight.toDp() }))
                            } else {
                                CategoryRow(
                                    categories = chipLabels,
                                    selected = selected,
                                    onSelect = ::filter,
                                    onCategories = onCategories,
                                    chips = listChips,
                                    cards = cards,
                                    tagHidden = standIn == HomeCard.CATEGORIES,
                                    modifier = Modifier
                                        .onSizeChanged { categoryRowHeight = it.height }
                                        .reportTo(cards, HomeCardsState.Part.CHIP_ROW),
                                )
                            }
                        }
                    }
                }
                when {
                    list == null -> Unit
                    libraryEmpty -> fullWidth("empty") { EmptyLibrary(onAdd, cards) }
                    list.isEmpty() -> fullWidth("no-match") {
                        Text(
                            "No recipes match.",
                            Modifier.fillMaxWidth().padding(top = 64.dp),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    else -> items(list, key = { "$generation:${it.recipe.id}" }) { item ->
                        val id = item.recipe.id
                        val fromFilter = remember { filterArrivals.claim() }
                        // When this card was composed, after the tap: a row that's late starts at once.
                        val composedAt = remember { switchClock.elapsed() }
                        val fromView = remember { viewArrivals.claim() }
                        val resize = rememberCardResize(compact)
                        val resizing by remember { derivedStateOf { resize.active } }
                        val shown = remember { MutableTransitionState(fromFilter == null) }.apply { targetState = true }
                        AnimatedVisibility(
                            visibleState = shown,
                            modifier = Modifier
                                .animateItem(fadeInSpec = null, placementSpec = cardPlacement, fadeOutSpec = null)
                                // A card that's resizing is drawn above the ones that only arrive.
                                .zIndex(if (resizing) 1f else 0f),
                            enter = if (fromFilter != null) {
                                // Its row: both cards of a row in the compact grid come in together.
                                CategorySwitch.enter(enterDirection, shift, row = fromFilter / (if (compact) 2 else 1), composedAtMillis = composedAt)
                            } else EnterTransition.None,
                            exit = ExitTransition.None,
                            label = "card",
                        ) {
                            RecipeCard(
                                item = item,
                                picture = app.pictures.pictureModel(id, item.recipe.thumbnailUrl, savedPictures),
                                compact = compact,
                                resize = resize,
                                leaving = id in Leaving.recipes,
                                hidePicture = { pictureHidden(id) },
                                hidden = { hideCards },
                                riseDelay = fromView?.let { Motion.Short + Motion.staggerDelay(it, reduce) },
                                onClick = { picture ->
                                    opened = id.takeIf { picture != null }
                                    onOpen(id, picture)
                                },
                                modifier = Modifier.padding(bottom = if (compact) 8.dp else 12.dp),
                            )
                        }
                    }
                }
            }
            // The status bar gets the background color, so nothing scrolls under the clock.
            Box(
                Modifier.fillMaxWidth()
                    .windowInsetsTopHeight(WindowInsets.statusBars)
                    .background(MaterialTheme.colorScheme.background),
            )
            if (canPin) {
                PinnedCategoryRow(pinned = pinned, rowHeight = rowHeight, hazeState = hazeState, cards = cards) {
                    // Starts where the list's row is, before its first frame; hands its place back when it goes.
                    val stripChips = remember { LazyListState(listChips.firstVisibleItemIndex, listChips.firstVisibleItemScrollOffset) }
                    DisposableEffect(stripChips) {
                        onDispose { listChips.requestScrollToItem(stripChips.firstVisibleItemIndex, stripChips.firstVisibleItemScrollOffset) }
                    }
                    CategoryRow(
                        categories = chipLabels,
                        selected = selected,
                        onSelect = ::filter,
                        onCategories = onCategories,
                        chips = stripChips,
                        cards = cards,
                        tagHidden = standIn == HomeCard.CATEGORIES,
                        modifier = Modifier.onSizeChanged { categoryRowHeight = it.height },
                    )
                }
            }
            if (list != null) {
                // The + is there unless the library is empty or search is open. Without it, the Add
                // card grows out of "Add your first recipe".
                val addButtonShown = !libraryEmpty && barMode != BottomBarLayout.Mode.SEARCH
                SideEffect { cards?.addButtonShown = addButtonShown }
                BottomBar(
                    mode = barMode,
                    // An empty library: only the round settings button. Not while searching.
                    empty = libraryEmpty && barMode != BottomBarLayout.Mode.SEARCH,
                    compact = compact,
                    query = query,
                    hazeState = hazeState,
                    onQuery = { vm.query.value = it },
                    onOpenSearch = ::openSearch,
                    onCloseSearch = ::closeSearch,
                    onToggleView = ::toggleView,
                    onSettings = ::openSettings,
                    onAdd = onAdd,
                    // 28 dp above the navigation bar, or above the keyboard while it's open. Not while
                    // a card is open: then the card goes above the keyboard, and the bar stays put.
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(
                            (if (cards?.shown != null) WindowInsets.navigationBars else WindowInsets.navigationBars.union(WindowInsets.ime))
                                .only(WindowInsetsSides.Bottom),
                        )
                        .padding(bottom = BarBottom)
                        .reportTo(cards, HomeCardsState.Part.BAR),
                    addHidden = standIn == HomeCard.ADD,
                    addModifier = Modifier.reportTo(cards, HomeCardsState.Part.ADD_BUTTON),
                )
            }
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

/**
 * The category chips, then a thin divider and the category button (issue #66). The chips scroll
 * sideways out under the left edge of the screen; the divider and the button stay where they are.
 * The same row shows in the list and, pinned under the status bar, in [PinnedCategoryRow].
 */
@Composable
private fun CategoryRow(
    categories: List<Pair<Long, String>>,
    selected: Long?,
    onSelect: (Long?) -> Unit,
    onCategories: () -> Unit,
    chips: LazyListState,
    cards: HomeCardsState?,
    tagHidden: Boolean,
    modifier: Modifier = Modifier,
) {
    // Reaches past the side padding: the chips to the left edge, the button 8 dp from the right one.
    Row(modifier.bleed(SidePadding), verticalAlignment = Alignment.CenterVertically) {
        CategoryChips(categories, selected, onSelect, chips, Modifier.weight(1f))
        Spacer(Modifier.width(4.dp))
        Box(Modifier.width(1.dp).height(28.dp).background(MaterialTheme.colorScheme.outlineVariant))
        Spacer(Modifier.width(4.dp))
        // While the Categories card is open, its host draws this button over everything (with the
        // honey highlight), so this one hides.
        CategoryButton(
            onClick = onCategories,
            contentDescription = "Categories",
            modifier = Modifier
                .reportTo(cards, HomeCardsState.Part.TAG_BUTTON)
                .then(if (tagHidden) Modifier.graphicsLayer { alpha = 0f }.clearAndSetSemantics {} else Modifier),
        )
        Spacer(Modifier.width(8.dp))
    }
}

/**
 * The category (tag) button. [highlight] 0 to 1 brings in the honey highlight behind it, as on
 * settings in the bottom bar: the Categories card's host draws it so while the card is open.
 */
@Composable
internal fun CategoryButton(
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    highlight: () -> Float = { 0f },
) {
    val colors = MaterialTheme.colorScheme
    val on = highlight().coerceIn(0f, 1f)
    CookIconButton(
        onClick = onClick,
        modifier = modifier.drawBehind { if (on > 0f) drawCircle(colors.tertiaryContainer, alpha = on) },
    ) {
        CookIcon(R.drawable.ic_tag, contentDescription, tint = lerp(colors.onBackground, colors.onTertiaryContainer, on))
    }
}

/**
 * The category row pinned under the status bar, over the list (issue #66). When it pins, a glass
 * strip pours down from the status bar behind it, top to bottom like a curtain; when it unpins, the
 * glass pulls back up. The row itself doesn't move: it sits exactly where the list's row was at that
 * moment. [rowHeight] (px) sizes the glass, so it grows with the row at large font sizes.
 *
 * [row] is only composed while [pinned]. An invisible row on top would still catch taps and be read
 * by TalkBack.
 */
@Composable
private fun PinnedCategoryRow(
    pinned: Boolean,
    rowHeight: Int,
    hazeState: HazeState,
    cards: HomeCardsState?,
    row: @Composable () -> Unit,
) {
    val reduce = LocalReduceMotion.current
    // How far the glass has come down, 0 to 1. Turning around mid-way goes on from where it is.
    val curtain = remember { Animatable(if (pinned) 1f else 0f) }
    LaunchedEffect(pinned, reduce) {
        val target = if (pinned) 1f else 0f
        if (!Motion.extras(reduce)) {
            curtain.snapTo(target)
        } else {
            curtain.animateTo(
                target,
                if (pinned) Motion.tween(Motion.PinCurtainIn, Motion.Enter) else Motion.tween(Motion.PinCurtainOut, Motion.Exit),
            )
        }
    }
    val glassShown by remember { derivedStateOf { curtain.value > 0f } }
    val glassShape = MaterialTheme.shapes.extraLarge.copy(topStart = CornerSize(0.dp), topEnd = CornerSize(0.dp))
    val glass = homeGlass()
    val statusBar = WindowInsets.statusBars
    val edge = homeGlassEdge()
    // Pinned, the Categories card drops from below the glass.
    Box(Modifier.fillMaxWidth().then(if (pinned) Modifier.reportTo(cards, HomeCardsState.Part.CHIP_ROW) else Modifier)) {
        if (pinned || glassShown) {
            Box(
                Modifier
                    .glassBounds(statusBar, rowHeight)
                    // Only the top part shows, and the rounded corners belong to its moving bottom edge.
                    // The layer clips everything below it, the blur included.
                    .graphicsLayer {
                        shape = Curtain(glassShape, curtain.value)
                        clip = true
                        shadowElevation = HomeGlassShadow.toPx()
                    }
                    .hazeEffect(hazeState, glass)
                    .border(1.dp, edge, glassShape),
            )
        }
        if (pinned) {
            // Clipped to the glass's own outline (same bounds, same rounded bottom corners), so no chip
            // can hang out of it. The row stays exactly where the list's row was: the padding only
            // undoes the 1 dp the glass box reaches past the screen. A sibling of the glass, so its
            // shadow isn't clipped; only drawing outside the glass is.
            Box(Modifier.glassBounds(statusBar, rowHeight).clip(glassShape)) {
                Box(
                    Modifier.padding(top = GlassPast, start = GlassPast + SidePadding, end = GlassPast + SidePadding)
                        .statusBarsPadding(),
                ) { row() }
            }
        }
    }
}

/** How far the glass box reaches past the top and sides of the screen, so its light edge only shows at the bottom. */
private val GlassPast = 1.dp

/**
 * The glass box's bounds: from the top of the screen (behind the status bar) to a little below the
 * pinned row, reaching [GlassPast] past the top and sides of the screen. It takes up only the
 * visible part in its parent.
 */
private fun Modifier.glassBounds(statusBar: WindowInsets, rowHeight: Int): Modifier = layout { measurable, constraints ->
    val past = GlassPast.roundToPx()
    val height = statusBar.getTop(this) + rowHeight + PinnedGlassBelow.roundToPx()
    val glassBox = measurable.measure(Constraints.fixed(constraints.maxWidth + 2 * past, height + past))
    layout(constraints.maxWidth, height) { glassBox.place(-past, -past) }
}

/** The top [progress] of a box in [shape]: the curtain of glass coming down. */
private class Curtain(private val shape: Shape, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        shape.createOutline(Size(size.width, size.height * progress.coerceIn(0f, 1f)), layoutDirection, density)
}

/** Category filter. The selected chip is yellow, bold and has a check mark, so color isn't the only sign. */
@Composable
private fun CategoryChips(
    categories: List<Pair<Long, String>>,
    selected: Long?,
    onSelect: (Long?) -> Unit,
    state: LazyListState,
    modifier: Modifier = Modifier,
) {
    LazyRow(
        modifier = modifier.edgeFade(state),
        state = state,
        // The chips start at the side padding and scroll out under the screen's left edge.
        contentPadding = PaddingValues(start = SidePadding, end = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") { CategoryChip("All", selected == null) { onSelect(null) } }
        items(categories, key = { it.first }) { (id, label) ->
            CategoryChip(label, selected == id) { onSelect(if (selected == id) null else id) }
        }
    }
}

/** How wide the soft fade at either end of the chip row is. */
private val ChipFadeWidth = 24.dp

/**
 * Soft ends on the chip row instead of hard cuts (see [ChipRowFade]): the start fades while the row
 * can scroll back, the end while it can scroll forward. A fade that appears or goes away fades in or
 * out in [Motion.Short]; with "Remove animations" it just switches.
 *
 * The row is drawn into its own layer and the fade is cut out of it ([BlendMode.DstIn]), so it works
 * on the plain background and on the glass alike, in every color. The black in the gradient is only
 * a mask: just its alpha is used.
 */
@Composable
private fun Modifier.edgeFade(state: LazyListState): Modifier {
    val reduce = LocalReduceMotion.current
    val fade = remember { EdgeFade() }
    LaunchedEffect(state, reduce) {
        snapshotFlow {
            // Nothing measured yet: the row's first frame takes the fades straight from the state.
            if (state.layoutInfo.totalItemsCount == 0) null
            else ChipRowFade.targets(state.canScrollBackward, state.canScrollForward)
        }.filterNotNull().collect { (start, end) ->
            if (!fade.ready || !Motion.extras(reduce)) {
                fade.start.snapTo(start)
                fade.end.snapTo(end)
                fade.ready = true
            } else {
                launch { fade.start.animateTo(start, Motion.tween(Motion.Short)) }
                launch { fade.end.animateTo(end, Motion.tween(Motion.Short)) }
            }
        }
    }
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            // Until the first change, straight from the state: the row that takes over when the row
            // pins or unpins shows the same fades in its very first frame, so the swap can't be seen.
            val (start, end) = if (fade.ready) fade.start.value to fade.end.value
            else ChipRowFade.targets(state.canScrollBackward, state.canScrollForward)
            val (left, right) = ChipRowFade.leftRight(start, end, layoutDirection == LayoutDirection.Rtl)
            val width = ChipFadeWidth.toPx().coerceAtMost(size.width / 2f)
            if (left > 0f) {
                drawRect(
                    Brush.horizontalGradient(0f to Color.Black.copy(alpha = 1f - left), 1f to Color.Black, startX = 0f, endX = width),
                    size = Size(width, size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
            if (right > 0f) {
                drawRect(
                    Brush.horizontalGradient(
                        0f to Color.Black,
                        1f to Color.Black.copy(alpha = 1f - right),
                        startX = size.width - width,
                        endX = size.width,
                    ),
                    topLeft = Offset(size.width - width, 0f),
                    size = Size(width, size.height),
                    blendMode = BlendMode.DstIn,
                )
            }
        }
}

/** The start and end fades of one chip row; [ready] once they follow the row's first measured state. */
private class EdgeFade {
    val start = Animatable(0f)
    val end = Animatable(0f)
    var ready by mutableStateOf(false)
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
    // Colors follow the selection through one value, and the theme as it is.
    val on by animateFloatAsState(if (selected) 1f else 0f, Motion.tween(Motion.Short), label = "chip")
    val border = lerp(MaterialTheme.colorScheme.outline, honey, on)
    val content = lerp(MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onTertiaryContainer, on)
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

/** The moment a category switch started (the tap), to time everything from it. */
private class SwitchClock {
    private var startedAt = 0L

    fun start() {
        startedAt = SystemClock.uptimeMillis()
    }

    /** Milliseconds since [start]. */
    fun elapsed(): Int = (SystemClock.uptimeMillis() - startedAt).coerceIn(0, Int.MAX_VALUE.toLong()).toInt()
}

/**
 * After a chip is tapped or the view is switched, the cards composed right then arrive one after
 * another; cards scrolled into view later just show.
 */
private class Arrivals {
    private var startedAt = Long.MIN_VALUE
    private var next = 0

    fun start() {
        startedAt = SystemClock.uptimeMillis()
        next = 0
    }

    /** The stagger index of a card composed now, or null if it isn't part of an arrival. */
    fun claim(): Int? =
        if (startedAt != Long.MIN_VALUE && SystemClock.uptimeMillis() - startedAt <= Motion.Screen) next++ else null
}

/**
 * A card's size change between big cards and the grid. The grid lays the card out at its new size
 * at once (and animateItem moves it); this keeps the old picture size and goes to the new one over
 * [Motion.Resize], so the card visibly shrinks or grows while it moves.
 */
@Stable
private class CardResize {
    val pictureSize = IntArray(2)
    var from: IntSize? = null
    val progress = mutableFloatStateOf(1f)
    val active: Boolean get() = from != null && progress.floatValue < 1f
}

@Composable
private fun rememberCardResize(compact: Boolean): CardResize {
    val reduce = LocalReduceMotion.current
    val resize = remember { CardResize() }
    remember(compact) {
        val size = resize.pictureSize
        resize.from = if (size[0] > 0 && Motion.extras(reduce)) IntSize(size[0], size[1]) else null
        if (resize.from != null) resize.progress.floatValue = 0f
    }
    LaunchedEffect(compact) {
        if (resize.from != null) {
            animate(resize.progress.floatValue, 1f, animationSpec = Motion.tween(Motion.Resize, Motion.Standard)) { v, _ ->
                resize.progress.floatValue = v
            }
        }
    }
    return resize
}

/**
 * The whole card is one tap target with a rounded ripple. The text sits a few dp inside the card, so
 * the rounded bottom corners never cut into it (they did when the text went right to the edge).
 *
 * Tapping it passes where its loaded picture is, so the recipe screen can grow it from there. While
 * the view switches, its picture is drawn at the size in between ([resize]) and the text fades out and
 * back in, so two sizes of text never show at once. A deleted recipe's card shrinks to 90 % and fades.
 */
@Composable
private fun RecipeCard(
    item: RecipeWithDetails,
    picture: String?,
    compact: Boolean,
    resize: CardResize,
    leaving: Boolean,
    hidePicture: () -> Boolean,
    hidden: () -> Boolean,
    riseDelay: Int?,
    onClick: (picture: PictureOrigin?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val r = item.recipe
    val reduce = LocalReduceMotion.current
    val density = LocalDensity.current
    var pictureLoaded by remember(picture) { mutableStateOf(false) }
    val pictureSpot = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val pictureShape = if (compact) MaterialTheme.shapes.medium else MaterialTheme.shapes.large
    val corner = with(density) { (if (compact) 16.dp else 20.dp).toPx() }
    val cardShape = MaterialTheme.shapes.medium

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
            .then(if (riseDelay != null) Modifier.riseIn(riseDelay, durationMillis = Motion.Short) else Modifier)
            .graphicsLayer {
                val scale = 1f - 0.1f * gone.value
                scaleX = scale
                scaleY = scale
                alpha = if (hidden()) 0f else 1f - gone.value
                // Clip like Modifier.clip, except while resizing: then the picture may be bigger than the card.
                shape = cardShape
                clip = !resize.active
            }
            .clickable(role = Role.Button) {
                val spot = pictureSpot[0]?.takeIf { it.isAttached }
                // The picture as the card shows it right now (link or saved file), so the flying
                // picture and the recipe screen use the very same one.
                val url = picture
                onClick(if (pictureLoaded && url != null && spot != null) PictureOrigin(url, spot.boundsInRoot(), corner) else null)
            },
    ) {
        RecipePicture(
            url = picture,
            title = r.title,
            modifier = Modifier.fillMaxWidth()
                .height(if (compact) CompactPictureHeight else CardPictureHeight)
                .onSizeChanged {
                    resize.pictureSize[0] = it.width
                    resize.pictureSize[1] = it.height
                }
                .onPlaced { pictureSpot[0] = it }
                // Lay the picture out at the size in between (same crop rules, so it never stretches),
                // while the card keeps its new size in the grid.
                .layout { measurable, constraints ->
                    val from = resize.from
                    val t = resize.progress.floatValue
                    val w = constraints.maxWidth
                    val h = constraints.maxHeight
                    val (pw, ph) = if (from != null && t < 1f) {
                        lerpInt(from.width, w, t) to lerpInt(from.height, h, t)
                    } else w to h
                    val placeable = measurable.measure(Constraints.fixed(pw.coerceAtLeast(1), ph.coerceAtLeast(1)))
                    layout(w, h) { placeable.place(0, 0) }
                }
                .graphicsLayer { alpha = if (hidePicture()) 0f else 1f },
            shape = pictureShape,
            onLoaded = { pictureLoaded = true },
        )
        Column(
            Modifier
                .graphicsLayer { alpha = if (resize.from != null) Motion.resizeTextAlpha(resize.progress.floatValue) else 1f }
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

private fun lerpInt(from: Int, to: Int, t: Float): Int = (from + (to - from) * t).roundToInt()

/**
 * Empty library: the icon circle pops in, the text and the buttons rise in after it. "Import a backup"
 * opens the file picker right here; once a file is picked, the import starts and settings open at the
 * Backup card. Cancelling the picker does nothing.
 */
@Composable
private fun EmptyLibrary(onAdd: () -> Unit, cards: HomeCardsState?) {
    val backup = appContainer().backup
    val settingsSheet = LocalSettingsSheet.current
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            backup.import(uri)
            settingsSheet?.openAtBackup()
        }
    }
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
            modifier = Modifier
                .padding(top = 10.dp)
                .riseIn(Motion.Short + 2 * Motion.StaggerMillis)
                // With no + yet, the Add card grows out of this button.
                .reportTo(cards, HomeCardsState.Part.ADD_FROM),
        )
        SecondaryButton(
            BackupTexts.ImportBackup,
            // Any file: picking a photo or another zip shows the error in the card.
            onClick = { runCatching { importPicker.launch(arrayOf("*/*")) } },
            icon = R.drawable.ic_import,
            modifier = Modifier.riseIn(Motion.Short + 3 * Motion.StaggerMillis),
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
