package com.sabri.recipes.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sabri.recipes.R
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.db.RecipeWithDetails
import com.sabri.recipes.domain.RecipeSummary
import com.sabri.recipes.ui.appContainer
import com.sabri.recipes.ui.components.CookIcon
import com.sabri.recipes.ui.components.MainButton
import com.sabri.recipes.ui.components.NoticeCard
import com.sabri.recipes.ui.components.RecipePicture
import com.sabri.recipes.ui.components.fieldColors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(repo: RecipeRepository) : ViewModel() {
    val query = MutableStateFlow("")
    val selectedCategory = MutableStateFlow<Long?>(null)

    val categories = repo.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recipes = combine(query, selectedCategory) { q, c -> q to c }
        .flatMapLatest { (q, c) -> repo.observeRecipes(c, q) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
}

private val SidePadding = 20.dp

@Composable
fun HomeScreen(
    onAdd: () -> Unit,
    onOpen: (Long) -> Unit,
    onCategories: () -> Unit,
    onSettings: () -> Unit,
) {
    val app = appContainer()
    val vm: HomeViewModel = viewModel { HomeViewModel(app.repository) }
    val query by vm.query.collectAsState()
    val selected by vm.selectedCategory.collectAsState()
    val categories by vm.categories.collectAsState()
    val recipes by vm.recipes.collectAsState()
    val compact by app.settings.homeCompact.collectAsState()
    val modelNotice by app.settings.modelSwitchNotice.collectAsState()

    val list = recipes
    // Nothing saved at all (not just nothing matching the search or filter).
    val libraryEmpty = list != null && list.isEmpty() && query.isEmpty() && selected == null
    val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (list != null && !libraryEmpty) {
                ExtendedFloatingActionButton(
                    onClick = onAdd,
                    icon = { CookIcon(R.drawable.ic_add, null) },
                    text = { Text("Add recipe", style = MaterialTheme.typography.labelLarge) },
                    shape = CircleShape,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.padding(bottom = bottomInset),
                )
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (compact) 2 else 1),
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = SidePadding, end = SidePadding, bottom = 96.dp + bottomInset),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            fullWidth("header") {
                Header(
                    compact = compact,
                    onToggleView = { app.settings.setHomeCompact(!compact) },
                    onCategories = onCategories,
                    onSettings = onSettings,
                )
            }
            modelNotice?.let { notice ->
                fullWidth("notice") {
                    NoticeCard(
                        text = notice,
                        modifier = Modifier.padding(top = 14.dp),
                        action = {
                            TextButton(onClick = { app.settings.setModelSwitchNotice(null) }) {
                                Text("OK", color = MaterialTheme.colorScheme.onPrimaryContainer)
                            }
                        },
                    )
                }
            }
            if (!libraryEmpty) {
                fullWidth("search") { SearchField(query, onChange = { vm.query.value = it }) }
                fullWidth("chips") {
                    CategoryChips(
                        categories = categories.map { it.id to "${it.emoji} ${it.name}".trim() },
                        selected = selected,
                        onSelect = { vm.selectedCategory.value = it },
                    )
                }
            }
            when {
                list == null -> Unit
                libraryEmpty -> fullWidth("empty") { EmptyLibrary(onAdd) }
                list.isEmpty() -> fullWidth("no-match") {
                    Text(
                        "No recipes match.",
                        Modifier.fillMaxWidth().padding(top = 64.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> items(list, key = { it.recipe.id }) { item ->
                    RecipeCard(
                        item = item,
                        compact = compact,
                        onClick = { onOpen(item.recipe.id) },
                        modifier = Modifier.padding(bottom = if (compact) 8.dp else 12.dp),
                    )
                }
            }
        }
    }
}

private fun LazyGridScope.fullWidth(key: String, content: @Composable () -> Unit) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }
}

