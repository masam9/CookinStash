package com.sabri.recipes.data

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Server address, app token and Gemini key/model, editable in the Settings screen. Saved on the phone. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val secrets = SecretStore(context)

    init {
        // Move a key saved in plain text by an earlier build into encrypted storage.
        prefs.getString("gemini_api_key", null)?.let { plain ->
            if (plain.isNotEmpty()) secrets.put("gemini_api_key", plain)
            prefs.edit().remove("gemini_api_key").apply()
        }
    }

    var serverUrl: String
        // 10.0.2.2 is the host machine when running in the Android emulator.
        get() = prefs.getString("server_url", null)?.let(::normalizeUrl) ?: DEFAULT_URL
        set(value) = prefs.edit().putString("server_url", value.trim()).apply()

    var appToken: String
        get() = prefs.getString("app_token", "") ?: ""
        set(value) = prefs.edit().putString("app_token", value.trim()).apply()

    /** Your own Gemini API key, encrypted with the Android Keystore. Blank = the server uses its .env key. */
    var geminiApiKey: String
        get() = secrets.get("gemini_api_key").orEmpty()
        set(value) = secrets.put("gemini_api_key", value.filterNot { it.isWhitespace() })

    /** Gemini model id, e.g. "gemini-2.5-flash". Blank = the server's default. */
    var geminiModel: String
        get() = prefs.getString("gemini_model", "") ?: ""
        set(value) = prefs.edit().putString("gemini_model", value.trim().removePrefix("models/")).apply()

    companion object {
        const val DEFAULT_URL = "http://10.0.2.2:8000/"
        const val DEFAULT_MODEL = "gemini-2.5-flash"

        /**
         * Cleans up what people type: strips spaces (keyboards like to insert them),
         * adds http:// and a trailing slash. Returns null if it still isn't a valid URL.
         */
        fun normalizeUrl(raw: String): String? {
            var s = raw.filterNot { it.isWhitespace() }
            if (s.isEmpty()) return null
            if (!s.startsWith("http://", ignoreCase = true) && !s.startsWith("https://", ignoreCase = true)) {
                s = "http://$s"
            }
            if (!s.endsWith("/")) s += "/"
            return s.toHttpUrlOrNull()?.toString()
        }
    }
}
