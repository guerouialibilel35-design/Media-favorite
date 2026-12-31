package com.example.data

import android.net.Uri
import android.os.Build
import android.text.Html
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class DetectedVideoMetadata(
    val title: String,
    val creator: String = "",
    val description: String = "",
    val durationLabel: String = "",
    val resolvedUrl: String = "",
    val source: String = "",
)

data class VideoMetadataContext(
    val resolvedUrl: String,
    val title: String = "",
    val creator: String = "",
    val description: String = "",
    val durationLabel: String = "",
    val source: String = "",
) {
    val hasCleanTitle: Boolean
        get() = title.isNotBlank() && !VideoMetadataFetcher.isTitleWeakOrGeneric(title)
}

object VideoMetadataFetcher {
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 6_000
    private const val MAX_HTML_BYTES = 524_288 // 512 KB covers <head>, JSON-LD, and YouTube/TikTok duration payloads
    private const val MAX_REDIRECTS = 6
    private const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"
    private const val SOCIAL_PREVIEW_USER_AGENT =
        "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"

    private val OG_TITLE_REGEX_1 = Regex(
        """<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val OG_TITLE_REGEX_2 = Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:title["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val TWITTER_TITLE_REGEX_1 = Regex(
        """<meta[^>]+name=["']twitter:title["'][^>]+content=["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val TWITTER_TITLE_REGEX_2 = Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+name=["']twitter:title["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val HTML_TITLE_REGEX = Regex(
        """<title[^>]*>(.*?)</title>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val OG_DESC_REGEX_1 = Regex(
        """<meta[^>]+property=["']og:description["'][^>]+content=["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val OG_DESC_REGEX_2 = Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:description["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val META_DESC_REGEX_1 = Regex(
        """<meta[^>]+name=["']description["'][^>]+content=["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val META_DESC_REGEX_2 = Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+name=["']description["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val TWITTER_DESC_REGEX_1 = Regex(
        """<meta[^>]+name=["']twitter:description["'][^>]+content=["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val TWITTER_DESC_REGEX_2 = Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+name=["']twitter:description["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val OG_URL_REGEX_1 = Regex(
        """<meta[^>]+property=["']og:url["'][^>]+content=["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val CANONICAL_REGEX = Regex(
        """<link[^>]+rel=["']canonical["'][^>]+href=["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val AUTHOR_META_REGEX_1 = Regex(
        """<meta[^>]+name=["']author["'][^>]+content=["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val AUTHOR_META_REGEX_2 = Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+name=["']author["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val JSON_LD_REGEX = Regex(
        """<script[^>]+type=["']application/ld\+json["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val META_DURATION_REGEX_1 = Regex(
        """<meta[^>]+(?:property|name|itemprop)=["'](?:video:duration|og:video:duration|duration)["'][^>]+content=["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val META_DURATION_REGEX_2 = Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name|itemprop)=["'](?:video:duration|og:video:duration|duration)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val YT_LENGTH_SECONDS_REGEX = Regex(
        """"lengthSeconds"\s*:\s*"?(\d{1,7})"?""",
        RegexOption.IGNORE_CASE,
    )
    private val YT_APPROX_DURATION_MS_REGEX = Regex(
        """"approxDurationMs"\s*:\s*"?(\d{3,10})"?""",
        RegexOption.IGNORE_CASE,
    )
    private val JSON_DURATION_SECONDS_REGEX = Regex(
        """"video"\s*:\s*\{[^{}]{0,400}"duration"\s*:\s*(\d{1,6})\b""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val GENERIC_DURATION_ISO_REGEX = Regex(
        """"duration"\s*:\s*"(P(?:\d+D)?T(?:\d+H)?(?:\d+M)?(?:\d+(?:\.\d+)?S)?)" """,
        setOf(RegexOption.IGNORE_CASE, RegexOption.COMMENTS),
    )
    private val ISO_8601_DURATION_REGEX = Regex(
        """^P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?$""",
        RegexOption.IGNORE_CASE,
    )
    private val IG_CAPTION_REGEX = Regex(
        """(?:on Instagram|sur Instagram)\s*:\s*["«“](.+?)["»”]\s*$""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val IG_AUTHOR_REGEX = Regex(
        """-\s*([^-\n]+?)\s+(?:on Instagram|sur Instagram)\s*:""",
        RegexOption.IGNORE_CASE,
    )
    private val STRIP_SUFFIX_REGEX = Regex(
        """\s*([-|•/]|—|–)\s*(YouTube|TikTok|Instagram|X|Twitter|Twitch|Facebook|LinkedIn|Vimeo|Dailymotion|Reddit)\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val FB_STATS_PREFIX_REGEX = Regex(
        """^[\d.,\s]+[KMBkmb]?\s*(?:vues?|views?|réactions?|reactions?|j'aime|j’aime|likes?|commentaires?|comments?|partages?|shares?)(?:\s*[·•|,]\s*[\d.,\s]+[KMBkmb]?\s*(?:vues?|views?|réactions?|reactions?|j'aime|j’aime|likes?|commentaires?|comments?|partages?|shares?))*\s*[|•·—–-]\s*""",
        RegexOption.IGNORE_CASE,
    )
    private val TRAILING_HASHTAGS_REGEX = Regex("""(?:\s+#\S+){2,}\s*$""")
    private val GENERIC_TITLES = setOf(
        "youtube", "tiktok", "instagram", "twitter", "x", "facebook", "linkedin",
        "twitch", "vimeo", "dailymotion", "reddit", "just a moment...",
        "tiktok - make your day", "log in to facebook", "login • instagram",
        "watch this reel", "video", "vidéo", "home / x", "sign in", "connexion",
        "instagram photo", "instagram video",
    )

    fun isTitleWeakOrGeneric(title: String): Boolean {
        val trimmed = title.trim()
        if (trimmed.length < 4) return true
        val lower = trimmed.lowercase(Locale.ROOT)
        if (lower in GENERIC_TITLES) return true
        if (lower.startsWith("http://") || lower.startsWith("https://")) return true
        if (lower.startsWith("tiktok -") || lower.startsWith("instagram:")) return true
        if (lower.startsWith("log in") || lower.startsWith("sign in") || lower.startsWith("before you continue")) {
            return true
        }
        val hashtagCount = trimmed.count { it == '#' }
        if (hashtagCount >= 3 || trimmed.length > 110) return true
        return false
    }

    suspend fun fetchMetadata(rawUrl: String): DetectedVideoMetadata? {
        val context = fetchMetadataContext(rawUrl) ?: return null
        if (context.title.isBlank()) return null
        return DetectedVideoMetadata(
            title = context.title,
            creator = context.creator,
            description = context.description,
            durationLabel = context.durationLabel,
            resolvedUrl = context.resolvedUrl,
            source = context.source,
        )
    }

    suspend fun fetchMetadataContext(rawUrl: String): VideoMetadataContext? = withContext(Dispatchers.IO) {
        val normalized = VideoUrlUtils.normalizeUrl(VideoUrlUtils.extractFirstUrl(rawUrl) ?: rawUrl)
        if (!VideoUrlUtils.isValidHttpUrl(normalized)) return@withContext null

        val host = runCatching { Uri.parse(normalized).host.orEmpty().lowercase(Locale.ROOT) }
            .getOrDefault("")
        val preferSocialUa = host.contains("instagram.com") ||
            host.contains("facebook.com") ||
            host.contains("fb.watch") ||
            host.contains("threads.net") ||
            host.contains("tiktok.com")

        // 1. Try fast official oEmbed endpoints for supported platforms
        val oEmbedUrl = buildOEmbedUrl(host, normalized)
        if (oEmbedUrl != null) {
            fetchOEmbed(oEmbedUrl, sourceLabel = "oEmbed")?.let { oembed ->
                var resolved = normalized
                var duration = oembed.durationLabel
                // YouTube / TikTok oEmbed omit video duration — peek HTML quickly to grab it
                if (duration.isBlank()) {
                    val htmlUa = if (host.contains("tiktok.com")) SOCIAL_PREVIEW_USER_AGENT else MOBILE_USER_AGENT
                    val (htmlResolved, html) = fetchHtmlWithRedirects(normalized, htmlUa)
                    if (!html.isNullOrBlank()) {
                        resolved = htmlResolved
                        duration = extractDurationLabel(html, parseJsonLd(html))
                    }
                }
                return@withContext VideoMetadataContext(
                    resolvedUrl = resolved,
                    title = oembed.title,
                    creator = oembed.creator,
                    description = oembed.description,
                    durationLabel = duration,
                    source = oembed.source,
                )
            }
        }

        // 2. Social crawler UA works far better for Instagram/Facebook/Threads/TikTok share links
        val firstUa = if (preferSocialUa) SOCIAL_PREVIEW_USER_AGENT else MOBILE_USER_AGENT
        val secondUa = if (preferSocialUa) MOBILE_USER_AGENT else SOCIAL_PREVIEW_USER_AGENT

        val (resolvedUrl, firstHtml) = fetchHtmlWithRedirects(normalized, firstUa)
        val firstContext = if (!firstHtml.isNullOrBlank()) parseHtmlContext(resolvedUrl, firstHtml) else null
        if (firstContext != null && firstContext.hasCleanTitle) {
            return@withContext firstContext
        }

        // 3. Try oEmbed against resolved URL (e.g. vm.tiktok.com, youtu.be, dai.ly)
        val targetUrl = firstContext?.resolvedUrl?.takeIf { VideoUrlUtils.isValidHttpUrl(it) } ?: resolvedUrl
        val resolvedHost = runCatching { Uri.parse(targetUrl).host.orEmpty().lowercase(Locale.ROOT) }
            .getOrDefault(host)
        if (targetUrl != normalized) {
            val resolvedOEmbed = buildOEmbedUrl(resolvedHost, targetUrl)
            if (resolvedOEmbed != null && resolvedOEmbed != oEmbedUrl) {
                fetchOEmbed(resolvedOEmbed, sourceLabel = "oEmbed")?.let {
                    return@withContext VideoMetadataContext(
                        resolvedUrl = targetUrl,
                        title = it.title,
                        creator = it.creator.ifBlank { firstContext?.creator.orEmpty() },
                        description = it.description.ifBlank { firstContext?.description.orEmpty() },
                        durationLabel = it.durationLabel.ifBlank { firstContext?.durationLabel.orEmpty() },
                        source = it.source,
                    )
                }
            }
        }

        // 4. Retry once with alternate User-Agent if first pass gave empty/generic metadata
        val (secondResolved, secondHtml) = fetchHtmlWithRedirects(targetUrl, secondUa)
        val secondContext = if (!secondHtml.isNullOrBlank()) parseHtmlContext(secondResolved, secondHtml) else null
        if (secondContext != null && secondContext.hasCleanTitle) {
            return@withContext secondContext.copy(
                durationLabel = secondContext.durationLabel.ifBlank { firstContext?.durationLabel.orEmpty() },
            )
        }

        val bestHtmlContext = when {
            firstContext != null && firstContext.title.isNotBlank() -> firstContext
            secondContext != null && secondContext.title.isNotBlank() -> secondContext
            secondContext != null && secondContext.description.isNotBlank() -> secondContext
            else -> firstContext
        }?.let { ctx ->
            ctx.copy(
                durationLabel = ctx.durationLabel
                    .ifBlank { firstContext?.durationLabel.orEmpty() }
                    .ifBlank { secondContext?.durationLabel.orEmpty() },
            )
        }
        val finalUrl = bestHtmlContext?.resolvedUrl?.takeIf { VideoUrlUtils.isValidHttpUrl(it) } ?: targetUrl

        // 5. Fallback to noembed aggregator
        val encoded = encodeUrl(finalUrl)
        val noembed = fetchOEmbed("https://noembed.com/embed?url=$encoded", sourceLabel = "noembed")
        if (noembed != null) {
            return@withContext VideoMetadataContext(
                resolvedUrl = finalUrl,
                title = noembed.title,
                creator = noembed.creator.ifBlank { bestHtmlContext?.creator.orEmpty() },
                description = noembed.description.ifBlank { bestHtmlContext?.description.orEmpty() },
                durationLabel = noembed.durationLabel.ifBlank { bestHtmlContext?.durationLabel.orEmpty() },
                source = noembed.source,
            )
        }

        bestHtmlContext ?: VideoMetadataContext(resolvedUrl = finalUrl)
    }

    private fun buildOEmbedUrl(host: String, url: String): String? {
        val encoded = encodeUrl(url)
        return when {
            host.contains("youtube.com") || host.contains("youtu.be") ->
                "https://www.youtube.com/oembed?url=$encoded&format=json"
            host.contains("tiktok.com") ->
                "https://www.tiktok.com/oembed?url=$encoded"
            host.contains("vimeo.com") ->
                "https://vimeo.com/api/oembed.json?url=$encoded"
            host.contains("dailymotion.com") || host.contains("dai.ly") ->
                "https://www.dailymotion.com/services/oembed?url=$encoded&format=json"
            host.contains("reddit.com") ->
                "https://www.reddit.com/oembed?url=$encoded"
            host.contains("twitter.com") || host == "x.com" || host.endsWith(".x.com") ->
                "https://publish.twitter.com/oembed?url=$encoded"
            else -> null
        }
    }

    private fun fetchOEmbed(endpoint: String, sourceLabel: String): DetectedVideoMetadata? {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", MOBILE_USER_AGENT)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Accept-Language", "fr,en;q=0.8")
            }
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val htmlSnippet = json.optString("html").takeIf { it.isNotBlank() }?.let { extractTextFromHtmlSnippet(it) }.orEmpty()
            val rawTitle = json.optString("title").takeIf { it.isNotBlank() }
                ?: htmlSnippet.takeIf { it.isNotBlank() }
            val title = cleanTitle(rawTitle) ?: return null
            val author = json.optString("author_name").trim().let { cleanCreator(it) }
            val rawDurationSec = json.optInt("duration", -1)
            val durationLabel = if (rawDurationSec > 0) formatDurationSeconds(rawDurationSec) else ""
            DetectedVideoMetadata(
                title = title,
                creator = author,
                description = htmlSnippet.take(500),
                durationLabel = durationLabel,
                source = sourceLabel,
            )
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun fetchHtmlWithRedirects(startUrl: String, userAgent: String): Pair<String, String?> {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", userAgent)
                    setRequestProperty("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5")
                    setRequestProperty("Accept-Language", "fr-FR,fr;q=0.9,en;q=0.7")
                }
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location") ?: return currentUrl to null
                    val nextUrl = runCatching { URL(URL(currentUrl), location).toString() }
                        .getOrNull() ?: return currentUrl to null
                    if (!VideoUrlUtils.isValidHttpUrl(nextUrl)) return currentUrl to null
                    currentUrl = nextUrl
                    return@repeat
                }
                if (code !in 200..299) return currentUrl to null
                val contentType = connection.contentType.orEmpty().lowercase(Locale.ROOT)
                if (contentType.isNotEmpty() && !contentType.contains("html") && !contentType.contains("xml")) {
                    return currentUrl to null
                }
                val html = readLimitedUtf8(connection)
                return currentUrl to html
            } catch (_: Exception) {
                return currentUrl to null
            } finally {
                connection?.disconnect()
            }
        }
        return currentUrl to null
    }

    private fun readLimitedUtf8(connection: HttpURLConnection): String {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        connection.inputStream.use { input ->
            var total = 0
            var durationMarkerSeen = false
            while (total < MAX_HTML_BYTES) {
                val read = input.read(buffer, 0, minOf(buffer.size, MAX_HTML_BYTES - total))
                if (read <= 0) break
                output.write(buffer, 0, read)
                total += read
                if (durationMarkerSeen && output.size() > 32_768) {
                    break
                }
                if (total > 2048 && !durationMarkerSeen) {
                    val chunk = String(buffer, 0, read, Charsets.UTF_8)
                    if (chunk.contains("lengthSeconds", ignoreCase = true) ||
                        chunk.contains("approxDurationMs", ignoreCase = true) ||
                        chunk.contains("video:duration", ignoreCase = true)
                    ) {
                        durationMarkerSeen = true
                    }
                }
            }
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private fun parseHtmlContext(resolvedUrl: String, html: String): VideoMetadataContext {
        val jsonLd = parseJsonLd(html)
        val rawOgUrl = OG_URL_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: CANONICAL_REGEX.find(html)?.groupValues?.getOrNull(1)
        val canonicalUrl = rawOgUrl?.let { decodeHtmlEntities(it).trim() }
            ?.takeIf { VideoUrlUtils.isValidHttpUrl(it) }
            ?: resolvedUrl

        val rawTitle = OG_TITLE_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: OG_TITLE_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: TWITTER_TITLE_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: TWITTER_TITLE_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: jsonLd?.title
            ?: HTML_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)

        val rawDesc = OG_DESC_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: OG_DESC_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: TWITTER_DESC_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: TWITTER_DESC_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: META_DESC_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: META_DESC_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: jsonLd?.description

        val description = rawDesc
            ?.let { decodeHtmlEntities(it).replace(Regex("\\s+"), " ").trim().take(600) }
            .orEmpty()

        val rawAuthor = AUTHOR_META_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: AUTHOR_META_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: jsonLd?.creator
            ?: IG_AUTHOR_REGEX.find(description)?.groupValues?.getOrNull(1)

        var title = cleanTitle(rawTitle).orEmpty()
        // Instagram / Facebook often put the real caption inside og:description while og:title is generic
        if (title.isBlank() || isTitleWeakOrGeneric(title)) {
            val igCaption = IG_CAPTION_REGEX.find(description)?.groupValues?.getOrNull(1)
            val cleanedCaption = cleanTitle(igCaption)
            if (!cleanedCaption.isNullOrBlank()) {
                title = cleanedCaption
            }
        }
        val author = rawAuthor?.let { cleanCreator(decodeHtmlEntities(it)) }.orEmpty()
        val durationLabel = extractDurationLabel(html, jsonLd)

        return VideoMetadataContext(
            resolvedUrl = canonicalUrl,
            title = title,
            creator = author,
            description = description,
            durationLabel = durationLabel,
            source = "page",
        )
    }

    private fun extractDurationLabel(html: String, jsonLd: JsonLdInfo?): String {
        // 1. JSON-LD duration (ISO 8601 e.g. PT4M25S or numeric seconds)
        jsonLd?.duration?.let { raw ->
            parseAnyDurationToLabel(raw)?.let { return it }
        }
        // 2. Meta tags: video:duration, og:video:duration, itemprop="duration"
        val metaRaw = META_DURATION_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: META_DURATION_REGEX_2.find(html)?.groupValues?.getOrNull(1)
        metaRaw?.let { raw ->
            parseAnyDurationToLabel(raw)?.let { return it }
        }
        // 3. YouTube player response lengthSeconds / approxDurationMs
        YT_LENGTH_SECONDS_REGEX.find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { sec ->
            if (sec in 1..86_400) return formatDurationSeconds(sec)
        }
        YT_APPROX_DURATION_MS_REGEX.find(html)?.groupValues?.getOrNull(1)?.toLongOrNull()?.let { ms ->
            val sec = ((ms + 500L) / 1000L).toInt()
            if (sec in 1..86_400) return formatDurationSeconds(sec)
        }
        // 4. TikTok / embedded player JSON duration
        JSON_DURATION_SECONDS_REGEX.find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { sec ->
            if (sec in 1..86_400) return formatDurationSeconds(sec)
        }
        // 5. Fallback inline ISO-8601 duration string
        GENERIC_DURATION_ISO_REGEX.find(html)?.groupValues?.getOrNull(1)?.let { iso ->
            parseIsoDurationSeconds(iso)?.let { return formatDurationSeconds(it) }
        }
        return ""
    }

    fun parseAnyDurationToLabel(raw: String): String? {
        val cleaned = decodeHtmlEntities(raw).trim()
        if (cleaned.isEmpty()) return null
        parseIsoDurationSeconds(cleaned)?.let { return formatDurationSeconds(it) }
        cleaned.toDoubleOrNull()?.toInt()?.let { sec ->
            if (sec in 1..86_400) return formatDurationSeconds(sec)
        }
        SmartCategorySuggester.parseDurationSeconds(cleaned)?.let { sec ->
            if (sec in 1..86_400) return formatDurationSeconds(sec)
        }
        return null
    }

    private fun parseIsoDurationSeconds(raw: String): Int? {
        val match = ISO_8601_DURATION_REGEX.matchEntire(raw.trim()) ?: return null
        val days = match.groupValues.getOrNull(1)?.toIntOrNull() ?: 0
        val hours = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
        val minutes = match.groupValues.getOrNull(3)?.toIntOrNull() ?: 0
        val seconds = match.groupValues.getOrNull(4)?.toDoubleOrNull()?.toInt() ?: 0
        val total = days * 86_400 + hours * 3600 + minutes * 60 + seconds
        return total.takeIf { it in 1..86_400 }
    }

    fun formatDurationSeconds(totalSeconds: Int): String {
        val safe = totalSeconds.coerceAtLeast(1)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val seconds = safe % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(Locale.ROOT, hours, minutes, seconds)
        } else {
            "%d:%02d".format(Locale.ROOT, minutes, seconds)
        }
    }

    private data class JsonLdInfo(
        val title: String?,
        val description: String?,
        val creator: String?,
        val duration: String?,
    )

    private fun parseJsonLd(html: String): JsonLdInfo? {
        JSON_LD_REGEX.findAll(html).forEach { match ->
            val rawJson = match.groupValues.getOrNull(1)?.trim() ?: return@forEach
            val parsed = runCatching {
                val rootObjects = mutableListOf<JSONObject>()
                when {
                    rawJson.startsWith("[") -> {
                        val arr = JSONArray(rawJson)
                        for (i in 0 until arr.length()) arr.optJSONObject(i)?.let(rootObjects::add)
                    }
                    rawJson.startsWith("{") -> {
                        val obj = JSONObject(rawJson)
                        rootObjects.add(obj)
                        obj.optJSONArray("@graph")?.let { graph ->
                            for (i in 0 until graph.length()) graph.optJSONObject(i)?.let(rootObjects::add)
                        }
                    }
                }
                var bestTitle: String? = null
                var bestDesc: String? = null
                var bestAuthor: String? = null
                var bestDuration: String? = null
                for (obj in rootObjects) {
                    if (bestTitle == null) {
                        bestTitle = obj.optString("headline").takeIf { it.isNotBlank() }
                            ?: obj.optString("name").takeIf { it.isNotBlank() }
                    }
                    if (bestDesc == null) {
                        bestDesc = obj.optString("description").takeIf { it.isNotBlank() }
                    }
                    if (bestAuthor == null) {
                        val authorObj = obj.optJSONObject("author")
                        bestAuthor = authorObj?.optString("name")?.takeIf { it.isNotBlank() }
                            ?: obj.optString("author").takeIf { it.isNotBlank() && !it.startsWith("{") }
                    }
                    if (bestDuration == null) {
                        bestDuration = obj.optString("duration").takeIf { it.isNotBlank() }
                    }
                }
                if (bestTitle != null || bestDesc != null || bestDuration != null) {
                    JsonLdInfo(bestTitle, bestDesc, bestAuthor, bestDuration)
                } else null
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    private fun extractTextFromHtmlSnippet(snippet: String): String? {
        val plain = decodeHtmlEntities(snippet.replace(Regex("<[^>]+>"), " "))
            .replace(Regex("\\s+"), " ")
            .trim()
        return plain.takeIf { it.isNotBlank() }
    }

    private fun cleanTitle(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        var text = decodeHtmlEntities(raw)
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('"', '“', '”', '«', '»')
        if (text.isBlank()) return null
        val lower = text.lowercase(Locale.ROOT)
        if (lower in GENERIC_TITLES) return null
        val strippedSuffix = text.replace(STRIP_SUFFIX_REGEX, "").trim()
        if (strippedSuffix.length >= 3) {
            text = strippedSuffix
        }
        val strippedFbStats = text.replace(FB_STATS_PREFIX_REGEX, "").trim()
        if (strippedFbStats.length >= 3) {
            text = strippedFbStats
        }
        val strippedTags = text.replace(TRAILING_HASHTAGS_REGEX, "").trim()
        if (strippedTags.length >= 12) {
            text = strippedTags
        }
        return text.take(140)
    }

    private fun cleanCreator(raw: String): String = raw.trim().take(80)

    private fun decodeHtmlEntities(input: String): String = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Html.fromHtml(input, Html.FROM_HTML_MODE_LEGACY).toString()
        } else {
            @Suppress("DEPRECATION")
            Html.fromHtml(input).toString()
        }
    } catch (_: Exception) {
        input
    }

    private fun encodeUrl(url: String): String =
        URLEncoder.encode(url, Charsets.UTF_8.name())
}
