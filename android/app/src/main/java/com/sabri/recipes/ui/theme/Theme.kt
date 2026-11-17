package com.sabri.recipes.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sabri.recipes.R
import com.sabri.recipes.domain.AppColor
import com.sabri.recipes.domain.AppMode

// ── Type: Fraunces SemiBold for headings, the system font (Roboto) for everything else ───────────

/** Static SemiBold (600) cut of Fraunces, SIL Open Font License (docs/licenses/OFL.txt). */
val Fraunces = FontFamily(Font(R.font.fraunces_semibold, FontWeight.SemiBold))

private fun heading(size: Int, lineHeight: Int, letterSpacing: Float = 0f) = TextStyle(
    fontFamily = Fraunces,
    fontWeight = FontWeight.SemiBold,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = letterSpacing.sp,
)

private fun body(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal) = TextStyle(
    fontFamily = FontFamily.Default,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = 0.sp,
)

/**
 * Every text size of the app, defined once:
 * - displaySmall: "My recipes" · headlineLarge: recipe title · headlineMedium: empty-state and
 *   loading headline · headlineSmall: top bar and dialog titles
 * - titleLarge: big card title · titleMedium: section headings · titleSmall: compact card title
 * - bodyLarge: body, fields, list rows · bodyMedium: secondary text · bodySmall: helper text
 * - labelLarge: buttons · labelMedium: field labels
 * - [stepText]: recipe steps, [letterTile]: the letter on recipes without a picture
 */
private val AppTypography = Typography(
    displaySmall = heading(36, 40, -0.5f),
    headlineLarge = heading(29, 34, -0.3f),
    headlineMedium = heading(26, 32),
    headlineSmall = heading(24, 30),
    titleLarge = heading(21, 26),
    titleMedium = heading(20, 26),
    titleSmall = heading(16, 21),
    bodyLarge = body(16, 24),
    bodyMedium = body(14, 20),
    bodySmall = body(13, 18),
    labelLarge = body(15, 20, FontWeight.Bold),
    labelMedium = body(13, 18, FontWeight.Medium),
    labelSmall = body(12, 16, FontWeight.Medium),
)

/** Recipe steps: larger than body text, so they can be read from a distance while cooking. */
val Typography.stepText: TextStyle get() = body(17, 26)

/** Main (filled, 52 dp) buttons: a bit larger than [Typography.labelLarge]. */
val Typography.mainButton: TextStyle get() = body(16, 20, FontWeight.Bold)

/** The first letter of a recipe title, on recipes without a picture. */
val Typography.letterTile: TextStyle get() = heading(44, 52)

// ── Shapes ────────────────────────────────────────────────────────────────────────────────────────

/** Fields 14 dp, compact cards 16 dp, big pictures 20 dp, dialogs and sheets 28 dp. */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(12.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/**
 * Changes whenever the app's colors change (color and mode). Parts that animate their own colors
 * internally (Material's text fields) are keyed on it, so they take the new colors at once and never
 * show a mix of old and new.
 */
val LocalThemeKey = staticCompositionLocalOf<Any> { Unit }

/** Whether the app is dark right now (the chosen mode, or the phone's when it follows the phone). */
val LocalAppDarkTheme = staticCompositionLocalOf { false }

/**
 * The scheme of [color] in light or dark. Wallpaper uses the colors Android gives the app
 * (Android 12 and newer); below that it falls back to CookinStash.
 */
@Composable
fun appColorScheme(color: AppColor, dark: Boolean): ColorScheme {
    if (color == AppColor.WALLPAPER && wallpaperColorsSupported) {
        val ctx = LocalContext.current
        return if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    }
    return (FixedColorSets[color] ?: FixedColorSets.getValue(AppColor.COOKINSTASH)).forMode(dark)
}

/**
 * The app theme: the chosen [color] in the chosen [mode]. [AppMode.SYSTEM] follows the phone;
 * Light and Dark override it. Both apply at once, without restarting the app; when they're changed in
 * Settings, the new colors spread out in a circle on top (ThemeReveal). Also provides
 * [LocalReduceMotion] from the phone's animation setting.
 */
@Composable
fun RecipeTheme(color: AppColor = AppColor.DEFAULT, mode: AppMode = AppMode.DEFAULT, content: @Composable () -> Unit) {
    val dark = mode.isDark(isSystemInDarkTheme())
    val reduce = rememberReduceMotion()
    CompositionLocalProvider(
        LocalAppDarkTheme provides dark,
        LocalReduceMotion provides reduce,
        LocalThemeKey provides (color to dark),
    ) {
        MaterialTheme(
            colorScheme = appColorScheme(color, dark),
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

/** Dynamic (wallpaper) colors exist from Android 12 on; below that the Wallpaper color is hidden. */
val wallpaperColorsSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
