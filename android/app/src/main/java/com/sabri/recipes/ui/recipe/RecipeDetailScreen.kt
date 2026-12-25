package com.sabri.recipes.ui.recipe

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import com.sabri.recipes.R
import com.sabri.recipes.data.db.IngredientEntity
import com.sabri.recipes.data.db.RecipeWithDetails
import com.sabri.recipes.domain.IngredientFormatter
import com.sabri.recipes.domain.RecipeSummary
import com.sabri.recipes.domain.UrlParser
import com.sabri.recipes.ui.Leaving
import com.sabri.recipes.ui.LocalScreenOrigin
import com.sabri.recipes.ui.LocalScreenScope
import com.sabri.recipes.ui.LocalTopRoute
import com.sabri.recipes.ui.Routes
import com.sabri.recipes.ui.ScreenOrigin
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.categories.CategoryPickerDialog
import com.sabri.recipes.ui.components.AnimatedDialog
import com.sabri.recipes.ui.components.ContentSwitch
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookIconButton
import com.sabri.recipes.ui.components.CookTextButton
import com.sabri.recipes.ui.components.DialogButton
import com.sabri.recipes.ui.components.DialogCard
import com.sabri.recipes.ui.components.LinkButton
import com.sabri.recipes.ui.components.NoticeCard
import com.sabri.recipes.ui.components.RecipePicture
import com.sabri.recipes.ui.components.RollingText
import com.sabri.recipes.ui.components.RoundIconButton
import com.sabri.recipes.ui.components.SegmentedControl
import com.sabri.recipes.ui.components.strikeThrough
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import com.sabri.recipes.ui.theme.RecipeOpening
import com.sabri.recipes.ui.theme.stepText
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val PictureHeight = 320.dp
private val SheetOverlap = 32.dp
private val SidePadding = 20.dp

