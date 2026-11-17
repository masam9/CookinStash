package com.sabri.recipes.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import com.sabri.recipes.domain.AppColor

// The fixed color sets of the app. Wallpaper isn't here: its colors come from Android
// (dynamicLightColorScheme / dynamicDarkColorScheme, see RecipeTheme).

/** One color of the picker: its light and its dark scheme. */
class ColorSet(val light: ColorScheme, val dark: ColorScheme) {
    fun forMode(dark: Boolean): ColorScheme = if (dark) this.dark else light
}

// ── Colors: basil green and honey yellow, the colors of the app icon ─────────────────────────────

private val Basil = Color(0xFF1E5E46)
private val Honey = Color(0xFFF5B83D)

private val LightSurface = Color(0xFFFFFBF0)
private val LightSurfaceVariant = Color(0xFFF2E8D0)
private val DarkSurface = Color(0xFF201E17)
private val DarkSurfaceVariant = Color(0xFF2B281F)

/** All roles are set, so dialogs, menus and switches never fall back to Material's purple-grey. */
internal val LightColors = lightColorScheme(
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

internal val DarkColors = darkColorScheme(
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

// The error card is the same in every color, so it always looks like an error (also in Tomato).
private val ErrorContainerLight = Color(0xFFFCE4DC)
private val OnErrorContainerLight = Color(0xFF7A1E0E)
private val ErrorContainerDark = Color(0xFF4A1B12)
private val OnErrorContainerDark = Color(0xFFFFD9CF)

/**
 * Builds a full scheme from the roles that differ between colors. The rest is set the same way as
 * in [LightColors] / [DarkColors], so nothing falls back to Material's purple-grey: secondary and
 * tertiary follow primary, surface containers use the surface value (surfaceVariant for Highest),
 * and the error card is the CookinStash one.
 */
private fun scheme(
    dark: Boolean,
    background: Color,
    surface: Color,
    surfaceVariant: Color,
    onSurface: Color,
    onSurfaceVariant: Color,
    outlineVariant: Color,
    outline: Color,
    primary: Color,
    onPrimary: Color,
    primaryContainer: Color,
    onPrimaryContainer: Color,
    tertiaryContainer: Color,
    onTertiaryContainer: Color,
): ColorScheme {
    return if (dark) {
        darkColorScheme(
            primary = primary, onPrimary = onPrimary,
            primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
            secondary = primary, onSecondary = onPrimary,
            secondaryContainer = primaryContainer, onSecondaryContainer = onPrimaryContainer,
            tertiary = primary, onTertiary = onPrimary,
            tertiaryContainer = tertiaryContainer, onTertiaryContainer = onTertiaryContainer,
            background = background, onBackground = onSurface,
            surface = surface, onSurface = onSurface,
            surfaceVariant = surfaceVariant, onSurfaceVariant = onSurfaceVariant,
            surfaceTint = primary,
            outline = outline, outlineVariant = outlineVariant,
            errorContainer = ErrorContainerDark, onErrorContainer = OnErrorContainerDark,
            surfaceBright = surfaceVariant, surfaceDim = surface,
            surfaceContainerLowest = surface, surfaceContainerLow = surface, surfaceContainer = surface,
            surfaceContainerHigh = surface, surfaceContainerHighest = surfaceVariant,
        )
    } else {
        lightColorScheme(
            primary = primary, onPrimary = onPrimary,
            primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
            secondary = primary, onSecondary = onPrimary,
            secondaryContainer = primaryContainer, onSecondaryContainer = onPrimaryContainer,
            tertiary = primary, onTertiary = onPrimary,
            tertiaryContainer = tertiaryContainer, onTertiaryContainer = onTertiaryContainer,
            background = background, onBackground = onSurface,
            surface = surface, onSurface = onSurface,
            surfaceVariant = surfaceVariant, onSurfaceVariant = onSurfaceVariant,
            surfaceTint = primary,
            outline = outline, outlineVariant = outlineVariant,
            errorContainer = ErrorContainerLight, onErrorContainer = OnErrorContainerLight,
            surfaceBright = surface, surfaceDim = surfaceVariant,
            surfaceContainerLowest = surface, surfaceContainerLow = surface, surfaceContainer = surface,
            surfaceContainerHigh = surface, surfaceContainerHighest = surfaceVariant,
        )
    }
}

private val CookinStashColors = ColorSet(light = LightColors, dark = DarkColors)

/** Light mode uses a deeper shade for primary, because white text on the pale one can't be read. */
private val RoseWaterColors = ColorSet(
    light = scheme(
        dark = false,
        background = Color(0xFFFFF4F6),
        surface = Color(0xFFFFFAFB),
        surfaceVariant = Color(0xFFFBE3E8),
        onSurface = Color(0xFF2A1F22),
        onSurfaceVariant = Color(0xFF6A5459),
        outlineVariant = Color(0xFFF0D2D9),
        outline = Color(0xFF8E747A),
        primary = Color(0xFFA83A5E),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFF9CFDA),
        onPrimaryContainer = Color(0xFF4A1026),
        tertiaryContainer = Color(0xFFF7B8C8),
        onTertiaryContainer = Color(0xFF4A1026),
    ),
    dark = scheme(
        dark = true,
        background = Color(0xFF171213),
        surface = Color(0xFF221A1C),
        surfaceVariant = Color(0xFF2E2327),
        onSurface = Color(0xFFF6E9EC),
        onSurfaceVariant = Color(0xFFC2ABB1),
        outlineVariant = Color(0xFF3D2F33),
        outline = Color(0xFF927C82),
        primary = Color(0xFFF7B8C8),
        onPrimary = Color(0xFF4A1026),
        primaryContainer = Color(0xFF7A2A45),
        onPrimaryContainer = Color(0xFFFFD9E2),
        tertiaryContainer = Color(0xFFF7B8C8),
        onTertiaryContainer = Color(0xFF4A1026),
    ),
)

private val TomatoColors = ColorSet(
    light = scheme(
        dark = false,
        background = Color(0xFFFFF5F1),
        surface = Color(0xFFFFFBF9),
        surfaceVariant = Color(0xFFFBE4DC),
        onSurface = Color(0xFF2A1E1B),
        onSurfaceVariant = Color(0xFF6B544E),
        outlineVariant = Color(0xFFF0D3C9),
        outline = Color(0xFF90766E),
        primary = Color(0xFFB3321F),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFD3C8),
        onPrimaryContainer = Color(0xFF4D0F06),
        tertiaryContainer = Color(0xFFFFD3C8),
        onTertiaryContainer = Color(0xFF4D0F06),
    ),
    dark = scheme(
        dark = true,
        background = Color(0xFF17110F),
        surface = Color(0xFF231A17),
        surfaceVariant = Color(0xFF2F231F),
        onSurface = Color(0xFFF7EAE6),
        onSurfaceVariant = Color(0xFFC4ADA6),
        outlineVariant = Color(0xFF3E2F2A),
        outline = Color(0xFF947D76),
        primary = Color(0xFFFFB4A3),
        onPrimary = Color(0xFF561207),
        primaryContainer = Color(0xFF8A2415),
        onPrimaryContainer = Color(0xFFFFDAD2),
        tertiaryContainer = Color(0xFF8A2415),
        onTertiaryContainer = Color(0xFFFFDAD2),
    ),
)

