package com.example.data

import java.util.Locale
import org.json.JSONArray
import org.json.JSONObject

data class BackupPayload(
    val videos: List<SavedVideo>,
    val metaItems: List<MetaItem>,
)

object SmartCategorySuggester {
    private val categoryKeywords = listOf(
        "Humour" to listOf(
            "humour", "drôle", "drole", "rire", "blague", "prank", "meme", "mème",
            "sketch", "parodie", "comedy", "funny", "lol", "fail", "insolite", "mort de rire", "mdr",
        ),
        "Études" to listOf(
            "étude", "etude", "études", "etudes", "cours", "révision", "revision", "examen",
            "bac", "fac", "université", "universite", "maths", "math", "physique", "chimie",
            "histoire", "philo", "biologie", "science", "anglais", "leçon", "lecon", "exercice",
            "apprendre", "scolaire", "mémoire", "memoire", "dissertation", "study", "lecture",
        ),
        "Tutoriel" to listOf(
            "tuto", "tutoriel", "tutorial", "comment", "how to", "astuce", "guide", "pas à pas",
            "débutant", "debutant", "expliqué", "maîtriser", "conseil",
        ),
        "Tech" to listOf(
            "tech", "code", "coding", "programmation", "python", "android", "iphone", "ia",
            "ai", "gemini", "chatgpt", "robot", "logiciel", "app", "design", "ux", "pc", "gaming",
            "hardware", "smartphone", "test tech",
        ),
        "Cuisine" to listOf(
            "cuisine", "recette", "recipe", "ramen", "pâte", "pate", "gâteau", "gateau", "pizza",
            "burger", "dessert", "chocolat", "salade", "plat", "chef", "cuisson", "poulet", "sushi",
            "boeuf", "bouillon", "repas", "cooking", "food",
        ),
        "Sport" to listOf(
            "sport", "fitness", "muscu", "musculation", "workout", "course", "running", "foot",
            "football", "basket", "yoga", "mobilité", "mobilite", "abdos", "entraînement", "coach",
            "match", "but", "goal", "cardio", "boxe",
        ),
        "Voyage" to listOf(
            "voyage", "travel", "vlog", "kyoto", "japon", "paris", "maroc", "espagne", "italie",
            "plage", "montagne", "hôtel", "hotel", "vol", "avion", "roadtrip", "visite", "guide ville",
        ),
        "Musique" to listOf(
            "musique", "music", "chanson", "clip", "cover", "piano", "guitare", "rap", "lofi",
            "lo-fi", "beat", "synthé", "concert", "live", "album", "mix", "dj", "remix", "song",
        ),
        "Culture" to listOf(
            "culture", "documentaire", "docu", "cinéma", "cinema", "film", "série", "serie",
            "livre", "art", "musée", "musee", "podcast", "interview", "débat", "histoire", "actu",
        ),
        "Lifestyle" to listOf(
            "lifestyle", "routine", "déco", "deco", "mode", "style", "organisation", "productivité",
            "bien-être", "beauté", "morning", "soirée", "maison", "astuce maison", "ménage",
        ),
    )

    fun suggestCategory(
        title: String,
        url: String,
        notes: String = "",
        availableCategories: List<String>,
    ): String? {
        if (availableCategories.isEmpty()) return null
        val haystack = "$title $url $notes".lowercase(Locale.ROOT)
        if (haystack.isBlank()) return null

        var bestCategory: String? = null
        var bestScore = 0
        for ((target, keywords) in categoryKeywords) {
            val matchedAvailable = availableCategories.firstOrNull {
                it.equals(target, ignoreCase = true)
            } ?: continue
            val score = keywords.count { kw -> haystack.contains(kw) }
            if (score > bestScore) {
                bestScore = score
                bestCategory = matchedAvailable
            }
        }
        return if (bestScore > 0) bestCategory else null
    }

