package com.example.data

import com.example.ui.theme.ColorPalette
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VideoViewMode
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class ClipothequeRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) {
            "Vous devez être connecté avec Google pour accéder à votre vidéothèque."
        }
        return uid
    }

    private fun videosCol(uid: String) =
        db.collection("users").document(uid).collection("videos")

    private fun metaCol(uid: String) =
        db.collection("users").document(uid).collection("collections_meta")

    private fun appearanceDoc(uid: String) =
        db.collection("users").document(uid).collection("preferences").document("appearance")

    fun observeVideos(userId: String): Flow<List<SavedVideo>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/videos"
        emitAll(
            videosCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        SavedVideo::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observeMetaItems(userId: String): Flow<List<MetaItem>> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/collections_meta"
        emitAll(
            metaCol(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        MetaItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                },
        )
    }

    fun observePreferences(userId: String): Flow<UserPreferences?> = flow {
        require(userId.isNotBlank()) { "userId must not be blank" }
        val path = "users/$userId/preferences/appearance"
        emitAll(
            appearanceDoc(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                },
        )
    }

    suspend fun addVideo(video: SavedVideo): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos"
        return try {
            val uid = requireUserId()
            val cleanTitle = video.title.trim().take(140)
            val cleanUrl = VideoUrlUtils.normalizeUrl(video.url).take(1000)
            require(cleanTitle.isNotEmpty()) { "Le titre est obligatoire." }
            require(VideoUrlUtils.isValidHttpUrl(cleanUrl)) { "Le lien URL est invalide." }
            val cleanPlatform = video.platform.trim().ifEmpty { "Autre" }.take(40)
            val cleanGenre = video.genre.trim().ifEmpty { "Autre" }.take(40)
            val cleanTags = video.tags.map { it.trim().take(32) }.filter { it.isNotEmpty() }.distinct().take(15)
            val cleanOrder = video.sortOrder.coerceIn(0L, 100_000_000L)

            val docRef = videosCol(uid).document()
            docPath = docRef.path
            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "url" to cleanUrl,
                "platform" to cleanPlatform,
                "creator" to video.creator.trim().take(80),
                "genre" to cleanGenre,
                "notes" to video.notes.trim().take(1000),
                "tags" to cleanTags,
                "durationLabel" to video.durationLabel.trim().take(20),
                "watchStatus" to WatchStatus.fromRaw(video.watchStatus).name,
                "favorite" to video.favorite,
                "sortOrder" to cleanOrder,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateVideo(video: SavedVideo): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos/${video.id}"
        return try {
            val uid = requireUserId()
            require(video.id.isNotBlank()) { "Identifiant vidéo manquant." }
            val cleanTitle = video.title.trim().take(140)
            val cleanUrl = VideoUrlUtils.normalizeUrl(video.url).take(1000)
            require(cleanTitle.isNotEmpty()) { "Le titre est obligatoire." }
            require(VideoUrlUtils.isValidHttpUrl(cleanUrl)) { "Le lien URL est invalide." }
            val cleanTags = video.tags.map { it.trim().take(32) }.filter { it.isNotEmpty() }.distinct().take(15)

            val docRef = videosCol(uid).document(video.id)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "title" to cleanTitle,
                    "url" to cleanUrl,
                    "platform" to video.platform.trim().ifEmpty { "Autre" }.take(40),
                    "creator" to video.creator.trim().take(80),
                    "genre" to video.genre.trim().ifEmpty { "Autre" }.take(40),
                    "notes" to video.notes.trim().take(1000),
                    "tags" to cleanTags,
                    "durationLabel" to video.durationLabel.trim().take(20),
                    "watchStatus" to WatchStatus.fromRaw(video.watchStatus).name,
                    "favorite" to video.favorite,
                    "sortOrder" to video.sortOrder.coerceIn(0L, 100_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(videoId: String, favorite: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos/$videoId"
        return try {
            val uid = requireUserId()
            val docRef = videosCol(uid).document(videoId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "favorite" to favorite,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateWatchStatus(videoId: String, status: WatchStatus): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos/$videoId"
        return try {
            val uid = requireUserId()
            val docRef = videosCol(uid).document(videoId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "watchStatus" to status.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun swapVideoOrders(firstId: String, firstOrder: Long, secondId: String, secondOrder: Long): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            val refA = videosCol(uid).document(firstId)
            val refB = videosCol(uid).document(secondId)
            docPath = refA.path
            batch.update(
                refA,
                mapOf(
                    "sortOrder" to secondOrder.coerceIn(0L, 100_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.update(
                refB,
                mapOf(
                    "sortOrder" to firstOrder.coerceIn(0L, 100_000_000L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteVideo(videoId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos/$videoId"
        return try {
            val uid = requireUserId()
            val docRef = videosCol(uid).document(videoId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addMetaItem(kind: MetaKind, name: String, colorHex: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/collections_meta"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(40)
            require(cleanName.isNotEmpty()) { "Le nom est obligatoire." }
            val safeHex = if (Regex("^#[0-9A-Fa-f]{6}$").matches(colorHex)) colorHex else "#8B5CF6"
            val docRef = metaCol(uid).document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "kind" to kind.name,
                    "name" to cleanName,
                    "colorHex" to safeHex,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateMetaItem(metaId: String, name: String, colorHex: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/collections_meta/$metaId"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim().take(40)
            require(cleanName.isNotEmpty()) { "Le nom est obligatoire." }
            val safeHex = if (Regex("^#[0-9A-Fa-f]{6}$").matches(colorHex)) colorHex else "#8B5CF6"
            val docRef = metaCol(uid).document(metaId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "name" to cleanName,
                    "colorHex" to safeHex,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMetaItem(metaId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/collections_meta/$metaId"
        return try {
            val uid = requireUserId()
            val docRef = metaCol(uid).document(metaId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun savePreferences(
        themeMode: ThemeMode,
        colorPalette: ColorPalette,
        viewMode: VideoViewMode,
        existsInCloud: Boolean,
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/preferences/appearance"
        return try {
            val uid = requireUserId()
            val docRef = appearanceDoc(uid)
            docPath = docRef.path
            if (existsInCloud) {
                docRef.update(
                    mapOf(
                        "themeMode" to themeMode.name,
                        "colorPalette" to colorPalette.name,
                        "viewMode" to viewMode.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "themeMode" to themeMode.name,
                        "colorPalette" to colorPalette.name,
                        "viewMode" to viewMode.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun seedStarterExamples(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/videos"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            val examples = listOf(
                SavedVideo(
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
                ),
                SavedVideo(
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
                ),
                SavedVideo(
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
                ),
                SavedVideo(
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
                ),
                SavedVideo(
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
                ),
                SavedVideo(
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
                ),
            )
            examples.forEach { video ->
                val ref = videosCol(uid).document()
                docPath = ref.path
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "title" to video.title,
                        "url" to video.url,
                        "platform" to video.platform,
                        "creator" to video.creator,
                        "genre" to video.genre,
                        "notes" to video.notes,
                        "tags" to video.tags,
                        "durationLabel" to video.durationLabel,
                        "watchStatus" to video.watchStatus,
                        "favorite" to video.favorite,
                        "sortOrder" to video.sortOrder,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            val starterTags = listOf(
                "inspiration" to "#FF4D6D",
                "à-tester" to "#F59E0B",
                "japon" to "#0EA5E9",
                "design" to "#8B5CF6",
                "rapide" to "#10B981",
            )
            starterTags.forEach { (name, hex) ->
                val ref = metaCol(uid).document()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "kind" to MetaKind.TAG.name,
                        "name" to name,
                        "colorHex" to hex,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    ),
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