@Composable
private fun Header(compact: Boolean, onToggleView: () -> Unit, onCategories: () -> Unit, onSettings: () -> Unit) {
    Column(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 8.dp)) {
        // The icons sit 8 dp from the edge, closer than the content's 20 dp.
        Row(Modifier.fillMaxWidth().offset(x = 12.dp), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onToggleView) {
                if (compact) CookIcon(R.drawable.ic_view_cards, "Switch to big cards")
                else CookIcon(R.drawable.ic_view_grid, "Switch to compact grid")
            }
            IconButton(onClick = onCategories) { CookIcon(R.drawable.ic_tag, "Categories") }
            IconButton(onClick = onSettings) { CookIcon(R.drawable.ic_tune, "Settings") }
        }
        Text("My recipes", style = MaterialTheme.typography.displaySmall)
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = query,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
        placeholder = { Text("Search recipes or ingredients") },
        leadingIcon = { CookIcon(R.drawable.ic_search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingIcon = if (query.isEmpty()) null else {
            { IconButton(onClick = { onChange("") }) { CookIcon(R.drawable.ic_close, "Clear search") } }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.small,
        colors = fieldColors(),
    )
}

/** Category filter. The selected chip is yellow, bold and has a check mark, so color isn't the only sign. */
@Composable
private fun CategoryChips(categories: List<Pair<Long, String>>, selected: Long?, onSelect: (Long?) -> Unit) {
    LazyRow(
        // Bleed to the screen edges, so chips scroll out under the side padding.
        modifier = Modifier.bleed(SidePadding).padding(top = 6.dp, bottom = 10.dp),
        contentPadding = PaddingValues(horizontal = SidePadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "all") { CategoryChip("All", selected == null) { onSelect(null) } }
        items(categories, key = { it.first }) { (id, label) ->
            CategoryChip(label, selected == id) { onSelect(if (selected == id) null else id) }
        }
    }
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            )
        },
        modifier = Modifier.heightIn(min = 44.dp),
        leadingIcon = if (selected) {
            { CookIcon(R.drawable.ic_check, null, size = 18.dp) }
        } else null,
        shape = MaterialTheme.shapes.extraSmall,
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Color.Transparent,
            labelColor = MaterialTheme.colorScheme.onSurface,
            selectedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onTertiaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outline,
            selectedBorderColor = MaterialTheme.colorScheme.tertiaryContainer,
            borderWidth = 1.dp,
            selectedBorderWidth = 1.dp,
        ),
    )
}

/**
 * The whole card is one tap target with a rounded ripple. The text sits a few dp inside the card, so
 * the rounded bottom corners never cut into it (they did when the text went right to the edge).
 */
@Composable
private fun RecipeCard(item: RecipeWithDetails, compact: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val r = item.recipe
    Column(
        modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        RecipePicture(
            url = r.thumbnailUrl,
            title = r.title,
            modifier = Modifier.fillMaxWidth().height(if (compact) 118.dp else 188.dp),
            shape = if (compact) MaterialTheme.shapes.medium else MaterialTheme.shapes.large,
        )
        Column(Modifier.padding(start = 6.dp, end = 6.dp, top = if (compact) 8.dp else 10.dp, bottom = 10.dp)) {
            Text(
                r.title,
                style = if (compact) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                RecipeSummary.cardLine(r.prepMinutes, r.cookMinutes, item.ingredients.size, r.platform, compact),
                Modifier.padding(top = if (compact) 2.dp else 4.dp),
                style = if (compact) MaterialTheme.typography.bodySmall else MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyLibrary(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 72.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(88.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            CookIcon(R.drawable.ic_book, null, tint = MaterialTheme.colorScheme.onPrimaryContainer, size = 40.dp)
        }
        Text("No recipes yet", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(
            "Share a cooking video from Instagram, TikTok or YouTube to CookinStash, or paste a link.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        MainButton("Add your first recipe", onClick = onAdd, modifier = Modifier.padding(top = 10.dp))
    }
}

/** Lets a full-width child reach past the parent's [side] padding on both sides. */
private fun Modifier.bleed(side: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val extra = (side * 2).roundToPx()
    val width = constraints.maxWidth + extra
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-extra / 2, 0) }
}
