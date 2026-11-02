package com.sabri.recipes.ui.edit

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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.db.IngredientEntity
import com.sabri.recipes.data.db.RecipeEntity
import com.sabri.recipes.domain.IngredientFormatter
import com.sabri.recipes.domain.QuantityParser
import com.sabri.recipes.ui.appContainer
import kotlinx.coroutines.launch

data class IngredientDraft(
    val key: Long,
    val quantity: String = "",
    val unit: String = "",
    val name: String = "",
    val note: String = "",
    val section: String = "",
)

class EditViewModel(private val repo: RecipeRepository, private val recipeId: Long) : ViewModel() {
    private var original: RecipeEntity? = null
    private var nextKey = 0L

    var loaded by mutableStateOf(recipeId == 0L)
        private set
    var title by mutableStateOf("")
    var servings by mutableStateOf("")
    var prep by mutableStateOf("")
    var cook by mutableStateOf("")
    var steps by mutableStateOf("")
    val ingredients = mutableStateListOf<IngredientDraft>()

    init {
        if (recipeId == 0L) {
            repeat(3) { addIngredient() }
        } else viewModelScope.launch {
            repo.getRecipe(recipeId)?.let { full ->
                val r = full.recipe
                original = r
                title = r.title
                servings = r.servings?.toString().orEmpty()
                prep = r.prepMinutes?.toString().orEmpty()
                cook = r.cookMinutes?.toString().orEmpty()
                steps = r.steps.joinToString("\n")
                ingredients.addAll(full.sortedIngredients.map {
                    IngredientDraft(
                        key = nextKey++,
                        quantity = IngredientFormatter.formatQuantity(it.quantity, it.unit),
                        unit = it.unit.orEmpty(), name = it.name, note = it.note.orEmpty(), section = it.section.orEmpty(),
                    )
                })
            }
            loaded = true
        }
    }

    fun addIngredient() {
        val section = ingredients.lastOrNull()?.section.orEmpty()
        ingredients.add(IngredientDraft(key = nextKey++, section = section))
    }

    fun move(from: Int, to: Int) {
        if (to in ingredients.indices) ingredients.add(to, ingredients.removeAt(from))
    }

    val canSave get() = title.isNotBlank()

    fun save(onSaved: (Long) -> Unit) = viewModelScope.launch {
        val base = original ?: RecipeEntity(
            title = "", servings = null, prepMinutes = null, cookMinutes = null,
            sourceUrl = null, platform = null, author = null, thumbnailUrl = null, steps = emptyList(),
        )
        val recipe = base.copy(
            title = title.trim(),
            servings = servings.toIntOrNull(),
            prepMinutes = prep.toIntOrNull(),
            cookMinutes = cook.toIntOrNull(),
            steps = steps.lines().map { it.trim().removePrefix("-").trim() }.filter { it.isNotEmpty() },
            warnings = emptyList(), // the user has reviewed it
        )
        val items = ingredients.filter { it.name.isNotBlank() }.map {
            IngredientEntity(
                recipeId = recipe.id, position = 0,
                section = it.section.trim().ifEmpty { null },
                quantity = QuantityParser.parse(it.quantity),
                unit = it.unit.trim().ifEmpty { null },
                name = it.name.trim(),
                note = it.note.trim().ifEmpty { null },
            )
        }
        onSaved(repo.saveEdited(recipe, items))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditRecipeScreen(recipeId: Long, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val repo = appContainer().repository
    val vm: EditViewModel = viewModel(key = "edit-$recipeId") { EditViewModel(repo, recipeId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (recipeId == 0L) "New recipe" else "Edit recipe") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { TextButton(onClick = { vm.save(onSaved) }, enabled = vm.canSave) { Text("Save") } },
            )
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                OutlinedTextField(vm.title, { vm.title = it }, Modifier.fillMaxWidth(), label = { Text("Title") })
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Servings", vm.servings, { vm.servings = it }, Modifier.weight(1f))
                    NumberField("Prep min", vm.prep, { vm.prep = it }, Modifier.weight(1f))
                    NumberField("Cook min", vm.cook, { vm.cook = it }, Modifier.weight(1f))
                }
            }
            item { Text("Ingredients", style = MaterialTheme.typography.titleMedium) }
            itemsIndexed(vm.ingredients, key = { _, d -> d.key }) { i, d ->
                IngredientEditor(
                    draft = d,
                    onChange = { vm.ingredients[i] = it },
                    onRemove = { vm.ingredients.removeAt(i) },
                    onUp = { vm.move(i, i - 1) },
                    onDown = { vm.move(i, i + 1) },
                )
            }
            item {
                OutlinedButton(onClick = vm::addIngredient, Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.Add, null); Text(" Add ingredient")
                }
            }
            item { Text("Steps (one per line)", style = MaterialTheme.typography.titleMedium) }
            item {
                OutlinedTextField(vm.steps, { vm.steps = it }, Modifier.fillMaxWidth().heightIn(min = 160.dp))
            }
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(4)) },
        modifier = modifier,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun IngredientEditor(
    draft: IngredientDraft,
    onChange: (IngredientDraft) -> Unit,
    onRemove: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
) {
    Card {
        Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(draft.quantity, { onChange(draft.copy(quantity = it)) }, Modifier.width(76.dp), label = { Text("Qty") }, singleLine = true)
                OutlinedTextField(draft.unit, { onChange(draft.copy(unit = it)) }, Modifier.width(76.dp), label = { Text("Unit") }, singleLine = true)
                OutlinedTextField(draft.name, { onChange(draft.copy(name = it)) }, Modifier.weight(1f), label = { Text("Ingredient") }, singleLine = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(draft.note, { onChange(draft.copy(note = it)) }, Modifier.weight(1f), label = { Text("Note") }, singleLine = true)
                OutlinedTextField(draft.section, { onChange(draft.copy(section = it)) }, Modifier.weight(1f), label = { Text("Section") }, singleLine = true)
            }
            Row {
                IconButton(onClick = onUp) { Icon(Icons.Default.KeyboardArrowUp, "Move up") }
                IconButton(onClick = onDown) { Icon(Icons.Default.KeyboardArrowDown, "Move down") }
                androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                IconButton(onClick = onRemove) { Icon(Icons.Default.Close, "Remove") }
            }
        }
    }
}
