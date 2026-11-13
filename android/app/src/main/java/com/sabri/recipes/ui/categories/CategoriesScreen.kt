package com.sabri.recipes.ui.categories

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.sabri.recipes.R
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.db.CategoryEntity
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookTopBar
import com.sabri.recipes.ui.components.LabeledField
import kotlinx.coroutines.launch

@Composable
fun CategoriesScreen(onBack: () -> Unit) {
    val repo = appContainer().repository
    val categories by remember { repo.observeCategories() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = { CookTopBar("Categories", onBack) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { creating = true },
                icon = { CookIcon(R.drawable.ic_add, null) },
                text = { Text("New category", style = MaterialTheme.typography.labelLarge) },
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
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
                Column {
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
                        IconButton(
                            onClick = { scope.launch { swap(repo, categories, index, index - 1) } },
                            enabled = index > 0,
                        ) { CookIcon(R.drawable.ic_chevron_up, "Move ${c.name} up") }
                        IconButton(
                            onClick = { scope.launch { swap(repo, categories, index, index + 1) } },
                            enabled = index < categories.lastIndex,
                        ) { CookIcon(R.drawable.ic_chevron_down, "Move ${c.name} down") }
                        IconButton(onClick = { deleting = c }) { CookIcon(R.drawable.ic_delete, "Delete ${c.name}") }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }

    if (creating) {
        CategoryEditDialog(
            title = "New category",
            initial = null,
            onDismiss = { creating = false },
            onSave = { name, emoji -> creating = false; scope.launch { repo.addCategory(name, emoji) } },
        )
    }
    editing?.let { c ->
        CategoryEditDialog(
            title = "Rename category",
            initial = c,
            onDismiss = { editing = null },
            onSave = { name, emoji -> editing = null; scope.launch { repo.updateCategory(c.copy(name = name.trim(), emoji = emoji.trim())) } },
        )
    }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete “${c.name}”?") },
            text = { Text("Recipes in it stay in your library.") },
            confirmButton = { TextButton(onClick = { deleting = null; scope.launch { repo.deleteCategory(c) } }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

/** Rewrites sortOrder for the whole list after swapping two neighbours. */
private suspend fun swap(repo: RecipeRepository, list: List<CategoryEntity>, a: Int, b: Int) {
    if (b !in list.indices) return
    val reordered = list.toMutableList().apply { add(b, removeAt(a)) }
    reordered.forEachIndexed { i, c -> if (c.sortOrder != i) repo.updateCategory(c.copy(sortOrder = i)) }
}

@Composable
fun CategoryEditDialog(title: String, initial: CategoryEntity?, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var name by remember { mutableStateOf(initial?.name.orEmpty()) }
    var emoji by remember { mutableStateOf(initial?.emoji.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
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
        confirmButton = { TextButton(onClick = { onSave(name, emoji) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Multi-select dialog used on the recipe screen; can also create a category inline. */
@Composable
fun CategoryPickerDialog(
    all: List<CategoryEntity>,
    selected: Set<Long>,
    onDismiss: () -> Unit,
    onConfirm: (Set<Long>) -> Unit,
    onCreate: (String, String) -> Unit,
) {
    var picked by remember { mutableStateOf(selected) }
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Categories") },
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
                    TextButton(
                        onClick = { onCreate(newName, ""); newName = "" },
                        enabled = newName.isNotBlank(),
                        modifier = Modifier.padding(start = 4.dp, bottom = 4.dp),
                    ) { Text("Add") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(picked) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
