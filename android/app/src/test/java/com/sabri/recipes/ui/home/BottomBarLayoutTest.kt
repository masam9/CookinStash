package com.sabri.recipes.ui.home

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.VectorConverter
import com.sabri.recipes.ui.home.BottomBarLayout.Mode
import com.sabri.recipes.ui.theme.Motion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BottomBarLayoutTest {
    private val phone = 390f
    private fun rest(width: Float = phone) = BottomBarLayout.of(Mode.REST, empty = false, screenWidth = width)

    @Test fun restOnAPhone() {
        val v = rest()
        assertEquals(16f, v.groupLeft, 0f)
        assertEquals(282f, v.barWidth, 0f)
        assertEquals(162f, v.searchWidth, 0f)
        assertEquals(310f, v.buttonX, 0f)
        // 12 dp from the bar's end to the button: no empty space in the middle.
        assertEquals(12f, v.buttonX - (v.groupLeft + v.barWidth), 0f)
        assertEquals(64f, v.buttonSize, 0f)
        assertEquals(22f, v.buttonCorner, 0f)
        // Search, then the view switch, then settings, 4 dp apart, 8 dp from the bar's ends.
        assertEquals(8f + 162f + 4f, v.viewX, 0f)
        assertEquals(v.viewX + 48f + 4f, v.settingsX, 0f)
        assertEquals(v.barWidth - 8f, v.settingsX + v.settingsWidth, 0f)
        // The honey highlight is behind search, with the label showing.
        assertEquals(8f, v.highlightX, 0f)
        assertEquals(162f, v.highlightWidth, 0f)
        assertEquals(0f, v.highlightField, 0f)
        assertEquals(1f, v.labelAlpha, 0f)
        assertEquals(0f, v.closeAlpha, 0f)
        assertEquals(1f, v.buttonAlpha, 0f)
    }

    @Test fun scrollingIsTheSameAsRest() {
        // There's no scrolling state: the bar and the button keep their size and place.
        assertEquals(Mode.entries.toSet(), setOf(Mode.REST, Mode.SEARCH, Mode.SETTINGS))
        assertEquals(rest(), rest())
    }

    @Test fun searchTakesTheFullWidth() {
        val v = BottomBarLayout.of(Mode.SEARCH, empty = false, screenWidth = phone)
        assertEquals(16f, v.groupLeft, 0f)
        assertEquals(358f, v.barWidth, 0f)
        assertEquals(286f, v.searchWidth, 0f)
        assertEquals(0f, v.viewWidth, 0f)
        assertEquals(0f, v.viewAlpha, 0f)
        assertEquals(0f, v.settingsWidth, 0f)
        assertEquals(0f, v.settingsAlpha, 0f)
        // The field's background replaces the honey, the label gives way to the field.
        assertEquals(1f, v.highlightField, 0f)
        assertEquals(0f, v.labelAlpha, 0f)
        assertEquals(1f, v.fieldAlpha, 0f)
        // The green button shrinks into the end of the bar, where the close button appears.
        assertEquals(0f, v.buttonAlpha, 0f)
        assertTrue(v.buttonScale < 1f)
        assertEquals(48f, v.buttonSize, 0f)
        assertEquals(1f, v.closeAlpha, 0f)
        assertEquals(1f, v.closeScale, 0f)
        assertEquals(v.groupLeft + v.closeX, v.buttonX, 0f)
        assertEquals(v.barWidth - 8f, v.closeX + 48f, 0f)
    }

    @Test fun settingsMovesTheHighlightToTheSettingsSlot() {
        val v = BottomBarLayout.of(Mode.SETTINGS, empty = false, screenWidth = phone)
        assertEquals(226f, v.highlightX, 0f)
        assertEquals(v.settingsX, v.highlightX, 0f)
        assertEquals(48f, v.highlightWidth, 0f)
        assertTrue(v.settingsActive)
        // Nothing else moves.
        val r = rest()
        assertEquals(r.barWidth, v.barWidth, 0f)
        assertEquals(r.buttonX, v.buttonX, 0f)
        assertEquals(r.searchWidth, v.searchWidth, 0f)
        assertFalse(r.settingsActive)
    }

    @Test fun emptyIsARoundSettingsButtonWithTheIconCentered() {
        for (mode in listOf(Mode.REST, Mode.SETTINGS)) {
            val v = BottomBarLayout.of(mode, empty = true, screenWidth = phone)
            assertEquals(64f, v.barWidth, 0f)
            assertEquals(BottomBarLayout.Height, v.barWidth, 0f)
            assertEquals(16f, v.groupLeft, 0f)
            assertEquals(0f, v.searchWidth, 0f)
            assertEquals(0f, v.searchAlpha, 0f)
            assertEquals(0f, v.viewWidth, 0f)
            assertEquals(0f, v.viewAlpha, 0f)
            // The icon's center is the circle's center: no leftover padding from hidden parts.
            assertEquals(v.barWidth / 2, v.settingsX + v.settingsWidth / 2, 0f)
            assertEquals(1f, v.settingsAlpha, 0f)
            assertEquals(0f, v.buttonAlpha, 0f)
        }
        assertEquals(0f, BottomBarLayout.of(Mode.REST, empty = true, screenWidth = phone).highlightAlpha, 0f)
        assertEquals(1f, BottomBarLayout.of(Mode.SETTINGS, empty = true, screenWidth = phone).highlightAlpha, 0f)
    }

    @Test fun theFirstRecipeUnrollsFromTheSameSpot() {
        // The circle and the full bar start at the same place, and the button pops in where it rests.
        val empty = BottomBarLayout.of(Mode.REST, empty = true, screenWidth = phone)
        val full = rest()
        assertEquals(full.groupLeft, empty.groupLeft, 0f)
        assertEquals(full.buttonX, empty.buttonX, 0f)
        assertTrue(empty.buttonScale < full.buttonScale)
    }

    @Test fun onAWideScreenBarAndButtonStayTogetherCentered() {
        for (width in listOf(600f, 840f, 1280f)) {
            val v = rest(width)
            val groupWidth = v.barWidth + 12f + 64f
            assertTrue("$width", groupWidth <= 560f)
            assertEquals(560f, groupWidth, 0.001f)
            assertEquals(width - (v.groupLeft + groupWidth), v.groupLeft, 0.001f) // same space left and right
            val search = BottomBarLayout.of(Mode.SEARCH, empty = false, screenWidth = width)
            assertEquals(560f, search.barWidth, 0.001f)
            assertEquals(v.groupLeft, search.groupLeft, 0.001f)
        }
        // A phone narrower than 560 + the edges just uses the edges.
        assertEquals(16f, rest(360f).groupLeft, 0f)
        assertEquals(360f - 32f - 76f, rest(360f).barWidth, 0f)
    }

    @Test fun theBarSpringSettlesInAbout450MsWithASlightOvershoot() {
        val spring = Motion.bar<Float>().vectorize(Float.VectorConverter)
        val start = AnimationVector1D(0f)
        val end = AnimationVector1D(1f)
        val ms = spring.getDurationNanos(start, end, AnimationVector1D(0f)) / 1_000_000
        assertTrue("$ms ms", ms in 300L..600L)
        val peak = (0..ms.toInt() step 4).maxOf { t -> spring.getValueFromNanos(t * 1_000_000L, start, end, AnimationVector1D(0f)).value }
        assertTrue("overshoot $peak", peak > 1f && peak < 1.1f)
        assertTrue(Motion.BarFade < 450)
    }

    // ── Where taps land ──────────────────────────────────────────────────────
    // The hidden close button sits exactly on settings at rest (and in the empty circle), and settings
    // shrinks next to the close button while search opens. So BarSlot must never make a hidden slot
    // clickable, and the tappable parts must never overlap.

    private data class Part(val name: String, val from: Float, val to: Float)

    private fun tappableParts(v: BottomBarLayout.Values): List<Part> = listOfNotNull(
        Part("search", BottomBarLayout.Padding, BottomBarLayout.Padding + v.searchWidth).takeIf { v.searchTappable },
        Part("view", v.viewX, v.viewX + v.viewWidth).takeIf { v.viewTappable },
        Part("settings", v.settingsX, v.settingsX + v.settingsWidth).takeIf { v.settingsTappable },
        Part("close", v.closeX, v.closeX + BottomBarLayout.Item).takeIf { v.closeTappable },
    ).filter { it.to > it.from }

    @Test fun tappablePartsNeverOverlap() {
        for (mode in Mode.entries) for (empty in listOf(false, true)) for (width in listOf(360f, 390f, 600f, 1280f)) {
            val parts = tappableParts(BottomBarLayout.of(mode, empty, width))
            for (a in parts) for (b in parts) {
                if (a === b) continue
                assertTrue("$mode empty=$empty $width dp: ${a.name} and ${b.name} overlap", a.to <= b.from || b.to <= a.from)
            }
        }
    }

    @Test fun theMiddleOfSettingsBelongsOnlyToSettings() {
        for (empty in listOf(false, true)) for (width in listOf(360f, 390f, 600f, 1280f)) {
            val v = BottomBarLayout.of(Mode.REST, empty, width)
            val middle = v.settingsX + v.settingsWidth / 2
            val hit = tappableParts(v).filter { middle >= it.from && middle < it.to }.map { it.name }
            assertEquals("empty=$empty $width dp", listOf("settings"), hit)
        }
    }

    @Test fun whichPartsTakeTaps() {
        val rest = rest()
        assertTrue(rest.searchTappable && rest.viewTappable && rest.settingsTappable)
        assertFalse(rest.closeTappable)
        val settings = BottomBarLayout.of(Mode.SETTINGS, empty = false, screenWidth = phone)
        assertTrue(settings.searchTappable && settings.viewTappable && settings.settingsTappable)
        assertFalse(settings.closeTappable)
        val search = BottomBarLayout.of(Mode.SEARCH, empty = false, screenWidth = phone)
        assertFalse(search.searchTappable || search.viewTappable || search.settingsTappable)
        assertTrue(search.closeTappable)
        for (mode in listOf(Mode.REST, Mode.SETTINGS)) {
            val empty = BottomBarLayout.of(mode, empty = true, screenWidth = phone)
            assertFalse(empty.searchTappable || empty.viewTappable || empty.closeTappable)
            assertTrue(empty.settingsTappable)
        }
    }
}
