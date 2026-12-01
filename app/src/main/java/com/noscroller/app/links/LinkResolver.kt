package com.noscroller.app.links

import com.noscroller.app.data.SocialNetwork
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class LinkResolver(
    private val cookieProvider: suspend (SocialNetwork, String) -> String? = { _, _ -> null },
    private val usePublicResolvers: Boolean = true,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private data class Page(val finalUrl: String, val html: String)

    private val responseCookies = mutableMapOf<String, MutableMap<String, String>>()

    suspend fun resolve(rawUrl: String): LinkResolution = withContext(Dispatchers.IO) {
        val normalized = LinkParser.normalize(rawUrl)
            ?: return@withContext LinkResolution.Failure(rawUrl, "Invalid link")
        try {
            resolveInternal(normalized)
        } catch (error: Exception) {
            LinkResolution.Failure(normalized, error.message ?: "Could not resolve link")
        }
    }

    private suspend fun resolveInternal(startUrl: String): LinkResolution {
        var url = startUrl
        var network = LinkParser.networkFor(url)

        if (LinkParser.isDirectMedia(url)) {
            return LinkResolution.Video(
                sourceUrl = url,
                mediaUrl = url,
                network = network,
                title = null,
                author = null,
                thumbnail = null,
            )
        }

        if (network == null) {
            return LinkResolution.Unsupported(url, null, "unsupported_host")
        }

        if (!LinkParser.isSinglePost(url) || isShortLink(url)) {
            val redirected = resolveRedirect(url, network)
            if (redirected != null && redirected != url) {
                url = redirected
                network = LinkParser.networkFor(url) ?: network
            }
        }

        if (!LinkParser.isSinglePost(url)) {
            return LinkResolution.Unsupported(url, network, "not_single_post")
        }

        return when (network) {
            SocialNetwork.X -> resolveX(url)
            SocialNetwork.TIKTOK -> resolveTikTok(url)
            SocialNetwork.INSTAGRAM -> resolveInstagram(url)
            SocialNetwork.FACEBOOK -> resolveFacebook(url)
        }
    }

    private suspend fun resolveX(url: String): LinkResolution {
        val statusId = Regex("/(?:i/)?(?:web/)?status(?:es)?/(\\d+)").find(url)?.groupValues?.getOrNull(1)
            ?: return LinkResolution.Unsupported(url, SocialNetwork.X, "not_single_post")
        val postUrl = "https://x.com/i/status/$statusId"
        val embed = "https://platform.twitter.com/embed/Tweet.html?id=$statusId&dnt=true"

        if (usePublicResolvers) {
            fetchPage("https://api.fxtwitter.com/status/$statusId", null, sendCookies = false)
                ?.let { page ->
                    runCatching { JSONObject(page.html) }.getOrNull()
                        ?.let { parseFxTweet(it, postUrl, embed) }
                        ?.let { return it }
                }
            fetchPage("https://api.vxtwitter.com/Twitter/status/$statusId", null, sendCookies = false)
                ?.let { page ->
                    runCatching { JSONObject(page.html) }.getOrNull()
                        ?.let { parseVxTweet(it, postUrl, embed) }
                        ?.let { return it }
                }
        }

        val page = fetchPage(postUrl, SocialNetwork.X, sendCookies = true)
            ?: return LinkResolution.Web(postUrl, embed, SocialNetwork.X, "X post", embed = true)
        val doc = Jsoup.parse(page.html, page.finalUrl)
        val video = metaContent(doc, "og:video:secure_url")
            ?: metaContent(doc, "og:video")
            ?: findVideoUrls(doc, setOf("playbackUrl", "playback_url")).firstOrNull()
        val images = metaImages(doc)
        val title = metaContent(doc, "og:title")
        val text = metaContent(doc, "og:description")

        if (!video.isNullOrBlank()) {
            return LinkResolution.Video(
                sourceUrl = postUrl,
                mediaUrl = normalizeMediaUrl(video),
                network = SocialNetwork.X,
                title = title,
                author = null,
                thumbnail = images.firstOrNull(),
                headers = mediaHeaders(SocialNetwork.X, normalizeMediaUrl(video)),
                embedUrl = embed,
            )
        }
        if (images.isNotEmpty() && !looksLikeLoginWall(doc, page.finalUrl)) {
            return LinkResolution.Post(
                sourceUrl = postUrl,
                network = SocialNetwork.X,
                title = title,
                text = text,
                author = null,
                images = images,
                embedUrl = embed,
            )
        }
        return LinkResolution.Web(postUrl, embed, SocialNetwork.X, title, embed = true)
    }

    private fun parseFxTweet(json: JSONObject, postUrl: String, embed: String): LinkResolution? {
        if (json.optInt("code", 200) != 200) return null
        val tweet = json.optJSONObject("tweet") ?: return null
        val text = tweet.optString("text").takeIf { it.isNotBlank() }
        val authorObj = tweet.optJSONObject("author")
        val authorName = authorObj?.optString("name")?.takeIf { it.isNotBlank() }
        val authorHandle = authorObj?.optString("screen_name")?.takeIf { it.isNotBlank() }
        val author = when {
            authorName != null && authorHandle != null -> "$authorName (@$authorHandle)"
            authorName != null -> authorName
            else -> authorHandle
        }
        val media = tweet.optJSONObject("media")
        val videos = mutableListOf<String>()
        val photos = mutableListOf<String>()
        var thumbnail: String? = null

        fun readMediaArray(array: JSONArray?) {
            if (array == null) return
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val type = item.optString("type").lowercase()
                val mediaUrl = item.optString("url").takeIf { it.isNotBlank() }
                if (mediaUrl == null) continue
                if (type == "video" || type == "gif" || looksLikeVideo(mediaUrl)) {
                    videos += normalizeMediaUrl(mediaUrl)
                    if (thumbnail == null) {
                        thumbnail = item.optString("thumbnail_url").takeIf { it.isNotBlank() }
                    }
                } else if (type == "photo" || type == "image") {
                    photos += normalizeMediaUrl(mediaUrl)
                }
            }
        }

        readMediaArray(media?.optJSONArray("videos"))
        readMediaArray(media?.optJSONArray("all"))
        readMediaArray(media?.optJSONArray("photos"))

        if (videos.isNotEmpty()) {
            return LinkResolution.Video(
                sourceUrl = postUrl,
                mediaUrl = videos.first(),
                network = SocialNetwork.X,
                title = author ?: "X post",
                author = author,
                thumbnail = thumbnail ?: photos.firstOrNull(),
                headers = mediaHeaders(SocialNetwork.X, videos.first()),
                embedUrl = embed,
            )
        }
        if (photos.isNotEmpty()) {
            return LinkResolution.Post(
                sourceUrl = postUrl,
                network = SocialNetwork.X,
                title = author ?: "X post",
                text = text,
                author = author,
                images = photos.distinct().take(10),
                embedUrl = embed,
            )
        }
        if (text != null) {
            return LinkResolution.Post(
                sourceUrl = postUrl,
                network = SocialNetwork.X,
                title = author ?: "X post",
                text = text,
                author = author,
                images = emptyList(),
                embedUrl = embed,
            )
        }
        return null
    }

    private fun parseVxTweet(json: JSONObject, postUrl: String, embed: String): LinkResolution? {
        val text = json.optString("tweetText").takeIf { it.isNotBlank() }
        val authorName = json.optString("user_name").takeIf { it.isNotBlank() }
        val handle = json.optString("user_screen_name").takeIf { it.isNotBlank() }
        val author = when {
            authorName != null && handle != null -> "$authorName (@$handle)"
            authorName != null -> authorName
            else -> handle
        }
        val videos = mutableListOf<String>()
        val photos = mutableListOf<String>()
        var thumbnail: String? = null
        val extended = json.optJSONArray("media_extended")
        if (extended != null) {
            for (i in 0 until extended.length()) {
                val item = extended.optJSONObject(i) ?: continue
                val type = item.optString("type").lowercase()
                val mediaUrl = item.optString("url").takeIf { it.isNotBlank() } ?: continue
                if (type == "video" || type == "gif") {
                    videos += normalizeMediaUrl(mediaUrl)
                    if (thumbnail == null) {
                        thumbnail = item.optString("thumbnail_url").takeIf { it.isNotBlank() }
                    }
                } else {
                    photos += normalizeMediaUrl(mediaUrl)
                }
            }
        }
        val mediaUrls = json.optJSONArray("mediaURLs")
        if (mediaUrls != null) {
            for (i in 0 until mediaUrls.length()) {
                val mediaUrl = mediaUrls.optString(i).takeIf { it.isNotBlank() } ?: continue
                if (looksLikeVideo(mediaUrl)) videos += normalizeMediaUrl(mediaUrl)
                else photos += normalizeMediaUrl(mediaUrl)
            }
        }
        if (videos.isNotEmpty()) {
            return LinkResolution.Video(
                sourceUrl = postUrl,
                mediaUrl = videos.first(),
                network = SocialNetwork.X,
                title = author ?: "X post",
                author = author,
                thumbnail = thumbnail ?: photos.firstOrNull(),
                headers = mediaHeaders(SocialNetwork.X, videos.first()),
                embedUrl = embed,
            )
        }
        if (photos.isNotEmpty()) {
            return LinkResolution.Post(
                sourceUrl = postUrl,
                network = SocialNetwork.X,
                title = author ?: "X post",
                text = text,
                author = author,
                images = photos.distinct().take(10),
                embedUrl = embed,
            )
        }
        if (text != null) {
            return LinkResolution.Post(
                sourceUrl = postUrl,
                network = SocialNetwork.X,
                title = author ?: "X post",
                text = text,
                author = author,
                images = emptyList(),
                embedUrl = embed,
            )
        }
        return null
    }

    private suspend fun resolveTikTok(url: String): LinkResolution {
        val videoId = Regex("/video/(\\d+)").find(url)?.groupValues?.getOrNull(1)
            ?: Regex("(\\d{15,25})").find(url)?.groupValues?.getOrNull(1)
        val postUrl = when {
            videoId == null -> url
            url.contains("/video/") || url.contains("/photo/") -> url
            else -> "https://www.tiktok.com/video/$videoId"
        }
        val embed = videoId?.let { "https://www.tiktok.com/embed/v2/$it?lang=en" }
        val page = fetchPage(postUrl, SocialNetwork.TIKTOK, sendCookies = true)
            ?: return videoFallback(postUrl, embed, SocialNetwork.TIKTOK, "TikTok video")

        val parsed = parseTikTok(page.html, page.finalUrl)
        if (parsed.videoUrl != null) {
            return LinkResolution.Video(
                sourceUrl = postUrl,
                mediaUrl = parsed.videoUrl,
                network = SocialNetwork.TIKTOK,
                title = parsed.title ?: "TikTok video",
                author = parsed.author,
                thumbnail = parsed.thumbnail,
                headers = mediaHeaders(SocialNetwork.TIKTOK, parsed.videoUrl),
                embedUrl = embed,
            )
        }
        return videoFallback(postUrl, embed, SocialNetwork.TIKTOK, parsed.title)
    }

    private data class TikTokData(
        val videoUrl: String?,
        val title: String?,
        val author: String?,
        val thumbnail: String?,
    )

    private fun parseTikTok(html: String, baseUrl: String): TikTokData {
        val doc = Jsoup.parse(html, baseUrl)
        val title = metaContent(doc, "og:title")
        val thumbnail = metaContent(doc, "og:image")
        var author: String? = null
        var description: String? = null
        val candidates = linkedSetOf<String>()

        val scriptSelectors = listOf(
            "script#__UNIVERSAL_DATA_FOR_REHYDRATION__",
            "script#SIGI_STATE",
            "script#__NEXT_DATA__",
        )
        scriptSelectors.forEach { selector ->
            val raw = doc.selectFirst(selector)?.data() ?: return@forEach
            val json = runCatching { JSONObject(raw) }.getOrNull() ?: return@forEach
            val videoKeys = setOf(
                "playAddr", "downloadAddr", "playApi", "playAddrH264", "playAddrBytevc1",
                "play_addr", "download_addr",
            )
            collectJsonCandidates(json, videoKeys, candidates)
            walkJson(json) { key, value ->
                if (key == "desc" && value is String && description == null) description = value
                if (key == "uniqueId" && value is String && author == null) author = value
                if (key == "nickname" && value is String && author == null) author = value
            }
        }

        val metaVideo = metaContent(doc, "og:video") ?: metaContent(doc, "og:video:secure_url")
        if (metaVideo != null) candidates += metaVideo

        val regex = Regex(
            "\"(?:playAddr|downloadAddr|playAddrH264|playAddrBytevc1|play_api)\"\\s*:\\s*\"([^\"]+)\"",
        )
        regex.findAll(html).forEach { match ->
            candidates += unescape(match.groupValues[1])
        }

        val videoUrl = candidates
            .map(::normalizeMediaUrl)
            .firstOrNull { it.startsWith("https://") && !looksLikeImage(it) }

        return TikTokData(
            videoUrl = videoUrl,
            title = description ?: title,
            author = author,
            thumbnail = thumbnail,
        )
    }

    private suspend fun resolveInstagram(url: String): LinkResolution {
        val match = Regex("/(p|reel|tv)/([A-Za-z0-9_-]+)").find(url)
            ?: return LinkResolution.Unsupported(url, SocialNetwork.INSTAGRAM, "not_single_post")
        val type = match.groupValues[1]
        val code = match.groupValues[2]
        val postUrl = "https://www.instagram.com/$type/$code/"
        val embed = "https://www.instagram.com/$type/$code/embed/captioned/"
        val page = fetchPage(postUrl, SocialNetwork.INSTAGRAM, sendCookies = true)
            ?: return LinkResolution.Web(postUrl, embed, SocialNetwork.INSTAGRAM, "Instagram post")

        val doc = Jsoup.parse(page.html, page.finalUrl)
        val metaVideo = metaContent(doc, "og:video")
            ?: metaContent(doc, "og:video:secure_url")
        val metaImage = metaContent(doc, "og:image")
        val title = metaContent(doc, "og:title")
        val description = metaContent(doc, "og:description")
        val videoCandidates = linkedSetOf<String>()
        val imageCandidates = linkedSetOf<String>()
        if (metaVideo != null) videoCandidates += metaVideo
        if (metaImage != null) imageCandidates += metaImage

        val videoKeys = setOf("video_url", "video_versions", "video_urls")
        val imageKeys = setOf("display_url", "image_versions2", "image_url")
        doc.select("script").forEach { script ->
            val raw = script.data()
            if (raw.length < 20) return@forEach
            if (!raw.contains("video_url") && !raw.contains("display_url") &&
                !raw.contains("image_versions2") && !raw.contains("video_versions")
            ) {
                return@forEach
            }
            val json = runCatching { JSONObject(raw) }.getOrNull()
            if (json != null) {
                collectJsonCandidates(json, videoKeys, videoCandidates)
                collectJsonCandidates(json, imageKeys, imageCandidates)
            }
        }

        val videoRegex = Regex("\"(?:video_url|playable_url)\"\\s*:\\s*\"([^\"]+)\"")
        videoRegex.findAll(page.html).forEach { videoCandidates += unescape(it.groupValues[1]) }
        val imageRegex = Regex("\"(?:display_url|thumbnail_src|src)\"\\s*:\\s*\"([^\"]+)\"")
        imageRegex.findAll(page.html).forEach { imageCandidates += unescape(it.groupValues[1]) }

        val videoUrl = videoCandidates
            .map(::normalizeMediaUrl)
            .firstOrNull { it.startsWith("https://") && !looksLikeImage(it) }
            ?: videoCandidates.map(::normalizeMediaUrl).firstOrNull(::looksLikeVideo)
        val images = imageCandidates
            .map(::normalizeMediaUrl)
            .filter { looksLikeImage(it) && !it.contains("profile_pic") && !it.contains("/rsrc.php/") }
            .distinct()
            .take(10)

        if (videoUrl != null) {
            return LinkResolution.Video(
                sourceUrl = postUrl,
                mediaUrl = videoUrl,
                network = SocialNetwork.INSTAGRAM,
                title = title,
                author = title?.substringBefore(" on Instagram")?.takeIf { it.isNotBlank() },
                thumbnail = images.firstOrNull(),
                headers = mediaHeaders(SocialNetwork.INSTAGRAM, videoUrl),
                embedUrl = embed,
            )
        }
        if (images.isNotEmpty()) {
            return LinkResolution.Post(
                sourceUrl = postUrl,
                network = SocialNetwork.INSTAGRAM,
                title = title,
                text = description,
                author = null,
                images = images,
                embedUrl = embed,
            )
        }
        return LinkResolution.Web(postUrl, embed, SocialNetwork.INSTAGRAM, title)
    }

    private suspend fun resolveFacebook(url: String): LinkResolution {
        val page = fetchPage(url, SocialNetwork.FACEBOOK, sendCookies = true)
            ?: return facebookWebFallback(url, null)
        // Share links (facebook.com/share/v/…) redirect to the canonical post.
        // Keep the canonical URL so the single-post policy can recognise it.
        val postUrl = canonicalFacebookUrl(url, page.finalUrl)
        val doc = Jsoup.parse(page.html, page.finalUrl)
        val title = metaContent(doc, "og:title")
        val description = metaContent(doc, "og:description")
        val metaVideo = metaContent(doc, "og:video")
            ?: metaContent(doc, "og:video:secure_url")
        val metaImage = metaContent(doc, "og:image")
        val candidates = linkedSetOf<String>()
        if (metaVideo != null) candidates += metaVideo

        val videoKeys = setOf(
            "playable_url", "playable_url_quality_hd", "browser_native_hd_url",
            "browser_native_sd_url", "hd_src", "sd_src", "video_url",
        )
        doc.select("script").forEach { script ->
            val raw = script.data()
            if (raw.length < 20) return@forEach
            if (!raw.contains("playable_url") && !raw.contains("browser_native") &&
                !raw.contains("hd_src") && !raw.contains("video_url")
            ) {
                return@forEach
            }
            runCatching { JSONObject(raw) }.getOrNull()?.let { json ->
                collectJsonCandidates(json, videoKeys, candidates)
            }
        }

        val regex = Regex(
            "\"(?:playable_url_quality_hd|playable_url|browser_native_hd_url|browser_native_sd_url|hd_src|sd_src|video_url)\"\\s*:\\s*\"([^\"]+)\"",
        )
        regex.findAll(page.html).forEach { candidates += unescape(it.groupValues[1]) }

        val videoUrl = candidates
            .map(::normalizeMediaUrl)
            .firstOrNull { it.startsWith("https://") && !looksLikeImage(it) }

        if (videoUrl != null) {
            return LinkResolution.Video(
                sourceUrl = postUrl,
                mediaUrl = videoUrl,
                network = SocialNetwork.FACEBOOK,
                title = title,
                author = title?.substringBefore(" | "),
                thumbnail = metaImage?.let(::normalizeMediaUrl),
                headers = mediaHeaders(SocialNetwork.FACEBOOK, videoUrl),
                embedUrl = facebookPluginUrl(postUrl),
            )
        }
        if (metaImage != null && looksLikeImage(metaImage)) {
            return LinkResolution.Post(
                sourceUrl = postUrl,
                network = SocialNetwork.FACEBOOK,
                title = title,
                text = description,
                author = null,
                images = listOf(normalizeMediaUrl(metaImage)),
                embedUrl = facebookPluginUrl(postUrl),
            )
        }
        return facebookWebFallback(postUrl, title)
    }

    private fun canonicalFacebookUrl(original: String, finalUrl: String): String {
        val clean = finalUrl.substringBefore('#')
        val looksLikePost = clean.contains("/reel/") ||
            clean.contains("/videos/") ||
            clean.contains("/watch") ||
            clean.contains("/share/") ||
            clean.contains("/photo") ||
            clean.contains("/photos/") ||
            clean.contains("/permalink.php") ||
            clean.contains("fb.watch")
        return if (looksLikePost) clean else original
    }

    private fun facebookWebFallback(url: String, title: String?): LinkResolution {
        val plugin = facebookPluginUrl(url)
        return LinkResolution.Web(url, plugin, SocialNetwork.FACEBOOK, title)
    }

    private fun facebookPluginUrl(url: String): String {
        val encoded = URLEncoder.encode(url, "UTF-8")
        return "https://www.facebook.com/plugins/video.php?href=$encoded&show_text=false&width=640&autoplay=true"
    }

    private fun videoFallback(
        sourceUrl: String,
        embedUrl: String?,
        network: SocialNetwork,
        title: String?,
    ): LinkResolution {
        return if (embedUrl != null) {
            LinkResolution.Web(sourceUrl, embedUrl, network, title)
        } else {
            LinkResolution.Web(sourceUrl, sourceUrl, network, title, embed = false)
        }
    }

    private suspend fun resolveRedirect(url: String, network: SocialNetwork): String? {
        val page = fetchPage(url, network, sendCookies = true, readBody = true) ?: return null
        if (page.finalUrl != url) return page.finalUrl
        val doc = runCatching { Jsoup.parse(page.html, page.finalUrl) }.getOrNull() ?: return null
        // Only trust an explicit canonical/og:url. A bare regex over the HTML
        // picks the first asset (favicon, icon, CDN image) on profile pages
        // and would send the timed browser to a random .webp instead.
        return doc.selectFirst("meta[property=og:url]")?.attr("content")
            ?.takeIf { it.startsWith("http") }
            ?: doc.selectFirst("link[rel=canonical]")?.attr("href")
                ?.takeIf { it.startsWith("http") }
    }

    private fun isShortLink(url: String): Boolean {
        val host = runCatching { url.toHttpUrlOrNull()?.host }.getOrNull()?.lowercase()
            ?: return false
        return host == "t.co" || host == "vm.tiktok.com" || host == "vt.tiktok.com" ||
            host == "fb.watch" || host == "fb.me" || host == "ig.me"
    }

    private suspend fun fetchPage(
        url: String,
        network: SocialNetwork?,
        sendCookies: Boolean,
        readBody: Boolean = true,
    ): Page? {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", if (network == SocialNetwork.INSTAGRAM) DESKTOP_UA else MOBILE_UA)
            .header(
                "Accept",
                "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8",
            )
            .header("Accept-Language", "en-US,en;q=0.9,es;q=0.8")
            .header("Cache-Control", "no-cache")
        val jarCookies = url.toHttpUrlOrNull()?.let(::cookieHeaderFor).orEmpty()
        val accountCookies = if (sendCookies && network != null) {
            runCatching { cookieProvider(network, url) }.getOrNull().orEmpty()
        } else {
            ""
        }
        val cookieHeader = listOf(accountCookies, jarCookies)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString("; ")
        if (cookieHeader.isNotBlank()) {
            builder.header("Cookie", cookieHeader)
        }
        client.newCall(builder.build()).execute().use { response ->
            saveCookies(response.request.url, response.headers)
            val body = if (readBody) response.body?.string() else null
            val finalUrl = response.request.url.toString()
            if (!readBody) return Page(finalUrl, "")
            if (body.isNullOrBlank()) return null
            return Page(finalUrl, body)
        }
    }

    private fun saveCookies(url: okhttp3.HttpUrl, headers: okhttp3.Headers) {
        headers.values("Set-Cookie").forEach { raw ->
            val parts = raw.split(';')
            val pair = parts.firstOrNull()?.trim().orEmpty()
            val equals = pair.indexOf('=')
            if (equals <= 0) return@forEach
            val name = pair.substring(0, equals).trim()
            val value = pair.substring(equals + 1).trim()
            if (name.isBlank() || value.isBlank()) return@forEach
            val domainAttribute = parts.drop(1)
                .firstOrNull { it.trim().startsWith("Domain=", ignoreCase = true) }
                ?.substringAfter('=')
                ?.trim()
            val domain = (domainAttribute?.takeIf { it.isNotBlank() } ?: url.host)
                .lowercase()
                .removePrefix(".")
            responseCookies.getOrPut(domain) { mutableMapOf() }[name] = value
        }
    }

    private fun cookieHeaderFor(url: okhttp3.HttpUrl): String {
        val host = url.host.lowercase()
        val pairs = linkedSetOf<String>()
        responseCookies.forEach { (domain, cookies) ->
            if (host == domain || host.endsWith(".$domain")) {
                cookies.forEach { (name, value) -> pairs += "$name=$value" }
            }
        }
        return pairs.joinToString("; ")
    }

    private fun mediaHeaders(network: SocialNetwork, mediaUrl: String): Map<String, String> {
        val headers = headersFor(network).toMutableMap()
        val cookies = mediaUrl.toHttpUrlOrNull()?.let(::cookieHeaderFor).orEmpty()
        if (cookies.isNotBlank()) headers["Cookie"] = cookies
        return headers
    }

    private fun metaContent(doc: Document, property: String): String? {
        return doc.selectFirst("meta[property=\"$property\"]")?.attr("content")?.takeIf { it.isNotBlank() }
            ?: doc.selectFirst("meta[name=\"$property\"]")?.attr("content")?.takeIf { it.isNotBlank() }
    }

    private fun metaImages(doc: Document): List<String> {
        val urls = mutableListOf<String>()
        metaContent(doc, "og:image")?.let { urls += it }
        metaContent(doc, "twitter:image")?.let { urls += it }
        return urls.map(::normalizeMediaUrl)
            .filter { looksLikeImage(it) }
            .distinct()
    }

    private fun findVideoUrls(doc: Document, keys: Set<String>): List<String> {
        val out = linkedSetOf<String>()
        doc.select("script").forEach { script ->
            val raw = script.data()
            if (raw.length < 20) return@forEach
            runCatching { JSONObject(raw) }.getOrNull()?.let { json ->
                collectJsonCandidates(json, keys, out)
            }
        }
        return out.map(::normalizeMediaUrl).filter(::looksLikeVideo)
    }

    private fun collectJsonCandidates(node: Any?, keys: Set<String>, out: MutableSet<String>) {
        walkJson(node) { key, value ->
            if (keys.contains(key)) {
                extractCandidates(value, out)
            }
        }
    }

    private fun extractCandidates(value: Any?, out: MutableSet<String>) {
        when (value) {
            is String -> {
                val clean = unescape(value)
                if (clean.startsWith("http") || clean.startsWith("//")) out += clean
            }
            is JSONObject -> {
                val direct = value.optString("url").takeIf { it.isNotBlank() }
                    ?: value.optString("src").takeIf { it.isNotBlank() }
                if (direct != null) out += unescape(direct)
                listOf("urlList", "UrlList", "url_list", "urls", "candidates").forEach { key ->
                    value.optJSONArray(key)?.let { extractCandidates(it, out) }
                    value.optJSONObject(key)?.let { extractCandidates(it, out) }
                }
            }
            is JSONArray -> {
                for (i in 0 until value.length()) {
                    extractCandidates(value.opt(i), out)
                }
            }
        }
    }

    private fun walkJson(node: Any?, action: (String, Any?) -> Unit) {
        when (node) {
            is JSONObject -> {
                val iterator = node.keys()
                while (iterator.hasNext()) {
                    val key = iterator.next()
                    val value = node.opt(key)
                    action(key, value)
                    walkJson(value, action)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    walkJson(node.opt(i), action)
                }
            }
        }
    }

    private fun normalizeMediaUrl(raw: String): String {
        var value = unescape(raw).trim()
        if (value.startsWith("//")) value = "https:$value"
        if (value.startsWith("http://")) value = "https://" + value.removePrefix("http://")
        return value
    }

    private fun unescape(value: String): String {
        var output = value
            .replace("\\/", "/")
            .replace("\\u0026", "&")
            .replace("\\u003D", "=")
            .replace("\\u003d", "=")
            .replace("\\u002F", "/")
            .replace("\\u003f", "?")
            .replace("&amp;", "&")
        val unicode = Regex("\\\\u([0-9a-fA-F]{4})")
        output = unicode.replace(output) { match ->
            match.groupValues[1].toIntOrNull(16)?.let { String(Character.toChars(it)) } ?: match.value
        }
        return output
    }

    private fun looksLikeVideo(url: String): Boolean {
        val clean = url.lowercase()
        if (clean.contains("profile_pic") || clean.contains("avatar")) return false
        return clean.contains(".mp4") ||
            clean.contains(".m3u8") ||
            clean.contains(".webm") ||
            clean.contains("/video/tos/") ||
            clean.contains("video.twimg.com") ||
            (clean.contains("fbcdn.net") && clean.contains("video")) ||
            (clean.contains("cdninstagram.com") && clean.contains("video"))
    }

    private fun looksLikeImage(url: String): Boolean {
        val clean = url.lowercase()
        if (clean.contains("profile_pic") || clean.contains("avatar") || clean.contains("/rsrc.php/")) {
            return false
        }
        return clean.contains(".jpg") || clean.contains(".jpeg") || clean.contains(".webp") ||
            clean.contains(".png") || clean.contains("scontent") || clean.contains("cdninstagram.com")
    }

    private fun looksLikeLoginWall(doc: Document, finalUrl: String): Boolean {
        val title = doc.title().lowercase()
        val description = metaContent(doc, "og:description")?.lowercase().orEmpty()
        return finalUrl.contains("/login") || title.contains("log in") ||
            title.contains("inicia sesión") || description.contains("log in to x")
    }

    private fun headersFor(network: SocialNetwork): Map<String, String> {
        val referer = when (network) {
            SocialNetwork.X -> "https://x.com/"
            SocialNetwork.TIKTOK -> "https://www.tiktok.com/"
            SocialNetwork.INSTAGRAM -> "https://www.instagram.com/"
            SocialNetwork.FACEBOOK -> "https://www.facebook.com/"
        }
        return mapOf(
            "Referer" to referer,
            "User-Agent" to MOBILE_UA,
            "Accept" to "*/*",
        )
    }

    companion object {
        private const val MOBILE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 6) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
        private const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
