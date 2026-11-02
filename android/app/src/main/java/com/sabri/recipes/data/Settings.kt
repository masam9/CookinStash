package com.sabri.recipes.data

import android.content.Context
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Server address + app token, editable in the Settings screen. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var serverUrl: String
        // 10.0.2.2 is the host machine when running in the Android emulator.
        get() = prefs.getString("server_url", null)?.let(::normalizeUrl) ?: DEFAULT_URL
        set(value) = prefs.edit().putString("server_url", value.trim()).apply()

    var appToken: String
        get() = prefs.getString("app_token", "") ?: ""
        set(value) = prefs.edit().putString("app_token", value.trim()).apply()

    companion object {
        const val DEFAULT_URL = "http://10.0.2.2:8000/"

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
