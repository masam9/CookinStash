package com.sabri.recipes.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.sabri.recipes.data.Secret
import com.sabri.recipes.domain.GeminiFields

/**
 * What's typed in the settings' Gemini fields until Save, and the question when closing would lose it.
 *
 * It survives a rotation because it's a ViewModel. It's on purpose not in `rememberSaveable` or a
 * SavedStateHandle: Android keeps those outside the app, and the typed key would be in there
 * unencrypted. So the key is only in memory here, and gone when the app is killed.
 */
class SettingsDraft : ViewModel() {
    private val key = mutableStateOf("")
    private val modelId = mutableStateOf("")
    private val question = mutableStateOf(false)
    private val unreadable = mutableStateOf(false)
    private var savedKey by mutableStateOf("")
    private var savedModel = ""

    /** From [start] to [end]: the sheet is open. */
    var active = false
        private set

    var apiKey: String
        get() = key.value
        set(value) { key.value = value; edited() }

    var model: String
        get() = modelId.value
        set(value) { modelId.value = value; edited() }

    /** Save would change something. */
    val changed: Boolean
        get() = active && (GeminiFields.cleanKey(apiKey) != savedKey || GeminiFields.cleanModel(model) != savedModel)

    /**
     * The phone couldn't read the saved key when the sheet opened. The field is empty then, but that
     * doesn't mean "no key": as long as nothing is typed, the saved one stays as it is.
     */
    val keyUnreadable: Boolean get() = unreadable.value

    /** What's in the key field is what's saved. */
    val keySaved: Boolean get() = GeminiFields.cleanKey(apiKey) == savedKey

    /** "Discard changes?" is showing. */
    val asking: Boolean get() = question.value

    /** The sheet opens with the [saved] key and model. After a rotation it's still open: nothing changes. */
    fun start(saved: () -> Pair<Secret, String>) {
        if (active) return
        val (secret, m) = saved()
        val k = (secret as? Secret.Value)?.text.orEmpty()
        unreadable.value = secret == Secret.Unreadable
        savedKey = k
        savedModel = m
        key.value = k
        modelId.value = m
        active = true
    }

    /** The user wants to close the sheet. False: something would be lost, so ask first. */
    fun mayClose(): Boolean {
        question.value = changed
        return !changed
    }

    /**
     * Writes what was changed, and nothing else. False: the key couldn't be saved, so everything stays
     * in the fields. Not while the sheet is already sliding away: that would save what was just discarded.
     */
    fun save(saveKey: (String) -> Boolean, saveModel: (String) -> Unit): Boolean {
        if (!active) return false
        val key = GeminiFields.cleanKey(apiKey)
        if (key != savedKey) {
            if (!saveKey(key)) return false
            savedKey = key
        }
        val id = GeminiFields.cleanModel(model)
        if (id != savedModel) {
            saveModel(id)
            savedModel = id
        }
        return true
    }

    fun keepEditing() {
        question.value = false
    }

    /** The sheet is closing. The text stays in the fields while it slides away. */
    fun end() {
        active = false
        question.value = false
    }

    /** The sheet is gone, and so is the typed key. */
    fun forget() {
        if (active) return
        key.value = ""
        modelId.value = ""
        savedKey = ""
        savedModel = ""
        unreadable.value = false
    }

    private fun edited() {
        if (!changed) question.value = false
    }
}