@Composable
fun RecipeDetailScreen(recipeId: Long, onBack: () -> Unit, onEdit: () -> Unit, onDeleted: () -> Unit) {
    val repo = appContainer().repository
    val data by remember(recipeId) { repo.observeRecipe(recipeId) }.collectAsState(initial = null)
    val allCategories by remember { repo.observeCategories() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var servings by rememberSaveable(recipeId) { mutableStateOf<Int?>(null) }
    var roll by remember { mutableStateOf(Motion.Roll.NONE) }
    // Ticked ingredients are kept per recipe (CheckedIngredients), so they stay after leaving the
    // recipe or closing the app. Read right away, so they're there in the first frame and the tick
    // animation doesn't play when the recipe opens.
    var checked by remember(recipeId) { mutableStateOf(repo.checkedIngredients(recipeId)) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickCategories by remember { mutableStateOf(false) }
    val app = appContainer()
    val savedPictures by app.pictures.saved.collectAsState()
    val reduce = LocalReduceMotion.current
    // Plain scrolling (not a lazy list), so the sheet can be given a minimum height: then it can
    // always be scrolled up over the whole picture and stays wherever it's left.
    val scroll = rememberScrollState()

    val item = data
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val opening = rememberOpeningMotion(recipeId, scroll)

    // Switching tabs never jumps (TabSwitchScroll): where the tabs and "the line" are. The line is
    // right under the floating buttons with a picture, the top of the scrolling area without one.
    val spots = remember { TabSpots() }
    var viewportPx by remember { mutableIntStateOf(0) }
    var boxTopPx by remember { mutableIntStateOf(0) }
    var buttonsBottomPx by remember { mutableIntStateOf(0) }
    var tabsHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val bottomPaddingPx = with(density) { (32.dp + bottomInset).roundToPx() }

    // A Surface for the text and icon color (onBackground; texts without an own color were black in
    // dark mode before). Its background is drawn separately, so it can fade while the recipe opens.
    Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
        BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { boxTopPx = it.positionInRoot().y.roundToInt() }) {
            val viewport = maxHeight
            Box(Modifier.matchParentSize().then(opening.background).background(MaterialTheme.colorScheme.background))

            // Opened from a card: the picture exactly as the card showed it (link or saved file), for the
            // whole visit, so going back flies the same picture. Otherwise the saved file, else the link.
            val pictureUrl = opening.origin?.pictureUrl
                ?: app.pictures.pictureModel(recipeId, item?.recipe?.thumbnailUrl, savedPictures)
            // Always drawn from this one place, so it stays the same picture once the recipe has loaded.
            if (pictureUrl != null) {
                RecipePicture(
                    pictureUrl,
                    item?.recipe?.title.orEmpty(),
                    Modifier.fillMaxWidth().height(PictureHeight).then(opening.picture),
                    shape = RectangleShape,
                    fullSize = true,
                )
            }
            if (item == null) return@BoxWithConstraints
            val r = item.recipe
            val base = r.servings
            val current = servings ?: base
            if (tab == 1) KeepScreenOn() // cooking mode while the steps are shown
            // Only ticks of this recipe's current ingredients count; stale ones are dropped from the store.
            val ingredientIds = item.ingredients.map { it.id }
            val shownChecked = checked.filterTo(mutableSetOf()) { it in ingredientIds }
            LaunchedEffect(recipeId, ingredientIds) { checked = repo.pruneChecked(recipeId, ingredientIds) }

            val line = if (pictureUrl != null) (buttonsBottomPx - boxTopPx).coerceAtLeast(0) else 0
            val minTabHeight = with(density) {
                TabSwitchScroll.minTabContentHeight(viewportPx, line, tabsHeightPx, bottomPaddingPx).toDp()
            }
            // Scrolled into the list: the tabs go onto the line, in this same frame, before the new tab
            // is shown. Otherwise nothing moves. The minimum height keeps either position reachable.
            fun switchTab(new: Int) {
                if (new == tab) return
                val content = spots.content?.takeIf { it.isAttached }
                val tabs = spots.tabs?.takeIf { it.isAttached }
                if (content != null && tabs != null) {
                    val tabsTop = content.localPositionOf(tabs, Offset.Zero).y.roundToInt()
                    val target = TabSwitchScroll.scrollAfterTabSwitch(scroll.value, tabsTop, line)
                    if (target != scroll.value) scroll.dispatchRawDelta((target - scroll.value).toFloat())
                }
                tab = new
            }

            val sheet: @Composable (Boolean) -> Unit = { onPicture ->
                RecipeSheet(
                    details = item,
                    onSheet = onPicture,
                    tab = tab,
                    onTab = ::switchTab,
                    minTabHeight = minTabHeight,
                    onTabsPlaced = {
                        spots.tabs = it
                        tabsHeightPx = it.size.height
                    },
                    base = base,
                    current = current,
                    roll = roll,
                    onServings = {
                        roll = Motion.rollDirection(current, it)
                        servings = it
                    },
                    checked = shownChecked,
                    onToggle = { id -> checked = repo.toggleChecked(recipeId, id) },
                    onClearChecks = {
                        repo.clearChecked(recipeId)
                        checked = emptySet()
                    },
                    onCopy = { copyList(context, item, base, current) },
                    onOpenSource = { r.sourceUrl?.let { openUrl(context, it) } },
                    onPickCategories = { pickCategories = true },
                    reduce = reduce,
                )
            }
            val buttons: @Composable (Modifier) -> Unit = { modifier ->
                TopButtons(
                    modifier = modifier,
                    onBack = onBack,
                    onShare = { shareList(context, item, base, current) },
                    onEdit = onEdit,
                    onDelete = { confirmDelete = true },
                )
            }

            if (pictureUrl != null) {
                // The picture (drawn above) stays put; the sheet scrolls up over it, the buttons float on top.
                Column(
                    Modifier.fillMaxSize().then(opening.sheet)
                        .onSizeChanged { viewportPx = it.height }
                        .verticalScroll(scroll)
                        .onGloballyPositioned { spots.content = it },
                ) {
                    Spacer(Modifier.height(PictureHeight - SheetOverlap))
                    Column(Modifier.heightIn(min = viewport).padding(bottom = 32.dp + bottomInset)) { sheet(true) }
                }
                buttons(
                    Modifier.then(opening.buttons).statusBarsPadding().padding(12.dp)
                        .onGloballyPositioned { buttonsBottomPx = (it.positionInRoot().y + it.size.height).roundToInt() },
                )
            } else {
                // No picture: the buttons are a normal row, the content starts below them.
                Column(Modifier.fillMaxSize()) {
                    buttons(Modifier.statusBarsPadding().padding(12.dp))
                    Column(
                        Modifier.weight(1f)
                            .onSizeChanged { viewportPx = it.height }
                            .verticalScroll(scroll)
                            .onGloballyPositioned { spots.content = it }
                            .padding(bottom = 32.dp + bottomInset),
                    ) { sheet(false) }
                }
            }
        }
    }

    AnimatedDialog(value = if (confirmDelete) Unit else null, onDismissRequest = { confirmDelete = false }) {
        DialogCard(
            title = "Delete recipe?",
            text = { Text("This removes it from your library.") },
            confirmButton = {
                DialogButton("Delete", onClick = {
                    confirmDelete = false
                    // Back on Home the card shrinks away first; the recipe is deleted right after.
                    val after = if (Motion.extras(reduce)) Motion.RecipeOpen + Motion.Dialog else 0
                    Leaving.deleteRecipe(app, recipeId, after)
                    onDeleted()
                })
            },
            dismissButton = { DialogButton("Cancel", onClick = { confirmDelete = false }) },
        )
    }
    if (item != null) {
        CategoryPickerDialog(
            open = pickCategories,
            all = allCategories,
            selected = item.categories.map { it.id }.toSet(),
            onDismiss = { pickCategories = false },
            onConfirm = { ids ->
                pickCategories = false
                scope.launch { repo.setCategories(recipeId, ids) }
            },
            onCreate = { name, emoji -> scope.launch { repo.addCategory(name, emoji) } },
        )
    }
}

