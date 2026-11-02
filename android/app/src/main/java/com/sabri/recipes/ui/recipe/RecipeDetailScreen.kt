package com.sabri.recipes.ui.recipe

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.sabri.recipes.data.db.IngredientEntity
import com.sabri.recipes.data.db.RecipeWithDetails
import com.sabri.recipes.domain.IngredientFormatter
import com.sabri.recipes.domain.UrlParser
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.categories.CategoryPickerDialog
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeDetailScreen(recipeId: Long, onBack: () -> Unit, onEdit: () -> Unit, onDeleted: () -> Unit) {
    val repo = appContainer().repository
    val data by remember(recipeId) { repo.observeRecipe(recipeId) }.collectAsState(initial = null)
    val allCategories by remember { repo.observeCategories() }.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    var tab by rememberSaveable { mutableIntStateOf(0) }
    var servings by rememberSaveable(recipeId) { mutableStateOf<Int?>(null) }
    var checked by rememberSaveable(recipeId) { mutableStateOf(setOf<Long>()) }
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickCategories by remember { mutableStateOf(false) }

    val item = data
    val base = item?.recipe?.servings
    val current = servings ?: base

    Scaffold(
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (item != null) {
                        IconButton(onClick = { shareList(context, item, base, current) }) { Icon(Icons.Default.Share, "Share ingredients") }
                        IconButton(onClick = onEdit) { Icon(Icons.Default.Edit, "Edit") }
                        IconButton(onClick = { menu = true }) { Icon(Icons.Default.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Delete") },
                                leadingIcon = { Icon(Icons.Default.Delete, null) },
                                onClick = { menu = false; confirmDelete = true },
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        if (item == null) return@Scaffold
        val r = item.recipe
        LazyColumn(Modifier.padding(padding).fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp)) {
            item {
                Header(item, onOpenSource = { r.sourceUrl?.let { openUrl(context, it) } })
            }
            item {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    item.categories.forEach { c -> AssistChip(onClick = { pickCategories = true }, label = { Text("${c.emoji} ${c.name}".trim()) }) }
                    TextButton(onClick = { pickCategories = true }) {
                        Text(if (item.categories.isEmpty()) "+ Add to category" else "Change")
                    }
                }
            }
            if (r.warnings.isNotEmpty()) item {
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Text(
                        r.warnings.joinToString("\n") { "• $it" },
                        Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            item {
                TabRow(selectedTabIndex = tab, Modifier.padding(top = 8.dp)) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Ingredients (${item.ingredients.size})") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Steps (${r.steps.size})") })
                }
            }
            if (tab == 0) {
                item {
                    IngredientToolbar(
                        servings = current,
                        onServings = { servings = it },
                        checkedCount = checked.size,
                        onClearChecks = { checked = emptySet() },
                        onCopy = { copyList(context, item, base, current) },
                    )
                }
                val ingredients = item.sortedIngredients
                if (ingredients.isEmpty()) item {
                    Text("No ingredients found. Tap edit to add them.", Modifier.padding(16.dp))
                }
                var lastSection: String? = null
                ingredients.forEach { ing ->
                    if (ing.section != null && ing.section != lastSection) {
                        val section = ing.section
                        item(key = "section-${ing.id}") {
                            Text(
                                section,
                                Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    lastSection = ing.section
                    item(key = ing.id) {
                        IngredientRow(
                            ing = ing,
                            quantity = IngredientFormatter.scale(ing.quantity, base, current),
                            checked = ing.id in checked,
                            onToggle = { checked = if (ing.id in checked) checked - ing.id else checked + ing.id },
                        )
                    }
                }
            } else {
                if (r.steps.isEmpty()) item {
                    Text("No steps found. Open the original video or tap edit to add them.", Modifier.padding(16.dp))
                }
                itemsIndexed(r.steps) { i, step -> StepRow(i + 1, step) }
                item { KeepScreenOn() }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete recipe?") },
            text = { Text("This removes it from your library.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { repo.delete(recipeId); onDeleted() }
                }) { Text("Delete") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
        )
    }
    if (pickCategories && item != null) {
        CategoryPickerDialog(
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

@Composable
private fun Header(item: RecipeWithDetails, onOpenSource: () -> Unit) {
    val r = item.recipe
    Column {
        if (r.thumbnailUrl != null) {
            AsyncImage(
                model = r.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().height(200.dp),
            )
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(r.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            val meta = listOfNotNull(
                r.prepMinutes?.let { "Prep $it min" },
                r.cookMinutes?.let { "Cook $it min" },
                r.author,
            ).joinToString(" · ")
            if (meta.isNotEmpty()) Text(meta, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (r.sourceUrl != null) {
                OutlinedButton(onClick = onOpenSource, Modifier.padding(top = 4.dp)) {
                    Text("Open in ${UrlParser.platformLabel(r.platform)}")
                }
            }
        }
    }
}

@Composable
private fun IngredientToolbar(
    servings: Int?,
    onServings: (Int) -> Unit,
    checkedCount: Int,
    onClearChecks: () -> Unit,
    onCopy: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (servings != null) {
            FilledTonalIconButton(onClick = { if (servings > 1) onServings(servings - 1) }, enabled = servings > 1) {
                Text("−", style = MaterialTheme.typography.titleLarge)
            }
            Text(
                "$servings ${if (servings == 1) "serving" else "servings"}",
                Modifier.padding(horizontal = 8.dp),
                style = MaterialTheme.typography.titleMedium,
            )
            FilledTonalIconButton(onClick = { onServings(servings + 1) }) {
                Text("+", style = MaterialTheme.typography.titleLarge)
            }
        } else {
            Text("Servings not stated", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.weight(1f))
        if (checkedCount > 0) TextButton(onClick = onClearChecks) { Text("Uncheck") }
        TextButton(onClick = onCopy) { Text("Copy") }
    }
    HorizontalDivider()
}

@Composable
private fun IngredientRow(ing: IngredientEntity, quantity: Double?, checked: Boolean, onToggle: () -> Unit) {
    val dim = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        val amount = listOf(IngredientFormatter.formatQuantity(quantity, ing.unit), ing.unit.orEmpty())
            .filter { it.isNotBlank() }.joinToString(" ")
        Text(
            amount,
            Modifier.width(88.dp),
            fontWeight = FontWeight.SemiBold,
            color = dim,
            textDecoration = if (checked) TextDecoration.LineThrough else null,
        )
        Column(Modifier.weight(1f)) {
            Text(ing.name, color = dim, textDecoration = if (checked) TextDecoration.LineThrough else null)
            if (!ing.note.isNullOrBlank()) {
                Text(ing.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun StepRow(n: Int, text: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(28.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Text("$n", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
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
        val q = IngredientFormatter.scale(ing.quantity, base, current)
        append("• ").append(IngredientFormatter.line(q, ing.unit, ing.name, ing.note)).append("\n")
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
