package com.sabri.recipes.ui.edit

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sabri.recipes.R
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.db.IngredientEntity
import com.sabri.recipes.data.db.RecipeEntity
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.components.AnimatedDialog
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.CookIconButton
import com.sabri.recipes.ui.components.CookTextButton
import com.sabri.recipes.ui.components.CookTopBar
import com.sabri.recipes.ui.components.DialogButton
import com.sabri.recipes.ui.components.DialogCard
import com.sabri.recipes.ui.components.FieldHint
import com.sabri.recipes.ui.components.LabeledField
import com.sabri.recipes.ui.components.SecondaryButton
import com.sabri.recipes.ui.components.SectionHeading
import com.sabri.recipes.ui.theme.LocalReduceMotion
import com.sabri.recipes.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class EditViewModel(private val repo: RecipeRepository, private val recipeId: Long) : ViewModel() {
    private var original: RecipeEntity? = null
    private var nextKey = 0L

    var loaded by mutableStateOf(recipeId == 0L)
        private set
    var title by mutableStateOf("")
    var servings by mutableStateOf("")
        private set
    var prep by mutableStateOf("")
    var cook by mutableStateOf("")
    var steps by mutableStateOf("")
    val ingredients = mutableStateListOf<IngredientDraft>()

    // What the servings field was filled with, and whether it can show its hint (like an amount, see
    // [IngredientDraft.amountChecked]).
    private var filledServings: String? = null
    private var servingsChecked by mutableStateOf(false)
    val servingsHint: String? get() = SERVINGS_HINT.takeIf { servingsChecked && draft().servingsMistake }

    // What Save would have written right after loading. Leaving asks first only when that changed.
    private var loadedSnapshot by mutableStateOf<SavableRecipe?>(null)

    /** A save is running or done. Save and back do nothing then, and leaving never asks. */
    var saving by mutableStateOf(false)
        private set

    /** The id the save returned. The screen navigates when it's set (see EditRecipeScreen). */
    var savedId by mutableStateOf<Long?>(null)
        private set

    /** I'm leaving without saving (Discard, or Back with nothing changed): the screen is on its way out. */
    var left by mutableStateOf(false)
        private set

    /** Something would be lost by leaving now. Compares what Save would write, see [savable]. */
    val hasChanges by derivedStateOf {
        !saving && !left && draftChanged(draft(), loadedSnapshot)
    }

    /** Leaving is already under way (a save, Discard or Back): back and Save are ignored. */
    val closing get() = saving || left

    private fun draft() = EditDraft(title, servings, prep, cook, steps, ingredients.toList(), filledServings)

    init {
        if (recipeId == 0L) {
            repeat(3) { addIngredient() }
            loadedSnapshot = draft().savable()
        } else viewModelScope.launch {
            repo.getRecipe(recipeId)?.let { full ->
                val r = full.recipe
                original = r
                title = r.title
                servings = r.servings?.toString().orEmpty()
                filledServings = servings
                prep = r.prepMinutes?.toString().orEmpty()
                cook = r.cookMinutes?.toString().orEmpty()
                steps = r.steps.joinToString("\n")
                ingredients.addAll(full.sortedIngredients.map {
                    IngredientDraft.of(nextKey++, it.section, it.quantity, it.unit, it.name, it.note)
                })
            }
            loadedSnapshot = draft().savable()
            loaded = true
        }
    }

    fun addIngredient() {
        val section = ingredients.lastOrNull()?.section.orEmpty()
        ingredients.add(IngredientDraft(key = nextKey++, section = section))
    }

    /** Changes the row as it is now, also when it has moved or the screen hasn't been drawn again yet. */
    fun change(key: Long, change: (IngredientDraft) -> IngredientDraft) {
        val i = ingredients.indexOfFirst { it.key == key }
        if (i >= 0) ingredients[i] = change(ingredients[i])
    }

    fun typeServings(text: String) {
        servings = text
        if (!draft().servingsMistake) servingsChecked = false
    }

    fun leftServings() {
        servingsChecked = draft().servingsMistake
    }

    fun move(from: Int, to: Int) {
        if (to in ingredients.indices) ingredients.add(to, ingredients.removeAt(from))
    }

    fun remove(key: Long) {
        ingredients.removeAll { it.key == key }
    }

    val canSave get() = title.isNotBlank() && !closing

    fun leave() {
        left = true
    }

    /**
     * Saves once. A second tap while it runs (or after it's done) does nothing. When it's done,
     * [savedId] is set and the screen navigates. Not a callback from here: after a rotation during
     * the save, it would hold the old screen's navigation and nothing would happen.
     *
     * With something it can't write, it saves nothing, shows the hints and returns where the first is.
     */
    fun save(): EditMistake? {
        if (closing || title.isBlank()) return null
        val draft = draft()
        draft.firstMistake()?.let { mistake ->
            leftServings()
            draft.withHints().ingredients.forEachIndexed { i, row -> if (row != ingredients[i]) ingredients[i] = row }
            return mistake
        }
        saving = true
        val toSave = draft.savable()
        viewModelScope.launch {
            var done = false
            try {
                val base = original ?: RecipeEntity(
                    title = "", servings = null, prepMinutes = null, cookMinutes = null,
                    sourceUrl = null, platform = null, author = null, thumbnailUrl = null, steps = emptyList(),
                )
                val recipe = base.copy(
                    title = toSave.title,
                    servings = toSave.servings,
                    prepMinutes = toSave.prepMinutes,
                    cookMinutes = toSave.cookMinutes,
                    steps = toSave.steps,
                    warnings = emptyList(), // the user has reviewed it
                )
                val items = toSave.ingredients.map {
                    IngredientEntity(
                        recipeId = recipe.id, position = 0,
                        section = it.section, quantity = it.quantity, unit = it.unit, name = it.name, note = it.note,
                    )
                }
                savedId = repo.saveEdited(recipe, items)
                done = true
            } finally {
                // If the save is cancelled before it's done, Save works again. After a good one the
                // screen is leaving. (A save that throws still crashes, as before.)
                if (!done) saving = false
            }
        }
        return null
    }
}