/** Light mode uses a deeper shade for primary, because white text on the pale one can't be read. */
private val TangerineColors = ColorSet(
    light = scheme(
        dark = false,
        background = Color(0xFFFFF6EC),
        surface = Color(0xFFFFFBF6),
        surfaceVariant = Color(0xFFFBE7D2),
        onSurface = Color(0xFF2A2018),
        onSurfaceVariant = Color(0xFF6A5747),
        outlineVariant = Color(0xFFF0D8BE),
        outline = Color(0xFF8F7964),
        primary = Color(0xFF9A4A00),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDCBD),
        onPrimaryContainer = Color(0xFF3A1B00),
        tertiaryContainer = Color(0xFFFFDCBD),
        onTertiaryContainer = Color(0xFF3A1B00),
    ),
    dark = scheme(
        dark = true,
        background = Color(0xFF17120D),
        surface = Color(0xFF231B14),
        surfaceVariant = Color(0xFF2F251B),
        onSurface = Color(0xFFF7ECE1),
        onSurfaceVariant = Color(0xFFC4B09D),
        outlineVariant = Color(0xFF3E3124),
        outline = Color(0xFF94806C),
        primary = Color(0xFFFFB877),
        onPrimary = Color(0xFF4A2400),
        primaryContainer = Color(0xFF733600),
        onPrimaryContainer = Color(0xFFFFDCBD),
        tertiaryContainer = Color(0xFF733600),
        onTertiaryContainer = Color(0xFFFFDCBD),
    ),
)