    fun parseDurationSeconds(raw: String): Int? {
        val text = raw.trim().lowercase(Locale.ROOT)
        if (text.isEmpty()) return null
        // Format HH:MM:SS or MM:SS
        val colonParts = text.split(":")
        if (colonParts.size in 2..3 && colonParts.all { it.trim().all(Char::isDigit) && it.isNotBlank() }) {
            val nums = colonParts.map { it.trim().toIntOrNull() ?: return null }
            return when (nums.size) {
                2 -> nums[0] * 60 + nums[1]
                3 -> nums[0] * 3600 + nums[1] * 60 + nums[2]
                else -> null
            }
        }
        // Format "1h20", "1h 20m", "15 min", "45s"
        var total = 0
        var matched = false
        Regex("""(\d+)\s*h""").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            total += it * 3600
            matched = true
        }
        Regex("""(\d+)\s*(?:m|min)""").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            total += it * 60
            matched = true
        }
        Regex("""(\d+)\s*s""").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let {
            total += it
            matched = true
        }
        return if (matched && total > 0) total else null
    }

    fun formatTotalDuration(totalSeconds: Int): String {
        if (totalSeconds <= 0) return ""
        val totalMinutes = (totalSeconds + 30) / 60
        if (totalMinutes < 60) return "${totalMinutes.coerceAtLeast(1)} min"
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return if (minutes == 0) "${hours} h" else "${hours} h ${minutes.toString().padStart(2, '0')}"
    }

    fun formatCategoryShareText(categoryName: String, videos: List<SavedVideo>): String = buildString {
        appendLine("Liste Clipothèque — $categoryName (${videos.size} vidéo${if (videos.size > 1) "s" else ""})")
        appendLine()
        videos.forEachIndexed { idx, video ->
            val duration = if (video.durationLabel.isNotBlank()) " (${video.durationLabel})" else ""
            appendLine("${idx + 1}. ${video.title}$duration")
            appendLine("   ${video.url}")
        }
    }.trim()
}

object LibraryBackupCodec {
    fun exportJson(videos: List<SavedVideo>, metaItems: List<MetaItem>): String {
        val root = JSONObject().apply {
            put("app", "Clipotheque")
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put(
                "metaItems",
                JSONArray().apply {
                    metaItems.forEach { item ->
                        put(
                            JSONObject().apply {
                                put("kind", item.kind)
                                put("name", item.name)
                                put("colorHex", item.colorHex)
                                put("createdAt", item.createdAt)
                            },
                        )
                    }
                },
            )
            put(
                "videos",
                JSONArray().apply {
                    videos.forEach { v ->
                        put(
                            JSONObject().apply {
                                put("title", v.title)
                                put("url", v.url)
                                put("platform", v.platform)
                                put("creator", v.creator)
                                put("genre", v.genre)
                                put("notes", v.notes)
                                put("durationLabel", v.durationLabel)
                                put("watchStatus", v.watchStatus)
                                put("favorite", v.favorite)
                                put("sortOrder", v.sortOrder)
                                put("createdAt", v.createdAt)
                                put("tags", JSONArray(v.tags))
                            },
                        )
                    }
                },
            )
        }
        return root.toString(2)
    }

    fun parseJson(rawJson: String): Result<BackupPayload> = runCatching {
        val root = JSONObject(rawJson)
        val metaArray = root.optJSONArray("metaItems") ?: JSONArray()
        val metaItems = (0 until metaArray.length()).mapNotNull { i ->
            val obj = metaArray.optJSONObject(i) ?: return@mapNotNull null
            val name = obj.optString("name").trim()
            if (name.isEmpty()) return@mapNotNull null
            MetaItem(
                kind = obj.optString("kind", MetaKind.TAG.name),
                name = name,
                colorHex = obj.optString("colorHex", "#8B5CF6"),
                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            )
        }
        val videosArray = root.optJSONArray("videos") ?: JSONArray()
        val videos = (0 until videosArray.length()).mapNotNull { i ->
            val obj = videosArray.optJSONObject(i) ?: return@mapNotNull null
            val url = obj.optString("url").trim()
            if (url.isEmpty()) return@mapNotNull null
            val tagsArray = obj.optJSONArray("tags") ?: JSONArray()
            val tags = (0 until tagsArray.length()).mapNotNull { t ->
                tagsArray.optString(t).trim().takeIf { it.isNotEmpty() }
            }
            SavedVideo(
                title = obj.optString("title"),
                url = url,
                platform = obj.optString("platform", VideoUrlUtils.detectPlatform(url)),
                creator = obj.optString("creator"),
                genre = obj.optString("genre", "Autre"),
                notes = obj.optString("notes"),
                tags = tags,
                durationLabel = obj.optString("durationLabel"),
                watchStatus = obj.optString("watchStatus", WatchStatus.TO_WATCH.name),
                favorite = obj.optBoolean("favorite", false),
                sortOrder = obj.optLong("sortOrder", i.toLong()),
                createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            )
        }
        BackupPayload(videos = videos, metaItems = metaItems)
    }
}
