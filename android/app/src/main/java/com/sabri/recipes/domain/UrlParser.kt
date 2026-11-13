package com.sabri.recipes.domain

import java.net.URI
import java.net.URLDecoder

object UrlParser {
    private val URL = Regex("""https?://[^\s<>"']+""")

    /** Query params that only track the share and never change the content (port of fetch.py). */
    val TRACKING_PARAMS = setOf(
        "igsh", "igshid", "si", "feature", "utm_source", "utm_medium", "utm_campaign",
        "is_from_webapp", "sender_device", "_r", "_t", "share_app_id", "share_link_id",
    )

    /** Shared text from Instagram/TikTok often wraps the link in other words; pull the first URL out. */
    fun findUrl(text: String?): String? =
        text?.let { URL.find(it)?.value?.trimEnd('.', ',', ')', '!') }

    /**
     * Removes tracking params and the #fragment (port of `clean_url`), so the same post shared twice
     * gives the same link. Other params (e.g. YouTube's `v=`) are kept exactly as they were.
     */
    fun cleanUrl(url: String): String {
        val uri = runCatching { URI(url) }.getOrNull() ?: return url
        val kept = uri.rawQuery.orEmpty().split('&').filter { pair ->
            if (pair.isEmpty()) return@filter false
            val (rawKey, value) = pair.split('=', limit = 2).let { it[0] to it.getOrNull(1).orEmpty() }
            val key = runCatching { URLDecoder.decode(rawKey, "UTF-8") }.getOrDefault(rawKey)
            key !in TRACKING_PARAMS && value.isNotEmpty() // parse_qsl drops blank values too
        }
        val base = buildString {
            append(uri.scheme).append("://").append(uri.rawAuthority.orEmpty()).append(uri.rawPath.orEmpty())
        }
        return if (kept.isEmpty()) base else base + "?" + kept.joinToString("&")
    }

    fun platformOf(url: String?): String? {
        val u = url ?: return null
        // Like detect_platform: look at the host, not the whole link.
        val host = runCatching { URI(u).host }.getOrNull()?.lowercase() ?: u.lowercase()
        return when {
            "youtube.com" in host || "youtu.be" in host -> "youtube"
            "tiktok.com" in host -> "tiktok"
            "instagram.com" in host -> "instagram"
            else -> "other"
        }
    }

    /** The link without "https://", "www." and tracking parameters, for showing: "tiktok.com/@cook/video/7301". */
    fun shortLink(url: String): String =
        cleanUrl(url.trim()).substringAfter("://").removePrefix("www.").removePrefix("m.").trimEnd('/')

    fun platformLabel(platform: String?): String = when (platform) {
        "youtube" -> "YouTube"
        "tiktok" -> "TikTok"
        "instagram" -> "Instagram"
        null -> "Manual"
        else -> "Web"
    }
}
