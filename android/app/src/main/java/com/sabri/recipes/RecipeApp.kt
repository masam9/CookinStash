package com.sabri.recipes

import android.app.Application
import com.sabri.recipes.data.RecipeRepository
import com.sabri.recipes.data.Settings
import com.sabri.recipes.data.db.AppDatabase

/** Manual dependency container; screens grab what they need from here. */
class RecipeApp : Application() {
    val settings by lazy { Settings(this) }
    val database by lazy { AppDatabase.build(this) }
    val repository by lazy { RecipeRepository(database, settings) }
}
