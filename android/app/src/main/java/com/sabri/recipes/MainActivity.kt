package com.sabri.recipes

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import com.sabri.recipes.ui.AppNavHost
import com.sabri.recipes.ui.LaunchRequest
import com.sabri.recipes.ui.components.LocalThemeReveal
import com.sabri.recipes.ui.components.rememberThemeReveal
import com.sabri.recipes.ui.components.themeReveal
import com.sabri.recipes.ui.theme.RecipeTheme
import com.sabri.recipes.work.Notifications

class MainActivity : ComponentActivity() {

    /** A share or notification tap; consumed by the nav host once handled. */
    private val launch = mutableStateOf<LaunchRequest?>(null)

    // The answer doesn't matter here: without the permission the import still works, just silently.
    private val askNotifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        val settings = (application as RecipeApp).settings
        setContent {
            val color by settings.appColor.collectAsState()
            val mode by settings.appMode.collectAsState()
            val dark = mode.isDark(isSystemInDarkTheme())
            // The status and navigation bar icons follow the app's mode, not the phone's: a dark
            // app on a light phone needs light icons, and the other way round.
            LaunchedEffect(dark) { applySystemBars(dark) }
            RecipeTheme(color = color, mode = mode) {
                // Changing the color or mode in Settings spreads the new colors from the tapped spot.
                val reveal = rememberThemeReveal()
                CompositionLocalProvider(LocalThemeReveal provides reveal) {
                    Box(Modifier.fillMaxSize().themeReveal(reveal)) {
                        AppNavHost(
                            launch = launch.value,
                            onLaunchHandled = { launch.value = null },
                        )
                    }
                }
            }
        }
    }

    private fun applySystemBars(dark: Boolean) {
        val transparent = android.graphics.Color.TRANSPARENT
        enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(transparent) else SystemBarStyle.light(transparent, transparent),
            // Same scrims as enableEdgeToEdge() uses by default, for 3-button navigation.
            navigationBarStyle = if (dark) SystemBarStyle.dark(NAV_SCRIM_DARK) else SystemBarStyle.light(NAV_SCRIM_LIGHT, NAV_SCRIM_DARK),
        )
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val recipeId = intent.getLongExtra(Notifications.EXTRA_OPEN_RECIPE, -1L)
        val prefill = intent.getStringExtra(Notifications.EXTRA_PREFILL_LINK)
        when {
            intent.action == Intent.ACTION_SEND && intent.type == "text/plain" ->
                intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
                    launch.value = LaunchRequest.Share(it)
                    askForNotificationsOnce()
                }
            recipeId > 0 -> launch.value = LaunchRequest.OpenRecipe(recipeId)
            prefill != null -> launch.value = LaunchRequest.PrefillLink(prefill)
        }
    }

    /** Android 13+: ask at the first share, so "Recipe ready" can reach the user after they leave the app. */
    private fun askForNotificationsOnce() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || Notifications.canPost(this)) return
        val prefs = getSharedPreferences("ui", MODE_PRIVATE)
        if (prefs.getBoolean(KEY_ASKED_NOTIFICATIONS, false)) return
        prefs.edit().putBoolean(KEY_ASKED_NOTIFICATIONS, true).apply()
        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private companion object {
        const val KEY_ASKED_NOTIFICATIONS = "asked_notifications"
        val NAV_SCRIM_LIGHT = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
        val NAV_SCRIM_DARK = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)
    }
}
