package com.noscroller.app.links

import com.noscroller.app.data.SocialNetwork
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

object LinkParser {
    private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)
    private val bareDomainRegex = Regex(
        """(?:www\.)?(?:tiktok\.com|instagram\.com|facebook\.com|fb\.watch|x\.com|twitter\.com|t\.co)/[^\s<>"']*""",
        RegexOption.IGNORE_CASE,
    )
    private val trailingPunctuation = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '}', '>', '"', '\'')

    fun extractUrl(text: String): String? {
        val direct = normalize(text)
        if (direct != null) return direct
        val match = urlRegex.find(text)?.value
            ?: bareDomainRegex.find(text)?.value
            ?: return null
        return normalize(match)
    }

    fun normalize(raw: String): String? {
        var candidate = raw.trim().replace("&amp;", "&")
        if (candidate.isEmpty()) return null
        if (!candidate.startsWith("http://", true) && !candidate.startsWith("https://", true)) {
            if (candidate.startsWith("//")) {
                candidate = "https:$candidate"
            } else if (bareDomainRegex.matches(candidate)) {
                candidate = "https://$candidate"
            } else {
                return null
            }
        }
        while (candidate.isNotEmpty() && candidate.last() in trailingPunctuation) {
            candidate = candidate.dropLast(1)
        }
        val parsed = candidate.toHttpUrlOrNull() ?: return null
        if (parsed.host.isBlank()) return null
        val secure = parsed.newBuilder().scheme("https").build()
        return cleanTracking(secure).toString()
    }

    fun parse(raw: String): ParsedLink? {
        val url = extractUrl(raw) ?: return null
        val network = networkFor(url)
        return ParsedLink(url = url, network = network, isSinglePost = isSinglePost(url))
    }

    fun networkFor(url: String): SocialNetwork? {
        val host = runCatching { url.toHttpUrlOrNull()?.host?.lowercase() }.getOrNull() ?: return null
        return SocialNetwork.entries.firstOrNull { network ->
            network.hosts.any { base ->
                host == base || host.endsWith(".$base")
            }
        }
    }

    fun isSinglePost(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        val host = parsed.host.lowercase()
        val path = parsed.encodedPath.lowercase()
        val network = networkFor(url) ?: return isDirectMedia(url)
        return when (network) {
            SocialNetwork.X -> path.contains("/status/") || host == "t.co" || host.endsWith(".t.co")
            SocialNetwork.TIKTOK ->
                host.startsWith("vm.") || host.startsWith("vt.") ||
                    path.contains("/video/") || Regex("/\\d{15,25}").containsMatchIn(path)
            SocialNetwork.INSTAGRAM ->
                path.contains("/p/") || path.contains("/reel/") || path.contains("/tv/") ||
                    (host == "ig.me" && path.length > 1)
            SocialNetwork.FACEBOOK ->
                host == "fb.watch" || path.contains("/reel/") || path.contains("/videos/") ||
                    path.contains("/watch") || path.contains("/share/v/") ||
                    path.contains("/share/p/") || path.contains("/photo") ||
                    path.contains("/photos/") || path.contains("/permalink.php")
        }
    }

    fun isDirectMedia(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        val path = parsed.encodedPath.lowercase()
        return path.endsWith(".mp4") || path.endsWith(".webm") || path.endsWith(".m3u8") ||
            path.endsWith(".mov") || parsed.queryParameter("format") == "mp4"
    }

    fun isStoryOrProfile(url: String): Boolean {
        val parsed = url.toHttpUrlOrNull() ?: return false
        val path = parsed.encodedPath.lowercase()
        return path.contains("/stories/") || path == "/" ||
            path.startsWith("/explore") || path.startsWith("/reels") ||
            path.startsWith("/home") || path.startsWith("/marketplace")
    }

    private fun cleanTracking(url: HttpUrl): HttpUrl {
        val tracking = setOf(
            "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
            "fbclid", "igsh", "igshid", "si", "_r", "_t", "is_from_webapp",
            "sender_device", "web_id", "ref", "ref_src", "ref_url",
        )
        val builder = url.newBuilder()
        tracking.forEach { key -> builder.removeAllQueryParameters(key) }
        return builder.build()
    }
}
