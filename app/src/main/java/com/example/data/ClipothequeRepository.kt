package com.example.data

import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ClipothequeRepository(
    private val dao: ClipothequeDao,
) {
    fun observeVideos(): Flow<List<SavedVideo>> =
        dao.observeVideos().map { list -> list.map { it.toDomain() } }

    fun observeMetaItems(): Flow<List<MetaItem>> =
        dao.observeMetaItems().map { list -> list.map { it.toDomain() } }

    suspend fun addVideo(video: SavedVideo): Result<Unit> = runCatchingLocal {
        val cleanTitle = video.title.trim().take(140)
        val cleanUrl = VideoUrlUtils.normalizeUrl(video.url).take(1000)
        require(cleanTitle.isNotEmpty()) { "Le titre est obligatoire." }
        require(VideoUrlUtils.isValidHttpUrl(cleanUrl)) { "Le lien URL est invalide." }
        val now = System.currentTimeMillis()
        val id = video.id.ifBlank { UUID.randomUUID().toString() }
        val created = if (video.createdAt > 0L) video.createdAt else now
        dao.upsertVideo(
            VideoEntity(
                id = id,
                title = cleanTitle,
                url = cleanUrl,
                platform = video.platform.trim().ifEmpty { "Autre" }.take(40),
                creator = video.creator.trim().take(80),
                genre = video.genre.trim().ifEmpty { "Autre" }.take(40),
                notes = video.notes.trim().take(1000),
                tags = video.tags.map { it.trim().take(32) }.filter { it.isNotEmpty() }.distinct().take(15),
                durationLabel = video.durationLabel.trim().take(20),
                watchStatus = WatchStatus.fromRaw(video.watchStatus).name,
                favorite = video.favorite,
                sortOrder = video.sortOrder.coerceIn(0L, 100_000_000L),
                createdAt = created,
                updatedAt = now,
            ),
        )
    }

    suspend fun updateVideo(video: SavedVideo): Result<Unit> = runCatchingLocal {
        require(video.id.isNotBlank()) { "Identifiant vidéo manquant." }
        val cleanTitle = video.title.trim().take(140)
        val cleanUrl = VideoUrlUtils.normalizeUrl(video.url).take(1000)
        require(cleanTitle.isNotEmpty()) { "Le titre est obligatoire." }
        require(VideoUrlUtils.isValidHttpUrl(cleanUrl)) { "Le lien URL est invalide." }
        val now = System.currentTimeMillis()
        dao.upsertVideo(
            VideoEntity(
                id = video.id,
                title = cleanTitle,
                url = cleanUrl,
                platform = video.platform.trim().ifEmpty { "Autre" }.take(40),
                creator = video.creator.trim().take(80),
                genre = video.genre.trim().ifEmpty { "Autre" }.take(40),
                notes = video.notes.trim().take(1000),
                tags = video.tags.map { it.trim().take(32) }.filter { it.isNotEmpty() }.distinct().take(15),
                durationLabel = video.durationLabel.trim().take(20),
                watchStatus = WatchStatus.fromRaw(video.watchStatus).name,
                favorite = video.favorite,
                sortOrder = video.sortOrder.coerceIn(0L, 100_000_000L),
                createdAt = if (video.createdAt > 0L) video.createdAt else now,
                updatedAt = now,
            ),
        )
    }

    suspend fun toggleFavorite(videoId: String, favorite: Boolean): Result<Unit> = runCatchingLocal {
        dao.updateFavorite(videoId, favorite, System.currentTimeMillis())
    }

    suspend fun updateWatchStatus(videoId: String, status: WatchStatus): Result<Unit> = runCatchingLocal {
        dao.updateWatchStatus(videoId, status.name, System.currentTimeMillis())
    }

    suspend fun swapVideoOrders(
        firstId: String,
        firstOrder: Long,
        secondId: String,
        secondOrder: Long,
    ): Result<Unit> = runCatchingLocal {
        dao.swapVideoOrders(
            firstId = firstId,
            firstNewOrder = secondOrder.coerceIn(0L, 100_000_000L),
            secondId = secondId,
            secondNewOrder = firstOrder.coerceIn(0L, 100_000_000L),
            updatedAt = System.currentTimeMillis(),
        )
    }

    suspend fun deleteVideo(videoId: String): Result<Unit> = runCatchingLocal {
        dao.deleteVideoById(videoId)
    }

    suspend fun addMetaItem(kind: MetaKind, name: String, colorHex: String): Result<Unit> = runCatchingLocal {
        val cleanName = name.trim().take(40)
        require(cleanName.isNotEmpty()) { "Le nom est obligatoire." }
        val safeHex = if (Regex("^#[0-9A-Fa-f]{6}$").matches(colorHex)) colorHex else "#8B5CF6"
        val now = System.currentTimeMillis()
        dao.upsertMetaItem(
            MetaEntity(
                id = UUID.randomUUID().toString(),
                kind = kind.name,
                name = cleanName,
                colorHex = safeHex,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    suspend fun updateMetaItem(metaId: String, name: String, colorHex: String): Result<Unit> = runCatchingLocal {
        val cleanName = name.trim().take(40)
        require(cleanName.isNotEmpty()) { "Le nom est obligatoire." }
        val safeHex = if (Regex("^#[0-9A-Fa-f]{6}$").matches(colorHex)) colorHex else "#8B5CF6"
        dao.updateMetaItem(metaId, cleanName, safeHex, System.currentTimeMillis())
    }

    suspend fun ensureStarterCategories(existingVideoGenres: List<String>): Result<Unit> = runCatchingLocal {
        if (dao.countMetaByKind(MetaKind.GENRE.name) == 0) {
            val now = System.currentTimeMillis()
            val names = (DefaultGenres + existingVideoGenres.map { it.trim() })
                .filter { it.isNotEmpty() }
                .distinctBy { it.lowercase() }
            val items = names.mapIndexed { idx, name ->
                MetaEntity(
                    id = UUID.randomUUID().toString(),
                    kind = MetaKind.GENRE.name,
                    name = name.take(40),
                    colorHex = DefaultGenreColors[name] ?: "#8B5CF6",
                    createdAt = now - idx,
                    updatedAt = now,
                )
            }
            dao.upsertMetaItems(items)
        }
    }

    suspend fun updateCategory(
        metaId: String,
        oldName: String,
        newName: String,
        colorHex: String,
    ): Result<Unit> = runCatchingLocal {
        val cleanName = newName.trim().take(40)
        require(cleanName.isNotEmpty()) { "Le nom est obligatoire." }
        val safeHex = if (Regex("^#[0-9A-Fa-f]{6}$").matches(colorHex)) colorHex else "#8B5CF6"
        val now = System.currentTimeMillis()
        dao.updateMetaItem(metaId, cleanName, safeHex, now)
        if (!oldName.equals(cleanName, ignoreCase = false) && oldName.isNotBlank()) {
            dao.renameVideoGenre(oldName, cleanName, now)
        }
    }

    suspend fun deleteCategory(item: MetaItem, moveVideosTo: String = "Autre"): Result<Unit> = runCatchingLocal {
        val now = System.currentTimeMillis()
        dao.deleteMetaItemById(item.id)
        if (!item.name.equals(moveVideosTo, ignoreCase = true)) {
            dao.renameVideoGenre(item.name, moveVideosTo, now)
        }
    }

    suspend fun assignVideoCategory(videoId: String, categoryName: String): Result<Unit> = runCatchingLocal {
        val clean = categoryName.trim().ifEmpty { "Autre" }.take(40)
        dao.updateVideoGenre(videoId, clean, System.currentTimeMillis())
    }

    suspend fun assignVideosToCategory(videoIds: List<String>, categoryName: String): Result<Unit> = runCatchingLocal {
        if (videoIds.isEmpty()) return@runCatchingLocal
        val clean = categoryName.trim().ifEmpty { "Autre" }.take(40)
        dao.updateVideosGenre(videoIds, clean, System.currentTimeMillis())
    }

    suspend fun importBackupData(
        videos: List<SavedVideo>,
        metaItems: List<MetaItem>,
        existingUrls: Set<String>,
        existingMetaKeys: Set<String>,
    ): Result<Pair<Int, Int>> = try {
        val now = System.currentTimeMillis()
        val newMeta = metaItems.filter { item ->
            item.name.isNotBlank() &&
                "${item.kindEnum.name}:${item.name.trim().lowercase()}" !in existingMetaKeys
        }.map { item ->
            MetaEntity(
                id = UUID.randomUUID().toString(),
                kind = item.kindEnum.name,
                name = item.name.trim().take(40),
                colorHex = if (Regex("^#[0-9A-Fa-f]{6}$").matches(item.colorHex)) item.colorHex else "#8B5CF6",
                createdAt = if (item.createdAt > 0L) item.createdAt else now,
                updatedAt = now,
            )
        }
        val newVideos = videos.filter { video ->
            val normalized = VideoUrlUtils.normalizeUrl(video.url)
            VideoUrlUtils.isValidHttpUrl(normalized) &&
                normalized.lowercase() !in existingUrls
        }.mapIndexed { idx, video ->
            VideoEntity(
                id = UUID.randomUUID().toString(),
                title = video.title.trim().ifBlank { "Vidéo importée ${idx + 1}" }.take(140),
                url = VideoUrlUtils.normalizeUrl(video.url).take(1000),
                platform = video.platform.trim().ifEmpty { "Autre" }.take(40),
                creator = video.creator.trim().take(80),
                genre = video.genre.trim().ifEmpty { "Autre" }.take(40),
                notes = video.notes.trim().take(1000),
                tags = video.tags.map { it.trim().take(32) }.filter { it.isNotEmpty() }.distinct().take(15),
                durationLabel = video.durationLabel.trim().take(20),
                watchStatus = WatchStatus.fromRaw(video.watchStatus).name,
                favorite = video.favorite,
                sortOrder = video.sortOrder.coerceIn(0L, 100_000_000L),
                createdAt = if (video.createdAt > 0L) video.createdAt else now - idx,
                updatedAt = now,
            )
        }
        if (newMeta.isNotEmpty()) dao.upsertMetaItems(newMeta)
        if (newVideos.isNotEmpty()) dao.upsertVideos(newVideos)
        Result.success(newVideos.size to newMeta.size)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun deleteMetaItem(metaId: String): Result<Unit> = runCatchingLocal {
        dao.deleteMetaItemById(metaId)
    }

    suspend fun seedStarterExamples(): Result<Unit> = runCatchingLocal {
        val now = System.currentTimeMillis()
        val examples = listOf(
            VideoEntity(
                id = UUID.randomUUID().toString(),
                title = "Maîtriser le cadrage cinématique au smartphone",
                url = "https://www.youtube.com/watch?v=M7lc1UVf-VE",
                platform = "YouTube",
                creator = "@StudioLumiere",
                genre = "Tutoriel",
                notes = "Astuces de lumière douce, mouvement gimbal et étalonnage chaud pour reels.",
                tags = listOf("vidéo", "tournage", "inspiration"),
                durationLabel = "11:24",
                watchStatus = WatchStatus.TO_WATCH.name,
                favorite = true,
                sortOrder = 0L,
                createdAt = now,
                updatedAt = now,
            ),
            VideoEntity(
                id = UUID.randomUUID().toString(),
                title = "Ramen express en 15 minutes ultra crémeux",
                url = "https://www.tiktok.com/@cuisine_rapide/video/7234567890123456789",
                platform = "TikTok",
                creator = "@cuisine_rapide",
                genre = "Cuisine",
                notes = "Bouillon miso, œuf mollet 6min30, huile de sésame grillée.",
                tags = listOf("rapide", "japon", "à-tester"),
                durationLabel = "0:58",
                watchStatus = WatchStatus.TO_WATCH.name,
                favorite = true,
                sortOrder = 1L,
                createdAt = now - 60_000L,
                updatedAt = now - 60_000L,
            ),
            VideoEntity(
                id = UUID.randomUUID().toString(),
                title = "Carnet visuel : 48h à Kyoto au lever du soleil",
                url = "https://www.instagram.com/reel/C8exampleKyoto/",
                platform = "Instagram",
                creator = "@nomade.frames",
                genre = "Voyage",
                notes = "Adresses café à Higashiyama et points de vue Fushimi Inari tôt le matin.",
                tags = listOf("japon", "voyage", "inspiration"),
                durationLabel = "1:15",
                watchStatus = WatchStatus.WATCHED.name,
                favorite = false,
                sortOrder = 2L,
                createdAt = now - 120_000L,
                updatedAt = now - 120_000L,
            ),
            VideoEntity(
                id = UUID.randomUUID().toString(),
                title = "Routine mobilité 10 min avant de courir",
                url = "https://www.youtube.com/shorts/dQw4w9WgXcQ",
                platform = "YouTube",
                creator = "@RunAtelier",
                genre = "Sport",
                notes = "Hanches, chevilles et posture avant sortie longue.",
                tags = listOf("rapide", "routine", "santé"),
                durationLabel = "10:02",
                watchStatus = WatchStatus.WATCHING.name,
                favorite = false,
                sortOrder = 3L,
                createdAt = now - 180_000L,
                updatedAt = now - 180_000L,
            ),
            VideoEntity(
                id = UUID.randomUUID().toString(),
                title = "Live session Lo-Fi & synthés modulaires",
                url = "https://www.twitch.tv/videos/1987654321",
                platform = "Twitch",
                creator = "@SynthVagues",
                genre = "Musique",
                notes = "Ambiance idéale pour travailler ou lire le soir.",
                tags = listOf("focus", "soirée", "musique"),
                durationLabel = "48:10",
                watchStatus = WatchStatus.TO_WATCH.name,
                favorite = false,
                sortOrder = 4L,
                createdAt = now - 240_000L,
                updatedAt = now - 240_000L,
            ),
            VideoEntity(
                id = UUID.randomUUID().toString(),
                title = "Animations fluides dans les apps mobiles modernes",
                url = "https://vimeo.com/76979871",
                platform = "Vimeo",
                creator = "@MotionCraft",
                genre = "Tech",
                notes = "Courbes spring, transitions partagées et hiérarchie typographique.",
                tags = listOf("design", "apprendre", "ux"),
                durationLabel = "06:45",
                watchStatus = WatchStatus.TO_WATCH.name,
                favorite = true,
                sortOrder = 5L,
                createdAt = now - 300_000L,
                updatedAt = now - 300_000L,
            ),
        )
        val starterTags = listOf(
            "inspiration" to "#FF4D6D",
            "à-tester" to "#F59E0B",
            "japon" to "#0EA5E9",
            "design" to "#8B5CF6",
            "rapide" to "#10B981",
        ).map { (name, hex) ->
            MetaEntity(
                id = UUID.randomUUID().toString(),
                kind = MetaKind.TAG.name,
                name = name,
                colorHex = hex,
                createdAt = now,
                updatedAt = now,
            )
        }
        dao.upsertVideos(examples)
        dao.upsertMetaItems(starterTags)
    }

    private suspend inline fun runCatchingLocal(block: () -> Unit): Result<Unit> = try {
        block()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}
