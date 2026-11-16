package com.sabri.recipes.domain

/** The app's color, chosen in Settings → Appearance. [id] is what gets stored (`app_color`). */
enum class AppColor(val id: String, val label: String, val description: String) {
    COOKINSTASH("cookinstash", "CookinStash", "The default. Basil green with the honey yellow accent."),
    WALLPAPER("wallpaper", "Wallpaper", "Material You. The colors follow your wallpaper."),
    ROSE_WATER(
        "rose_water", "Rose water",
        "Pale pink for soft areas, a deeper rose for buttons in light mode so text stays readable.",
    ),
    TOMATO(
        "tomato", "Tomato",
        "A warm red. The error card stays a different, pinker red with an icon, so the two aren't confused.",
    ),
    TANGERINE(
        "tangerine", "Tangerine",
        "Orange. Buttons use a deep burnt orange in light mode, because bright orange can't carry white text.",
    ),
    BLUEBERRY("blueberry", "Blueberry", "A calm blue."),
    LAVENDER("lavender", "Lavender", "A soft purple."),
    COCOA("cocoa", "Cocoa", "A warm brown."),
    PEPPER("pepper", "Pepper", "Neutral grey, for people who want no color at all.");

    companion object {
        val DEFAULT = COOKINSTASH
        fun fromId(id: String?): AppColor? = entries.firstOrNull { it.id == id }
    }
}

/** Light, dark or follow the phone. [id] is what gets stored (`app_mode`). */
enum class AppMode(val id: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Light"),
    DARK("dark", "Dark");

    /** Whether the app is dark, given whether the phone is. */
    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }

    companion object {
        val DEFAULT = SYSTEM
        fun fromId(id: String?): AppMode? = entries.firstOrNull { it.id == id }
    }
}

/** Reading the stored appearance, including the carry-over from the 0.5.0 wallpaper switch. */
object Appearance {
    /**
     * [storedColor] is `app_color` (null when it was never saved), [oldWallpaperSwitch] is
     * `use_wallpaper_colors` from 0.5.0. Someone who had the switch on keeps wallpaper colors until
     * they pick a color. An unknown value (for example from a newer version) falls back to the
     * default, and so does Wallpaper on a phone without dynamic colors (below Android 12).
     */
    fun resolveColor(storedColor: String?, oldWallpaperSwitch: Boolean, wallpaperSupported: Boolean): AppColor {
        val color = when {
            storedColor == null -> if (oldWallpaperSwitch) AppColor.WALLPAPER else AppColor.DEFAULT
            else -> AppColor.fromId(storedColor) ?: AppColor.DEFAULT
        }
        return if (color == AppColor.WALLPAPER && !wallpaperSupported) AppColor.DEFAULT else color
    }

    /** `app_mode`; unknown or missing means "follow the phone". */
    fun resolveMode(storedMode: String?): AppMode = AppMode.fromId(storedMode) ?: AppMode.DEFAULT
}
