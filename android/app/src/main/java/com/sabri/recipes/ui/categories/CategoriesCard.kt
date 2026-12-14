package com.sabri.recipes.ui.categories

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sabri.recipes.R
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.db.CategoryEntity
import com.sabri.recipes.domain.CategoryName
import com.sabri.recipes.domain.CategoryNames
import com.sabri.recipes.ui.Leaving
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.cards.CardArrival
import com.sabri.recipes.ui.cards.CardGeometry
import com.sabri.recipes.ui.cards.CardTitle
import com.sabri.recipes.ui.cards.arrive
import com.sabri.recipes.ui.components.AnimatedDialog
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookIconButton
import com.sabri.recipes.ui.components.DialogButton
import com.sabri.recipes.ui.components.DialogCard
import com.sabri.recipes.ui.components.LabeledField
import com.sabri.recipes.ui.components.rememberPress
import com.sabri.recipes.ui.components.squish
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import kotlin.math.max
import kotlinx.coroutines.launch

/**
 * Categories as a glass card over Home (HomeCardsHost) that drops down out of the tag button: the
 * title, the rows with up, down and delete, and "New category" at the bottom right. With many
 * categories the card stops above the bottom bar and the list scrolls inside it. The new, rename and
 * delete dialogs open above the card. [title] gets the focus when the card opens; [arrival] makes the
 * blocks rise in one after another.
 */
@Composable
fun CategoriesCard(title: FocusRequester, arrival: CardArrival?) {
    val app = appContainer()
    val repo = app.repository
    // Null until the first list is there, so "No categories yet" never shows for a moment.
    val categories by remember { repo.observeCategories() }.collectAsState(initial = null)
    val scope = rememberCoroutineScope()
    val reduce = LocalReduceMotion.current
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }
    val listState = rememberLazyListState()
    // The list grows and shrinks with its rows (a new one, a deleted one), as the rows move.
    val listSize = Modifier.animateContentSize(Motion.tween(Motion.Screen, Motion.Standard))

    val list = categories
    val header: @Composable () -> Unit = { Header(title, hint = !list.isNullOrEmpty(), arrival) }
    val footer: @Composable () -> Unit = {
        NewCategoryButton(onClick = { creating = true }, modifier = Modifier.arrive(arrival, 2 + (list?.size ?: 0)))
    }
    val rows: LazyListScope.(List<CategoryEntity>) -> Unit = { all ->
        categoryRows(
            all = all,
            arrival = arrival,
            onRename = { editing = it },
            onMove = { from, to -> scope.launch { swap(repo, all, from, to) } },
            onDelete = { deleting = it },
        )
    }

    BoxWithConstraints {
        if (CardGeometry.categoriesKeepsEnds(maxHeight.value, LocalDensity.current.fontScale)) {
            // The title stays at the top and "New category" at the bottom; only the list scrolls.
            Column {
                header()
                if (list != null) {
                    LazyColumn(Modifier.weight(1f, fill = false).then(listSize), state = listState) { rows(list) }
                    footer()
                }
            }
        } else {
            // Little room (landscape, a very large font): everything scrolls together.
            LazyColumn(listSize, state = listState) {
                item(key = "header") { header() }
                if (list != null) {
                    rows(list)
                    item(key = "footer") { footer() }
                }
            }
        }
    }

    // The dialogs don't let a taken name through. Should the database still refuse one, the dialog
    // stays open with what was typed instead of closing as if it had worked.
    AnimatedDialog(value = if (creating) Unit else null, onDismissRequest = { creating = false }) {
        CategoryEditDialog(
            title = "New category",
            initial = null,
            all = list.orEmpty(),
            onDismiss = { creating = false },
            onSave = { name, emoji -> scope.launch { if (repo.addCategory(name, emoji) != -1L) creating = false } },
        )
    }
    AnimatedDialog(value = editing, onDismissRequest = { editing = null }) { c ->
        CategoryEditDialog(
            title = "Rename category",
            initial = c,
            all = list.orEmpty(),
            onDismiss = { editing = null },
            onSave = { name, emoji -> scope.launch { if (repo.renameCategory(c, name, emoji)) editing = null } },
        )
    }
    AnimatedDialog(value = deleting, onDismissRequest = { deleting = null }) { c ->
        DialogCard(
            title = "Delete “${c.name}”?",
            text = { Text("Recipes in it stay in your library.") },
            confirmButton = {
                DialogButton("Delete", onClick = {
                    deleting = null
                    Leaving.deleteCategory(app, c, if (Motion.extras(reduce)) Motion.Dialog else 0)
                })
            },
            dismissButton = { DialogButton("Cancel", onClick = { deleting = null }) },
        )
    }
}

