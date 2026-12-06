package com.sabri.recipes.ui.home

import com.sabri.recipes.ui.home.ChipRowFade.leftRight
import com.sabri.recipes.ui.home.ChipRowFade.targets
import org.junit.Assert.assertEquals
import org.junit.Test

class ChipRowFadeTest {
    @Test fun allChipsFitNoFade() {
        assertEquals(0f to 0f, targets(canScrollBackward = false, canScrollForward = false))
    }

    @Test fun atTheStartOnlyTheEndFades() {
        assertEquals(0f to 1f, targets(canScrollBackward = false, canScrollForward = true))
    }

    @Test fun inTheMiddleBothEndsFade() {
        assertEquals(1f to 1f, targets(canScrollBackward = true, canScrollForward = true))
    }

    @Test fun atTheEndOnlyTheStartFades() {
        assertEquals(1f to 0f, targets(canScrollBackward = true, canScrollForward = false))
    }

    @Test fun rightToLeftPutsTheStartOnTheRight() {
        assertEquals(0.3f to 0.8f, leftRight(start = 0.3f, end = 0.8f, rtl = false))
        assertEquals(0.8f to 0.3f, leftRight(start = 0.3f, end = 0.8f, rtl = true))
    }
}
