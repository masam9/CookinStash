package com.sabri.recipes.data

import com.sabri.recipes.data.db.AppDatabase
import com.sabri.recipes.data.db.CategoryEntity
import com.sabri.recipes.data.db.IngredientEntity
import com.sabri.recipes.data.db.RecipeEntity
import com.sabri.recipes.data.db.RecipeWithDetails
import com.sabri.recipes.data.model.ExtractException
import com.sabri.recipes.data.model.RecipeDto
import com.sabri.recipes.domain.ImportStage
import com.sabri.recipes.domain.UrlParser
import kotlinx.coroutines.flow.Flow

class RecipeRepository(
    private val db: AppDatabase,
    private val extractor: LocalExtractor,
) {
    private val recipes = db.recipeDao()
    private val categories = db.categoryDao()

    fun observeRecipes(categoryId: Long?, query: String): Flow<List<RecipeWithDetails>> =
        recipes.observeRecipes(categoryId, query.trim())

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
        return recipes.insertFull(recipe, ingredients)
    }

    suspend fun saveEdited(recipe: RecipeEntity, ingredients: List<IngredientEntity>): Long =
        if (recipe.id == 0L) recipes.insertFull(recipe, ingredients)
        else recipes.replaceFull(recipe, ingredients).let { recipe.id }

    suspend fun delete(id: Long) = recipes.deleteRecipe(id)
    suspend fun setCategories(recipeId: Long, ids: Collection<Long>) = recipes.setCategories(recipeId, ids)

    suspend fun addCategory(name: String, emoji: String): Long =
        categories.insert(CategoryEntity(name = name.trim(), emoji = emoji.trim(), sortOrder = categories.nextSortOrder()))

    suspend fun updateCategory(c: CategoryEntity) = categories.update(c)
    suspend fun deleteCategory(c: CategoryEntity) = categories.delete(c)
}
