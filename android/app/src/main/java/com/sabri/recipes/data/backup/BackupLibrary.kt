package com.sabri.recipes.data.backup

import com.sabri.recipes.data.db.CategoryDao
import com.sabri.recipes.data.db.CategoryEntity
import com.sabri.recipes.data.db.IngredientEntity
import com.sabri.recipes.data.db.RecipeCategoryCrossRef
import com.sabri.recipes.data.db.RecipeDao
import com.sabri.recipes.data.db.RecipeEntity
import com.sabri.recipes.domain.CategoryName
import com.sabri.recipes.domain.CategoryNames

/** What the backup reads from and adds to the library. [RoomBackupLibrary] is the real one. */
interface BackupLibrary {
    /** Every recipe with its ingredients and categories, and every category in its order. */
    suspend fun snapshot(): LibrarySnapshot
    suspend fun existingRecipes(): List<ExistingRecipe>
    suspend fun categories(): List<CategoryName>
    suspend fun nextSortOrder(): Int

    /** Returns the new category's id, or -1 when the name is taken. */
    suspend fun addCategory(name: String, emoji: String, sortOrder: Int): Long

    /** Adds [recipe] with its ingredients and its links to [categoryIds]. Returns the new id. */
    suspend fun addRecipe(recipe: ImportRecipe, categoryIds: List<Long>): Long
}

/** The library in Room. Call it inside one transaction (see BackupController). */
class RoomBackupLibrary(private val recipes: RecipeDao, private val categories: CategoryDao) : BackupLibrary {
    override suspend fun snapshot() = LibrarySnapshot(recipes.getAll(), categories.getAll())

    override suspend fun existingRecipes(): List<ExistingRecipe> {
        val names = recipes.ingredientNames().groupBy({ it.recipeId }, { it.name }) // in position order
        return recipes.recipeKeys().map { ExistingRecipe(it.sourceUrl, it.title, names[it.id].orEmpty()) }
    }

    override suspend fun categories() = categories.getAll().map { CategoryName(it.id, it.name) }

    override suspend fun nextSortOrder() = categories.nextSortOrder()

    override suspend fun addCategory(name: String, emoji: String, sortOrder: Int): Long =
        categories.insert(CategoryEntity(name = name, emoji = emoji, sortOrder = sortOrder))

    override suspend fun addRecipe(recipe: ImportRecipe, categoryIds: List<Long>): Long {
        val id = recipes.insertFull(recipe.toEntity(), recipe.toIngredientEntities())
        if (categoryIds.isNotEmpty()) recipes.insertCrossRefs(categoryIds.map { RecipeCategoryCrossRef(id, it) })
        return id
    }
}

/** A recipe the commit added, with the new id. */
data class AddedRecipe(val id: Long, val recipe: ImportRecipe)

data class Committed(val added: List<AddedRecipe>, val skipped: Int)

object BackupImporter {
    /**
     * Adds the new recipes of [content] and the categories they need. Runs inside the transaction and
     * makes the plan again there, because a shared recipe may have been saved since the question. My
     * categories keep their emoji and order; new ones go to the end in the file's order. Throws when
     * anything fails, so the transaction rolls everything back. Pictures are not touched here: they're
     * put in place only after the commit.
     */
    suspend fun commit(content: BackupContent, library: BackupLibrary): Committed {
        val known = library.categories().toMutableList()
        val plan = BackupPlan.make(content, library.existingRecipes(), known)
        if (plan.newRecipes.isEmpty()) return Committed(emptyList(), plan.skipped)
        var sortOrder = library.nextSortOrder()
        for (c in plan.newCategories) {
            val id = library.addCategory(c.name, c.emoji, sortOrder++)
            check(id > 0) { "a new category's name was taken" }
            known += CategoryName(id, c.name)
        }
        val added = plan.newRecipes.map { r ->
            val ids = r.categories.mapNotNull { CategoryNames.existingId(it, known) }.distinct()
            AddedRecipe(library.addRecipe(r, ids), r)
        }
        return Committed(added, plan.skipped)
    }
}

/** The recipe row: a new id, no picture link (the picture is in the file), its original date. */
internal fun ImportRecipe.toEntity() = RecipeEntity(
    title = title,
    servings = servings,
    prepMinutes = prepMinutes,
    cookMinutes = cookMinutes,
    sourceUrl = sourceUrl,
    platform = platform,
    author = author,
    thumbnailUrl = null,
    steps = steps,
    warnings = warnings,
    notes = notes,
    createdAt = createdAt,
)

/** The ingredient rows, in order; RecipeDao.insertFull sets the ids, the recipe and the positions. */
internal fun ImportRecipe.toIngredientEntities() = ingredients.mapIndexed { i, it ->
    IngredientEntity(recipeId = 0, position = i, section = it.section, quantity = it.quantity, unit = it.unit, name = it.name, note = it.note)
}