// Places in the list below, for scrolling to a mistake: title, numbers, heading, then the ingredients.
private const val NUMBERS_ITEM = 1
private const val FIRST_INGREDIENT_ITEM = 3

/** Room a hint needs below its row to count as in view. It grows with the font size, like the hint. */
private val HintRoom = 48.sp

@Composable
fun EditRecipeScreen(recipeId: Long, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val repo = appContainer().repository
    val vm: EditViewModel = viewModel(key = "edit-$recipeId") { EditViewModel(repo, recipeId) }
    val reduce = LocalReduceMotion.current
    val scope = rememberCoroutineScope()
    // Removed ingredients shrink to 90 % and fade out first; then the others move up.
    var leaving by remember { mutableStateOf(setOf<Long>()) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    // Back (gesture or the top button): ask only when something would be lost. Otherwise the handler
    // is off, so the system's predictive back animation still plays. While saving or leaving,
    // back is caught and does nothing, so the screen can't be left twice.
    fun back() {
        when {
            vm.closing -> Unit
            vm.hasChanges -> confirmDiscard = true
            else -> {
                vm.leave()
                onBack()
            }
        }
    }
    BackHandler(enabled = vm.hasChanges || vm.closing) { back() }
    // After Save with something it can't write: to the first hint, unless it's in view already.
    val list = rememberLazyListState()
    val hintRoom = with(LocalDensity.current) { HintRoom.roundToPx() }
    fun save() {
        val item = when (val mistake = vm.save()) {
            null -> return
            EditMistake.Servings -> NUMBERS_ITEM
            is EditMistake.Amount -> FIRST_INGREDIENT_ITEM + mistake.row
        }
        val inView = list.layoutInfo.visibleItemsInfo.any {
            it.index == item && it.offset >= 0 && it.offset + it.size + hintRoom <= list.layoutInfo.viewportEndOffset
        }
        if (!inView) scope.launch { if (Motion.extras(reduce)) list.animateScrollToItem(item) else list.scrollToItem(item) }
    }

    // A hint opens its space step by step, and the rows below have to follow it exactly. Their own
    // sliding (for moving rows) would lag behind and let the hint's row run over them.
    val hints = listOf(vm.servingsHint) + vm.ingredients.map { it.hint }.filterNotNull()
    var hintMoving by remember(hints) { mutableStateOf(true) }
    LaunchedEffect(hints) {
        delay(Motion.Medium + 50L)
        hintMoving = false
    }

    // Navigates with this composition's onSaved, so it also works when the save ends after a rotation.
    LaunchedEffect(vm.savedId) { vm.savedId?.let(onSaved) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            CookTopBar(
                title = if (recipeId == 0L) "New recipe" else "Edit recipe",
                onBack = { back() },
                actions = { CookTextButton("Save", onClick = ::save, enabled = vm.canSave) },
            )
        },
    ) { padding ->
        if (!vm.loaded) return@Scaffold
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            state = list,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "title") { LabeledField("Title", vm.title, { vm.title = it }) }
            item(key = "numbers") {
                Column {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NumberField(
                            "Servings", vm.servings, vm::typeServings, Modifier.weight(1f),
                            fieldModifier = Modifier.onFocusLeft(vm::leftServings), error = vm.servingsHint,
                        )
                        NumberField("Prep min", vm.prep, { vm.prep = it }, Modifier.weight(1f))
                        NumberField("Cook min", vm.cook, { vm.cook = it }, Modifier.weight(1f))
                    }
                    FieldHint(vm.servingsHint)
                }
            }
            item(key = "ingredients-heading") { SectionHeading("Ingredients", Modifier.padding(top = 6.dp)) }
            itemsIndexed(vm.ingredients, key = { _, d -> d.key }) { i, d ->
                val gone by animateFloatAsState(if (d.key in leaving) 1f else 0f, Motion.tween(Motion.Dialog, Motion.Exit), label = "gone")
                IngredientEditor(
                    draft = d,
                    onChange = { change -> vm.change(d.key, change) },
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
                            placementSpec = if (hintMoving) null else Motion.tween(Motion.Screen, Motion.Standard),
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

    // Back or a tap outside the dialog means "Keep editing". Only shown while there's something to
    // lose: after the app was killed with the dialog open, the reloaded draft has nothing to discard.
    AnimatedDialog(value = if (confirmDiscard && vm.hasChanges) Unit else null, onDismissRequest = { confirmDiscard = false }) {
        DialogCard(
            title = "Discard changes?",
            text = {
                Text(if (recipeId == 0L) "This recipe won't be saved." else "Your changes to this recipe won't be saved.")
            },
            confirmButton = {
                DialogButton("Discard", onClick = {
                    // The dialog can still be tapped while it fades out: a second tap, or "Keep
                    // editing" then "Discard", must not leave (or leave twice).
                    if (confirmDiscard && !vm.closing) {
                        confirmDiscard = false
                        vm.leave()
                        onBack()
                    }
                })
            },
            dismissButton = { DialogButton("Keep editing", onClick = { confirmDiscard = false }) },
        )
    }
}

@Composable
private fun NumberField(
    label: String, value: String, onChange: (String) -> Unit, modifier: Modifier,
    fieldModifier: Modifier = Modifier, error: String? = null,
) {
    LabeledField(
        label = label,
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(4)) },
        modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        fieldModifier = fieldModifier,
        errorText = error,
    )
}

