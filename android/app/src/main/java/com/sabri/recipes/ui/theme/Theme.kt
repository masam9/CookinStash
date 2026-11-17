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
import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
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
 * Light and Dark override it. Both apply at once, without restarting the app: every color of the
 * scheme crossfades to the new one over [Motion.Medium]. Also provides [LocalReduceMotion] from the
 * phone's animation setting.
 */
@Composable
fun RecipeTheme(color: AppColor = AppColor.DEFAULT, mode: AppMode = AppMode.DEFAULT, content: @Composable () -> Unit) {
    val dark = mode.isDark(isSystemInDarkTheme())
    val reduce = rememberReduceMotion()
    CompositionLocalProvider(LocalAppDarkTheme provides dark, LocalReduceMotion provides reduce) {
        MaterialTheme(
            colorScheme = animatedColorScheme(appColorScheme(color, dark), key = color to dark, reduce = reduce),
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}

/** Dynamic (wallpaper) colors exist from Android 12 on; below that the Wallpaper color is hidden. */
val wallpaperColorsSupported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/**
 * [target], but when [key] (the color and the mode) changes every color crossfades from the old
 * scheme to the new one. One progress value drives all colors, so they always move together. A
 * change during a crossfade starts from the colors shown at that moment. With "Remove animations" on
 * it switches at once. Keyed rather than compared, because the wallpaper scheme is a new object on
 * every call.
 */
@Composable
private fun animatedColorScheme(target: ColorScheme, key: Any, reduce: Boolean): ColorScheme {
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    var shownKey by remember { mutableStateOf(key) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(key) {
        if (key == shownKey) return@LaunchedEffect
        from = lerp(from, to, progress.value)
        to = target
        shownKey = key
        if (reduce) {
            progress.snapTo(1f)
        } else {
            progress.snapTo(0f)
            progress.animateTo(1f, Motion.tween(Motion.Medium, Motion.Standard))
        }
    }
    val p = progress.value
    return when {
        key != shownKey -> to // changed, but the crossfade starts on the next frame: keep the old colors until then
        p >= 1f -> target
        else -> lerp(from, to, p)
    }
}

/** Every color of [a] moved [t] of the way to [b]. */
internal fun lerp(a: ColorScheme, b: ColorScheme, t: Float): ColorScheme {
    fun c(x: Color, y: Color) = if (x == y) x else lerp(x, y, t)
    return a.copy(
        primary = c(a.primary, b.primary),
        onPrimary = c(a.onPrimary, b.onPrimary),
        primaryContainer = c(a.primaryContainer, b.primaryContainer),
        onPrimaryContainer = c(a.onPrimaryContainer, b.onPrimaryContainer),
        inversePrimary = c(a.inversePrimary, b.inversePrimary),
        secondary = c(a.secondary, b.secondary),
        onSecondary = c(a.onSecondary, b.onSecondary),
        secondaryContainer = c(a.secondaryContainer, b.secondaryContainer),
        onSecondaryContainer = c(a.onSecondaryContainer, b.onSecondaryContainer),
        tertiary = c(a.tertiary, b.tertiary),
        onTertiary = c(a.onTertiary, b.onTertiary),
        tertiaryContainer = c(a.tertiaryContainer, b.tertiaryContainer),
        onTertiaryContainer = c(a.onTertiaryContainer, b.onTertiaryContainer),
        background = c(a.background, b.background),
        onBackground = c(a.onBackground, b.onBackground),
        surface = c(a.surface, b.surface),
        onSurface = c(a.onSurface, b.onSurface),
        surfaceVariant = c(a.surfaceVariant, b.surfaceVariant),
        onSurfaceVariant = c(a.onSurfaceVariant, b.onSurfaceVariant),
        surfaceTint = c(a.surfaceTint, b.surfaceTint),
        inverseSurface = c(a.inverseSurface, b.inverseSurface),
        inverseOnSurface = c(a.inverseOnSurface, b.inverseOnSurface),
        error = c(a.error, b.error),
        onError = c(a.onError, b.onError),
        errorContainer = c(a.errorContainer, b.errorContainer),
        onErrorContainer = c(a.onErrorContainer, b.onErrorContainer),
        outline = c(a.outline, b.outline),
        outlineVariant = c(a.outlineVariant, b.outlineVariant),
        scrim = c(a.scrim, b.scrim),
        surfaceBright = c(a.surfaceBright, b.surfaceBright),
        surfaceDim = c(a.surfaceDim, b.surfaceDim),
        surfaceContainer = c(a.surfaceContainer, b.surfaceContainer),
        surfaceContainerHigh = c(a.surfaceContainerHigh, b.surfaceContainerHigh),
        surfaceContainerHighest = c(a.surfaceContainerHighest, b.surfaceContainerHighest),
        surfaceContainerLow = c(a.surfaceContainerLow, b.surfaceContainerLow),
        surfaceContainerLowest = c(a.surfaceContainerLowest, b.surfaceContainerLowest),
    )
}