/**
 * Opening a recipe from its picture on Home, the one big moment (docs/design/MOTION.md), as one
 * movement over [Motion.RecipeOpen] with [Motion.Enter]:
 * - Home fades out in the first 100 ms (the nav host) while this screen's background fades in.
 * - The picture grows from the card's bounds into the header, its corners going square. Only its
 *   bounds change; it's the same full-size picture with the same centered crop the whole time.
 * - The sheet is drawn above the picture and moves with its bottom edge, so its rounded top is
 *   always visible, it never covers the title and there's never a gap. It fades in after Home has
 *   gone, so the two screens' content is never visible at once.
 * - The top buttons fade in at the end.
 * Back plays it in reverse. Not when Edit opens on top or closes again: then everything stays put.
 */
private class OpeningMotion(
    val origin: ScreenOrigin?,
    val background: Modifier,
    val picture: Modifier,
    val sheet: Modifier,
    val buttons: Modifier,
)

@Composable
private fun rememberOpeningMotion(recipeId: Long, scroll: ScrollState): OpeningMotion {
    val origin = LocalScreenOrigin.current
    val screen = LocalScreenScope.current
    if (origin == null || screen == null) return OpeningMotion(null, Modifier, Modifier, Modifier, Modifier)
    val coveredByEdit = LocalTopRoute.current == Routes.EDIT
    // After the first opening, coming back from Edit doesn't play it again.
    var arrived by rememberSaveable(recipeId) { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(Motion.RecipeOpen.toLong())
        arrived = true
    }
    // The picture: grows out of the card when opening (400 ms, the gentle in-and-out curve, so the
    // growth is spread evenly), shrinks back into it when going back (350 ms).
    val progress = screen.transition.animateFloat(
        {
            if (targetState == EnterExitState.Visible) Motion.tween(Motion.RecipeOpen, Motion.Gentle)
            else Motion.tween(Motion.RecipeClose, Motion.Standard)
        },
        label = "open",
    ) { state ->
        when (state) {
            EnterExitState.Visible -> 1f
            EnterExitState.PreEnter -> if (arrived) 1f else 0f
            EnterExitState.PostExit -> if (coveredByEdit) 1f else 0f
        }
    }
    // Going back, the sheet has its own movement: straight down off the screen (250 ms), done before
    // the picture lands. It no longer follows the picture back up into the card.
    val drop = screen.transition.animateFloat({ Motion.tween(Motion.SheetDrop, Motion.Exit) }, label = "drop") { state ->
        if (state == EnterExitState.PostExit && !coveredByEdit) 1f else 0f
    }
    val fade = Motion.Fade
    val enter = !arrived
    val exit = !coveredByEdit
    val pictureHeight = with(LocalDensity.current) { PictureHeight.toPx() }
    val sheetTop = with(LocalDensity.current) { (PictureHeight - SheetOverlap).toPx() }
    return with(screen) {
        OpeningMotion(
            origin = origin,
            // Opening, the mirror of going back: Home stays visible behind the recipe (Nav.kt keeps it),
            // and the background only switches on in the frame the picture has fully grown, the same
            // frame the opening ends and Home goes. Going back, it fades right away, so Home is behind
            // the recipe from the start. Turning around during the opening, it stays off.
            background = Modifier
                .graphicsLayer { alpha = if (enter && progress.value < 1f) 0f else 1f }
                .animateEnterExit(
                    enter = EnterTransition.None,
                    exit = if (exit) fadeOut(Motion.tween(Motion.Short, Motion.Exit)) else ExitTransition.None,
                ),
            picture = Modifier
                .layout { measurable, constraints ->
                    val full = Rect(0f, 0f, constraints.maxWidth.toFloat(), pictureHeight)
                    val r = RecipeOpening.picture(origin.bounds, full, progress.value)
                    val placeable = measurable.measure(
                        Constraints.fixed(r.width.roundToInt().coerceAtLeast(1), r.height.roundToInt().coerceAtLeast(1)),
                    )
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(r.left.roundToInt(), r.top.roundToInt()) }
                }
                .roundedClip { RecipeOpening.corner(origin.cornerPx, progress.value) },
            // Never fades, both ways: it slides as one opaque piece.
            sheet = Modifier
                .graphicsLayer {
                    val top = sheetTop - scroll.value
                    // Opening: up from just below the screen, on the picture's curve and time, so the two
                    // arrive together.
                    val opening = RecipeOpening.openingSheetOffset(progress.value, size.height, top)
                    translationY = if (screen.transition.targetState == EnterExitState.PostExit && exit) {
                        // Going back: straight down. Turned around before the opening was done: from
                        // wherever it was, never jumping up first.
                        val closing = RecipeOpening.closingSheetOffset(drop.value, size.height, top)
                        if (enter) max(opening, closing) else closing
                    } else {
                        opening
                    }
                },
            buttons = Modifier.animateEnterExit(
                enter = if (enter) fadeIn(Motion.tween(fade, delayMillis = Motion.RecipeOpen - fade)) else EnterTransition.None,
                exit = if (exit) fadeOut(Motion.tween(fade)) else ExitTransition.None,
            ),
        )
    }
}

