package com.sabri.recipes.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppearanceTest {
    private fun color(stored: String?, oldSwitch: Boolean, supported: Boolean = true) =
        Appearance.resolveColor(stored, oldSwitch, supported)

    @Test fun freshInstallIsCookinStash() {
        assertEquals(AppColor.COOKINSTASH, color(stored = null, oldSwitch = false))
    }

    @Test fun oldSwitchOffIsCookinStash() {
        assertEquals(AppColor.COOKINSTASH, color(stored = null, oldSwitch = false))
    }

    @Test fun oldSwitchOnBecomesWallpaper() {
        assertEquals(AppColor.WALLPAPER, color(stored = null, oldSwitch = true))
    }

    @Test fun savedColorWinsOverTheOldSwitch() {
        assertEquals(AppColor.TOMATO, color(stored = "tomato", oldSwitch = true))
        assertEquals(AppColor.COOKINSTASH, color(stored = "cookinstash", oldSwitch = true))
        assertEquals(AppColor.ROSE_WATER, color(stored = "rose_water", oldSwitch = false))
    }

    @Test fun unknownStoredColorFallsBackToTheDefault() {
        assertEquals(AppColor.COOKINSTASH, color(stored = "saffron", oldSwitch = false))
        assertEquals(AppColor.COOKINSTASH, color(stored = "saffron", oldSwitch = true))
        assertEquals(AppColor.COOKINSTASH, color(stored = "", oldSwitch = false))
    }

    @Test fun wallpaperBelowAndroid12FallsBackToCookinStash() {
        assertEquals(AppColor.COOKINSTASH, color(stored = "wallpaper", oldSwitch = false, supported = false))
        assertEquals(AppColor.COOKINSTASH, color(stored = null, oldSwitch = true, supported = false))
        assertEquals(AppColor.BLUEBERRY, color(stored = "blueberry", oldSwitch = false, supported = false))
    }

    @Test fun everyColorRoundTripsThroughItsStoredId() {
        AppColor.entries.forEach { assertEquals(it, color(stored = it.id, oldSwitch = false)) }
        assertEquals(9, AppColor.entries.size)
    }

    @Test fun modes() {
        assertEquals(AppMode.SYSTEM, Appearance.resolveMode(null))
        assertEquals(AppMode.SYSTEM, Appearance.resolveMode("sepia"))
        AppMode.entries.forEach { assertEquals(it, Appearance.resolveMode(it.id)) }
        assertTrue(AppMode.SYSTEM.isDark(systemDark = true))
        assertFalse(AppMode.SYSTEM.isDark(systemDark = false))
        assertFalse(AppMode.LIGHT.isDark(systemDark = true))
        assertTrue(AppMode.DARK.isDark(systemDark = false))
    }
}
