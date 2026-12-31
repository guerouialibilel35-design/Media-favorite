package com.example.data

import android.net.Uri
import java.util.Calendar
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class WatchStatus(val label: String, val shortLabel: String) {
    TO_WATCH("À regarder", "À voir"),
    WATCHING("En cours", "En cours"),
    WATCHED("Visionnée", "Vu");

    fun next(): WatchStatus = when (this) {
        TO_WATCH -> WATCHING
        WATCHING -> WATCHED
        WATCHED -> TO_WATCH
    }

    companion object {
        fun fromRaw(raw: String?): WatchStatus =
            entries.firstOrNull { it.name == raw } ?: TO_WATCH
    }
}

enum class MetaKind(val label: String, val pluralLabel: String) {
    GENRE("Catégorie", "Catégories"),
    TAG("Tag", "Tags"),
    PLATFORM("Réseau", "Réseaux");

    companion object {
        fun fromRaw(raw: String?): MetaKind =
            entries.firstOrNull { it.name == raw } ?: TAG
    }
}

enum class DateFilter(val label: String) {
    ALL("Toutes les dates"),
    TODAY("Aujourd'hui"),
    WEEK("7 derniers jours"),
    MONTH("30 derniers jours"),
    OLDER("Plus d'un mois");

    fun matches(timestampMillis: Long): Boolean {
        if (this == ALL) return true
        if (timestampMillis <= 0L) return false
        val millis = timestampMillis
        val now = System.currentTimeMillis()
        val startOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val weekAgo = now - 7L * 24L * 60L * 60L * 1000L
        val monthAgo = now - 30L * 24L * 60L * 60L * 1000L
        return when (this) {
            ALL -> true
            TODAY -> millis >= startOfToday
            WEEK -> millis >= weekAgo
            MONTH -> millis >= monthAgo
            OLDER -> millis < monthAgo
        }
    }
}

enum class SortOption(val label: String) {
    NEWEST("Plus récentes"),
    OLDEST("Plus anciennes"),
    MANUAL("Ordre personnalisé"),
    GENRE("Catégorie (A → Z)"),
    FAVORITES("Favoris d'abord"),
    DURATION_SHORT("Plus courtes"),
    TITLE_ASC("Titre (A → Z)"),
    PLATFORM("Réseau social"),
}

enum class SearchScope(val label: String) {
    ALL("Tout"),
    TITLE("Titre"),
    NOTES("Notes"),
    CREATOR("Créateur"),
    TAGS("Tags"),
    GENRE("Genre"),
    URL("Lien"),
}

enum class SearchMatchMode(val label: String) {
    AND("Tous les mots (ET)"),
    OR("Au moins un (OU)"),
}

data class SavedVideo(
    val id: String = "",
    val title: String = "",
    val url: String = "",
    val platform: String = "Autre",
    val creator: String = "",
    val genre: String = "Divertissement",
    val notes: String = "",
    val tags: List<String> = emptyList(),
    val durationLabel: String = "",
    val watchStatus: String = WatchStatus.TO_WATCH.name,
    val favorite: Boolean = false,
    val sortOrder: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val statusEnum: WatchStatus
        get() = WatchStatus.fromRaw(watchStatus)
}

data class MetaItem(
    val id: String = "",
    val kind: String = MetaKind.TAG.name,
    val name: String = "",
    val colorHex: String = "#8B5CF6",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val kindEnum: MetaKind
        get() = MetaKind.fromRaw(kind)
}

data class FilterState(
    val platforms: Set<String> = emptySet(),
    val genres: Set<String> = emptySet(),
    val tags: Set<String> = emptySet(),
    val statuses: Set<WatchStatus> = emptySet(),
    val favoritesOnly: Boolean = false,
    val dateFilter: DateFilter = DateFilter.ALL,
) {
    val activeCount: Int
        get() = platforms.size +
            genres.size +
            tags.size +
            statuses.size +
            (if (favoritesOnly) 1 else 0) +
            (if (dateFilter != DateFilter.ALL) 1 else 0)

    val hasAny: Boolean
        get() = activeCount > 0
}

val DefaultPlatforms = listOf(
    "YouTube",
    "TikTok",
    "Instagram",
    "X / Twitter",
    "Twitch",
    "Facebook",
    "LinkedIn",
    "Vimeo",
    "Autre",
)

val DefaultGenres = listOf(
    "Humour",
    "Études",
    "Divertissement",
    "Tutoriel",
    "Tech",
    "Cuisine",
    "Musique",
    "Sport",
    "Voyage",
    "Culture",
    "Lifestyle",
    "Autre",
)

