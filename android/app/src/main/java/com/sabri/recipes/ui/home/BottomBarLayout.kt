package com.sabri.recipes.ui.home

/**
 * Where everything in Home's floating bar is, for each state (all values in dp). Every animation of
 * the bar and the green button reads its targets from [of], so they all agree.
 *
 * At rest the bar holds search (the honey highlight with "Search"), the view switch and settings,
 * and reaches the green add button with a 12 dp gap. Scrolling doesn't change anything.
 */
internal object BottomBarLayout {
    /** What the bar is doing. Scrolling is [REST]: nothing changes while scrolling. */
    enum class Mode { REST, SEARCH, SETTINGS }

    const val Height = 64f
    const val Padding = 8f
    const val Item = 48f
    const val Gap = 4f
    const val ButtonGap = 12f
    const val Button = 64f
    const val ButtonCorner = 22f
    const val Edge = 16f

    /** On wide screens the bar and the button stay together, centered, at most this wide. */
    const val MaxWidth = 560f

    data class Values(
        /** Where the bar starts, from the screen's left edge. */
        val groupLeft: Float,
        val barWidth: Float,
        /** The search part (inside the bar, from its left edge). Its label shows at rest, the field while searching. */
        val searchWidth: Float,
        val searchAlpha: Float,
        val labelAlpha: Float,
        val fieldAlpha: Float,
        val viewX: Float,
        val viewWidth: Float,
        val viewAlpha: Float,
        val settingsX: Float,
        val settingsWidth: Float,
        val settingsAlpha: Float,
        /** The settings icon shows it's the active one (the highlight is on it). */
        val settingsActive: Boolean,
        /** The highlight behind search or settings: place, opacity, and 0 = honey, 1 = the search field's color. */
        val highlightX: Float,
        val highlightWidth: Float,
        val highlightAlpha: Float,
        val highlightField: Float,
        /** The close button at the end of the bar (from its left edge), only while searching. */
        val closeX: Float,
        val closeAlpha: Float,
        val closeScale: Float,
        /** The green add button, from the screen's left edge; it shares the bar's bottom. */
        val buttonX: Float,
        val buttonSize: Float,
        val buttonCorner: Float,
        val buttonAlpha: Float,
        val buttonScale: Float,
        /**
         * Which parts take taps. A hidden part only fades; it must never take a tap, because some sit
         * on top of a visible one (the hidden close button is exactly on settings at rest).
         */
        val searchTappable: Boolean,
        val viewTappable: Boolean,
        val settingsTappable: Boolean,
        val closeTappable: Boolean,
    )

    /** The layout for [mode] on a screen [screenWidth] dp wide. [empty]: no recipes yet. */
    fun of(mode: Mode, empty: Boolean, screenWidth: Float): Values {
        val total = minOf(screenWidth - 2 * Edge, MaxWidth).coerceAtLeast(Button)
        val left = (screenWidth - total) / 2
        val restBar = (total - ButtonGap - Button).coerceAtLeast(Height)
        val restSearch = (restBar - 2 * Padding - 2 * Item - 2 * Gap).coerceAtLeast(0f)
        val restButtonX = left + restBar + ButtonGap

        if (empty) {
            // Only the settings icon, exactly centered in a 64 dp circle: search and the view switch
            // take no space at all, not even their gaps.
            return Values(
                groupLeft = left,
                barWidth = Height,
                searchWidth = 0f, searchAlpha = 0f, labelAlpha = 0f, fieldAlpha = 0f,
                viewX = Padding, viewWidth = 0f, viewAlpha = 0f,
                settingsX = Padding, settingsWidth = Item, settingsAlpha = 1f,
                settingsActive = mode == Mode.SETTINGS,
                highlightX = Padding, highlightWidth = Item,
                highlightAlpha = if (mode == Mode.SETTINGS) 1f else 0f, highlightField = 0f,
                closeX = Height - Padding - Item, closeAlpha = 0f, closeScale = 0.4f,
                buttonX = restButtonX, buttonSize = Button, buttonCorner = ButtonCorner, buttonAlpha = 0f, buttonScale = 0.3f,
                searchTappable = false, viewTappable = false, settingsTappable = true, closeTappable = false,
            )
        }

        return when (mode) {
            Mode.SEARCH -> {
                // The bar takes the full width; the field fills it up to the close button at the end,
                // where the green button shrinks away.
                val bar = total
                val closeX = bar - Padding - Item
                val field = (closeX - Padding - Padding).coerceAtLeast(0f)
                val toolsX = Padding + field + Gap
                Values(
                    groupLeft = left,
                    barWidth = bar,
                    searchWidth = field, searchAlpha = 1f, labelAlpha = 0f, fieldAlpha = 1f,
                    viewX = toolsX, viewWidth = 0f, viewAlpha = 0f,
                    settingsX = toolsX, settingsWidth = 0f, settingsAlpha = 0f,
                    settingsActive = false,
                    highlightX = Padding, highlightWidth = field, highlightAlpha = 1f, highlightField = 1f,
                    closeX = closeX, closeAlpha = 1f, closeScale = 1f,
                    buttonX = left + closeX, buttonSize = Item, buttonCorner = Item / 2, buttonAlpha = 0f, buttonScale = 0.5f,
                    searchTappable = false, viewTappable = false, settingsTappable = false, closeTappable = true,
                )
            }
            Mode.REST, Mode.SETTINGS -> {
                val viewX = Padding + restSearch + Gap
                val settingsX = viewX + Item + Gap
                val onSettings = mode == Mode.SETTINGS
                Values(
                    groupLeft = left,
                    barWidth = restBar,
                    searchWidth = restSearch, searchAlpha = 1f, labelAlpha = 1f, fieldAlpha = 0f,
                    viewX = viewX, viewWidth = Item, viewAlpha = 1f,
                    settingsX = settingsX, settingsWidth = Item, settingsAlpha = 1f,
                    settingsActive = onSettings,
                    highlightX = if (onSettings) settingsX else Padding,
                    highlightWidth = if (onSettings) Item else restSearch,
                    highlightAlpha = 1f, highlightField = 0f,
                    closeX = restBar - Padding - Item, closeAlpha = 0f, closeScale = 0.4f,
                    buttonX = restButtonX, buttonSize = Button, buttonCorner = ButtonCorner, buttonAlpha = 1f, buttonScale = 1f,
                    searchTappable = true, viewTappable = true, settingsTappable = true, closeTappable = false,
                )
            }
        }
    }
}
