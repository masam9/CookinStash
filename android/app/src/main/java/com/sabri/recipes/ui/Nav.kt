package com.sabri.recipes.ui

import android.net.Uri
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sabri.recipes.RecipeApp
import com.sabri.recipes.ui.add.AddRecipeCard
import com.sabri.recipes.ui.add.AddRecipeScreen
import com.sabri.recipes.ui.cards.HomeCard
import com.sabri.recipes.ui.cards.HomeCardsHost
import com.sabri.recipes.ui.cards.LocalHomeCards
import com.sabri.recipes.ui.cards.rememberHomeCardsState
import com.sabri.recipes.ui.categories.CategoriesCard
import com.sabri.recipes.ui.edit.EditRecipeScreen
import com.sabri.recipes.ui.home.HomeScreen
import com.sabri.recipes.ui.recipe.RecipeDetailScreen
import com.sabri.recipes.ui.settings.LocalSettingsSheet
import com.sabri.recipes.ui.settings.SettingsSheetHost
import com.sabri.recipes.ui.settings.rememberSettingsSheetState
import com.sabri.recipes.ui.theme.Motion

object Routes {
    const val HOME = "home"
    const val ADD = "add?text={text}&auto={auto}"
    const val RECIPE = "recipe/{id}"
    const val EDIT = "edit/{id}"

    /** [auto] = start importing [text] right away (a share); false = only fill in the link. */
    fun add(text: String? = null, auto: Boolean = true) =
        if (text == null) "add" else "add?text=${Uri.encode(text)}&auto=$auto"
    fun recipe(id: Long) = "recipe/$id"
    fun edit(id: Long) = "edit/$id" // 0 = new manual recipe
}

@Composable
fun appContainer(): RecipeApp = LocalContext.current.applicationContext as RecipeApp

/** Why the app was opened from outside: a share, or a tap on one of our notifications. */
sealed interface LaunchRequest {
    data class Share(val text: String) : LaunchRequest
    data class OpenRecipe(val id: Long) : LaunchRequest
    data class PrefillLink(val link: String) : LaunchRequest
}

/**
 * All screens. Moving between them is the shared axis: the new screen slides in from 30 dp to the
 * right while fading in, the old one slides 30 dp to the left while fading out; back is the reverse.
 * The one exception is opening a recipe from its picture on Home (see RecipeDetailScreen).
 * Settings isn't a screen: it's a sheet over the current screen (SettingsSheetHost). Add recipe and
 * Categories on Home aren't screens either: they're glass cards over Home (HomeCardsHost). A shared
 * link and the "Couldn't get the recipe" notification still open the Add screen.
 * See docs/design/MOTION.md.
 */
