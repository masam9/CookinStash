package com.sabri.recipes.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Gemini key and model, editable in the Settings screen. Saved on the phone. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val secrets = SecretStore(context)

    init {
        // Move a key saved in plain text by an earlier build into encrypted storage.
        prefs.getString("gemini_api_key", null)?.let { plain ->
            if (plain.isNotEmpty()) secrets.put("gemini_api_key", plain)
            prefs.edit().remove("gemini_api_key").apply()
        }
        // v0.3.0: no recipe server any more; forget its address and token.
        if (prefs.contains("server_url") || prefs.contains("app_token")) {
            prefs.edit().remove("server_url").remove("app_token").apply()
        }
    }

    /** Your own Gemini API key, encrypted with the Android Keystore. Needed for every extraction. */
    var geminiApiKey: String
        get() = secrets.get("gemini_api_key").orEmpty()
        set(value) = secrets.put("gemini_api_key", value.filterNot { it.isWhitespace() })

    /** Gemini model id, e.g. "gemini-3.5-flash-lite". Blank = [DEFAULT_MODEL]. */
    var geminiModel: String
        get() = prefs.getString("gemini_model", "") ?: ""
        set(value) = prefs.edit().putString("gemini_model", value.trim().removePrefix("models/")).apply()

    /** The model to actually use: the chosen one, or [DEFAULT_MODEL]. */
    val effectiveModel: String
        get() = geminiModel.ifBlank { DEFAULT_MODEL }

    private val notice = MutableStateFlow(prefs.getString("model_switch_notice", null))

    /**
     * One-time message after the app replaced a retired model by itself, e.g. "Gemini X was
     * retired, so CookinStash switched to Y." Null once it has been shown or dismissed.
     */
    val modelSwitchNotice: StateFlow<String?> get() = notice

    fun setModelSwitchNotice(text: String?) {
        prefs.edit().apply { if (text == null) remove("model_switch_notice") else putString("model_switch_notice", text) }.apply()
        notice.value = text
    }

    companion object {
        /**
         * Flash-Lite on purpose: reading a recipe from a caption or a short video is a simple task,
         * and the bigger Flash model was too slow for videos in practice (requests timed out).
         */
        const val DEFAULT_MODEL = "gemini-3.5-flash-lite"
    }
}