/** "Categories" with "Tap a name to rename it." ([hint]) next to it, or below it when it doesn't fit; then a divider. */
@Composable
private fun Header(title: FocusRequester, hint: Boolean, arrival: CardArrival?) {
    Column {
        TitleAndHint(
            title = { CardTitle("Categories", title, Modifier.arrive(arrival, 0)) },
            hint = if (!hint) null else {
                {
                    Text(
                        "Tap a name to rename it.",
                        Modifier.arrive(arrival, 1),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/**
 * [title] with [hint] at the other end of its line, on the same baseline. When the hint doesn't fit
 * there (a narrow screen, a large font), it goes below the title, as wide as it needs.
 */
@Composable
private fun TitleAndHint(title: @Composable () -> Unit, hint: (@Composable () -> Unit)?, modifier: Modifier = Modifier) {
    Layout(content = { title(); hint?.invoke() }, modifier = modifier) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val titlePlaceable = measurables[0].measure(loose)
        val hintMeasurable = measurables.getOrNull(1)
            ?: return@Layout layout(constraints.maxWidth, titlePlaceable.height) { titlePlaceable.placeRelative(0, 0) }
        val room = constraints.maxWidth - titlePlaceable.width - TitleHintGap.roundToPx()
        if (room > 0 && hintMeasurable.maxIntrinsicWidth(titlePlaceable.height) <= room) {
            val hintPlaceable = hintMeasurable.measure(loose.copy(maxWidth = room))
            val titleBaseline = titlePlaceable[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: titlePlaceable.height
            val hintBaseline = hintPlaceable[FirstBaseline].takeIf { it != AlignmentLine.Unspecified } ?: hintPlaceable.height
            val shift = titleBaseline - hintBaseline
            val titleY = maxOf(0, -shift)
            val hintY = titleY + shift
            val height = maxOf(titleY + titlePlaceable.height, hintY + hintPlaceable.height)
            layout(constraints.maxWidth, height) {
                titlePlaceable.placeRelative(0, titleY)
                hintPlaceable.placeRelative(constraints.maxWidth - hintPlaceable.width, hintY)
            }
        } else {
            val hintPlaceable = hintMeasurable.measure(loose)
            val hintY = titlePlaceable.height + TitleHintBelow.roundToPx()
            layout(constraints.maxWidth, hintY + hintPlaceable.height) {
                titlePlaceable.placeRelative(0, 0)
                hintPlaceable.placeRelative(0, hintY)
            }
        }
    }
}

private val TitleHintGap = 12.dp
private val TitleHintBelow = 4.dp

/**
 * The categories, each a row with its name (tap to rename), up, down and delete. Rows move to their
 * new place after a move or a delete; a deleted row shrinks to 90 % and fades out first.
 */
private fun LazyListScope.categoryRows(
    all: List<CategoryEntity>,
    arrival: CardArrival?,
    onRename: (CategoryEntity) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onDelete: (CategoryEntity) -> Unit,
) {
    if (all.isEmpty()) {
        item(key = "empty") {
            Text(
                "No categories yet.",
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp).arrive(arrival, 1),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        return
    }
    itemsIndexed(all, key = { _, c -> c.id }) { index, c ->
        val name = "${c.emoji} ${c.name}".trim()
        val gone by animateFloatAsState(
            if (c.id in Leaving.categories) 1f else 0f,
            Motion.tween(Motion.Dialog, Motion.Exit),
            label = "gone",
        )
        Column(
            Modifier
                // Rows move to their new place after a move or a delete.
                .animateItem(fadeInSpec = null, placementSpec = Motion.tween(Motion.Screen, Motion.Standard), fadeOutSpec = null)
                .arrive(arrival, 2 + index)
                .graphicsLayer {
                    // A deleted row shrinks to 90 % and fades out.
                    scaleX = 1f - 0.1f * gone
                    scaleY = 1f - 0.1f * gone
                    alpha = 1f - gone
                },
        ) {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 20.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    name,
                    Modifier.weight(1f)
                        .clickable(onClickLabel = "Rename", role = Role.Button) { onRename(c) }
                        .heightIn(min = 48.dp)
                        .padding(vertical = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                )
                CookIconButton(
                    onClick = { onMove(index, index - 1) },
                    enabled = index > 0,
                ) { CookIcon(R.drawable.ic_chevron_up, "Move ${c.name} up") }
                CookIconButton(
                    onClick = { onMove(index, index + 1) },
                    enabled = index < all.lastIndex,
                ) { CookIcon(R.drawable.ic_chevron_down, "Move ${c.name} down") }
                CookIconButton(
                    onClick = { onDelete(c) },
                ) { CookIcon(R.drawable.ic_delete, "Delete ${c.name}") }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
    }
}

/** "New category": the green button at the bottom right of the card, 48 dp high. */
@Composable
private fun NewCategoryButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.End,
    ) {
        val press = rememberPress()
        Button(
            onClick = onClick,
            modifier = Modifier.squish(press).heightIn(min = 48.dp),
            shape = CircleShape,
            contentPadding = PaddingValues(start = 16.dp, end = 20.dp),
            interactionSource = press,
        ) {
            CookIcon(R.drawable.ic_add, null, size = 20.dp)
            Spacer(Modifier.width(8.dp))
            Text("New category", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** Rewrites sortOrder for the whole list after swapping two neighbours. */
private suspend fun swap(repo: RecipeRepository, list: List<CategoryEntity>, a: Int, b: Int) {
    if (b !in list.indices) return
    val reordered = list.toMutableList().apply { add(b, removeAt(a)) }
    reordered.forEachIndexed { i, c -> if (c.sortOrder != i) repo.updateCategory(c.copy(sortOrder = i)) }
}

/**
 * The new / rename dialog's card; shown inside an [AnimatedDialog]. While another category in [all]
 * already has the name (see [CategoryNames.isTaken]), a line under the field says so and Save is off.
 * It updates as you type. The line's space is always kept, so the dialog never moves.
 */
@Composable
private fun CategoryEditDialog(
    title: String,
    initial: CategoryEntity?,
    all: List<CategoryEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var emoji by remember { mutableStateOf(initial?.emoji.orEmpty()) }
    // The names as they were when the dialog opened. Right after Save the new name is in the list,
    // and the dialog shouldn't call it taken while it fades out.
    val others = remember { all.map { it.toName() } }
    val taken = CategoryNames.isTaken(name, others, initial?.toName())
    DialogCard(
        title = title,
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField(
                    "Emoji", emoji, { emoji = it.take(4) }, Modifier.width(80.dp),
                    container = MaterialTheme.colorScheme.background,
                )
                LabeledField(
                    "Name", name, { name = it }, Modifier.weight(1f),
                    isError = taken,
                    container = MaterialTheme.colorScheme.background,
                    steadyHelper = "Name already taken",
                    steadyHelperShown = taken,
                )
            }
        },
        confirmButton = { DialogButton("Save", onClick = { onSave(name, emoji) }, enabled = name.isNotBlank() && !taken) },
        dismissButton = { DialogButton("Cancel", onClick = onDismiss) },
    )
}

/**
 * Multi-select dialog used on the recipe screen, shown while [open]; can also create a category inline.
 * "Add" with a name that's already in the list ticks that category instead of making a second one.
 */
@Composable
fun CategoryPickerDialog(
    open: Boolean,
    all: List<CategoryEntity>,
    selected: Set<Long>,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit,
    onCreate: (String, String) -> Unit,
) {
    AnimatedDialog(value = if (open) selected else null, onDismissRequest = onDismiss) { start ->
        var picked by remember { mutableStateOf(start) }
        var newName by remember { mutableStateOf("") }
        val existing = CategoryNames.existingId(newName, all.map { it.toName() })
        DialogCard(
            title = "Categories",
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    all.forEach { c ->
                        Row(
                            Modifier.fillMaxWidth()
                                .toggleable(value = c.id in picked, role = Role.Checkbox) {
                                    picked = if (c.id in picked) picked - c.id else picked + c.id
                                }
                                .heightIn(min = 48.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Checkbox(checked = c.id in picked, onCheckedChange = null)
                            Text("${c.emoji} ${c.name}".trim(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    // "Add" sits next to the field, not next to the line that's always kept under it.
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                        LabeledField(
                            label = "New category",
                            value = newName,
                            onValueChange = { newName = it },
                            modifier = Modifier.weight(1f).alignBy(FieldBottom),
                            fieldModifier = Modifier.layout { measurable, constraints ->
                                val field = measurable.measure(constraints)
                                layout(field.width, field.height, mapOf<AlignmentLine, Int>(FieldBottom to field.height)) {
                                    field.placeRelative(0, 0)
                                }
                            },
                            placeholder = "For example: Soup",
                            container = MaterialTheme.colorScheme.background,
                            steadyHelper = "Already in the list. Add ticks it.",
                            steadyHelperShown = existing != null,
                        )
                        Box(Modifier.alignBy { it.measuredHeight }.padding(start = 4.dp, bottom = 4.dp)) {
                            DialogButton(
                                "Add",
                                onClick = {
                                    if (existing != null) picked = picked + existing else onCreate(newName, "")
                                    newName = ""
                                },
                                enabled = newName.isNotBlank(),
                            )
                        }
                    }
                }
            },
            confirmButton = { DialogButton("Done", onClick = { onConfirm(picked) }) },
            dismissButton = { DialogButton("Cancel", onClick = onDismiss) },
        )
    }
}

/** The bottom edge of the picker's "New category" field, without the line under it. */
private val FieldBottom = HorizontalAlignmentLine(::max)

private fun CategoryEntity.toName() = CategoryName(id, name)