/** Calls [left] when the field had the focus and loses it. */
@Composable
private fun Modifier.onFocusLeft(left: () -> Unit): Modifier {
    val had = remember { booleanArrayOf(false) }
    return onFocusChanged {
        if (had[0] && !it.isFocused) left()
        had[0] = it.isFocused
    }
}

@Composable
private fun IngredientEditor(
    draft: IngredientDraft,
    onChange: ((IngredientDraft) -> IngredientDraft) -> Unit,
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
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LabeledField(
                        "Qty", draft.quantity, { text -> onChange { it.typed(text) } }, Modifier.width(76.dp), container = inner,
                        fieldModifier = Modifier.onFocusLeft { onChange { it.leftAmount() } }, errorText = draft.hint,
                    )
                    LabeledField("Unit", draft.unit, { text -> onChange { it.copy(unit = text) } }, Modifier.width(76.dp), container = inner)
                    LabeledField("Ingredient", draft.name, { text -> onChange { it.copy(name = text) } }, Modifier.weight(1f), container = inner)
                }
                FieldHint(draft.hint)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LabeledField("Note", draft.note, { text -> onChange { it.copy(note = text) } }, Modifier.weight(1f), container = inner)
                LabeledField("Section", draft.section, { text -> onChange { it.copy(section = text) } }, Modifier.weight(1f), container = inner)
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
