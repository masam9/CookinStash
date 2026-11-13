package com.sabri.recipes.ui.recipe

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.sabri.recipes.R
import com.sabri.recipes.data.db.IngredientEntity
import com.sabri.recipes.data.db.RecipeWithDetails
import com.sabri.recipes.domain.IngredientFormatter
import com.sabri.recipes.domain.RecipeSummary
import com.sabri.recipes.domain.UrlParser
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.categories.CategoryPickerDialog
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.LinkButton
import com.sabri.recipes.ui.components.NoticeCard
import com.sabri.recipes.ui.components.RecipePicture
import com.sabri.recipes.ui.components.RoundIconButton
import com.sabri.recipes.ui.theme.stepText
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
    var checked by rememberSaveable(recipeId) { mutableStateOf(setOf<Long>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    var pickCategories by remember { mutableStateOf(false) }

    val item = data
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Surface, not a plain Box: it sets the text and icon color for the background (onBackground).
    // Without it, texts without an own color fell back to black, unreadable in dark mode.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Box(Modifier.fillMaxSize()) {
        if (item == null) return@Box
        val r = item.recipe
        val base = r.servings
        val current = servings ?: base
        val hasPicture = r.thumbnailUrl != null
        if (tab == 1) KeepScreenOn() // cooking mode while the steps are shown

        val content: LazyListScope.() -> Unit = {
            recipeContent(
                details = item,
                onSheet = hasPicture,
                tab = tab,
                onTab = { tab = it },
                base = base,
                current = current,
                onServings = { servings = it },
                checked = checked,
                onToggle = { id -> checked = if (id in checked) checked - id else checked + id },
                onClearChecks = { checked = emptySet() },
                onCopy = { copyList(context, item, base, current) },
                onOpenSource = { r.sourceUrl?.let { openUrl(context, it) } },
                onPickCategories = { pickCategories = true },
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

        if (hasPicture) {
            // The picture stays put; the sheet scrolls up over it, the buttons float on top.
            RecipePicture(r.thumbnailUrl, r.title, Modifier.fillMaxWidth().height(PictureHeight), shape = RectangleShape)
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 32.dp + bottomInset)) {
                item(key = "picture-space") { Spacer(Modifier.height(PictureHeight - SheetOverlap)) }
                content()
            }
            buttons(Modifier.statusBarsPadding().padding(12.dp))
        } else {
            // No picture: the buttons are a normal row, the content starts below them.
            Column(Modifier.fillMaxSize()) {
                buttons(Modifier.statusBarsPadding().padding(12.dp))
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 32.dp + bottomInset)) { content() }
            }
        }
    } }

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

