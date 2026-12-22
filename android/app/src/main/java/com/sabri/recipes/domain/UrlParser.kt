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

    /**
     * "youtube", "tiktok", "instagram" or "other", from the link's host only: the site itself or one of
     * its subdomains (`www.`, `m.`, `vm.`). Look-alikes like `youtube.com.evil.tld`, `notyoutube.com` or
     * `youtube.com@evil.tld` are "other", and so is any link whose host can't be read safely. Null for null.
     */
    fun platformOf(url: String?): String? {
        val host = hostOf(url ?: return null) ?: return "other"
        fun isOn(site: String) = host == site || host.endsWith(".$site")
        return when {
            isOn("youtube.com") || isOn("youtu.be") -> "youtube"
            isOn("tiktok.com") -> "tiktok"
            isOn("instagram.com") -> "instagram"
            else -> "other"
        }
    }

    private val HOST = Regex("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)*")

    /**
     * The lowercase host of an http or https link, or null when it can't be read safely. Done by hand,
     * because java.net.URI refuses real links with odd characters in the path (`|`, spaces, a bare `%`),
     * and only the part before the path matters here: the authority ends at the first `/`, `?` or `#`.
     * An authority with `\` or `@` is never read: browsers treat `\` like `/` but Python (yt-dlp)
     * doesn't, so `www.youtube.com\@evil.tld` means a different server to each of them, and real share
     * links never have a user part. A port must be digits; the host may only have letters, digits,
     * dots and dashes.
     */
    private fun hostOf(url: String): String? {
        val link = url.trim()
        val schemeEnd = link.indexOf("://")
        if (schemeEnd < 0 || link.substring(0, schemeEnd).lowercase() !in setOf("http", "https")) return null
        val rest = link.substring(schemeEnd + 3)
        val authority = rest.substring(0, rest.indexOfAny(charArrayOf('/', '?', '#')).takeIf { it >= 0 } ?: rest.length)
        if ('\\' in authority || '@' in authority) return null
        val colon = authority.lastIndexOf(':')
        val host = if (colon < 0) {
            authority
        } else {
            val port = authority.substring(colon + 1)
            if (port.isNotEmpty() && !port.all { it in '0'..'9' }) return null
            authority.substring(0, colon)
        }.lowercase().removeSuffix(".")
        return host.takeIf { HOST.matches(it) }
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