/** Back on the left; share, edit and more on the right. Round 44 dp buttons in the surface color. */
@Composable
private fun TopButtons(modifier: Modifier, onBack: () -> Unit, onShare: () -> Unit, onEdit: () -> Unit, onDelete: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundIconButton(R.drawable.ic_back, "Back", onBack)
        Spacer(Modifier.weight(1f))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundIconButton(R.drawable.ic_share, "Share ingredients", onShare)
            RoundIconButton(R.drawable.ic_edit, "Edit recipe", onEdit)
            Box {
                RoundIconButton(R.drawable.ic_more, "More options", { menu = true })
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        leadingIcon = { CookIcon(R.drawable.ic_delete, null) },
                        onClick = { menu = false; onDelete() },
                    )
                }
            }
        }
    }
}

/**
 * A sheet row: the background color, so the picture behind it is hidden while scrolling. [modifier]
 * (usually the spacing above the row) goes inside the background, so no gap lets the picture through.
 */
@Composable
private fun SheetRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).then(modifier).padding(horizontal = SidePadding)) {
        content()
    }
}

@Composable
private fun RecipeSheet(
    details: RecipeWithDetails,
    onSheet: Boolean,
    tab: Int,
    onTab: (Int) -> Unit,
    minTabHeight: Dp,
    onTabsPlaced: (LayoutCoordinates) -> Unit,
    base: Int?,
    current: Int?,
    roll: Motion.Roll,
    onServings: (Int) -> Unit,
    checked: Set<Long>,
    onToggle: (Long) -> Unit,
    onClearChecks: () -> Unit,
    onCopy: () -> Unit,
    onOpenSource: () -> Unit,
    onPickCategories: () -> Unit,
    reduce: Boolean,
) {
    val r = details.recipe
    val top = if (onSheet) RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) else RectangleShape
    Column(
        Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.background, top)
            .padding(start = SidePadding, end = SidePadding, top = if (onSheet) 24.dp else 4.dp),
    ) {
        Text(r.title, style = MaterialTheme.typography.headlineLarge)
        MetaLine(details, onPickCategories)
    }
    if (r.sourceUrl != null) {
        SheetRow(Modifier.padding(top = 2.dp)) {
            LinkButton(
                text = "Open in ${UrlParser.platformLabel(r.platform)}",
                icon = R.drawable.ic_open_external,
                onClick = onOpenSource,
            )
        }
    }
    if (r.warnings.isNotEmpty()) {
        SheetRow(Modifier.padding(top = 8.dp)) { NoticeCard(r.warnings.joinToString("\n") { "• $it" }) }
    }
    SheetRow(Modifier.padding(top = 14.dp)) {
        SegmentedControl(
            selected = tab,
            labels = listOf("Ingredients (${details.ingredients.size})", "Steps (${r.steps.size})"),
            onSelect = onTab,
            modifier = Modifier.onGloballyPositioned(onTabsPlaced),
        )
    }
    run {
        // Switching tabs (the same motion as the category chips on Home, ContentSwitch): the old list
        // slides out to one side, the new one comes in from the other, in the direction of the tapped
        // tab. The steps arrive one after another.
        val shift = with(LocalDensity.current) { ContentSwitch.ShiftDp.dp.roundToPx() }
        AnimatedContent(
            targetState = tab,
            // The picture stays behind the sheet, and the rows (with their own backgrounds) slide and
            // fade during the switch. This background doesn't animate, so the picture never shows
            // through the tab content while it switches.
            // The minimum height keeps the page tall enough for either tab, so a switch to a shorter tab
            // never shortens it under the scroll position (that clamp was the jump, see TabSwitchScroll).
            // Short tabs get empty space in the background color at the end of the page.
            modifier = Modifier.fillMaxWidth().heightIn(min = minTabHeight).background(MaterialTheme.colorScheme.background),
            transitionSpec = { ContentSwitch.transform(Motion.slideDirection(initialState, targetState), shift) },
            label = "tab",
        ) { shown ->
            Column {
                if (shown == 0) {
                    SheetRow(Modifier.padding(top = 14.dp)) {
                        IngredientToolbar(current, roll, onServings, checked.size, onClearChecks, onCopy)
                    }
                    val ingredients = details.sortedIngredients
                    if (ingredients.isEmpty()) {
                        SheetRow(Modifier.padding(top = 16.dp)) { Text("No ingredients found. Tap edit to add them.") }
                    }
                    var lastSection: String? = null
                    ingredients.forEachIndexed { index, ing ->
                        if (ing.section != null && ing.section != lastSection) {
                            SheetRow(Modifier.padding(top = 16.dp)) {
                                Text(
                                    ing.section,
                                    Modifier.padding(bottom = 4.dp),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                        lastSection = ing.section
                        key(ing.id) {
                            SheetRow {
                                IngredientRow(
                                    ing = ing,
                                    shown = remember(ing, base, current) {
                                        IngredientFormatter.shown(ing.quantity, ing.unit, ing.note, base, current)
                                    },
                                    checked = ing.id in checked,
                                    onToggle = { onToggle(ing.id) },
                                    roll = roll,
                                    rollDelay = Motion.staggerDelay(index, reduce),
                                )
                            }
                        }
                    }
                } else {
                    SheetRow(Modifier.padding(top = 14.dp)) {
                        Text(
                            "The screen stays on while you cook.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (r.steps.isEmpty()) {
                        SheetRow(Modifier.padding(top = 16.dp)) {
                            Text("No steps found. Open the original video or tap edit to add them.")
                        }
                    }
                    r.steps.forEachIndexed { i, step ->
                        val delay = Motion.staggerDelay(i, reduce, Motion.StaggerSteps)
                        SheetRow(
                            Modifier.padding(top = if (i == 0) 14.dp else 18.dp).then(
                                if (delay > 0) {
                                    Modifier.animateEnterExit(enter = ContentSwitch.item(shift, delay), exit = ExitTransition.None)
                                } else Modifier,
                            ),
                        ) { StepRow(i + 1, step) }
                    }
                }
            }
        }
    }
}

/**
 * "Prep 10 min · Cook 15 min · author · Dinner, Pasta". Tapping the categories opens the picker.
 * When the categories don't fit next to the info, they move to their own line and the dot is left
 * out (see [MetaLineLayout]).
 */
@Composable
private fun MetaLine(item: RecipeWithDetails, onPickCategories: () -> Unit) {
    val r = item.recipe
    val info = RecipeSummary.detailLine(r.prepMinutes, r.cookMinutes, r.author)
    val categories = item.categories.joinToString(", ") { "${it.emoji} ${it.name}".trim() }
    val style = MaterialTheme.typography.bodyMedium
    val infoColor = MaterialTheme.colorScheme.onSurfaceVariant
    Layout(
        content = {
            if (info.isNotEmpty()) {
                Text(info, style = style, color = infoColor)
                // Decoration only: TalkBack shouldn't read out "dot".
                Text(" · ", Modifier.clearAndSetSemantics {}, style = style, color = infoColor)
            }
            Text(
                categories.ifEmpty { "Add to category" },
                Modifier.clip(MaterialTheme.shapes.extraSmall)
                    .clickable(onClickLabel = "Change categories", role = Role.Button, onClick = onPickCategories)
                    .minimumInteractiveComponentSize()
                    // Marks the top of the text, so the layout below can see how far down the
                    // 48 dp touch target puts it.
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        layout(placeable.width, placeable.height, mapOf(CategoriesTextTop to 0)) {
                            placeable.place(0, 0)
                        }
                    },
                style = style,
                fontWeight = if (categories.isEmpty()) FontWeight.Bold else null,
                color = if (categories.isEmpty()) MaterialTheme.colorScheme.primary else infoColor,
            )
        },
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
    ) { measurables, constraints ->
        val maxWidth = constraints.maxWidth
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        if (measurables.size == 1) {
            // No info: just the categories.
            val categoriesPlaceable = measurables[0].measure(loose)
            return@Layout layout(
                constraints.constrainWidth(maxWidth),
                constraints.constrainHeight(categoriesPlaceable.height),
            ) { categoriesPlaceable.placeRelative(0, 0) }
        }
        val (infoMeasurable, separatorMeasurable, categoriesMeasurable) = measurables
        val infoWidth = infoMeasurable.maxIntrinsicWidth(Constraints.Infinity)
        val separatorWidth = separatorMeasurable.maxIntrinsicWidth(Constraints.Infinity)
        val categoriesWidth = categoriesMeasurable.maxIntrinsicWidth(Constraints.Infinity)
        if (MetaLineLayout.fitsOnOneLine(infoWidth, separatorWidth, categoriesWidth, maxWidth)) {
            // One line: side by side, each centred vertically in the tallest child's height.
            val placeables = listOf(
                infoMeasurable.measure(loose.copy(maxWidth = infoWidth)),
                separatorMeasurable.measure(loose.copy(maxWidth = separatorWidth)),
                categoriesMeasurable.measure(loose.copy(maxWidth = categoriesWidth)),
            )
            val height = placeables.maxOf { it.height }
            layout(constraints.constrainWidth(maxWidth), constraints.constrainHeight(height)) {
                var x = 0
                placeables.forEach {
                    it.placeRelative(x, (height - it.height) / 2)
                    x += it.width
                }
            }
        } else {
            // Two lines: info on top (wrapping inside itself if it's very long), categories below,
            // and no separator at all. The categories move up by the empty space above their text,
            // so the gap looks like a normal line gap. Their touch target then overlaps the bottom
            // of the info, and they're placed last so it stays on top.
            val infoPlaceable = infoMeasurable.measure(loose)
            val categoriesPlaceable = categoriesMeasurable.measure(loose)
            val lines = MetaLineLayout.twoLines(
                infoHeight = infoPlaceable.height,
                categoriesHeight = categoriesPlaceable.height,
                slackAbove = categoriesPlaceable[CategoriesTextTop],
            )
            layout(constraints.constrainWidth(maxWidth), constraints.constrainHeight(lines.height)) {
                infoPlaceable.placeRelative(0, 0)
                categoriesPlaceable.placeRelative(0, lines.categoriesY)
            }
        }
    }
}

/** The top of the categories text inside its 48 dp touch target (see [MetaLine]). */
private val CategoriesTextTop = HorizontalAlignmentLine(::min)

@Composable
private fun IngredientToolbar(
    servings: Int?,
    roll: Motion.Roll,
    onServings: (Int) -> Unit,
    checkedCount: Int,
    onClearChecks: () -> Unit,
    onCopy: () -> Unit,
) {
    Column {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (servings != null) {
                val stepper = MaterialTheme.colorScheme.primaryContainer
                val onStepper = MaterialTheme.colorScheme.onPrimaryContainer
                RoundIconButton(
                    R.drawable.ic_remove, "Fewer servings", { if (servings > 1) onServings(servings - 1) },
                    enabled = servings > 1, container = stepper, content = onStepper,
                )
                val label = "$servings ${if (servings == 1) "serving" else "servings"}"
                // The number rolls like a counter: up when it grows, down when it shrinks.
                Row(
                    Modifier.widthIn(min = 86.dp).padding(horizontal = 6.dp).clearAndSetSemantics { contentDescription = label },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RollingText("$servings", roll, MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                    Text(
                        if (servings == 1) " serving" else " servings",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                RoundIconButton(R.drawable.ic_add, "More servings", { onServings(servings + 1) }, container = stepper, content = onStepper)
            } else {
                Text("Servings not stated", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            AnimatedVisibility(
                visible = checkedCount > 0,
                enter = fadeIn(Motion.tween(Motion.Short)) + scaleIn(Motion.pop()),
                exit = fadeOut(Motion.tween(Motion.Short)) + scaleOut(Motion.tween(Motion.Short)),
                label = "uncheck",
            ) {
                CookTextButton("Uncheck", onClick = onClearChecks)
            }
            CookIconButton(onClick = onCopy) { CookIcon(R.drawable.ic_copy, "Copy ingredients") }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** How much of the room next to the checkbox the amount can take. */
private const val AMOUNT_SHARE = 0.55f

/**
 * Checkbox, name (note below), amount on the right in bold. Checking it is the calm kind of motion:
 * the box fills and the tick draws (Material's checkbox), a line runs through the name and the
 * amount, and they turn grey. No bounce. Unchecking plays it backwards. The amount rolls when the
 * servings change ([roll], [rollDelay]).
 */
@Composable
private fun IngredientRow(
    ing: IngredientEntity,
    shown: IngredientFormatter.Shown,
    checked: Boolean,
    onToggle: () -> Unit,
    roll: Motion.Roll,
    rollDelay: Int,
) {
    val strike = animateFloatAsState(if (checked) 1f else 0f, Motion.tween(Motion.Medium, Motion.Standard), label = "strike")
    val color = lerp(MaterialTheme.colorScheme.onSurface, MaterialTheme.colorScheme.onSurfaceVariant, strike.value)
    val nameLayout = remember { arrayOfNulls<TextLayoutResult>(1) }
    val amountLayout = remember { arrayOfNulls<TextLayoutResult>(1) }
    val lineColor = { color }
    Column {
        Row(
            Modifier.fillMaxWidth()
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
                .heightIn(min = 52.dp)
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Column(Modifier.weight(1f)) {
                Text(
                    ing.name,
                    Modifier.strikeThrough({ strike.value }, lineColor, { nameLayout[0] }),
                    style = MaterialTheme.typography.bodyLarge,
                    color = color,
                    onTextLayout = { nameLayout[0] = it },
                )
                if (shown.note != null) {
                    Text(shown.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (shown.amount.isNotEmpty()) {
                RollingText(
                    shown.amount,
                    roll,
                    MaterialTheme.typography.labelLarge,
                    Modifier
                        // The name keeps its room: with a large font, a long amount wraps instead.
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints.copy(maxWidth = (constraints.maxWidth * AMOUNT_SHARE).toInt()))
                            // Wrapped text is as wide as it was allowed to be. It only needs its longest line.
                            val lines = amountLayout[0]?.takeIf { it.lineCount > 1 }
                            val unused = lines?.let { l -> (0 until l.lineCount).minOf { l.getLineLeft(it) }.toInt() } ?: 0
                            val width = (placeable.width - unused).coerceIn(0, placeable.width)
                            layout(width, placeable.height) { placeable.place(width - placeable.width, 0) }
                        }
                        .then(
                            if (shown.spoken == shown.amount) Modifier
                            else Modifier.clearAndSetSemantics { text = AnnotatedString(shown.spoken) },
                        )
                        .strikeThrough({ strike.value }, lineColor, { amountLayout[0]?.takeIf { it.lineCount > 1 } }),
                    delayMillis = rollDelay,
                    color = color,
                    textAlign = TextAlign.End,
                    onTextLayout = { amountLayout[0] = it },
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun StepRow(n: Int, text: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(
            Modifier.size(32.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text("$n", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Text(text, Modifier.weight(1f).padding(top = 3.dp), style = MaterialTheme.typography.stepText)
    }
}

/** Keep the screen awake while the Steps tab is visible (cooking mode). */
@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

private fun ingredientText(item: RecipeWithDetails, base: Int?, current: Int?): String = buildString {
    append(item.recipe.title)
    current?.let { append(" ($it servings)") }
    append("\n")
    var section: String? = null
    item.sortedIngredients.forEach { ing ->
        if (ing.section != null && ing.section != section) append("\n").append(ing.section).append(":\n")
        section = ing.section
        append("• ").append(IngredientFormatter.line(ing.quantity, ing.unit, ing.name, ing.note, base, current)).append("\n")
    }
}

private fun copyList(context: Context, item: RecipeWithDetails, base: Int?, current: Int?) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("Ingredients", ingredientText(item, base, current)))
    Toast.makeText(context, "Ingredients copied", Toast.LENGTH_SHORT).show()
}

private fun shareList(context: Context, item: RecipeWithDetails, base: Int?, current: Int?) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, ingredientText(item, base, current))
    }
    context.startActivity(Intent.createChooser(send, "Share ingredients"))
}

private fun openUrl(context: Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

/**
 * Clips to a rounded rectangle whose corner radius (px) may change every frame (read while drawing).
 * It clips the same way as Modifier.clip with a RoundedCornerShape, which the card's picture on Home
 * uses, so when the picture lands in its card the corners match to the pixel.
 */
private fun Modifier.roundedClip(radiusPx: () -> Float): Modifier = graphicsLayer {
    val r = radiusPx()
    shape = if (r > 0f) RoundedCornerShape(r) else RectangleShape
    clip = true
}

/** The live positions of the scrolling page and the tabs, read when a tab is tapped. Not state: nothing redraws from it. */
private class TabSpots {
    var content: LayoutCoordinates? = null
    var tabs: LayoutCoordinates? = null
}
