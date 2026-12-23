package com.sabri.recipes.ui.settings

import com.sabri.recipes.data.Secret
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What's typed in the Gemini fields, and when closing the settings asks first. */
class SettingsDraftTest {
    private var savedKey: Secret = Secret.Value("test-key")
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
        savedKey = Secret.Value("other-key")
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

    // ── Saving ──────────────────────────────────────────────────────────────

    private val written = mutableListOf<String>()
    private var keyWorks = true
    private fun save() = draft.save(
        saveKey = { written += "key:$it"; keyWorks },
        saveModel = { written += "model:$it" },
    )

    @Test fun savingWithoutAChangeWritesNothing() {
        open()
        draft.apiKey = " test-key\n"
        assertTrue(save())
        assertEquals(emptyList<String>(), written)
    }

    @Test fun savingOnlyWritesWhatIChanged() {
        open()
        draft.model = "gemini-b"
        assertTrue(save())
        assertEquals(listOf("model:gemini-b"), written)
        written.clear()
        draft.apiKey = " new-key "
        assertTrue(save())
        assertEquals("the model is saved already", listOf("key:new-key"), written)
    }

    @Test fun emptyingAReadableKeyDeletesIt() {
        open()
        draft.apiKey = ""
        assertTrue(save())
        assertEquals(listOf("key:"), written)
    }

    @Test fun withNoKeyYetATypedOneIsSaved() {
        savedKey = Secret.None
        open()
        assertFalse(draft.keyUnreadable)
        assertTrue(draft.mayClose())
        draft.apiKey = "new-key"
        assertTrue(save())
        assertEquals(listOf("key:new-key"), written)
    }

    @Test fun whenTheKeyCantBeSavedNothingIsLostInTheFields() {
        open()
        draft.apiKey = "new-key"
        draft.model = "gemini-b"
        keyWorks = false
        assertFalse(save())
        assertEquals("not half of it", listOf("key:new-key"), written)
        assertTrue("the sheet is still open", draft.active)
        assertEquals("new-key", draft.apiKey)
        assertTrue("closing still asks", draft.changed)
        keyWorks = true
        assertTrue(save())
        assertEquals(listOf("key:new-key", "key:new-key", "model:gemini-b"), written)
    }

    @Test fun whileClosingNothingIsSaved() {
        open()
        draft.apiKey = "thrown-away"
        draft.end()
        assertFalse(save())
        assertEquals(emptyList<String>(), written)
    }

    @Test fun aTypedKeyOnlyCountsAsSavedOnceItIs() {
        open()
        assertTrue(draft.keySaved)
        draft.apiKey = "new-key"
        assertFalse(draft.keySaved)
        keyWorks = false
        save()
        assertFalse(draft.keySaved)
        keyWorks = true
        save()
        assertTrue(draft.keySaved)
    }

    // ── A saved key the phone can't read ────────────────────────────────────

    private fun openUnreadable() {
        savedKey = Secret.Unreadable
        open()
        assertTrue(draft.keyUnreadable)
        assertEquals("", draft.apiKey)
    }

    @Test fun unreadableIsNoUnsavedChange() {
        openUnreadable()
        assertFalse(draft.changed)
        assertTrue(draft.mayClose())
        assertFalse(draft.asking)
    }

    @Test fun unreadableAndOnlyTheModelChangedLeavesTheKeyAlone() {
        openUnreadable()
        draft.model = "gemini-b"
        assertTrue(save())
        assertEquals(listOf("model:gemini-b"), written)
    }

    @Test fun unreadableAndTypedThenEmptiedLeavesTheKeyAlone() {
        openUnreadable()
        draft.apiKey = "new-key"
        assertFalse(draft.mayClose())
        draft.apiKey = " "
        assertTrue(draft.mayClose())
        assertTrue(save())
        assertEquals(emptyList<String>(), written)
    }

    @Test fun unreadableAndANewKeyReplacesIt() {
        openUnreadable()
        draft.apiKey = "new-key"
        assertTrue(save())
        assertEquals(listOf("key:new-key"), written)
    }

    @Test fun openingAgainReadsAgain() {
        openUnreadable()
        draft.end()
        savedKey = Secret.Value("test-key")
        open()
        assertFalse(draft.keyUnreadable)
        assertEquals("test-key", draft.apiKey)
    }
}
