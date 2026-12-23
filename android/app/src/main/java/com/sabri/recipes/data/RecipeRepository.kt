package com.sabri.recipes.data

import android.database.sqlite.SQLiteConstraintException
import android.util.Log
import com.sabri.recipes.data.db.AppDatabase
import com.sabri.recipes.data.db.CategoryEntity
import com.sabri.recipes.data.db.IngredientEntity
import com.sabri.recipes.data.db.RecipeEntity
import com.sabri.recipes.data.db.RecipeWithDetails
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.data.model.RecipeDto
import com.sabri.recipes.domain.ImportStage
import com.sabri.recipes.domain.UrlParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeoutOrNull

class RecipeRepository(
    private val db: AppDatabase,
    private val extractor: LocalExtractor,
    private val pictures: PictureStore,
    private val checked: CheckedIngredients,
) {
    private val recipes = db.recipeDao()
    private val categories = db.categoryDao()

    fun observeRecipes(categoryId: Long?, query: String): Flow<List<RecipeWithDetails>> =
        recipes.observeRecipes(categoryId, query.trim())

    fun observeRecipeCount(): Flow<Int> = recipes.observeCount()

    fun observeRecipe(id: Long): Flow<RecipeWithDetails?> = recipes.observeRecipe(id)
    suspend fun getRecipe(id: Long): RecipeWithDetails? = recipes.getRecipe(id)
    fun observeCategories(): Flow<List<CategoryEntity>> = categories.observeAll()

    /** Returns the id of an already-saved recipe for this link, if any. */
    suspend fun existingFor(sharedText: String): Long? {
        val url = UrlParser.findUrl(sharedText) ?: return null
        return recipes.findIdBySourceUrl(UrlParser.cleanUrl(url)) ?: recipes.findIdBySourceUrl(url)
    }

    /**
     * Extracts the recipe on the phone and saves it. Returns the new recipe id. Throws ExtractException.
     * [onStage] reports the progress (see [LocalExtractor.extract]).
     */
    suspend fun importFromLink(sharedText: String, onStage: suspend (ImportStage) -> Unit = {}): Long {
        val dto = try {
            extractor.extract(sharedText, onStage)
        } catch (t: Throwable) {
            throw ExtractException.from(t)
        }
        dto.source?.url?.let { url -> recipes.findIdBySourceUrl(url)?.let { return it } }
        return save(dto, originalUrl = UrlParser.findUrl(sharedText))
    }

    /** Fallback: the user pastes the caption/recipe text themselves. */
    suspend fun importFromText(text: String, sourceUrl: String?): Long {
        val dto = try {
            extractor.extractText(text)
        } catch (t: Throwable) {
            throw ExtractException.from(t)
        }
        return save(dto, originalUrl = sourceUrl)
    }

    private suspend fun save(dto: RecipeDto, originalUrl: String?): Long {
        val url = dto.source?.url ?: originalUrl
        val recipe = RecipeEntity(
            title = dto.title.ifBlank { "Untitled recipe" },
            servings = dto.servings,
            prepMinutes = dto.prepMinutes,
            cookMinutes = dto.cookMinutes,
            sourceUrl = url,
            platform = dto.source?.platform ?: UrlParser.platformOf(url),
            author = dto.source?.author,
            thumbnailUrl = dto.source?.thumbnail,
            steps = dto.steps,
            warnings = dto.warnings,
        )
        val ingredients = dto.ingredients.map {
            IngredientEntity(
                recipeId = 0, position = 0, section = it.section?.takeIf(String::isNotBlank),
                quantity = it.quantity, unit = it.unit?.takeIf(String::isNotBlank),
                name = it.name, note = it.note?.takeIf(String::isNotBlank),
            )
        }
        return saveThenKeepPicture(
            insert = { recipes.insertFull(recipe, ingredients) },
            thumbnail = dto.source?.thumbnail,
            download = pictures::download,
        )
    }

    /**
     * Saving an edited recipe clears its ticks: its ingredients get new ids, and old ticks could land
     * on the wrong ingredient.
     */
    suspend fun saveEdited(recipe: RecipeEntity, ingredients: List<IngredientEntity>): Long =
        if (recipe.id == 0L) {
            recipes.insertFull(recipe, ingredients)
        } else {
            recipes.replaceFull(recipe, ingredients)
            checked.clear(recipe.id)
            recipe.id
        }

    /** Deletes the recipe, then its ticks and its picture. A picture left behind is cleaned up by the next picture sync. */
    suspend fun delete(id: Long) {
        recipes.deleteRecipe(id)
        checked.clear(id)
        pictures.delete(id)
    }

    // Ticked ingredients (see CheckedIngredients). Read right away, without waiting, so a recipe has
    // its ticks in its very first frame.

    fun checkedIngredients(recipeId: Long): Set<Long> = checked.get(recipeId)
    fun toggleChecked(recipeId: Long, ingredientId: Long): Set<Long> = checked.toggle(recipeId, ingredientId)
    fun clearChecked(recipeId: Long) = checked.clear(recipeId)
    fun pruneChecked(recipeId: Long, ingredientIds: Collection<Long>): Set<Long> = checked.prune(recipeId, ingredientIds)
    suspend fun setCategories(recipeId: Long, ids: Collection<Long>) = recipes.setCategories(recipeId, ids)

    /** Returns the new category's id, or -1 when the name is already taken (nothing is added). */
    suspend fun addCategory(name: String, emoji: String): Long =
        categories.insert(CategoryEntity(name = name.trim(), emoji = emoji.trim(), sortOrder = categories.nextSortOrder()))

    /**
     * Gives [c] a new name and emoji. Returns false, and changes nothing, when another category already
     * has exactly that name: the dialog checks names first, this only makes sure a missed case can't
     * crash the app.
     */
    suspend fun renameCategory(c: CategoryEntity, name: String, emoji: String): Boolean =
        try {
            categories.update(c.copy(name = name.trim(), emoji = emoji.trim()))
            true
        } catch (e: SQLiteConstraintException) {
            Log.w("Categories", "category ${c.id}: name already taken (${e.javaClass.simpleName})")
            false
        }

    suspend fun updateCategory(c: CategoryEntity) = categories.update(c)
    suspend fun deleteCategory(c: CategoryEntity) = categories.delete(c)
}

private const val PICTURE_TIMEOUT_MS = 15_000L

/**
 * Inserts the recipe ([insert]), then keeps its picture on the phone if [thumbnail] is a web link.
 * Returns the new id whatever happens with the picture: a failed or slow download (more than
 * [timeoutMs]) never breaks the import, and the picture sync tries again later.
 */
internal suspend fun saveThenKeepPicture(
    insert: suspend () -> Long,
    thumbnail: String?,
    download: suspend (id: Long, url: String) -> Boolean,
    timeoutMs: Long = PICTURE_TIMEOUT_MS,
): Long {
    val id = insert()
    if (thumbnail != null && PictureStore.isWebLink(thumbnail)) {
        try {
            if (withTimeoutOrNull(timeoutMs) { download(id, thumbnail) } == null) {
                Log.w("Pictures", "picture $id: took too long, the picture sync tries again later")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("Pictures", "picture $id: ${e.javaClass.simpleName}")
        }
    }
    return id
}
