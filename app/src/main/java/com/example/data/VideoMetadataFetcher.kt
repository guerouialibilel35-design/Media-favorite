package com.example.data

import android.media.MediaMetadataRetriever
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
    private const val CONNECT_TIMEOUT_MS = 7_000
    private const val READ_TIMEOUT_MS = 8_000
    // YouTube / TikTok watch pages frequently exceed 512 KB before ytInitialPlayerResponse or hydration JSON
    private const val MAX_HTML_BYTES = 2_097_152 // 2 MB
    private const val MAX_REDIRECTS = 6

    private const val DESKTOP_USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Safari/537.36"
    private const val MOBILE_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
    private const val SOCIAL_PREVIEW_USER_AGENT =
        "facebookexternalhit/1.1 (+http://www.facebook.com/externalhit_uatext.php)"
    private const val YOUTUBE_CONSENT_COOKIE = "SOCS=CAI; CONSENT=YES+cb.20240101-17-p0.fr+FX+999"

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
    private val TIKTOK_UNIVERSAL_DATA_REGEX = Regex(
        """<script[^>]+id=["']__UNIVERSAL_DATA_FOR_REHYDRATION__["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val TIKTOK_SIGI_STATE_REGEX = Regex(
        """<script[^>]+id=["']SIGI_STATE["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )

    // Meta / HTML attribute duration patterns
    private val META_DURATION_REGEX_1 = Regex(
        """<meta[^>]+(?:property|name|itemprop)=["'](?:video:duration|og:video:duration|duration)["'][^>]+content=["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val META_DURATION_REGEX_2 = Regex(
        """<meta[^>]+content=["']([^"']+)["'][^>]+(?:property|name|itemprop)=["'](?:video:duration|og:video:duration|duration)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val DATA_DURATION_ATTR_REGEX = Regex(
        """data-(?:video-)?duration=["'](\d{1,6}(?:\.\d+)?|P[^"']+)["']""",
        RegexOption.IGNORE_CASE,
    )

    // Platform JSON duration patterns (seconds)
    private val YT_LENGTH_SECONDS_REGEX = Regex(
        """\\?"lengthSeconds\\?"\s*:\s*\\?"?(\d{1,7})\\?"?""",
        RegexOption.IGNORE_CASE,
    )
    private val DURATION_SECONDS_FIELD_REGEX = Regex(
        """\\?"(?:video_duration|length_in_second|duration_s|durationSeconds|durationInSeconds|videoDuration)\\?"\s*:\s*\\?"?(\d{1,6}(?:\.\d+)?)\\?"?""",
        RegexOption.IGNORE_CASE,
    )

    // Platform JSON duration patterns (milliseconds)
    private val DURATION_MS_FIELD_REGEX = Regex(
        """\\?"(?:approxDurationMs|playable_duration_in_ms|total_duration_ms|duration_ms|durationMs)\\?"\s*:\s*\\?"?(\d{3,10}(?:\.\d+)?)\\?"?""",
        RegexOption.IGNORE_CASE,
    )

    // ISO-8601 duration inside JSON
    private val GENERIC_DURATION_ISO_REGEX = Regex(
        """\\?"duration\\?"\s*:\s*\\?"(P(?:\d+D)?T(?:\d+H)?(?:\d+M)?(?:\d+(?:\.\d+)?S)?)\\?"""",
        RegexOption.IGNORE_CASE,
    )
    private val ISO_8601_DURATION_REGEX = Regex(
        """^P(?:(\d+)D)?T?(?:(\d+)H)?(?:(\d+)M)?(?:(\d+(?:\.\d+)?)S)?$""",
        RegexOption.IGNORE_CASE,
    )
    // Allows nested braces between "video": { and "duration": N (used by TikTok & modern players)
    private val TIKTOK_VIDEO_DURATION_REGEX = Regex(
        """"video"\s*:\s*\{[\s\S]{0,4000}?"duration"\s*:\s*(\d{1,6})\b""",
        RegexOption.IGNORE_CASE,
    )
    private val YOUTUBE_ID_REGEX = Regex(
        """(?:youtube\.com/(?:watch\?(?:.*&)?v=|shorts/|embed/|live/)|youtu\.be/)([a-zA-Z0-9_-]{11})""",
        RegexOption.IGNORE_CASE,
    )
    private val DAILYMOTION_ID_REGEX = Regex(
        """(?:dailymotion\.com/(?:video|embed/video)/|dai\.ly/)([a-zA-Z0-9]+)""",
        RegexOption.IGNORE_CASE,
    )
    private val DIRECT_VIDEO_EXT_REGEX = Regex(
        """\.(?:mp4|mov|webm|mkv|m4v|3gp)(?:\?.*)?$""",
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

        // 0. Direct video file (.mp4, .mov, .webm, etc.): read duration directly via MediaMetadataRetriever
        if (DIRECT_VIDEO_EXT_REGEX.containsMatchIn(normalized)) {
            val directDuration = fetchDirectVideoDuration(normalized)
            return@withContext VideoMetadataContext(
                resolvedUrl = normalized,
                durationLabel = directDuration,
                source = "media",
            )
        }

        val host = runCatching { Uri.parse(normalized).host.orEmpty().lowercase(Locale.ROOT) }
            .getOrDefault("")
        val isYouTube = host.contains("youtube.com") || host.contains("youtu.be")
        val isTikTok = host.contains("tiktok.com")
        val isDailymotion = host.contains("dailymotion.com") || host.contains("dai.ly")
        val preferSocialUa = host.contains("instagram.com") ||
            host.contains("facebook.com") ||
            host.contains("fb.watch") ||
            host.contains("threads.net") ||
            isTikTok

        // 1a. Dailymotion official public API returns title, author, and duration in one fast call
        if (isDailymotion) {
            fetchDailymotionMetadata(normalized)?.let { return@withContext it }
        }

        // 1b. Try official oEmbed endpoints (Vimeo includes duration; YouTube/TikTok do not)
        val oEmbedUrl = buildOEmbedUrl(host, normalized)
        val oEmbedMeta = oEmbedUrl?.let { fetchOEmbed(it, sourceLabel = "oEmbed") }
        if (oEmbedMeta != null && oEmbedMeta.durationLabel.isNotBlank()) {
            return@withContext VideoMetadataContext(
                resolvedUrl = normalized,
                title = oEmbedMeta.title,
                creator = oEmbedMeta.creator,
                description = oEmbedMeta.description,
                durationLabel = oEmbedMeta.durationLabel,
                source = oEmbedMeta.source,
            )
        }

        // 1c. Dedicated YouTube fast path: Desktop watch page with SOCS consent cookie + embed fallback
        if (isYouTube) {
            val ytId = extractYouTubeId(normalized)
            var ytDuration = ""
            var ytTitle = oEmbedMeta?.title.orEmpty()
            var ytCreator = oEmbedMeta?.creator.orEmpty()
            var ytDesc = oEmbedMeta?.description.orEmpty()
            if (ytId != null) {
                val (watchResolved, watchHtml) = fetchHtmlWithRedirects(
                    "https://www.youtube.com/watch?v=$ytId&hl=fr",
                    DESKTOP_USER_AGENT,
                    extraCookie = YOUTUBE_CONSENT_COOKIE,
                )
                if (!watchHtml.isNullOrBlank()) {
                    val parsed = parseHtmlContext(watchResolved, watchHtml)
                    ytDuration = parsed.durationLabel
                    if (ytTitle.isBlank()) ytTitle = parsed.title
                    if (ytCreator.isBlank()) ytCreator = parsed.creator
                    if (ytDesc.isBlank()) ytDesc = parsed.description
                }
                if (ytDuration.isBlank()) {
                    val (_, embedHtml) = fetchHtmlWithRedirects(
                        "https://www.youtube.com/embed/$ytId",
                        DESKTOP_USER_AGENT,
                        extraCookie = YOUTUBE_CONSENT_COOKIE,
                    )
                    if (!embedHtml.isNullOrBlank()) {
                        ytDuration = extractDurationLabel(embedHtml, parseJsonLd(embedHtml))
                    }
                }
            }
            if (ytTitle.isNotBlank() || ytDuration.isNotBlank()) {
                return@withContext VideoMetadataContext(
                    resolvedUrl = normalized,
                    title = ytTitle,
                    creator = ytCreator,
                    description = ytDesc,
                    durationLabel = ytDuration,
                    source = oEmbedMeta?.source ?: "youtube",
                )
            }
        }

        // 2. HTML scrape — social crawler UA for FB/IG/Threads/TikTok titles, Desktop Chrome for rich player JSON
        val firstUa = if (preferSocialUa) SOCIAL_PREVIEW_USER_AGENT else DESKTOP_USER_AGENT
        val secondUa = if (preferSocialUa) DESKTOP_USER_AGENT else SOCIAL_PREVIEW_USER_AGENT

        val (resolvedUrl, firstHtml) = fetchHtmlWithRedirects(normalized, firstUa)
        val firstContext = if (!firstHtml.isNullOrBlank()) parseHtmlContext(resolvedUrl, firstHtml) else null

        // Return early ONLY if we already have BOTH a clean title AND duration!
        if (firstContext != null && firstContext.hasCleanTitle && firstContext.durationLabel.isNotBlank()) {
            return@withContext firstContext
        }

        // 3. Resolve shortened URLs (vm.tiktok.com, vt.tiktok.com, fb.watch, dai.ly) for oEmbed/API
        val targetUrl = firstContext?.resolvedUrl?.takeIf { VideoUrlUtils.isValidHttpUrl(it) } ?: resolvedUrl
        val resolvedHost = runCatching { Uri.parse(targetUrl).host.orEmpty().lowercase(Locale.ROOT) }
            .getOrDefault(host)

        var resolvedOEmbed: DetectedVideoMetadata? = oEmbedMeta
        if (targetUrl != normalized) {
            if (resolvedHost.contains("dailymotion.com") || resolvedHost.contains("dai.ly")) {
                fetchDailymotionMetadata(targetUrl)?.let { dm ->
                    if (dm.durationLabel.isNotBlank()) return@withContext dm
                }
            }
            val resolvedOEmbedUrl = buildOEmbedUrl(resolvedHost, targetUrl)
            if (resolvedOEmbedUrl != null && resolvedOEmbedUrl != oEmbedUrl) {
                resolvedOEmbed = fetchOEmbed(resolvedOEmbedUrl, sourceLabel = "oEmbed") ?: resolvedOEmbed
                if (resolvedOEmbed?.durationLabel?.isNotBlank() == true) {
                    return@withContext VideoMetadataContext(
                        resolvedUrl = targetUrl,
                        title = resolvedOEmbed.title,
                        creator = resolvedOEmbed.creator.ifBlank { firstContext?.creator.orEmpty() },
                        description = resolvedOEmbed.description.ifBlank { firstContext?.description.orEmpty() },
                        durationLabel = resolvedOEmbed.durationLabel,
                        source = resolvedOEmbed.source,
                    )
                }
            }
        }

        // 4. Second HTML pass with alternate UA (crucial for TikTok/FB/IG duration inside Desktop HTML!)
        val (secondResolved, secondHtml) = fetchHtmlWithRedirects(
            targetUrl,
            secondUa,
            extraCookie = if (resolvedHost.contains("youtube.com")) YOUTUBE_CONSENT_COOKIE else null,
        )
        val secondContext = if (!secondHtml.isNullOrBlank()) parseHtmlContext(secondResolved, secondHtml) else null

        // If TikTok mobile/desktop gave empty duration, try one more quick pass with Mobile UA
        var thirdDuration = ""
        if (resolvedHost.contains("tiktok.com") &&
            firstContext?.durationLabel.isNullOrBlank() &&
            secondContext?.durationLabel.isNullOrBlank()
        ) {
            val (_, mobileHtml) = fetchHtmlWithRedirects(targetUrl, MOBILE_USER_AGENT)
            if (!mobileHtml.isNullOrBlank()) {
                thirdDuration = extractDurationLabel(mobileHtml, parseJsonLd(mobileHtml))
            }
        }

        val mergedTitle = sequenceOf(
            resolvedOEmbed?.title.orEmpty(),
            firstContext?.title.takeIf { !it.isNullOrBlank() && !isTitleWeakOrGeneric(it) }.orEmpty(),
            secondContext?.title.takeIf { !it.isNullOrBlank() && !isTitleWeakOrGeneric(it) }.orEmpty(),
            firstContext?.title.orEmpty(),
            secondContext?.title.orEmpty(),
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        val mergedCreator = sequenceOf(
            resolvedOEmbed?.creator.orEmpty(),
            firstContext?.creator.orEmpty(),
            secondContext?.creator.orEmpty(),
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        val mergedDesc = sequenceOf(
            firstContext?.description.orEmpty(),
            secondContext?.description.orEmpty(),
            resolvedOEmbed?.description.orEmpty(),
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        val mergedDuration = sequenceOf(
            resolvedOEmbed?.durationLabel.orEmpty(),
            firstContext?.durationLabel.orEmpty(),
            secondContext?.durationLabel.orEmpty(),
            thirdDuration,
        ).firstOrNull { it.isNotBlank() }.orEmpty()

        if (mergedTitle.isNotBlank() || mergedDuration.isNotBlank() || mergedDesc.isNotBlank()) {
            return@withContext VideoMetadataContext(
                resolvedUrl = targetUrl,
                title = mergedTitle,
                creator = mergedCreator,
                description = mergedDesc,
                durationLabel = mergedDuration,
                source = resolvedOEmbed?.source ?: "page",
            )
        }

        // 5. Fallback to noembed aggregator
        val encoded = encodeUrl(targetUrl)
        val noembed = fetchOEmbed("https://noembed.com/embed?url=$encoded", sourceLabel = "noembed")
        if (noembed != null) {
            return@withContext VideoMetadataContext(
                resolvedUrl = targetUrl,
                title = noembed.title,
                creator = noembed.creator,
                description = noembed.description,
                durationLabel = noembed.durationLabel,
                source = noembed.source,
            )
        }

        VideoMetadataContext(resolvedUrl = targetUrl)
    }

    private fun extractYouTubeId(url: String): String? =
        YOUTUBE_ID_REGEX.find(url)?.groupValues?.getOrNull(1)

    private fun fetchDailymotionMetadata(url: String): VideoMetadataContext? {
        val videoId = DAILYMOTION_ID_REGEX.find(url)?.groupValues?.getOrNull(1) ?: return null
        var connection: HttpURLConnection? = null
        return try {
            val endpoint = "https://api.dailymotion.com/video/$videoId?fields=title,duration,owner.screenname,description"
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", "application/json")
            }
            if (connection.responseCode !in 200..299) return null
            val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val title = cleanTitle(json.optString("title")).orEmpty()
            val creator = cleanCreator(json.optString("owner.screenname"))
            val desc = json.optString("description").take(500)
            val durSec = json.optInt("duration", -1)
            val duration = if (durSec > 0) formatDurationSeconds(durSec) else ""
            if (title.isBlank() && duration.isBlank()) null
            else VideoMetadataContext(
                resolvedUrl = url,
                title = title,
                creator = creator,
                description = desc,
                durationLabel = duration,
                source = "dailymotion",
            )
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun fetchDirectVideoDuration(url: String): String {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(url, emptyMap())
            val ms = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: return ""
            val sec = ((ms + 500L) / 1000L).toInt()
            if (sec in 1..86_400) formatDurationSeconds(sec) else ""
        } catch (_: Exception) {
            ""
        } finally {
            runCatching { retriever.release() }
        }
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
                setRequestProperty("User-Agent", DESKTOP_USER_AGENT)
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
            val rawDurationSec = json.optDouble("duration", -1.0).toInt()
            val durationLabel = if (rawDurationSec in 1..86_400) formatDurationSeconds(rawDurationSec) else ""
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

    private fun fetchHtmlWithRedirects(
        startUrl: String,
        userAgent: String,
        extraCookie: String? = null,
    ): Pair<String, String?> {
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
                    if (!extraCookie.isNullOrBlank()) {
                        setRequestProperty("Cookie", extraCookie)
                    }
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
        val buffer = ByteArray(8192)
        connection.inputStream.use { input ->
            var total = 0
            var durationMarkerSeen = false
            var chunksAfterMarker = 0
            while (total < MAX_HTML_BYTES) {
                val read = input.read(buffer, 0, minOf(buffer.size, MAX_HTML_BYTES - total))
                if (read <= 0) break
                output.write(buffer, 0, read)
                total += read
                if (durationMarkerSeen) {
                    chunksAfterMarker++
                    // Grab ~16KB past the marker so full JSON value & closing context are intact
                    if (chunksAfterMarker >= 2 && total >= 65_536) {
                        break
                    }
                } else if (total > 2048) {
                    val chunk = String(buffer, 0, read, Charsets.UTF_8)
                    if (chunk.contains("lengthSeconds", ignoreCase = true) ||
                        chunk.contains("approxDurationMs", ignoreCase = true) ||
                        chunk.contains("playable_duration_in_ms", ignoreCase = true) ||
                        chunk.contains("video_duration", ignoreCase = true) ||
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
        val tikTokInfo = parseTikTokJson(html)

        val rawOgUrl = OG_URL_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: CANONICAL_REGEX.find(html)?.groupValues?.getOrNull(1)
        val canonicalUrl = rawOgUrl?.let { decodeHtmlEntities(it).trim() }
            ?.takeIf { VideoUrlUtils.isValidHttpUrl(it) }
            ?: resolvedUrl

        val rawTitle = OG_TITLE_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: OG_TITLE_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: TWITTER_TITLE_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: TWITTER_TITLE_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: tikTokInfo?.title
            ?: jsonLd?.title
            ?: HTML_TITLE_REGEX.find(html)?.groupValues?.getOrNull(1)

        val rawDesc = OG_DESC_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: OG_DESC_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: TWITTER_DESC_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: TWITTER_DESC_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: META_DESC_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: META_DESC_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: jsonLd?.description
            ?: tikTokInfo?.title

        val description = rawDesc
            ?.let { decodeHtmlEntities(it).replace(Regex("\\s+"), " ").trim().take(600) }
            .orEmpty()

        val rawAuthor = AUTHOR_META_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: AUTHOR_META_REGEX_2.find(html)?.groupValues?.getOrNull(1)
            ?: tikTokInfo?.creator
            ?: jsonLd?.creator
            ?: IG_AUTHOR_REGEX.find(description)?.groupValues?.getOrNull(1)

        var title = cleanTitle(rawTitle).orEmpty()
        if (title.isBlank() || isTitleWeakOrGeneric(title)) {
            val igCaption = IG_CAPTION_REGEX.find(description)?.groupValues?.getOrNull(1)
            val cleanedCaption = cleanTitle(igCaption)
            if (!cleanedCaption.isNullOrBlank()) {
                title = cleanedCaption
            }
        }
        val author = rawAuthor?.let { cleanCreator(decodeHtmlEntities(it)) }.orEmpty()
        val durationLabel = tikTokInfo?.durationLabel?.takeIf { it.isNotBlank() }
            ?: extractDurationLabel(html, jsonLd)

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
        // 1. TikTok hydration JSON (exact integer seconds)
        parseTikTokJson(html)?.durationLabel?.takeIf { it.isNotBlank() }?.let { return it }

        // 2. JSON-LD duration (ISO 8601 e.g. PT4M25S or numeric seconds)
        jsonLd?.duration?.let { raw ->
            parseAnyDurationToLabel(raw)?.let { return it }
        }

        // 3. Meta tags: video:duration, og:video:duration, itemprop="duration"
        val metaRaw = META_DURATION_REGEX_1.find(html)?.groupValues?.getOrNull(1)
            ?: META_DURATION_REGEX_2.find(html)?.groupValues?.getOrNull(1)
        metaRaw?.let { raw ->
            parseAnyDurationToLabel(raw)?.let { return it }
        }

        // 4. HTML data-duration / data-video-duration attributes
        DATA_DURATION_ATTR_REGEX.find(html)?.groupValues?.getOrNull(1)?.let { raw ->
            parseAnyDurationToLabel(raw)?.let { return it }
        }

        // 5. YouTube lengthSeconds
        YT_LENGTH_SECONDS_REGEX.find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { sec ->
            if (sec in 1..86_400) return formatDurationSeconds(sec)
        }

        // 6. Facebook / Instagram / YouTube / Twitch millisecond duration keys
        DURATION_MS_FIELD_REGEX.find(html)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { ms ->
            val sec = ((ms + 500.0) / 1000.0).toInt()
            if (sec in 1..86_400) return formatDurationSeconds(sec)
        }

        // 7. Facebook / Instagram / player second duration keys
        DURATION_SECONDS_FIELD_REGEX.find(html)?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { secD ->
            val sec = secD.toInt()
            if (sec in 1..86_400) return formatDurationSeconds(sec)
        }

        // 8. TikTok / embedded player JSON duration (allows nested braces)
        TIKTOK_VIDEO_DURATION_REGEX.find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { sec ->
            if (sec in 1..86_400) return formatDurationSeconds(sec)
        }

        // 9. Fallback inline ISO-8601 duration string
        GENERIC_DURATION_ISO_REGEX.find(html)?.groupValues?.getOrNull(1)?.let { iso ->
            parseIsoDurationSeconds(iso)?.let { return formatDurationSeconds(it) }
        }
        return ""
    }

    private data class TikTokJsonInfo(
        val title: String = "",
        val creator: String = "",
        val durationLabel: String = "",
    )

    private fun parseTikTokJson(html: String): TikTokJsonInfo? {
        TIKTOK_UNIVERSAL_DATA_REGEX.find(html)?.groupValues?.getOrNull(1)?.trim()?.let { raw ->
            runCatching {
                val root = JSONObject(raw)
                val scope = root.optJSONObject("__DEFAULT_SCOPE__") ?: return@runCatching null
                val itemStruct = scope.optJSONObject("webapp.video-detail")
                    ?.optJSONObject("itemInfo")
                    ?.optJSONObject("itemStruct")
                    ?: return@runCatching null
                val durSec = itemStruct.optJSONObject("video")?.optInt("duration", -1) ?: -1
                val desc = itemStruct.optString("desc").trim()
                val uniqueId = itemStruct.optJSONObject("author")?.optString("uniqueId").orEmpty().trim()
                val creator = if (uniqueId.isNotBlank()) "@$uniqueId" else ""
                val durationLabel = if (durSec in 1..86_400) formatDurationSeconds(durSec) else ""
                if (durationLabel.isNotBlank() || desc.isNotBlank()) {
                    return TikTokJsonInfo(desc, creator, durationLabel)
                }
            }
        }
        TIKTOK_SIGI_STATE_REGEX.find(html)?.groupValues?.getOrNull(1)?.trim()?.let { raw ->
            runCatching {
                val root = JSONObject(raw)
                val itemModule = root.optJSONObject("ItemModule") ?: return@runCatching null
                val keys = itemModule.keys()
                if (keys.hasNext()) {
                    val item = itemModule.optJSONObject(keys.next()) ?: return@runCatching null
                    val durSec = item.optJSONObject("video")?.optInt("duration", -1) ?: -1
                    val desc = item.optString("desc").trim()
                    val author = item.optString("author").trim().let { if (it.isNotBlank()) "@$it" else "" }
                    val durationLabel = if (durSec in 1..86_400) formatDurationSeconds(durSec) else ""
                    if (durationLabel.isNotBlank() || desc.isNotBlank()) {
                        return TikTokJsonInfo(desc, author, durationLabel)
                    }
                }
            }
        }
        return null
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
                        val rawDur = obj.opt("duration")
                        bestDuration = when (rawDur) {
                            is Number -> rawDur.toInt().takeIf { it > 0 }?.toString()
                            is String -> rawDur.takeIf { it.isNotBlank() }
                            else -> null
                        }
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
