package com.sabri.recipes.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Junction
import androidx.room.PrimaryKey
import androidx.room.Relation

@Entity(tableName = "recipes")
data class RecipeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val servings: Int?,
    val prepMinutes: Int?,
    val cookMinutes: Int?,
    val sourceUrl: String?,
    val platform: String?,
    val author: String?,
    val thumbnailUrl: String?,
    val steps: List<String>,
    val warnings: List<String> = emptyList(),
    val notes: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "ingredients",
    foreignKeys = [ForeignKey(
        entity = RecipeEntity::class,
        parentColumns = ["id"],
        childColumns = ["recipeId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("recipeId"), Index("name")],
)
data class IngredientEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeId: Long,
    val position: Int,
    val section: String?,
    val quantity: Double?,
    val unit: String?,
    val name: String,
    val note: String?,
)

@Entity(tableName = "categories", indices = [Index(value = ["name"], unique = true)])
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String = "",
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "recipe_category",
    primaryKeys = ["recipeId", "categoryId"],
    foreignKeys = [
        ForeignKey(RecipeEntity::class, ["id"], ["recipeId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(CategoryEntity::class, ["id"], ["categoryId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("categoryId")],
)
data class RecipeCategoryCrossRef(val recipeId: Long, val categoryId: Long)

data class RecipeWithDetails(
    @Embedded val recipe: RecipeEntity,
    @Relation(parentColumn = "id", entityColumn = "recipeId")
    val ingredients: List<IngredientEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "id",
        associateBy = Junction(RecipeCategoryCrossRef::class, parentColumn = "recipeId", entityColumn = "categoryId"),
    )
    val categories: List<CategoryEntity>,
) {
    val sortedIngredients: List<IngredientEntity> get() = ingredients.sortedBy { it.position }
}
