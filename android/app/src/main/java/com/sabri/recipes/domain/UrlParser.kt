package com.sabri.recipes.domain

object UrlParser {
    private val URL = Regex("""https?://[^\s<>"']+""")

    /** Shared text from Instagram/TikTok often wraps the link in other words; pull the first URL out. */
    fun findUrl(text: String?): String? =
        text?.let { URL.find(it)?.value?.trimEnd('.', ',', ')', '!') }

    fun platformOf(url: String?): String? {
        val u = url?.lowercase() ?: return null
        return when {
            "youtube.com" in u || "youtu.be" in u -> "youtube"
            "tiktok.com" in u -> "tiktok"
            "instagram.com" in u -> "instagram"
            else -> "other"
        }
    }

    fun platformLabel(platform: String?): String = when (platform) {
        "youtube" -> "YouTube"
        "tiktok" -> "TikTok"
        "instagram" -> "Instagram"
        null -> "Manual"
        else -> "Web"
    }
}
