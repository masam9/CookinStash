package com.sabri.recipes.ui.cards

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.sabri.recipes.ui.theme.Motion
import kotlin.math.max
import kotlin.math.min

/**
 * Where Home's glass cards go and where they grow from. Pure, so it can be tested. Bounds are pixels
 * in the screen's coordinates (0 is the top left); the sizes below are dp and get [density].
 */
internal object CardGeometry {
    /** A card sits this far in from the screen's sides… */
    const val SideDp = 12f

    /** …and is at most this wide (as wide as the bottom bar can get), centered. */
    const val MaxWidthDp = 560f

    /** The Add card's bottom sits this far above the green +… */
    const val AboveButtonDp = 12f

    /** …and this far above the keyboard while it's open. */
    const val AboveKeyboardDp = 12f

    /** A card reaches at most this far up: just below the status bar, like the settings sheet. */
    const val BelowStatusBarDp = 8f

    /** The Categories card's top sits this far below the chip row… */
    const val BelowRowDp = 8f

    /** …and it ends this far above the bottom bar. */
    const val AboveBarDp = 12f

    /**
     * The room a card may take: its sides, and the highest top and lowest bottom it may reach. Inside
     * it the card is as tall as its content. [fromBottom]: it hangs from [bottom] and grows upward
     * (Add); otherwise it hangs from [top] and grows downward (Categories).
     */
    data class Slot(val left: Float, val top: Float, val right: Float, val bottom: Float, val fromBottom: Boolean) {
        val maxHeight: Float get() = (bottom - top).coerceAtLeast(0f)
    }

    /**
     * The Add card: above the + ([button]), or above the keyboard ([keyboard] px high, 0 when closed)
     * if that's higher, and no higher than just below the status bar ([statusBar] px high).
     */
    fun addSlot(button: Rect, screenWidth: Float, screenHeight: Float, statusBar: Float, keyboard: Float, density: Float): Slot {
        val (left, right) = sides(screenWidth, density)
        val top = statusBar + BelowStatusBarDp * density
        val aboveButton = button.top - AboveButtonDp * density
        val aboveKeyboard = if (keyboard > 0f) screenHeight - keyboard - AboveKeyboardDp * density else aboveButton
        return Slot(left, top, right, min(aboveButton, aboveKeyboard).coerceAtLeast(top), fromBottom = true)
    }

    /** The Categories card: from just below the chip row ([rowBottom]) down to above the bottom bar ([barTop]). */
    fun categoriesSlot(rowBottom: Float, barTop: Float, screenWidth: Float, density: Float): Slot {
        val (left, right) = sides(screenWidth, density)
        val top = rowBottom + BelowRowDp * density
        return Slot(left, top, right, (barTop - AboveBarDp * density).coerceAtLeast(top), fromBottom = false)
    }

    /**
     * The card's bounds once its content is [contentHeight] tall: as tall as the content, but never
     * taller than the slot. When the content is taller, the card stops there and scrolls inside.
     */
    fun place(slot: Slot, contentHeight: Float): Rect {
        val height = contentHeight.coerceIn(0f, slot.maxHeight)
        return if (slot.fromBottom) Rect(slot.left, slot.bottom - height, slot.right, slot.bottom)
        else Rect(slot.left, slot.top, slot.right, slot.top + height)
    }

    /**
     * Where the card grows from and shrinks back into: the center of its [button], as fractions of
     * the [card]'s width and height (a transform origin). It may lie outside the card.
     */
    fun origin(card: Rect, button: Rect): Offset =
        if (card.width <= 0f || card.height <= 0f) Offset(0.5f, 0.5f)
        else Offset((button.center.x - card.left) / card.width, (button.center.y - card.top) / card.height)

    /**
     * The Categories card keeps its title at the top and "New category" at the bottom, with only the
     * list scrolling between them, when it may be [maxHeightDp] tall. With less room (landscape, or a
     * very large font size, [fontScale]) everything in it scrolls together, so nothing is cut off.
     */
    fun categoriesKeepsEnds(maxHeightDp: Float, fontScale: Float): Boolean =
        maxHeightDp >= CategoriesEndsRoomDp * max(1f, fontScale)

    /** The title, "New category" and two rows, at the normal font size. */
    const val CategoriesEndsRoomDp = 260f

    private fun sides(screenWidth: Float, density: Float): Pair<Float, Float> {
        val width = min(screenWidth - 2 * SideDp * density, MaxWidthDp * density).coerceAtLeast(0f)
        val left = (screenWidth - width) / 2
        return left to left + width
    }
}

/** The motion of Home's glass cards that doesn't need Android. Durations are in [Motion]. */
internal object CardMotion {
    /** A card grows from 12 % of its size and shrinks back to it. */
    const val StartScale = 0.12f

    /** The + turns this far when the Add card opens, so it becomes an ×… */
    const val ButtonTurn = 135f

    /** …and the button shrinks to 86 %. */
    const val ButtonScale = 0.86f

    /** At most this many blocks of a card arrive one after another; the rest arrive with the last of them. */
    const val RiseBlocks = 8

    /** When block [index] of a card starts rising in, in ms after the tap. */
    fun riseDelay(index: Int): Int = Motion.CardRiseStart + min(index.coerceAtLeast(0), RiseBlocks - 1) * Motion.CardRiseStep

    /**
     * How long block [index], shown [elapsed] ms after the tap, still waits before it rises in. A
     * block that shows a little late (its data took a moment) starts at once; one that only shows
     * after the last block has started (scrolled into view later) doesn't rise at all: null.
     */
    fun riseWait(index: Int, elapsed: Long): Int? {
        val delay = riseDelay(index)
        return when {
            elapsed <= delay -> (delay - elapsed).toInt()
            elapsed <= riseDelay(RiseBlocks - 1) -> 0
            else -> null
        }
    }

    /** How the screen behind looks: its blur and the scrim over it. */
    data class Behind(val blurDp: Float, val scrim: Float)

    /** [open]: 0 = normal, 1 = fully behind [card]. */
    fun behind(card: HomeCard, open: Float): Behind {
        val p = open.coerceIn(0f, 1f)
        return Behind(blurDp = card.blurDp * p, scrim = card.scrim * p)
    }

    /** The button's size while the Add card opens: [turn] 0 = the +, 1 = the × (the spring may pass 1 a little). */
    fun buttonScale(turn: Float): Float = 1f - (1f - ButtonScale) * turn
}

/**
 * The two glass cards over Home. [blurDp] and [scrim]: how much the screen behind blurs and dims —
 * all of it for Add, only the part below the chip row for Categories.
 */
enum class HomeCard(val blurDp: Float, val scrim: Float) {
    ADD(blurDp = 6f, scrim = 0.22f),
    CATEGORIES(blurDp = 8f, scrim = 0.18f),
}
