package com.sabri.recipes.ui.categories

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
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
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import com.sabri.recipes.ui.theme.ScrollLatch
import kotlinx.coroutines.launch

@Composable
fun CategoriesScreen(onBack: () -> Unit) {
    val app = appContainer()
    val repo = app.repository
    val categories by remember { repo.observeCategories() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val reduce = LocalReduceMotion.current
    val density = LocalDensity.current
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }

    // "New category" shrinks after scrolling down 48 dp and grows after scrolling up 48 dp or at the top.
    val list = rememberLazyListState()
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
    LaunchedEffect(list) {
        snapshotFlow { list.canScrollBackward }.collect { canScrollUp ->
            if (!canScrollUp) latch.atTop()?.let { fabExpanded = it }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { CookTopBar("Categories", onBack) },
        floatingActionButton = {
            CookFab(
                text = "New category",
                icon = R.drawable.ic_add,
                onClick = { creating = true },
                expanded = fabExpanded,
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
                val gone by animateFloatAsState(
                    if (c.id in Leaving.categories) 1f else 0f,
                    Motion.tween(Motion.Dialog, Motion.Exit),
                    label = "gone",
                )
                Column(
                    Modifier
                        // Rows move to their new place after a move or a delete.
                        .animateItem(fadeInSpec = null, placementSpec = Motion.tween(Motion.Screen, Motion.Standard), fadeOutSpec = null)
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
                                .clickable(onClickLabel = "Rename", role = Role.Button) { editing = c }
                                .heightIn(min = 48.dp)
                                .padding(vertical = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        CookIconButton(
                            onClick = { scope.launch { swap(repo, categories, index, index - 1) } },
                            enabled = index > 0,
                        ) { CookIcon(R.drawable.ic_chevron_up, "Move ${c.name} up") }
                        CookIconButton(
                            onClick = { scope.launch { swap(repo, categories, index, index + 1) } },
                            enabled = index < categories.lastIndex,
                        ) { CookIcon(R.drawable.ic_chevron_down, "Move ${c.name} down") }
                        CookIconButton(
                            onClick = { deleting = c },
                        ) { CookIcon(R.drawable.ic_delete, "Delete ${c.name}") }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }

    AnimatedDialog(value = if (creating) Unit else null, onDismissRequest = { creating = false }) {
        CategoryEditDialog(
            title = "New category",
            initial = null,
            onDismiss = { creating = false },
            onSave = { name, emoji -> creating = false; scope.launch { repo.addCategory(name, emoji) } },
        )
    }
    AnimatedDialog(value = editing, onDismissRequest = { editing = null }) { c ->
        CategoryEditDialog(
            title = "Rename category",
            initial = c,
            onDismiss = { editing = null },
            onSave = { name, emoji -> editing = null; scope.launch { repo.updateCategory(c.copy(name = name.trim(), emoji = emoji.trim())) } },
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

/** Multi-select dialog used on the recipe screen, shown while [open]; can also create a category inline. */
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
