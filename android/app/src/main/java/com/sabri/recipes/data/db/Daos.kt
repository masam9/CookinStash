package com.sabri.recipes.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RecipeDao {
    /** Library list: optional category filter and search over title + ingredient names. */
    @Transaction
    @Query(
        """
        SELECT * FROM recipes r
        WHERE (:categoryId IS NULL OR r.id IN (SELECT recipeId FROM recipe_category WHERE categoryId = :categoryId))
          AND (:query = '' OR r.title LIKE '%' || :query || '%'
               OR r.id IN (SELECT recipeId FROM ingredients WHERE name LIKE '%' || :query || '%'))
        ORDER BY r.createdAt DESC
        """
    )
    fun observeRecipes(categoryId: Long?, query: String): Flow<List<RecipeWithDetails>>

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id")
    fun observeRecipe(id: Long): Flow<RecipeWithDetails?>

    @Transaction
    @Query("SELECT * FROM recipes WHERE id = :id")
    suspend fun getRecipe(id: Long): RecipeWithDetails?

    @Query("SELECT id FROM recipes WHERE sourceUrl = :url LIMIT 1")
    suspend fun findIdBySourceUrl(url: String): Long?

    /** True while there are no recipes at all (the backup's "Nothing to back up yet."). */
    @Query("SELECT NOT EXISTS(SELECT 1 FROM recipes)")
    fun observeIsEmpty(): Flow<Boolean>

    /** How many recipes there are (Home's title plays when there's a new one). */
    @Query("SELECT COUNT(*) FROM recipes")
    fun observeCount(): Flow<Int>

    /** Every recipe with its details, newest first (for the backup export). */
    @Transaction
    @Query("SELECT * FROM recipes ORDER BY createdAt DESC")
    suspend fun getAll(): List<RecipeWithDetails>

    /** Each recipe's id, title and link (for the backup import's "already have it"). */
    @Query("SELECT id, title, sourceUrl FROM recipes")
    suspend fun recipeKeys(): List<RecipeKey>

    /** Every ingredient name, by recipe and in order (for the backup import's "already have it"). */
    @Query("SELECT recipeId, name FROM ingredients ORDER BY recipeId, position")
    suspend fun ingredientNames(): List<IngredientName>

    /** Where each recipe's picture can come from (for the picture sync). Read only. */
    @Query("SELECT id, thumbnailUrl, sourceUrl FROM recipes")
    suspend fun pictureSources(): List<PictureSource>

    @Insert
    suspend fun insertRecipe(recipe: RecipeEntity): Long

    @Update
    suspend fun updateRecipe(recipe: RecipeEntity)

    @Query("DELETE FROM recipes WHERE id = :id")
    suspend fun deleteRecipe(id: Long)

    @Insert
    suspend fun insertIngredients(items: List<IngredientEntity>)

    @Query("DELETE FROM ingredients WHERE recipeId = :recipeId")
    suspend fun deleteIngredients(recipeId: Long)

    @Query("DELETE FROM recipe_category WHERE recipeId = :recipeId")
    suspend fun clearCategories(recipeId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRefs(refs: List<RecipeCategoryCrossRef>)

    @Transaction
    suspend fun insertFull(recipe: RecipeEntity, ingredients: List<IngredientEntity>): Long {
        val id = insertRecipe(recipe)
        insertIngredients(ingredients.mapIndexed { i, ing -> ing.copy(id = 0, recipeId = id, position = i) })
        return id
    }

    @Transaction
    suspend fun replaceFull(recipe: RecipeEntity, ingredients: List<IngredientEntity>) {
        updateRecipe(recipe)
        deleteIngredients(recipe.id)
        insertIngredients(ingredients.mapIndexed { i, ing -> ing.copy(id = 0, recipeId = recipe.id, position = i) })
    }

    @Transaction
    suspend fun setCategories(recipeId: Long, categoryIds: Collection<Long>) {
        clearCategories(recipeId)
        insertCrossRefs(categoryIds.map { RecipeCategoryCrossRef(recipeId, it) })
    }
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY sortOrder, name")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY sortOrder, name")
    suspend fun getAll(): List<CategoryEntity>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM categories")
    suspend fun nextSortOrder(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    @Delete
    suspend fun delete(category: CategoryEntity)
}

/** A recipe's id and the links its picture can come from. Not a table, just the result of [RecipeDao.pictureSources]. */
data class PictureSource(val id: Long, val thumbnailUrl: String?, val sourceUrl: String?)

/** A recipe's id, title and link. Not a table, just the result of [RecipeDao.recipeKeys]. */
data class RecipeKey(val id: Long, val title: String, val sourceUrl: String?)

/** One ingredient's recipe and name. Not a table, just the result of [RecipeDao.ingredientNames]. */
data class IngredientName(val recipeId: Long, val name: String)
