package com.sabri.recipes.ui.settings

import com.sabri.recipes.ui.settings.SettingsSheetMotion.behind
import com.sabri.recipes.ui.settings.SettingsSheetMotion.dragTo
import com.sabri.recipes.ui.settings.SettingsSheetMotion.Release
import com.sabri.recipes.ui.settings.SettingsSheetMotion.openFraction
import com.sabri.recipes.ui.settings.SettingsSheetMotion.releaseAction
import com.sabri.recipes.ui.settings.SettingsSheetMotion.shouldClose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSheetMotionTest {
    private val eps = 0.0001f

    @Test fun behindIsNormalWhenTheSheetIsGone() {
        val b = behind(0f)
        assertEquals(1f, b.scale, eps)
        assertEquals(0f, b.cornerDp, eps)
        assertEquals(0f, b.blurDp, eps)
        assertEquals(0f, b.scrim, eps)
    }

    @Test fun behindIsHalfwayAtHalfOpen() {
        val b = behind(0.5f)
        assertEquals(0.96f, b.scale, eps)
        assertEquals(14f, b.cornerDp, eps)
        assertEquals(8f, b.blurDp, eps)
        assertEquals(0.08f, b.scrim, eps)
    }

    @Test fun behindIsFullyCoveredWhenOpen() {
        val b = behind(1f)
        assertEquals(0.92f, b.scale, eps)
        assertEquals(28f, b.cornerDp, eps)
        assertEquals(16f, b.blurDp, eps)
        assertEquals(0.16f, b.scrim, eps)
    }

    @Test fun behindNeverGoesPastItsEnds() {
        // The opening spring overshoots a little; the screen behind must not.
        assertEquals(behind(1f), behind(1.03f))
        assertEquals(behind(0f), behind(-0.2f))
    }

    @Test fun openFractionFollowsTheSheet() {
        assertEquals(1f, openFraction(0f, 2000f), eps)
        assertEquals(0.5f, openFraction(1000f, 2000f), eps)
        assertEquals(0f, openFraction(2000f, 2000f), eps)
        assertEquals(1f, openFraction(-30f, 2000f), eps) // pulled up a little past its place
    }

    @Test fun lettingGoPast120dpCloses() {
        assertTrue(shouldClose(draggedDp = 121f, velocityDp = 0f))
        assertFalse(shouldClose(draggedDp = 120f, velocityDp = 0f))
        assertFalse(shouldClose(draggedDp = 60f, velocityDp = 200f))
    }

    @Test fun aFastFlickDownClosesEvenAfterAShortDrag() {
        assertTrue(shouldClose(draggedDp = 20f, velocityDp = 1000f))
        assertTrue(shouldClose(draggedDp = 5f, velocityDp = 2500f))
    }

    @Test fun aFastFlickUpKeepsItOpenEvenAfterALongDrag() {
        assertFalse(shouldClose(draggedDp = 300f, velocityDp = -1200f))
    }

    @Test fun dragFollowsTheFingerBelowTheOpenPlace() {
        assertEquals(150f, dragTo(100f, 50f, maxOverPx = 60f), eps)
        assertEquals(40f, dragTo(100f, -60f, maxOverPx = 60f), eps)
    }

    @Test fun draggingUpPastTheOpenPlaceResists() {
        assertEquals(-30f, dragTo(0f, -100f, maxOverPx = 60f), eps)
        assertEquals(-60f, dragTo(-50f, -100f, maxOverPx = 60f), eps) // never further than the limit
        assertEquals(-15f, dragTo(20f, -70f, maxOverPx = 60f), eps) // only the part above resists
        assertEquals(10f, dragTo(-20f, 30f, maxOverPx = 60f), eps) // back down: 1:1 again
    }

    // ── Letting go (issue #76) ───────────────────────────────────────────────

    @Test fun lettingGoWhileClosingAlwaysFinishesTheClose() {
        // Once the sheet is closing, the finger can't stop it: far, near, up, down, still.
        assertEquals(Release.FINISH_CLOSING, releaseAction(isOpen = false, draggedDp = 300f, velocityDpPerSec = 2000f))
        assertEquals(Release.FINISH_CLOSING, releaseAction(isOpen = false, draggedDp = 10f, velocityDpPerSec = 0f))
        assertEquals(Release.FINISH_CLOSING, releaseAction(isOpen = false, draggedDp = 0f, velocityDpPerSec = -2000f))
        assertEquals(Release.FINISH_CLOSING, releaseAction(isOpen = false, draggedDp = -10f, velocityDpPerSec = 0f))
    }

    @Test fun lettingGoPastTheCloseDistanceCloses() {
        assertEquals(Release.CLOSE, releaseAction(isOpen = true, draggedDp = 121f, velocityDpPerSec = 0f))
    }

    @Test fun aFastFlickDownWhileOpenCloses() {
        assertEquals(Release.CLOSE, releaseAction(isOpen = true, draggedDp = 20f, velocityDpPerSec = 1000f))
    }

    @Test fun aShortSlowDragWhileOpenSpringsBack() {
        assertEquals(Release.SPRING_BACK, releaseAction(isOpen = true, draggedDp = 60f, velocityDpPerSec = 200f))
    }

    @Test fun notDraggedDownAtAllSpringsBackEvenWithAFastFlick() {
        // At its place (or pushed up past it), letting go never closes the sheet.
        assertEquals(Release.SPRING_BACK, releaseAction(isOpen = true, draggedDp = 0f, velocityDpPerSec = 2000f))
        assertEquals(Release.SPRING_BACK, releaseAction(isOpen = true, draggedDp = -8f, velocityDpPerSec = 2000f))
    }
}
