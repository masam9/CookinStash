package com.sabri.recipes.ui.edit

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sabri.recipes.R
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.db.IngredientEntity
import com.sabri.recipes.data.db.RecipeEntity
import com.sabri.recipes.domain.IngredientFormatter
import com.sabri.recipes.domain.QuantityDraft
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookIconButton
import com.sabri.recipes.ui.components.CookTextButton
import com.sabri.recipes.ui.components.CookTopBar
import com.sabri.recipes.ui.components.LabeledField
import com.sabri.recipes.ui.components.SecondaryButton
import com.sabri.recipes.ui.components.SectionHeading
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

data class IngredientDraft(
    val key: Long,
    val quantity: String = "",
    val unit: String = "",
    val name: String = "",
    val note: String = "",
    val section: String = "",
    // What the amount field was filled with, and the stored number behind it. Both null for a new
    // ingredient. Saving keeps the stored number while the field still shows that text.
    val filledQuantity: String? = null,
    val originalQuantity: Double? = null,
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
                    val shown = IngredientFormatter.formatQuantity(it.quantity, it.unit)
                    IngredientDraft(
                        key = nextKey++,
                        quantity = shown,
                        unit = it.unit.orEmpty(), name = it.name, note = it.note.orEmpty(), section = it.section.orEmpty(),
                        filledQuantity = shown,
                        originalQuantity = it.quantity,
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

    fun remove(key: Long) {
        ingredients.removeAll { it.key == key }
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
                quantity = QuantityDraft.resolve(it.quantity, it.filledQuantity, it.originalQuantity),
                unit = it.unit.trim().ifEmpty { null },
                name = it.name.trim(),
                note = it.note.trim().ifEmpty { null },
            )
        }
        onSaved(repo.saveEdited(recipe, items))
    }
}

@Composable
fun EditRecipeScreen(recipeId: Long, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val repo = appContainer().repository
    val vm: EditViewModel = viewModel(key = "edit-$recipeId") { EditViewModel(repo, recipeId) }
    val reduce = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    // Removed ingredients shrink to 90 % and fade out first; then the others move up.
    var leaving by remember { mutableStateOf(setOf<Long>()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CookTopBar(
                title = if (recipeId == 0L) "New recipe" else "Edit recipe",
                onBack = onBack,
                actions = { CookTextButton("Save", onClick = { vm.save(onSaved) }, enabled = vm.canSave) },
            )
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "title") { LabeledField("Title", vm.title, { vm.title = it }) }
            item(key = "numbers") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NumberField("Servings", vm.servings, { vm.servings = it }, Modifier.weight(1f))
                    NumberField("Prep min", vm.prep, { vm.prep = it }, Modifier.weight(1f))
                    NumberField("Cook min", vm.cook, { vm.cook = it }, Modifier.weight(1f))
                }
            }
            item(key = "ingredients-heading") { SectionHeading("Ingredients", Modifier.padding(top = 6.dp)) }
            itemsIndexed(vm.ingredients, key = { _, d -> d.key }) { i, d ->
                val gone by animateFloatAsState(if (d.key in leaving) 1f else 0f, Motion.tween(Motion.Dialog, Motion.Exit), label = "gone")
                IngredientEditor(
                    draft = d,
                    onChange = { vm.ingredients[i] = it },
                    onRemove = {
                        if (d.key !in leaving) {
                            leaving = leaving + d.key
                            scope.launch {
                                if (Motion.extras(reduce)) delay(Motion.Dialog.toLong())
                                vm.remove(d.key)
                                leaving = leaving - d.key
                            }
                        }
                    },
                    onUp = { vm.move(i, i - 1) },
                    onDown = { vm.move(i, i + 1) },
                    modifier = Modifier
                        // New ones fade in, moved ones slide to their new place.
                        .animateItem(
                            fadeInSpec = Motion.tween(Motion.Dialog),
                            placementSpec = Motion.tween(Motion.Screen, Motion.Standard),
                            fadeOutSpec = null,
                        )
                        .graphicsLayer {
                            scaleX = 1f - 0.1f * gone
                            scaleY = 1f - 0.1f * gone
                            alpha = 1f - gone
                        },
                )
            }
            item(key = "add-ingredient") { SecondaryButton("Add ingredient", vm::addIngredient, icon = R.drawable.ic_add) }
            item(key = "steps-heading") { SectionHeading("Steps, one per line", Modifier.padding(top = 6.dp)) }
            item(key = "steps") { LabeledField("Steps", vm.steps, { vm.steps = it }, singleLine = false, minLines = 6) }
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    LabeledField(
        label = label,
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(4)) },
        modifier = modifier,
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
    modifier: Modifier = Modifier,
) {
    val inner = MaterialTheme.colorScheme.background
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField("Qty", draft.quantity, { onChange(draft.copy(quantity = it)) }, Modifier.width(76.dp), container = inner)
                LabeledField("Unit", draft.unit, { onChange(draft.copy(unit = it)) }, Modifier.width(76.dp), container = inner)
                LabeledField("Ingredient", draft.name, { onChange(draft.copy(name = it)) }, Modifier.weight(1f), container = inner)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField("Note", draft.note, { onChange(draft.copy(note = it)) }, Modifier.weight(1f), container = inner)
                LabeledField("Section", draft.section, { onChange(draft.copy(section = it)) }, Modifier.weight(1f), container = inner)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CookIconButton(onClick = onUp) { CookIcon(R.drawable.ic_chevron_up, "Move up") }
                CookIconButton(onClick = onDown) { CookIcon(R.drawable.ic_chevron_down, "Move down") }
                Spacer(Modifier.weight(1f))
                CookIconButton(onClick = onRemove) { CookIcon(R.drawable.ic_close, "Remove ingredient") }
            }
        }
    }
}