@Composable
fun AppNavHost(launch: LaunchRequest?, onLaunchHandled: () -> Unit) {
    val nav = rememberNavController()
    // Recipes opened from a card picture (by back stack entry id). Lost on rotation; back then slides.
    val origins = remember { mutableStateMapOf<String, ScreenOrigin>() }
    val settingsSheet = rememberSettingsSheetState()
    val cards = rememberHomeCardsState()

    fun openRecipe(id: Long, picture: PictureOrigin?) {
        val from = nav.currentBackStackEntry?.destination?.route
        nav.navigate(Routes.recipe(id))
        val entry = nav.currentBackStackEntry ?: return
        if (picture != null) origins[entry.id] = ScreenOrigin(from, picture.url, picture.bounds, picture.cornerPx)
    }

    LaunchedEffect(launch) {
        // A share or a notification tap shows its screen, not settings or a card.
        if (launch != null) {
            settingsSheet.close()
            cards.close()
        }
        when (launch) {
            is LaunchRequest.Share -> nav.navigate(Routes.add(launch.text)) { launchSingleTop = true }
            is LaunchRequest.OpenRecipe -> nav.navigate(Routes.recipe(launch.id)) { popUpTo(Routes.HOME) }
            is LaunchRequest.PrefillLink -> nav.navigate(Routes.add(launch.link, auto = false)) { launchSingleTop = true }
            null -> return@LaunchedEffect
        }
        onLaunchHandled()
    }

    // True if [opened] is a recipe opened from a picture on [other]: going forward to it, or closing
    // it back to [other]. Then the recipe screen does the motion itself.
    fun fromPicture(opened: NavBackStackEntry, other: NavBackStackEntry): Boolean =
        origins[opened.id]?.fromRoute == other.destination.route

    val topRoute = nav.currentBackStackEntryAsState().value?.destination?.route
    val slide = with(LocalDensity.current) { Motion.ScreenSlideDp.dp.roundToPx() }
    val move = Motion.tween<IntOffset>(Motion.Screen, Motion.Standard)
    // The old screen is gone before the new one shows, so the two are never drawn over each other.
    val fadeOutOld = fadeOut(Motion.tween(Motion.Fade, Motion.Exit))
    val fadeInNew = fadeIn(Motion.tween(Motion.Screen - Motion.Fade, Motion.Enter, delayMillis = Motion.Fade))

    CompositionLocalProvider(LocalTopRoute provides topRoute, LocalSettingsSheet provides settingsSheet, LocalHomeCards provides cards) {
        SettingsSheetHost(settingsSheet) {
            HomeCardsHost(
                state = cards,
                topRoute = topRoute,
                card = { card, arrival, title ->
                    when (card) {
                        HomeCard.ADD -> AddRecipeCard(
                            title = title,
                            arrival = arrival,
                            // Saved: the card closes into the + and the recipe opens, as after an import
                            // on the Add screen. Not when the card was closed meanwhile.
                            onImported = { id ->
                                if (cards.open == HomeCard.ADD) {
                                    cards.close()
                                    nav.navigate(Routes.recipe(id)) { popUpTo(Routes.HOME) }
                                }
                            },
                            onManual = {
                                cards.close()
                                nav.navigate(Routes.edit(0)) { popUpTo(Routes.HOME) }
                            },
                            onSettings = {
                                cards.close()
                                settingsSheet.open()
                            },
                        )
                        HomeCard.CATEGORIES -> CategoriesCard(title = title, arrival = arrival)
                    }
                },
            ) {
                NavHost(
                    navController = nav,
                    startDestination = Routes.HOME,
                    // Between the fades the background shows, not the window behind the app.
                    modifier = Modifier.background(MaterialTheme.colorScheme.background),
                    enterTransition = {
                        if (fromPicture(targetState, initialState)) EnterTransition.None
                        else slideInHorizontally(move) { slide } + fadeInNew
                    },
                    exitTransition = {
                        // Opening a recipe from its picture: Home stays fully visible behind it until the opening
                        // is done, the mirror of going back (popExitTransition below).
                        if (fromPicture(targetState, initialState)) ExitTransition.KeepUntilTransitionsFinished
                        else slideOutHorizontally(move) { -slide } + fadeOutOld
                    },
                    popEnterTransition = {
                        if (fromPicture(initialState, targetState)) EnterTransition.None
                        else slideInHorizontally(move) { -slide } + fadeInNew
                    },
                    popExitTransition = {
                        if (fromPicture(initialState, targetState)) ExitTransition.KeepUntilTransitionsFinished
                        else slideOutHorizontally(move) { slide } + fadeOutOld
                    },
                ) {
                    composable(Routes.HOME) {
                        Screen(null) {
                            HomeScreen(
                                onAdd = { cards.open(HomeCard.ADD) },
                                onOpen = { id, picture -> openRecipe(id, picture) },
                                onCategories = { cards.open(HomeCard.CATEGORIES) },
                                onSettings = settingsSheet::open,
                            )
                        }
                    }
                    composable(
                        Routes.ADD,
                        arguments = listOf(
                            navArgument("text") { type = NavType.StringType; nullable = true; defaultValue = null },
                            navArgument("auto") { type = NavType.BoolType; defaultValue = true },
                        ),
                    ) { entry ->
                        Screen(null) {
                            AddRecipeScreen(
                                initialText = entry.arguments?.getString("text"),
                                autoStart = entry.arguments?.getBoolean("auto") ?: true,
                                onBack = { nav.popBackStack() },
                                onImported = { id ->
                                    nav.navigate(Routes.recipe(id)) { popUpTo(Routes.HOME) }
                                },
                                onManual = { nav.navigate(Routes.edit(0)) { popUpTo(Routes.HOME) } },
                                onSettings = settingsSheet::open,
                            )
                        }
                    }
                    composable(Routes.RECIPE, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                        val id = entry.arguments!!.getLong("id")
                        Screen(origins[entry.id]) {
                            RecipeDetailScreen(
                                recipeId = id,
                                onBack = { nav.popBackStack() },
                                onEdit = { nav.navigate(Routes.edit(id)) },
                                onDeleted = { nav.popBackStack(Routes.HOME, inclusive = false) },
                            )
                        }
                    }
                    composable(Routes.EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                        val id = entry.arguments!!.getLong("id")
                        Screen(null) {
                            EditRecipeScreen(
                                recipeId = id,
                                onBack = { nav.popBackStack() },
                                onSaved = { savedId ->
                                    if (id == 0L) nav.navigate(Routes.recipe(savedId)) { popUpTo(Routes.HOME) }
                                    else nav.popBackStack()
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Where a card's loaded picture was when it was tapped (root coordinates, px). */
data class PictureOrigin(val url: String, val bounds: Rect, val cornerPx: Float)

/** Wraps every screen: makes its enter/exit scope and its origin available to the screen. */
@Composable
private fun AnimatedContentScope.Screen(origin: ScreenOrigin?, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalScreenScope provides this, LocalScreenOrigin provides origin, content = content)
}
