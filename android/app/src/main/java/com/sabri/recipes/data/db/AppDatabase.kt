package com.sabri.recipes.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Converters {
    @TypeConverter
    fun fromList(value: List<String>): String = Json.encodeToString(value)

    @TypeConverter
    fun toList(value: String): List<String> =
        runCatching { Json.decodeFromString<List<String>>(value) }.getOrDefault(emptyList())
}

@Database(
    entities = [RecipeEntity::class, IngredientEntity::class, CategoryEntity::class, RecipeCategoryCrossRef::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun recipeDao(): RecipeDao
    abstract fun categoryDao(): CategoryDao

    companion object {
        private val DEFAULT_CATEGORIES = listOf(
            "🍳" to "Breakfast", "🥗" to "Lunch", "🍝" to "Dinner",
            "🍰" to "Dessert", "🥤" to "Snacks & Drinks", "📦" to "Meal prep",
        )

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "recipes.db")
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        DEFAULT_CATEGORIES.forEachIndexed { i, (emoji, name) ->
                            db.execSQL(
                                "INSERT INTO categories (name, emoji, sortOrder) VALUES (?, ?, ?)",
                                arrayOf<Any>(name, emoji, i),
                            )
                        }
                    }
                })
                .build()
    }
}
