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
import org.json.JSONObject

data class DetectedVideoMetadata(
    val title: String,
    val creator: String = "",
    val source: String = "",
)

object VideoMetadataFetcher {
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 6_000
    private const val MAX_HTML_BYTES = 131_072 // 128 KB is plenty for <head> meta tags
    private const val MAX_REDIRECTS = 5
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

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
    private val AUTHOR_META_REGEX_1 = Regex(
        """<meta[^>]+name=["']author["'][^>]+content=["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val AUTHOR_META_REGEX_2 = Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+name=["']author["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val STRIP_SUFFIX_REGEX = Regex(
        """\s*([-|•/]|—|–)\s*(YouTube|TikTok|Instagram|X|Twitter|Twitch|Facebook|LinkedIn|Vimeo|Dailymotion|Reddit)\s*$""",
        RegexOption.IGNORE_CASE,
    )

    suspend fun fetchMetadata(rawUrl: String): DetectedVideoMetadata? = withContext(Dispatchers.IO) {
        val normalized = VideoUrlUtils.normalizeUrl(VideoUrlUtils.extractFirstUrl(rawUrl) ?: rawUrl)
        if (!VideoUrlUtils.isValidHttpUrl(normalized)) return@withContext null

        val host = runCatching { Uri.parse(normalized).host.orEmpty().lowercase(Locale.ROOT) }
            .getOrDefault("")

        // 1. Try fast official oEmbed endpoints for supported platforms
        val oEmbedUrl = buildOEmbedUrl(host, normalized)
        if (oEmbedUrl != null) {
            fetchOEmbed(oEmbedUrl, sourceLabel = "oEmbed")?.let { return@withContext it }
        }

        // 2. Resolve redirects once (helps short links like vm.tiktok.com, youtu.be, fb.watch, dai.ly)
        val (resolvedUrl, html) = fetchHtmlWithRedirects(normalized)

        val resolvedHost = runCatching { Uri.parse(resolvedUrl).host.orEmpty().lowercase(Locale.ROOT) }
            .getOrDefault(host)
        if (resolvedUrl != normalized) {
            val resolvedOEmbed = buildOEmbedUrl(resolvedHost, resolvedUrl)
            if (resolvedOEmbed != null && resolvedOEmbed != oEmbedUrl) {
                fetchOEmbed(resolvedOEmbed, sourceLabel = "oEmbed")?.let { return@withContext it }
            }
        }

        // 3. Parse Open Graph / Twitter / <title> from page HTML
        if (!html.isNullOrBlank()) {
            parseHtmlMetadata(html)?.let { return@withContext it }
        }

        // 4. Fallback to noembed aggregator
        val encoded = encodeUrl(resolvedUrl)
        fetchOEmbed("https://noembed.com/embed?url=$encoded", sourceLabel = "noembed")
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
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json")
                setRequestProperty("Accept-Language", "fr,en;q=0.8")
            }
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val rawTitle = json.optString("title").takeIf { it.isNotBlank() }
                ?: json.optString("html").takeIf { it.isNotBlank() }?.let { extractTextFromHtmlSnippet(it) }
            val title = cleanTitle(rawTitle) ?: return null
            val author = json.optString("author_name").trim().let { cleanCreator(it) }
            DetectedVideoMetadata(
                title = title,
                creator = author,
                source = sourceLabel,
            )
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun fetchHtmlWithRedirects(startUrl: String): Pair<String, String?> {
        var currentUrl = startUrl
        repeat(MAX_REDIRECTS) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", USER_AGENT)
                    setRequestProperty("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.5")
                    setRequestProperty("Accept-Language", "fr,en;q=0.8")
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
            while (total < MAX_HTML_BYTES) {
                val read = input.read(buffer, 0, minOf(buffer.size, MAX_HTML_BYTES - total))
                if (read <= 0) break
                output.write(buffer, 0, read)
                total += read
                // Stop early once </head> has been received
                if (total > 2048) {
                    val chunk = String(buffer, 0, read, Charsets.UTF_8)
                    if (chunk.contains("</head>", ignoreCase = true)) break
                }
            }
        }
        return output.toString(Charsets.UTF_8.name())
    }

    private fun parseHtmlMetadata(html: String): DetectedVideoMetadata? {
        val rawTitle = OG_TITLE_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: OG_TITLE_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: TWITTER_TITLE_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: TWITTER_TITLE_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: HTML_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)
        val title = cleanTitle(rawTitle) ?: return null
        val rawAuthor = AUTHOR_META_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: AUTHOR_META_REGEX_2.find(html)?.groupValues?.getOrNull(1)
        val author = rawAuthor?.let { cleanCreator(decodeHtmlEntities(it)) }.orEmpty()
        return DetectedVideoMetadata(
            title = title,
            creator = author,
            source = "page",
        )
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
        if (text.isBlank()) return null
        // Filter generic login/cookie wall titles
        val lower = text.lowercase(Locale.ROOT)
        if (lower in setOf("youtube", "tiktok", "instagram", "twitter", "x", "facebook", "linkedin", "just a moment...")) {
            return null
        }
        val stripped = text.replace(STRIP_SUFFIX_REGEX, "").trim()
        if (stripped.length >= 3) {
            text = stripped
        }
        return text.take(140)
    }

    private fun cleanCreator(raw: String): String {
        val cleaned = raw.trim().take(80)
        return cleaned
    }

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