val DefaultGenreColors = mapOf(
    "Humour" to "#F59E0B",
    "Études" to "#3B82F6",
    "Divertissement" to "#EC4899",
    "Tutoriel" to "#10B981",
    "Tech" to "#8B5CF6",
    "Cuisine" to "#F97316",
    "Musique" to "#06B6D4",
    "Sport" to "#EF4444",
    "Voyage" to "#0EA5E9",
    "Culture" to "#A855F7",
    "Lifestyle" to "#14B8A6",
    "Autre" to "#64748B",
)

val QuickCategoryIdeas = listOf(
    "Humour" to "#F59E0B",
    "Études" to "#3B82F6",
    "Gaming" to "#7C3AED",
    "Podcast" to "#0EA5E9",
    "Finance" to "#10B981",
    "DIY" to "#F97316",
    "Santé" to "#EF4444",
    "Cinéma" to "#EC4899",
    "Inspiration" to "#FF4D6D",
    "Actus" to "#6366F1",
)

val StarterTagSuggestions = listOf(
    "à-tester",
    "inspiration",
    "favori",
    "rapide",
    "apprendre",
    "soirée",
)

object VideoUrlUtils {
    private val URL_REGEX = Regex("""https?://[^\s<>"{}|\\^`\[\]]+""", RegexOption.IGNORE_CASE)

    fun extractFirstUrl(rawText: String?): String? {
        if (rawText.isNullOrBlank()) return null
        return URL_REGEX.find(rawText)?.value?.trimEnd('.', ',', ';', ')', ']')
    }

    fun normalizeUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }

    fun isValidHttpUrl(url: String): Boolean {
        val trimmed = url.trim()
        if (trimmed.length < 8 || trimmed.length > 1000) return false
        if (!trimmed.startsWith("https://", ignoreCase = true) &&
            !trimmed.startsWith("http://", ignoreCase = true)
        ) return false
        return try {
            val host = Uri.parse(trimmed).host
            !host.isNullOrBlank() && host.contains('.')
        } catch (_: Exception) {
            false
        }
    }

    fun detectPlatform(url: String): String {
        val host = try {
            Uri.parse(normalizeUrl(url)).host.orEmpty().lowercase(Locale.ROOT)
        } catch (_: Exception) {
            url.lowercase(Locale.ROOT)
        }
        return when {
            host.contains("youtube.com") || host.contains("youtu.be") -> "YouTube"
            host.contains("tiktok.com") -> "TikTok"
            host.contains("instagram.com") || host.contains("instagr.am") -> "Instagram"
            host.contains("twitter.com") || host == "x.com" || host.endsWith(".x.com") -> "X / Twitter"
            host.contains("twitch.tv") -> "Twitch"
            host.contains("facebook.com") || host.contains("fb.watch") -> "Facebook"
            host.contains("linkedin.com") -> "LinkedIn"
            host.contains("vimeo.com") -> "Vimeo"
            host.contains("dailymotion.com") || host.contains("dai.ly") -> "Dailymotion"
            host.contains("reddit.com") -> "Reddit"
            host.contains("pinterest.") -> "Pinterest"
            else -> "Autre"
        }
    }

    fun suggestCreatorFromUrl(url: String): String {
        return try {
            val uri = Uri.parse(normalizeUrl(url))
            val path = uri.path.orEmpty()
            val handleMatch = Regex("""/@([a-zA-Z0-9._-]+)""").find(path)
            if (handleMatch != null) return "@${handleMatch.groupValues[1]}"
            val firstSegment = uri.pathSegments.firstOrNull().orEmpty()
            val host = uri.host.orEmpty().lowercase(Locale.ROOT)
            if (host.contains("instagram.com") && firstSegment.isNotBlank() &&
                firstSegment !in setOf("p", "reel", "reels", "tv", "stories", "share")
            ) {
                return "@$firstSegment"
            }
            ""
        } catch (_: Exception) {
            ""
        }
    }

    fun displayHost(url: String): String {
        return try {
            Uri.parse(normalizeUrl(url)).host.orEmpty().removePrefix("www.")
        } catch (_: Exception) {
            url
        }
    }

    fun formatRelativeDate(timestampMillis: Long): String {
        if (timestampMillis <= 0L) return "À l'instant"
        val diffMs = (System.currentTimeMillis() - timestampMillis).coerceAtLeast(0L)
        val minutes = diffMs / 60_000L
        val hours = minutes / 60L
        val days = hours / 24L
        return when {
            minutes < 1L -> "À l'instant"
            minutes < 60L -> "Il y a ${minutes} min"
            hours < 24L -> "Il y a ${hours} h"
            days == 1L -> "Hier"
            days < 7L -> "Il y a ${days} j"
            days < 30L -> "Il y a ${days / 7L} sem."
            days < 365L -> "Il y a ${days / 30L} mois"
            else -> "Il y a ${days / 365L} an(s)"
        }
    }
}