private val BlueberryColors = ColorSet(
    light = scheme(
        dark = false,
        background = Color(0xFFF1F6FC),
        surface = Color(0xFFFAFCFF),
        surfaceVariant = Color(0xFFDDE8F5),
        onSurface = Color(0xFF1A2028),
        onSurfaceVariant = Color(0xFF4F5B6A),
        outlineVariant = Color(0xFFCBD9EA),
        outline = Color(0xFF6F7E90),
        primary = Color(0xFF1F5A96),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD2E4F8),
        onPrimaryContainer = Color(0xFF062A4F),
        tertiaryContainer = Color(0xFFD2E4F8),
        onTertiaryContainer = Color(0xFF062A4F),
    ),
    dark = scheme(
        dark = true,
        background = Color(0xFF0F1318),
        surface = Color(0xFF181E26),
        surfaceVariant = Color(0xFF212934),
        onSurface = Color(0xFFE6EDF6),
        onSurfaceVariant = Color(0xFFA7B4C4),
        outlineVariant = Color(0xFF2C3644),
        outline = Color(0xFF77869A),
        primary = Color(0xFF9CCBF5),
        onPrimary = Color(0xFF06315A),
        primaryContainer = Color(0xFF1F4E80),
        onPrimaryContainer = Color(0xFFD2E4F8),
        tertiaryContainer = Color(0xFF1F4E80),
        onTertiaryContainer = Color(0xFFD2E4F8),
    ),
)

private val LavenderColors = ColorSet(
    light = scheme(
        dark = false,
        background = Color(0xFFF7F4FD),
        surface = Color(0xFFFCFAFF),
        surfaceVariant = Color(0xFFE9E2F7),
        onSurface = Color(0xFF201D28),
        onSurfaceVariant = Color(0xFF5A546A),
        outlineVariant = Color(0xFFD9D0EC),
        outline = Color(0xFF7C7590),
        primary = Color(0xFF5B45A0),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE4DAFA),
        onPrimaryContainer = Color(0xFF23104F),
        tertiaryContainer = Color(0xFFE4DAFA),
        onTertiaryContainer = Color(0xFF23104F),
    ),
    dark = scheme(
        dark = true,
        background = Color(0xFF131118),
        surface = Color(0xFF1D1A25),
        surfaceVariant = Color(0xFF282432),
        onSurface = Color(0xFFEDE9F6),
        onSurfaceVariant = Color(0xFFB3ADC4),
        outlineVariant = Color(0xFF353043),
        outline = Color(0xFF827B98),
        primary = Color(0xFFCBB9F5),
        onPrimary = Color(0xFF2E1A66),
        primaryContainer = Color(0xFF45328A),
        onPrimaryContainer = Color(0xFFE4DAFA),
        tertiaryContainer = Color(0xFF45328A),
        onTertiaryContainer = Color(0xFFE4DAFA),
    ),
)

