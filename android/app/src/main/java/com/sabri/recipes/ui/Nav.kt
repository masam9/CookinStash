package com.sabri.recipes.ui

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sabri.recipes.RecipeApp
import com.sabri.recipes.ui.add.AddRecipeScreen
import com.sabri.recipes.ui.categories.CategoriesScreen
import com.sabri.recipes.ui.edit.EditRecipeScreen
import com.sabri.recipes.ui.home.HomeScreen
import com.sabri.recipes.ui.recipe.RecipeDetailScreen
import com.sabri.recipes.ui.settings.SettingsScreen

object Routes {
    const val HOME = "home"
    const val ADD = "add?text={text}"
    const val RECIPE = "recipe/{id}"
    const val EDIT = "edit/{id}"
    const val CATEGORIES = "categories"
    const val SETTINGS = "settings"

    fun add(text: String? = null) = if (text == null) "add" else "add?text=${Uri.encode(text)}"
    fun recipe(id: Long) = "recipe/$id"
    fun edit(id: Long) = "edit/$id" // 0 = new manual recipe
}

@Composable
fun appContainer(): RecipeApp = LocalContext.current.applicationContext as RecipeApp

@Composable
fun AppNavHost(sharedText: String?, onSharedTextHandled: () -> Unit) {
    val nav = rememberNavController()

    LaunchedEffect(sharedText) {
        if (sharedText != null) {
            nav.navigate(Routes.add(sharedText)) { launchSingleTop = true }
            onSharedTextHandled()
        }
    }

    NavHost(navController = nav, startDestination = Routes.HOME) {
        composable(Routes.HOME) {
            HomeScreen(
                onAdd = { nav.navigate(Routes.add()) },
                onOpen = { nav.navigate(Routes.recipe(it)) },
                onCategories = { nav.navigate(Routes.CATEGORIES) },
                onSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(
            Routes.ADD,
            arguments = listOf(navArgument("text") { type = NavType.StringType; nullable = true; defaultValue = null }),
        ) { entry ->
            AddRecipeScreen(
                initialText = entry.arguments?.getString("text"),
                onBack = { nav.popBackStack() },
                onImported = { id ->
                    nav.navigate(Routes.recipe(id)) { popUpTo(Routes.HOME) }
                },
                onManual = { nav.navigate(Routes.edit(0)) { popUpTo(Routes.HOME) } },
                onSettings = { nav.navigate(Routes.SETTINGS) },
            )
        }
        composable(Routes.RECIPE, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments!!.getLong("id")
            RecipeDetailScreen(
                recipeId = id,
                onBack = { nav.popBackStack() },
                onEdit = { nav.navigate(Routes.edit(id)) },
                onDeleted = { nav.popBackStack(Routes.HOME, inclusive = false) },
            )
        }
        composable(Routes.EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
            val id = entry.arguments!!.getLong("id")
            EditRecipeScreen(
                recipeId = id,
                onBack = { nav.popBackStack() },
                onSaved = { savedId ->
                    if (id == 0L) nav.navigate(Routes.recipe(savedId)) { popUpTo(Routes.HOME) }
                    else nav.popBackStack()
                },
            )
        }
        composable(Routes.CATEGORIES) { CategoriesScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.SETTINGS) { SettingsScreen(onBack = { nav.popBackStack() }) }
    }
}
