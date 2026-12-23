package com.sabri.recipes.ui.settings

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The key is never in plain text on the screen while the window isn't secure. */
class KeyVisibilityTest {
    private var secure = false
    private var changes = 0
    private val key = KeyVisibility { secure = it; changes++ }

    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private var nextFrame = CompletableDeferred<Unit>()
    private var waiting: CompletableDeferred<Unit>? = null
    private var effect: Job? = null
    private var lastWanted: Boolean? = null

    /** What the last drawn frame shows. Like on the phone, it's still there until the next one. */
    private var drawn = false

    /** Compose starts the effect again when [KeyVisibility.wanted] has changed. */
    private fun compose() {
        if (key.wanted == lastWanted) return
        lastWanted = key.wanted
        effect?.cancel()
        effect = scope.launch { key.follow(frame = { nextFrame.await() }, settled = { waiting?.await() }) }
    }

    private fun frame() {
        val now = nextFrame
        nextFrame = CompletableDeferred()
        now.complete(Unit)
        assertFalse("not secure while the last frame still shows the key", drawn && !secure)
        compose()
        if (key.visible) assertTrue("secure before the key is drawn", secure)
        drawn = key.visible
    }

    private fun frames(n: Int = 20) = repeat(n) { frame() }

    @After fun tearDown() = scope.cancel()

    @Test fun nothingHappensWithoutShow() {
        frames()
        assertEquals("the flag is never touched", 0, changes)
        assertFalse(key.visible)
    }

    @Test fun showingMakesTheWindowSecureFirst() {
        frames(2)
        key.toggle()
        assertFalse("not yet", key.visible)
        frame()
        assertTrue(secure)
        assertFalse("still not, the phone has to know first", drawn)
        frames()
        assertTrue(drawn)
        assertTrue(secure)
    }

    @Test fun hidingComesBeforeTheWindowIsNormalAgain() {
        key.toggle()
        frames()
        key.toggle()
        assertFalse("at once", key.visible)
        frame()
        assertFalse(drawn)
        assertTrue("still secure", secure)
        frames()
        assertFalse("screenshots work again", secure)
    }

    @Test fun inTheBackgroundItsHiddenAndStaysHidden() {
        key.toggle()
        frames()
        key.hide()
        waiting = CompletableDeferred()
        assertFalse(key.visible)
        // Frames can still come while the app is leaving.
        frames()
        assertTrue("secure until it's back", secure)
        waiting!!.complete(Unit)
        frames()
        assertFalse(secure)
        assertFalse("I have to tap Show again", key.visible)
        key.hide()
        frames()
        assertFalse(key.visible)
    }

    @Test fun tappingFastEndsRight() {
        for (taps in 2..7) for (between in 0..8) {
            repeat(taps) { key.toggle(); frames(between) }
            frames()
            assertEquals("$taps taps, $between frames", taps % 2 == 1, drawn)
            assertEquals("$taps taps, $between frames", drawn, secure)
            key.hide()
            frames()
            assertFalse(secure)
        }
    }

    @Test fun shownAndHiddenAgainWithinOneFrameDoesntLeaveItSecure() {
        for (n in 0..8) {
            key.toggle()
            frames()
            key.toggle()
            frames(n)
            // Compose never sees this one, so it doesn't start the effect again.
            key.toggle()
            val now = nextFrame
            nextFrame = CompletableDeferred()
            now.complete(Unit)
            key.hide()
            compose()
            drawn = key.visible
            frames()
            assertFalse("after $n frames", secure)
        }
    }

    @Test fun aPictureOfTheOldScreenKeepsItSecure() {
        // Changing the color draws a picture of the old screen on top for a moment, with the key in it.
        key.toggle()
        frames()
        waiting = CompletableDeferred()
        key.toggle()
        frames()
        assertTrue(secure)
        waiting!!.complete(Unit)
        frame()
        assertTrue("the picture has to be off the screen first", secure)
        frames()
        assertFalse(secure)
    }
}