private val CocoaColors = ColorSet(
    light = scheme(
        dark = false,
        background = Color(0xFFFAF4EF),
        surface = Color(0xFFFEFBF8),
        surfaceVariant = Color(0xFFEFE2D8),
        onSurface = Color(0xFF261E19),
        onSurfaceVariant = Color(0xFF63554B),
        outlineVariant = Color(0xFFE2D2C5),
        outline = Color(0xFF86766A),
        primary = Color(0xFF6F4428),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFEBD6C6),
        onPrimaryContainer = Color(0xFF33190A),
        tertiaryContainer = Color(0xFFEBD6C6),
        onTertiaryContainer = Color(0xFF33190A),
    ),
    dark = scheme(
        dark = true,
        background = Color(0xFF15110E),
        surface = Color(0xFF201A16),
        surfaceVariant = Color(0xFF2B231E),
        onSurface = Color(0xFFF3EAE3),
        onSurfaceVariant = Color(0xFFBDAEA2),
        outlineVariant = Color(0xFF3A2F28),
        outline = Color(0xFF8E7F73),
        primary = Color(0xFFE3BFA3),
        onPrimary = Color(0xFF3F2210),
        primaryContainer = Color(0xFF5E3A22),
        onPrimaryContainer = Color(0xFFF2DDCD),
        tertiaryContainer = Color(0xFF5E3A22),
        onTertiaryContainer = Color(0xFFF2DDCD),
    ),
)

private val PepperColors = ColorSet(
    light = scheme(
        dark = false,
        background = Color(0xFFF5F5F4),
        surface = Color(0xFFFCFCFB),
        surfaceVariant = Color(0xFFE6E6E4),
        onSurface = Color(0xFF1E1F20),
        onSurfaceVariant = Color(0xFF56585A),
        outlineVariant = Color(0xFFD6D6D3),
        outline = Color(0xFF77797B),
        primary = Color(0xFF3A3D40),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFDEDFE0),
        onPrimaryContainer = Color(0xFF1A1C1E),
        tertiaryContainer = Color(0xFFDEDFE0),
        onTertiaryContainer = Color(0xFF1A1C1E),
    ),
    dark = scheme(
        dark = true,
        background = Color(0xFF121313),
        surface = Color(0xFF1C1D1E),
        surfaceVariant = Color(0xFF27292A),
        onSurface = Color(0xFFECEDED),
        onSurfaceVariant = Color(0xFFAEB1B3),
        outlineVariant = Color(0xFF333637),
        outline = Color(0xFF7E8183),
        primary = Color(0xFFC9CCCE),
        onPrimary = Color(0xFF23262A),
        primaryContainer = Color(0xFF44484B),
        onPrimaryContainer = Color(0xFFE3E5E6),
        tertiaryContainer = Color(0xFF44484B),
        onTertiaryContainer = Color(0xFFE3E5E6),
    ),
)

/**
 * The fixed color sets: CookinStash and the seven others. The yellow accent (tertiaryContainer,
 * the selected chip) belongs to CookinStash only; in the other colors it follows the color.
 */
val FixedColorSets: Map<AppColor, ColorSet> = mapOf(
    AppColor.COOKINSTASH to CookinStashColors,
    AppColor.ROSE_WATER to RoseWaterColors,
    AppColor.TOMATO to TomatoColors,
    AppColor.TANGERINE to TangerineColors,
    AppColor.BLUEBERRY to BlueberryColors,
    AppColor.LAVENDER to LavenderColors,
    AppColor.COCOA to CocoaColors,
    AppColor.PEPPER to PepperColors,
)

/**
 * The fried egg from the app icon (tools/icon/gen_icon.py), drawn on the import screen while the app
 * waits. It's the brand illustration, so these stay the same in every app color and mode.
 */
object EggColors {
    val White = Color(0xFFFBEED3)
    val Yolk = Color(0xFFF5B83D)
    val YolkRing = Color(0xFFF3D99F)
    val Highlight = Color(0xFFFFF1CF)
    val CrispDeep = Color(0xFFB8712A)
    val CrispGold = Color(0xFFDDA04F)
}
