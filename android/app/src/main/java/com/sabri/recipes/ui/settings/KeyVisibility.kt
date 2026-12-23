package com.sabri.recipes.ui.settings

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether the Gemini key is shown in plain text. While it is, the app's window is secure
 * ([setSecure], FLAG_SECURE): no screenshots, no recordings, and a black picture in the recent apps.
 *
 * The window is secure a moment before the key shows, and until the last frame with the key is off the
 * screen. That's what [follow] is for. It isn't kept when the screen is rebuilt: the key is hidden then,
 * and a new window isn't secure.
 */
@Stable
internal class KeyVisibility(private val setSecure: (Boolean) -> Unit) {
    /** Show was tapped. */
    var wanted by mutableStateOf(false)
        private set

    private var secure by mutableStateOf(false)

    /** The key can be drawn in plain text now. */
    val visible: Boolean get() = wanted && secure

    /** The window has the flag, maybe before [secure] says that it's safe to show the key. */
    private var flagged = false

    fun toggle() {
        wanted = !wanted
    }

    fun hide() {
        wanted = false
    }

    /**
     * Runs again whenever [wanted] changes. [frame] waits for the next frame, which doesn't come while the
     * app is in the background: the window stays secure until it's back. [pictureGone] waits while a
     * picture of the old screen is drawn on top (changing the color), because the key may be in it.
     */
    suspend fun follow(frame: suspend () -> Unit, pictureGone: suspend () -> Unit) {
        if (wanted) {
            setSecure(true)
            flagged = true
            repeat(FramesBefore) { frame() }
            secure = true
        } else if (flagged) {
            do {
                repeat(FramesAfter) { frame() }
                pictureGone()
                repeat(FramesAfter) { frame() }
            } while (wanted) // Show was tapped in this very frame: usually that starts this again
            secure = false
            setSecure(false)
            flagged = false
        }
    }

    private companion object {
        /** In the first one the window tells the phone about the flag. */
        const val FramesBefore = 2

        /** In the first one the key is hidden; then that has to reach the screen. */
        const val FramesAfter = 3
    }
}
