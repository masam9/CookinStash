package com.sabri.recipes.ui

import android.net.Uri
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.sabri.recipes.RecipeApp
import com.sabri.recipes.ui.add.AddRecipeScreen
import com.sabri.recipes.ui.categories.CategoriesScreen
import com.sabri.recipes.ui.edit.EditRecipeScreen
import com.sabri.recipes.ui.home.HomeScreen
import com.sabri.recipes.ui.recipe.RecipeDetailScreen
import com.sabri.recipes.ui.settings.SettingsScreen
import com.sabri.recipes.ui.theme.Motion

object Routes {
    const val HOME = "home"
    const val ADD = "add?text={text}&auto={auto}"
    const val RECIPE = "recipe/{id}"
    const val EDIT = "edit/{id}"
    const val CATEGORIES = "categories"
    const val SETTINGS = "settings"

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
 * All screens. Opening a screen by tapping something grows the screen out of it (shared bounds);
 * back shrinks it into it again. Opened from outside (a share, a notification) or after an import,
 * the screen slides in from the right instead. See docs/design/MOTION.md.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavHost(launch: LaunchRequest?, onLaunchHandled: () -> Unit) {
    val nav = rememberNavController()
    // What each open screen (by back stack entry id) grew out of. Lost on rotation; back then slides.
    val origins = remember { mutableStateMapOf<String, ScreenOrigin>() }

    /** Opens [route]; with [key], the new screen grows out of the element with that key. */
    fun open(route: String, key: String? = null, kind: ScreenOrigin.Kind = ScreenOrigin.Kind.WHOLE_SCREEN, pictureUrl: String? = null) {
        val from = nav.currentBackStackEntry?.destination?.route
        nav.navigate(route)
        val entry = nav.currentBackStackEntry ?: return
        if (key != null) origins[entry.id] = ScreenOrigin(key, from, kind, pictureUrl)
    }

    LaunchedEffect(launch) {
        when (launch) {
            is LaunchRequest.Share -> nav.navigate(Routes.add(launch.text)) { launchSingleTop = true }
            is LaunchRequest.OpenRecipe -> nav.navigate(Routes.recipe(launch.id)) { popUpTo(Routes.HOME) }
            is LaunchRequest.PrefillLink -> nav.navigate(Routes.add(launch.link, auto = false)) { launchSingleTop = true }
            null -> return@LaunchedEffect
        }
        onLaunchHandled()
    }

    // How [opened] was opened, if [other] is the screen it grew out of: going forward to [opened],
    // or closing [opened] back to [other]. Otherwise null, and the screens slide.
    fun link(opened: NavBackStackEntry, other: NavBackStackEntry): ScreenOrigin? =
        origins[opened.id]?.takeIf { it.fromRoute == other.destination.route }

    val topRoute = nav.currentBackStackEntryAsState().value?.destination?.route

    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransitionScope provides this, LocalTopRoute provides topRoute) {
            NavHost(
                navController = nav,
                startDestination = Routes.HOME,
                enterTransition = {
                    when (link(targetState, initialState)?.kind) {
                        ScreenOrigin.Kind.WHOLE_SCREEN -> EnterTransition.None
                        ScreenOrigin.Kind.PICTURE -> fadeIn(Motion.tween(Motion.Medium, Motion.Enter))
                        null -> slideInHorizontally(Motion.tween(Motion.Screen, Motion.Enter)) { it }
                    }
                },
                exitTransition = {
                    if (link(targetState, initialState) != null) ExitTransition.KeepUntilTransitionsFinished
                    else slideOutHorizontally(Motion.tween(Motion.Screen, Motion.Enter)) { -it / 4 }
                },
                popEnterTransition = {
                    if (link(initialState, targetState) != null) EnterTransition.None
                    else slideInHorizontally(Motion.tween(Motion.Screen, Motion.Enter)) { -it / 4 }
                },
                popExitTransition = {
                    when (link(initialState, targetState)?.kind) {
                        ScreenOrigin.Kind.WHOLE_SCREEN -> ExitTransition.KeepUntilTransitionsFinished
                        ScreenOrigin.Kind.PICTURE -> fadeOut(Motion.tween(Motion.Medium, Motion.Exit, delayMillis = Motion.Short))
                        null -> slideOutHorizontally(Motion.tween(Motion.Screen, Motion.Exit)) { it }
                    }
                },
            ) {
                composable(Routes.HOME) { entry ->
                    Screen(origins[entry.id]) {
                        HomeScreen(
                            onAdd = { open(Routes.add(), SharedKeys.ADD) },
                            onOpen = { id, loadedPicture ->
                                if (loadedPicture != null) {
                                    open(Routes.recipe(id), SharedKeys.picture(id), ScreenOrigin.Kind.PICTURE, loadedPicture)
                                } else {
                                    open(Routes.recipe(id), SharedKeys.card(id))
                                }
                            },
                            onCategories = { open(Routes.CATEGORIES, SharedKeys.CATEGORIES) },
                            onSettings = { open(Routes.SETTINGS, SharedKeys.SETTINGS) },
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
                    Screen(origins[entry.id]) {
                        AddRecipeScreen(
                            initialText = entry.arguments?.getString("text"),
                            autoStart = entry.arguments?.getBoolean("auto") ?: true,
                            onBack = { nav.popBackStack() },
                            onImported = { id ->
                                nav.navigate(Routes.recipe(id)) { popUpTo(Routes.HOME) }
                            },
                            onManual = { nav.navigate(Routes.edit(0)) { popUpTo(Routes.HOME) } },
                            onSettings = { open(Routes.SETTINGS, SharedKeys.SETTINGS) },
                        )
                    }
                }
                composable(Routes.RECIPE, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    val id = entry.arguments!!.getLong("id")
                    Screen(origins[entry.id]) {
                        RecipeDetailScreen(
                            recipeId = id,
                            onBack = { nav.popBackStack() },
                            onEdit = { open(Routes.edit(id), SharedKeys.edit(id)) },
                            onDeleted = { nav.popBackStack(Routes.HOME, inclusive = false) },
                        )
                    }
                }
                composable(Routes.EDIT, arguments = listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                    val id = entry.arguments!!.getLong("id")
                    Screen(origins[entry.id]) {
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
                composable(Routes.CATEGORIES) { entry ->
                    Screen(origins[entry.id]) { CategoriesScreen(onBack = { nav.popBackStack() }) }
                }
                composable(Routes.SETTINGS) { entry ->
                    Screen(origins[entry.id]) { SettingsScreen(onBack = { nav.popBackStack() }) }
                }
            }
        }
    }
}

/**
 * Wraps every screen: makes its enter/exit scope and its origin available to the screen, and lets
 * the whole screen grow out of the tapped element when it was opened that way.
 */
@Composable
private fun AnimatedContentScope.Screen(origin: ScreenOrigin?, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalScreenScope provides this, LocalScreenOrigin provides origin) {
        val grow = if (origin?.kind == ScreenOrigin.Kind.WHOLE_SCREEN) Modifier.sharedScreenBounds(origin.key, isScreen = true) else Modifier
        Box(Modifier.fillMaxSize().then(grow)) { content() }
    }
}