private fun LazyListScope.recipeContent(
    details: RecipeWithDetails,
    onSheet: Boolean,
    tab: Int,
    onTab: (Int) -> Unit,
    base: Int?,
    current: Int?,
    onServings: (Int) -> Unit,
    checked: Set<Long>,
    onToggle: (Long) -> Unit,
    onClearChecks: () -> Unit,
    onCopy: () -> Unit,
    onOpenSource: () -> Unit,
    onPickCategories: () -> Unit,
) {
    val r = details.recipe
    item(key = "title") {
        val top = if (onSheet) RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) else RectangleShape
        Column(
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.background, top)
                .padding(start = SidePadding, end = SidePadding, top = if (onSheet) 24.dp else 4.dp),
        ) {
            Text(r.title, style = MaterialTheme.typography.headlineLarge)
            MetaLine(details, onPickCategories)
        }
    }
    if (r.sourceUrl != null) item(key = "source") {
        SheetRow(Modifier.padding(top = 2.dp)) {
            LinkButton(
                text = "Open in ${UrlParser.platformLabel(r.platform)}",
                icon = R.drawable.ic_open_external,
                onClick = onOpenSource,
            )
        }
    }
    if (r.warnings.isNotEmpty()) item(key = "warnings") {
        SheetRow(Modifier.padding(top = 8.dp)) { NoticeCard(r.warnings.joinToString("\n") { "• $it" }) }
    }
    item(key = "tabs") {
        SheetRow(Modifier.padding(top = 14.dp)) {
            SegmentedTabs(
                selected = tab,
                labels = listOf("Ingredients (${details.ingredients.size})", "Steps (${r.steps.size})"),
                onSelect = onTab,
            )
        }
    }
    if (tab == 0) {
        item(key = "toolbar") {
            SheetRow(Modifier.padding(top = 14.dp)) {
                IngredientToolbar(current, onServings, checked.size, onClearChecks, onCopy)
            }
        }
        val ingredients = details.sortedIngredients
        if (ingredients.isEmpty()) item(key = "no-ingredients") {
            SheetRow(Modifier.padding(top = 16.dp)) { Text("No ingredients found. Tap edit to add them.") }
        }
        var lastSection: String? = null
        ingredients.forEach { ing ->
            if (ing.section != null && ing.section != lastSection) {
                val section = ing.section
                item(key = "section-${ing.id}") {
                    SheetRow(Modifier.padding(top = 16.dp)) {
                        Text(
                            section,
                            Modifier.padding(bottom = 4.dp),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            lastSection = ing.section
            item(key = ing.id) {
                SheetRow {
                    IngredientRow(
                        ing = ing,
                        quantity = IngredientFormatter.scale(ing.quantity, base, current),
                        checked = ing.id in checked,
                        onToggle = { onToggle(ing.id) },
                    )
                }
            }
        }
    } else {
        item(key = "screen-on") {
            SheetRow(Modifier.padding(top = 14.dp)) {
                Text(
                    "The screen stays on while you cook.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (r.steps.isEmpty()) item(key = "no-steps") {
            SheetRow(Modifier.padding(top = 16.dp)) {
                Text("No steps found. Open the original video or tap edit to add them.")
            }
        }
        itemsIndexed(r.steps) { i, step -> SheetRow(Modifier.padding(top = if (i == 0) 14.dp else 18.dp)) { StepRow(i + 1, step) } }
    }
}

/** "Prep 10 min · Cook 15 min · author · Dinner, Pasta". Tapping the categories opens the picker. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaLine(item: RecipeWithDetails, onPickCategories: () -> Unit) {
    val r = item.recipe
    val info = RecipeSummary.detailLine(r.prepMinutes, r.cookMinutes, r.author)
    val categories = item.categories.joinToString(", ") { "${it.emoji} ${it.name}".trim() }
    val style = MaterialTheme.typography.bodyMedium
    FlowRow(Modifier.fillMaxWidth().padding(top = 2.dp)) {
        if (info.isNotEmpty()) {
            Text("$info · ", Modifier.align(Alignment.CenterVertically), style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            categories.ifEmpty { "Add to category" },
            Modifier.align(Alignment.CenterVertically)
                .clip(MaterialTheme.shapes.extraSmall)
                .clickable(onClickLabel = "Change categories", role = Role.Button, onClick = onPickCategories)
                .minimumInteractiveComponentSize(),
            style = style,
            fontWeight = if (categories.isEmpty()) FontWeight.Bold else null,
            color = if (categories.isEmpty()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Ingredients / Steps as a segmented control: a track in surfaceVariant, the selected part raised in
 * the surface color and bold. Each part is a tab for TalkBack.
 */
@Composable
private fun SegmentedTabs(selected: Int, labels: List<String>, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        labels.forEachIndexed { i, label ->
            val isSelected = i == selected
            val shape = RoundedCornerShape(10.dp)
            Box(
                Modifier.weight(1f)
                    .heightIn(min = 44.dp)
                    .then(if (isSelected) Modifier.shadow(1.dp, shape) else Modifier)
                    .clip(shape)
                    .background(if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(i) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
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
    Column {
        Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (servings != null) {
                val stepper = MaterialTheme.colorScheme.primaryContainer
                val onStepper = MaterialTheme.colorScheme.onPrimaryContainer
                RoundIconButton(
                    R.drawable.ic_remove, "Fewer servings", { if (servings > 1) onServings(servings - 1) },
                    enabled = servings > 1, container = stepper, content = onStepper,
                )
                Text(
                    "$servings ${if (servings == 1) "serving" else "servings"}",
                    Modifier.widthIn(min = 86.dp).padding(horizontal = 6.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                RoundIconButton(R.drawable.ic_add, "More servings", { onServings(servings + 1) }, container = stepper, content = onStepper)
            } else {
                Text("Servings not stated", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.weight(1f))
            if (checkedCount > 0) TextButton(onClick = onClearChecks) { Text("Uncheck") }
            IconButton(onClick = onCopy) { CookIcon(R.drawable.ic_copy, "Copy ingredients") }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Checkbox, name (note below), amount on the right in bold. Checked rows are struck through and greyed. */
@Composable
private fun IngredientRow(ing: IngredientEntity, quantity: Double?, checked: Boolean, onToggle: () -> Unit) {
    val color = if (checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val strike = if (checked) TextDecoration.LineThrough else null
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
                Text(ing.name, style = MaterialTheme.typography.bodyLarge, color = color, textDecoration = strike)
                if (!ing.note.isNullOrBlank()) {
                    Text(ing.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            val amount = listOf(IngredientFormatter.formatQuantity(quantity, ing.unit), ing.unit.orEmpty())
                .filter { it.isNotBlank() }.joinToString(" ")
            if (amount.isNotEmpty()) {
                Text(amount, style = MaterialTheme.typography.labelLarge, color = color, textDecoration = strike, textAlign = TextAlign.End)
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
