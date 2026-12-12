package com.sabri.recipes.ui.settings

/**
 * The settings sheet's numbers that don't need Android: how the screen behind looks for how far the
 * sheet is open, when letting go closes it, and how it resists being dragged up past its place.
 * Offsets are pixels from the open place (0 = open, larger = further down).
 */
internal object SettingsSheetMotion {
    /** The screen behind, fully covered: 92 %, 28 dp corners, 16 dp blur, a 16 % scrim. */
    const val BehindScale = 0.92f
    const val BehindCornerDp = 28f
    const val BehindBlurDp = 16f
    const val ScrimAlpha = 0.16f

    /**
     * How opaque the sheet's glass is (its `surface`). Calm enough that the screen behind doesn't
     * ghost through, and text keeps 4.5:1 even over a white or black photo (ColorContrastTest).
     */
    const val SheetGlassAlpha = 0.94f

    /** Letting go further down than this closes the sheet… */
    const val CloseDistanceDp = 120f

    /** …and so does a flick down at least this fast (dp per second). A flick up this fast keeps it open. */
    const val CloseVelocityDp = 1000f

    /** Dragging up past the open place moves the sheet this much of the finger's way… */
    const val OverDragResistance = 0.3f

    /** …and at most this far. */
    const val OverDragMaxDp = 24f

    /** How the screen behind looks: [open] 0 = normal, 1 = fully behind the sheet. */
    data class Behind(val scale: Float, val cornerDp: Float, val blurDp: Float, val scrim: Float)

    fun behind(open: Float): Behind {
        val p = open.coerceIn(0f, 1f)
        return Behind(
            scale = 1f - (1f - BehindScale) * p,
            cornerDp = BehindCornerDp * p,
            blurDp = BehindBlurDp * p,
            scrim = ScrimAlpha * p,
        )
    }

    /** How far open the sheet is (1 = in place, 0 = off the screen) at [offset], with [closedOffset] meaning gone. */
    fun openFraction(offset: Float, closedOffset: Float): Float =
        if (closedOffset <= 0f) 0f else (1f - offset / closedOffset).coerceIn(0f, 1f)

    /** True when letting go [draggedDp] below the open place at [velocityDp] (down is positive) closes the sheet. */
    fun shouldClose(draggedDp: Float, velocityDp: Float): Boolean = when {
        velocityDp >= CloseVelocityDp -> true
        velocityDp <= -CloseVelocityDp -> false
        else -> draggedDp > CloseDistanceDp
    }

    /** The sheet's offset after the finger moves [delta] from [offset]: 1:1, resisting above the open place. */
    fun dragTo(offset: Float, delta: Float, maxOverPx: Float): Float {
        val next = offset + delta
        return when {
            next >= 0f -> next
            delta > 0f -> next // on its way back down
            offset > 0f -> (next * OverDragResistance).coerceAtLeast(-maxOverPx)
            else -> (offset + delta * OverDragResistance).coerceAtLeast(-maxOverPx)
        }
    }

    /** What letting go of the sheet does. */
    enum class Release { CLOSE, SPRING_BACK, FINISH_CLOSING }

    /**
     * Letting go [draggedDp] below the open place at [velocityDpPerSec] (down is positive). Once the
     * sheet is closing ([isOpen] false), it finishes closing whatever the finger did (issue #76).
     * Open, it closes by [shouldClose], but only when it was pulled down at all; otherwise it springs
     * back up.
     */
    fun releaseAction(isOpen: Boolean, draggedDp: Float, velocityDpPerSec: Float): Release = when {
        !isOpen -> Release.FINISH_CLOSING
        draggedDp > 0f && shouldClose(draggedDp, velocityDpPerSec) -> Release.CLOSE
        else -> Release.SPRING_BACK
    }
}
