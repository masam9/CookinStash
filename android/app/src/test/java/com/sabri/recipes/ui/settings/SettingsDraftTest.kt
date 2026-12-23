package com.sabri.recipes.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What's typed in the Gemini fields, and when closing the settings asks first. */
class SettingsDraftTest {
    private var savedKey = "test-key"
    private var savedModel = "gemini-a"
    private val draft = SettingsDraft()

    private fun open() = draft.start { savedKey to savedModel }

    @Test fun startsWithWhatsSaved() {
        open()
        assertEquals("test-key", draft.apiKey)
        assertEquals("gemini-a", draft.model)
        assertFalse(draft.changed)
        assertTrue("nothing typed: closes right away", draft.mayClose())
        assertFalse(draft.asking)
    }

    @Test fun aTypedKeyOrModelAsksFirst() {
        open()
        draft.apiKey = "new-key"
        assertFalse(draft.mayClose())
        assertTrue(draft.asking)

        draft.keepEditing()
        assertFalse(draft.asking)
        assertEquals("new-key", draft.apiKey)

        draft.apiKey = "test-key"
        draft.model = "gemini-b"
        assertFalse(draft.mayClose())
    }

    @Test fun removingTheKeyIsAChangeToo() {
        open()
        draft.apiKey = ""
        assertFalse(draft.mayClose())
    }

    @Test fun whatSavingWouldntChangeDoesntAsk() {
        open()
        draft.apiKey = " test-key\n"
        draft.model = " models/gemini-a "
        assertFalse(draft.changed)
        assertTrue(draft.mayClose())
    }

    @Test fun rotatingKeepsWhatWasTypedAndTheQuestion() {
        open()
        draft.apiKey = "new-key"
        draft.mayClose()
        open() // the screen is built again, the ViewModel is the same
        assertEquals("new-key", draft.apiKey)
        assertTrue(draft.changed)
        assertTrue(draft.asking)
    }

    @Test fun rotatingDoesntReadTheSavedKeyAgain() {
        open()
        draft.start { throw AssertionError("read again") }
    }

    @Test fun theQuestionGoesWhenNothingIsLeftToLose() {
        open()
        draft.apiKey = "new-key"
        draft.mayClose()
        draft.apiKey = "test-key"
        assertFalse(draft.asking)
        draft.apiKey = "new-key"
        assertFalse("and doesn't come back by itself", draft.asking)
    }

    @Test fun whileClosingTheTextStaysButNothingAsksOrSaves() {
        open()
        draft.apiKey = "new-key"
        draft.end()
        assertEquals("the field doesn't change while the sheet slides away", "new-key", draft.apiKey)
        assertFalse(draft.active)
        assertFalse(draft.changed)
        assertFalse(draft.asking)
    }

    @Test fun onceClosedTheKeyIsForgotten() {
        open()
        draft.apiKey = "new-key"
        draft.end()
        draft.forget()
        assertEquals("", draft.apiKey)
        assertEquals("", draft.model)
    }

    @Test fun openingAgainStartsWithWhatsSavedAlsoWhileStillClosing() {
        open()
        draft.apiKey = "thrown-away"
        draft.end()
        savedKey = "other-key"
        open()
        assertEquals("other-key", draft.apiKey)
        assertFalse(draft.changed)
    }

    @Test fun forgettingWhileOpenDoesNothing() {
        open()
        draft.apiKey = "new-key"
        draft.forget()
        assertEquals("new-key", draft.apiKey)
    }
}
