package com.sabri.recipes.ui

import androidx.compose.runtime.mutableStateListOf
import com.sabri.recipes.RecipeApp
import com.sabri.recipes.data.db.CategoryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Things that shrink away on screen before they are really deleted (docs/design/MOTION.md,
 * "Deleting"). The delete itself runs in the app scope, so it still happens when the screen is left
 * during the animation.
 */
object Leaving {
    /** Recipes whose card is shrinking away on Home. */
    val recipes = mutableStateListOf<Long>()

    /** Categories whose row is shrinking away on Categories. */
    val categories = mutableStateListOf<Long>()

    /**
     * Deletes the recipe [id] after [afterMillis] (the time its card needs to shrink away). The id
     * stays marked a moment longer, until the list on Home no longer has the recipe; otherwise the
     * card could flash back in between.
     */
    fun deleteRecipe(app: RecipeApp, id: Long, afterMillis: Int) {
        recipes.add(id)
        app.appScope.launch {
            delay(afterMillis.toLong())
            try {
                app.repository.delete(id)
                delay(UNMARK_DELAY)
            } finally {
                withContext(Dispatchers.Main) { recipes.remove(id) }
            }
        }
    }

    /** Deletes [category] after [afterMillis] (the time its row needs to shrink away). */
    fun deleteCategory(app: RecipeApp, category: CategoryEntity, afterMillis: Int) {
        categories.add(category.id)
        app.appScope.launch {
            delay(afterMillis.toLong())
            try {
                app.repository.deleteCategory(category)
                delay(UNMARK_DELAY)
            } finally {
                withContext(Dispatchers.Main) { categories.remove(category.id) }
            }
        }
    }

    private const val UNMARK_DELAY = 1000L
}
