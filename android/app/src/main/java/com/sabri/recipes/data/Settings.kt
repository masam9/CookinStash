package com.sabri.recipes.data

import android.content.Context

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

    /** Gemini model id, e.g. "gemini-2.5-flash". Blank = [DEFAULT_MODEL]. */
    var geminiModel: String
        get() = prefs.getString("gemini_model", "") ?: ""
        set(value) = prefs.edit().putString("gemini_model", value.trim().removePrefix("models/")).apply()

    /** The model to actually use: the chosen one, or [DEFAULT_MODEL]. */
    val effectiveModel: String
        get() = geminiModel.ifBlank { DEFAULT_MODEL }

    companion object {
        const val DEFAULT_MODEL = "gemini-2.5-flash"
    }
}
