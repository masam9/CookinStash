package com.sabri.recipes.ui.categories

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sabri.recipes.data.db.CategoryEntity
import com.sabri.recipes.ui.appContainer
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CategoriesScreen(onBack: () -> Unit) {
    val repo = appContainer().repository
    val categories by remember { repo.observeCategories() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var editing by remember { mutableStateOf<CategoryEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CategoryEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Categories") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) { Icon(Icons.Default.Add, "New category") }
        },
    ) { padding ->
        LazyColumn(Modifier.padding(padding).fillMaxSize()) {
            items(categories, key = { it.id }) { c ->
                val index = categories.indexOf(c)
                ListItem(
                    modifier = Modifier.clickable { editing = c },
                    headlineContent = { Text("${c.emoji} ${c.name}".trim()) },
                    trailingContent = {
                        Row {
                            IconButton(onClick = { scope.launch { swap(repo, categories, index, index - 1) } }, enabled = index > 0) {
                                Icon(Icons.Default.KeyboardArrowUp, "Move up")
                            }
                            IconButton(
                                onClick = { scope.launch { swap(repo, categories, index, index + 1) } },
                                enabled = index < categories.lastIndex,
                            ) { Icon(Icons.Default.KeyboardArrowDown, "Move down") }
                            IconButton(onClick = { deleting = c }) { Icon(Icons.Default.Delete, "Delete") }
                        }
                    },
                )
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
private suspend fun swap(repo: com.sabri.recipes.data.RecipeRepository, list: List<CategoryEntity>, a: Int, b: Int) {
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
                OutlinedTextField(emoji, { emoji = it.take(4) }, Modifier.width(72.dp), label = { Text("Emoji") }, singleLine = true)
                OutlinedTextField(name, { name = it }, Modifier.weight(1f), label = { Text("Name") }, singleLine = true)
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
                        Modifier.fillMaxWidth().clickable { picked = if (c.id in picked) picked - c.id else picked + c.id },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = c.id in picked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        Text("${c.emoji} ${c.name}".trim())
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(newName, { newName = it }, Modifier.weight(1f), placeholder = { Text("New category") }, singleLine = true)
                    TextButton(onClick = { onCreate(newName, ""); newName = "" }, enabled = newName.isNotBlank()) { Text("Add") }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onConfirm(picked) }) { Text("Done") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
