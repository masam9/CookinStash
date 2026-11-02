package com.sabri.recipes.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

private val Light = lightColorScheme(
    primary = Color(0xFF3D6B35),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFBEF0AE),
    onPrimaryContainer = Color(0xFF002201),
    secondary = Color(0xFFB4541F),
    secondaryContainer = Color(0xFFFFDBCB),
    background = Color(0xFFFBFDF6),
    surface = Color(0xFFFBFDF6),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA3D394),
    onPrimary = Color(0xFF0D390B),
    primaryContainer = Color(0xFF255220),
    onPrimaryContainer = Color(0xFFBEF0AE),
    secondary = Color(0xFFFFB691),
    secondaryContainer = Color(0xFF7A3000),
)

@Composable
fun RecipeTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        dark -> Dark
        else -> Light
    }
    MaterialTheme(colorScheme = colors, content = content)
}
