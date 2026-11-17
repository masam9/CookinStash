package com.sabri.recipes.ui.categories

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.sabri.recipes.R
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.db.CategoryEntity
import com.sabri.recipes.ui.Leaving
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.components.AnimatedDialog
import com.sabri.recipes.ui.components.CookFab
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookIconButton
import com.sabri.recipes.ui.components.CookTopBar
import com.sabri.recipes.ui.components.DialogButton
import com.sabri.recipes.ui.components.DialogCard
import com.sabri.recipes.ui.components.LabeledField
import com.sabri.recipes.ui.components.dialogOrigin
import com.sabri.recipes.ui.components.rememberDialogOrigin
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CategoriesScreen(onBack: () -> Unit) {
    val app = appContainer()
    val repo = app.repository
    val categories by remember { repo.observeCategories() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val reduce = LocalReduceMotion.current
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }
    var dialogFrom by remember { mutableStateOf<Offset?>(null) }
    // The row that was just moved: it lifts while it travels, then settles.
    var moving by remember { mutableStateOf<Long?>(null) }
    val fab = rememberDialogOrigin()

    val list = rememberLazyListState()
    var scrollingUp by remember { mutableStateOf(true) }
    val scrollWatcher = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -1f) scrollingUp = false else if (available.y > 1f) scrollingUp = true
                return Offset.Zero
            }
        }
    }

    fun move(c: CategoryEntity, from: Int, to: Int) {
        moving = c.id
        scope.launch {
            swap(repo, categories, from, to)
            delay(Motion.Long.toLong())
            if (moving == c.id) moving = null
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { CookTopBar("Categories", onBack) },
        floatingActionButton = {
            CookFab(
                text = "New category",
                icon = R.drawable.ic_add,
                onClick = {
                    dialogFrom = fab.center()
                    creating = true
                },
                expanded = scrollingUp || !list.canScrollBackward,
                modifier = Modifier.dialogOrigin(fab),
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize().nestedScroll(scrollWatcher),
            state = list,
            contentPadding = PaddingValues(bottom = 96.dp), // room for the FAB
        ) {
            item(key = "hint") {
                Column {
                    Text(
                        "Tap a name to rename it.",
                        Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
            itemsIndexed(categories, key = { _, c -> c.id }) { index, c ->
                val name = "${c.emoji} ${c.name}".trim()
                val nameOrigin = rememberDialogOrigin()
                val deleteOrigin = rememberDialogOrigin()
                val lifted = moving == c.id
                val lift by animateFloatAsState(if (lifted) 1f else 0f, Motion.popOrTween(reduce), label = "lift")
                val gone by animateFloatAsState(
                    if (c.id in Leaving.categories) 1f else 0f,
                    Motion.tween(Motion.Medium, Motion.Exit),
                    label = "gone",
                )
                val raised = MaterialTheme.colorScheme.surface
                Column(
                    Modifier
                        // Rows travel to their new place; after a move or a delete they settle with a pop.
                        .animateItem(fadeInSpec = Motion.tween(Motion.Medium), placementSpec = Motion.pop(), fadeOutSpec = null)
                        .zIndex(if (lifted) 1f else 0f)
                        .graphicsLayer {
                            val l = if (Motion.extras(reduce)) lift else 0f
                            // A moved row lifts: a bit bigger, with a shadow. A deleted one shrinks
                            // toward its center and drops out.
                            val scale = (1f + 0.03f * l) * (1f - 0.4f * gone)
                            scaleX = scale
                            scaleY = scale
                            shadowElevation = 8.dp.toPx() * l.coerceIn(0f, 1f)
                            shape = RoundedCornerShape(12.dp)
                            alpha = 1f - gone
                            translationY = gone * 16.dp.toPx()
                        }
                        .drawBehind {
                            if (lift > 0f) drawRoundRect(raised.copy(alpha = lift.coerceIn(0f, 1f)), cornerRadius = CornerRadius(12.dp.toPx()))
                        },
                ) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 20.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            name,
                            Modifier.weight(1f)
                                .dialogOrigin(nameOrigin)
                                .clickable(onClickLabel = "Rename", role = Role.Button) {
                                    dialogFrom = nameOrigin.center()
                                    editing = c
                                }
                                .heightIn(min = 48.dp)
                                .padding(vertical = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        CookIconButton(
                            onClick = { move(c, index, index - 1) },
                            enabled = index > 0,
                        ) { CookIcon(R.drawable.ic_chevron_up, "Move ${c.name} up") }
                        CookIconButton(
                            onClick = { move(c, index, index + 1) },
                            enabled = index < categories.lastIndex,
                        ) { CookIcon(R.drawable.ic_chevron_down, "Move ${c.name} down") }
                        CookIconButton(
                            onClick = {
                                dialogFrom = deleteOrigin.center()
                                deleting = c
                            },
                            modifier = Modifier.dialogOrigin(deleteOrigin),
                        ) { CookIcon(R.drawable.ic_delete, "Delete ${c.name}") }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }

    AnimatedDialog(value = if (creating) Unit else null, onDismissRequest = { creating = false }, from = dialogFrom) {
        CategoryEditDialog(
            title = "New category",
            initial = null,
            onDismiss = { creating = false },
            onSave = { name, emoji -> creating = false; scope.launch { repo.addCategory(name, emoji) } },
        )
    }
    AnimatedDialog(value = editing, onDismissRequest = { editing = null }, from = dialogFrom) { c ->
        CategoryEditDialog(
            title = "Rename category",
            initial = c,
            onDismiss = { editing = null },
            onSave = { name, emoji -> editing = null; scope.launch { repo.updateCategory(c.copy(name = name.trim(), emoji = emoji.trim())) } },
        )
    }
    AnimatedDialog(value = deleting, onDismissRequest = { deleting = null }, from = dialogFrom) { c ->
        DialogCard(
            title = "Delete “${c.name}”?",
            text = { Text("Recipes in it stay in your library.") },
            confirmButton = {
                DialogButton("Delete", onClick = {
                    deleting = null
                    Leaving.deleteCategory(app, c, if (Motion.extras(reduce)) Motion.Medium else 0)
                })
            },
            dismissButton = { DialogButton("Cancel", onClick = { deleting = null }) },
        )
    }
}

/** Rewrites sortOrder for the whole list after swapping two neighbours. */
private suspend fun swap(repo: RecipeRepository, list: List<CategoryEntity>, a: Int, b: Int) {
    if (b !in list.indices) return
    val reordered = list.toMutableList().apply { add(b, removeAt(a)) }
    reordered.forEachIndexed { i, c -> if (c.sortOrder != i) repo.updateCategory(c.copy(sortOrder = i)) }
}

/** The new / rename dialog's card; shown inside an [AnimatedDialog]. */
@Composable
private fun CategoryEditDialog(title: String, initial: CategoryEntity?, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var emoji by remember { mutableStateOf(initial?.emoji.orEmpty()) }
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
                    container = MaterialTheme.colorScheme.background,
                )
            }
        },
        confirmButton = { DialogButton("Save", onClick = { onSave(name, emoji) }, enabled = name.isNotBlank()) },
        dismissButton = { DialogButton("Cancel", onClick = onDismiss) },
    )
}

/**
 * Multi-select dialog used on the recipe screen; can also create a category inline. It grows out of
 * [from] while [open] and shrinks back into it when closed.
 */
@Composable
fun CategoryPickerDialog(
    open: Boolean,
    from: Offset?,
    all: List<CategoryEntity>,
    selected: Set<Long>,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit,
    onCreate: (String, String) -> Unit,
) {
    AnimatedDialog(value = if (open) selected else null, onDismissRequest = onDismiss, from = from) { start ->
        var picked by remember { mutableStateOf(start) }
        var newName by remember { mutableStateOf("") }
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
                    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                        LabeledField(
                            label = "New category",
                            value = newName,
                            onValueChange = { newName = it },
                            modifier = Modifier.weight(1f),
                            placeholder = "For example: Soup",
                            container = MaterialTheme.colorScheme.background,
                        )
                        Box(Modifier.padding(start = 4.dp, bottom = 4.dp)) {
                            DialogButton("Add", onClick = { onCreate(newName, ""); newName = "" }, enabled = newName.isNotBlank())
                        }
                    }
                }
            },
            confirmButton = { DialogButton("Done", onClick = { onConfirm(picked) }) },
            dismissButton = { DialogButton("Cancel", onClick = onDismiss) },
        )
    }
}
