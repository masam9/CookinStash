package com.sabri.recipes.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sabri.recipes.R

// ── Colors: basil green and honey yellow, the colors of the app icon ─────────────────────────────

private val Basil = Color(0xFF1E5E46)
private val Honey = Color(0xFFF5B83D)

private val LightSurface = Color(0xFFFFFBF0)
private val LightSurfaceVariant = Color(0xFFF2E8D0)
private val DarkSurface = Color(0xFF201E17)
private val DarkSurfaceVariant = Color(0xFF2B281F)

/** All roles are set, so dialogs, menus and switches never fall back to Material's purple-grey. */
private val LightColors = lightColorScheme(
    primary = Basil,
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD6EBDF),
    onPrimaryContainer = Color(0xFF0F3B2B),
    secondary = Basil,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD6EBDF),
    onSecondaryContainer = Color(0xFF0F3B2B),
    tertiary = Basil,
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Honey,
    onTertiaryContainer = Color(0xFF2B1D00),
    background = Color(0xFFFBF3E1),
    onBackground = Color(0xFF23201A),
    surface = LightSurface,
    onSurface = Color(0xFF23201A),
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF5C5547),
    surfaceTint = Basil,
    outline = Color(0xFF857B66),
    outlineVariant = Color(0xFFE0D3B6),
    errorContainer = Color(0xFFFCE4DC),
    onErrorContainer = Color(0xFF7A1E0E),
    surfaceBright = LightSurface,
    surfaceDim = LightSurfaceVariant,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = LightSurface,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurface,
    surfaceContainerHighest = LightSurfaceVariant,
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD3B4),
    onPrimary = Color(0xFF0B3324),
    primaryContainer = Basil,
    onPrimaryContainer = Color(0xFFD6EBDF),
    secondary = Color(0xFF8FD3B4),
    onSecondary = Color(0xFF0B3324),
    secondaryContainer = Basil,
    onSecondaryContainer = Color(0xFFD6EBDF),
    tertiary = Color(0xFF8FD3B4),
    onTertiary = Color(0xFF0B3324),
    tertiaryContainer = Honey,
    onTertiaryContainer = Color(0xFF2B1D00),
    background = Color(0xFF15140F),
    onBackground = Color(0xFFF1EBDC),
    surface = DarkSurface,
    onSurface = Color(0xFFF1EBDC),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB7AF9C),
    surfaceTint = Color(0xFF8FD3B4),
    outline = Color(0xFF8A8272),
    outlineVariant = Color(0xFF3A3629),
    errorContainer = Color(0xFF4A1B12),
    onErrorContainer = Color(0xFFFFD9CF),
    surfaceBright = DarkSurfaceVariant,
    surfaceDim = DarkSurface,
    surfaceContainerLowest = DarkSurface,
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurface,
    surfaceContainerHighest = DarkSurfaceVariant,
)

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
 * The app theme. Brand colors on every Android version; [useWallpaperColors] switches to the
 * wallpaper colors (Android 12 and newer only). Dark mode follows the phone.
 */
@Composable
fun RecipeTheme(useWallpaperColors: Boolean = false, content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val colors: ColorScheme = when {
        useWallpaperColors && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val ctx = LocalContext.current
            if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        }
        dark -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, typography = AppTypography, shapes = AppShapes, content = content)
}

/** Dynamic (wallpaper) colors exist from Android 12 on; below that the switch is hidden. */
val wallpaperColorsSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
