package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ClipothequeRepository
import com.example.data.DateFilter
import com.example.data.DefaultGenres
import com.example.data.DefaultPlatforms
import com.example.data.FilterState
import com.example.data.LocalPreferencesStore
import com.example.data.MetaItem
import com.example.data.MetaKind
import com.example.data.SavedVideo
import com.example.data.SearchMatchMode
import com.example.data.SearchScope
import com.example.data.SortOption
import com.example.data.UiState
import com.example.data.UserPreferences
import com.example.data.WatchStatus
import com.example.data.userFriendlyFirestoreMessage
import com.example.ui.theme.ColorPalette
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VideoViewMode
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ParsedSearchQuery(
    val positiveTerms: List<String>,
    val excludedTerms: List<String>,
)

fun parseAdvancedQuery(rawQuery: String): ParsedSearchQuery {
    if (rawQuery.isBlank()) return ParsedSearchQuery(emptyList(), emptyList())
    val regex = Regex("""(-?"[^"]+"|\S+)""")
    val positive = mutableListOf<String>()
    val excluded = mutableListOf<String>()
    regex.findAll(rawQuery).forEach { match ->
        val token = match.value.trim()
        when {
            token.startsWith("-") && token.length > 1 -> {
                val cleaned = token.removePrefix("-").trim('"').trim().lowercase()
                if (cleaned.isNotEmpty()) excluded.add(cleaned)
            }
            else -> {
                val cleaned = token.trim('"').trim().lowercase()
                if (cleaned.isNotEmpty()) positive.add(cleaned)
            }
        }
    }
    return ParsedSearchQuery(positive, excluded)
}

fun matchesAdvancedSearch(
    video: SavedVideo,
    parsed: ParsedSearchQuery,
    scope: SearchScope,
    mode: SearchMatchMode,
): Boolean {
    if (parsed.positiveTerms.isEmpty() && parsed.excludedTerms.isEmpty()) return true
    val haystack = when (scope) {
        SearchScope.ALL -> listOf(
            video.title,
            video.notes,
            video.creator,
            video.tags.joinToString(" "),
            video.genre,
            video.platform,
            video.url,
        ).joinToString(" ")
        SearchScope.TITLE -> video.title
        SearchScope.NOTES -> video.notes
        SearchScope.CREATOR -> video.creator
        SearchScope.TAGS -> video.tags.joinToString(" ")
        SearchScope.GENRE -> video.genre
        SearchScope.URL -> video.url
    }.lowercase()

    if (parsed.excludedTerms.any { haystack.contains(it) }) return false
    if (parsed.positiveTerms.isEmpty()) return true

    return when (mode) {
        SearchMatchMode.AND -> parsed.positiveTerms.all { haystack.contains(it) }
        SearchMatchMode.OR -> parsed.positiveTerms.any { haystack.contains(it) }
    }
}

sealed interface SnackbarMessage {
    data class Info(val text: String) : SnackbarMessage
    data class DeletedVideo(val video: SavedVideo) : SnackbarMessage
}

data class LibraryStats(
    val total: Int = 0,
    val toWatch: Int = 0,
    val watching: Int = 0,
    val watched: Int = 0,
    val favorites: Int = 0,
    val topPlatform: String? = null,
    val topGenre: String? = null,
    val platformCounts: Map<String, Int> = emptyMap(),
)

class ClipothequeViewModel(
    private val repository: ClipothequeRepository,
    private val localPrefs: LocalPreferencesStore,
    private val currentUserId: String,
) : ViewModel() {

    private val _events = MutableSharedFlow<SnackbarMessage>(extraBufferCapacity = 8)
    val events: SharedFlow<SnackbarMessage> = _events.asSharedFlow()

    val videosState: StateFlow<UiState<List<SavedVideo>>> = repository.observeVideos(currentUserId)
        .map<List<SavedVideo>, UiState<List<SavedVideo>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(UiState.Error(userFriendlyFirestoreMessage(rootError)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val metaItemsState: StateFlow<UiState<List<MetaItem>>> = repository.observeMetaItems(currentUserId)
        .map<List<MetaItem>, UiState<List<MetaItem>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            emit(UiState.Error(userFriendlyFirestoreMessage(rootError)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val cloudPreferences: StateFlow<UserPreferences?> = repository.observePreferences(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            emit(null)
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = null,
        )

    val recentSearches: StateFlow<List<String>> = localPrefs.recentSearches
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptyList(),
        )

    private val _libraryFilter = MutableStateFlow(FilterState())
    val libraryFilter: StateFlow<FilterState> = _libraryFilter.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.NEWEST)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchScope = MutableStateFlow(SearchScope.ALL)
    val searchScope: StateFlow<SearchScope> = _searchScope.asStateFlow()

    private val _searchMatchMode = MutableStateFlow(SearchMatchMode.AND)
    val searchMatchMode: StateFlow<SearchMatchMode> = _searchMatchMode.asStateFlow()

    private val _searchFilter = MutableStateFlow(FilterState())
    val searchFilter: StateFlow<FilterState> = _searchFilter.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    val allVideos: StateFlow<List<SavedVideo>> = videosState
        .map { if (it is UiState.Success) it.data else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val customMetaItems: StateFlow<List<MetaItem>> = metaItemsState
        .map { if (it is UiState.Success) it.data else emptyList() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val availablePlatforms: StateFlow<List<String>> = combine(allVideos, customMetaItems) { videos, meta ->
        val custom = meta.filter { it.kindEnum == MetaKind.PLATFORM }.map { it.name }
        val fromVideos = videos.map { it.platform }
        (DefaultPlatforms + custom + fromVideos).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DefaultPlatforms)

    val availableGenres: StateFlow<List<String>> = combine(allVideos, customMetaItems) { videos, meta ->
        val custom = meta.filter { it.kindEnum == MetaKind.GENRE }.map { it.name }
        val fromVideos = videos.map { it.genre }
        (DefaultGenres + custom + fromVideos).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), DefaultGenres)

    val availableTags: StateFlow<List<String>> = combine(allVideos, customMetaItems) { videos, meta ->
        val custom = meta.filter { it.kindEnum == MetaKind.TAG }.map { it.name }
        val fromVideos = videos.flatMap { it.tags }
        (custom + fromVideos).map { it.trim() }.filter { it.isNotEmpty() }.distinct().sorted()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val tagColors: StateFlow<Map<String, String>> = customMetaItems.map { meta ->
        meta.filter { it.kindEnum == MetaKind.TAG }
            .associate { it.name.lowercase() to it.colorHex }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val stats: StateFlow<LibraryStats> = allVideos.map { videos ->
        val counts = videos.groupingBy { it.platform }.eachCount()
        val genreCounts = videos.groupingBy { it.genre }.eachCount()
        LibraryStats(
            total = videos.size,
            toWatch = videos.count { it.statusEnum == WatchStatus.TO_WATCH },
            watching = videos.count { it.statusEnum == WatchStatus.WATCHING },
            watched = videos.count { it.statusEnum == WatchStatus.WATCHED },
            favorites = videos.count { it.favorite },
            topPlatform = counts.maxByOrNull { it.value }?.key,
            topGenre = genreCounts.maxByOrNull { it.value }?.key,
            platformCounts = counts,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LibraryStats())

    val filteredLibraryVideos: StateFlow<List<SavedVideo>> = combine(
        allVideos,
        _libraryFilter,
        _sortOption,
    ) { videos, filter, sort ->
        val filtered = applyFilter(videos, filter)
        when (sort) {
            SortOption.NEWEST -> filtered.sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            SortOption.OLDEST -> filtered.sortedBy { it.createdAt ?: Timestamp(0, 0) }
            SortOption.MANUAL -> filtered.sortedWith(
                compareBy<SavedVideo> { it.sortOrder }.thenByDescending { it.createdAt ?: Timestamp(0, 0) },
            )
            SortOption.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
            SortOption.PLATFORM -> filtered.sortedWith(
                compareBy<SavedVideo> { it.platform.lowercase() }.thenBy { it.title.lowercase() },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val searchResults: StateFlow<List<SavedVideo>> = combine(
        allVideos,
        _searchQuery,
        _searchScope,
        _searchMatchMode,
        _searchFilter,
    ) { videos, query, scope, mode, filter ->
        val parsed = parseAdvancedQuery(query)
        applyFilter(videos, filter)
            .filter { matchesAdvancedSearch(it, parsed, scope, mode) }
            .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    init {
        viewModelScope.launch {
            cloudPreferences.collect { prefs ->
                if (prefs != null) {
                    localPrefs.saveAppearance(
                        themeMode = ThemeMode.fromRaw(prefs.themeMode),
                        colorPalette = ColorPalette.fromRaw(prefs.colorPalette),
                        viewMode = VideoViewMode.fromRaw(prefs.viewMode),
                    )
                }
            }
        }
    }

    private fun applyFilter(videos: List<SavedVideo>, filter: FilterState): List<SavedVideo> {
        if (!filter.hasAny) return videos
        return videos.filter { video ->
            val matchPlatform = filter.platforms.isEmpty() || video.platform in filter.platforms
            val matchGenre = filter.genres.isEmpty() || video.genre in filter.genres
            val matchStatus = filter.statuses.isEmpty() || video.statusEnum in filter.statuses
            val matchFavorite = !filter.favoritesOnly || video.favorite
            val matchDate = filter.dateFilter.matches(video.createdAt)
            val matchTags = filter.tags.isEmpty() || filter.tags.all { req ->
                video.tags.any { it.equals(req, ignoreCase = true) }
            }
            matchPlatform && matchGenre && matchStatus && matchFavorite && matchDate && matchTags
        }
    }

    fun updateLibraryFilter(filter: FilterState) {
        _libraryFilter.value = filter
    }

    fun toggleLibraryPlatform(platform: String) {
        _libraryFilter.update { current ->
            val next = if (platform in current.platforms) current.platforms - platform else current.platforms + platform
            current.copy(platforms = next)
        }
    }

    fun toggleLibraryTag(tag: String) {
        _libraryFilter.update { current ->
            val next = if (tag in current.tags) current.tags - tag else current.tags + tag
            current.copy(tags = next)
        }
    }

    fun applySingleFilterFromLists(kind: MetaKind, name: String) {
        _libraryFilter.value = when (kind) {
            MetaKind.TAG -> FilterState(tags = setOf(name))
            MetaKind.GENRE -> FilterState(genres = setOf(name))
            MetaKind.PLATFORM -> FilterState(platforms = setOf(name))
        }
    }

    fun clearLibraryFilters() {
        _libraryFilter.value = FilterState()
    }

    fun setSortOption(option: SortOption) {
        _sortOption.value = option
    }

    fun setSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun commitRecentSearch(query: String) {
        viewModelScope.launch { localPrefs.addRecentSearch(query) }
    }

    fun removeRecentSearch(query: String) {
        viewModelScope.launch { localPrefs.removeRecentSearch(query) }
    }

    fun clearRecentSearches() {
        viewModelScope.launch { localPrefs.clearRecentSearches() }
    }

    fun setSearchScope(scope: SearchScope) {
        _searchScope.value = scope
    }

    fun setSearchMatchMode(mode: SearchMatchMode) {
        _searchMatchMode.value = mode
    }

    fun updateSearchFilter(filter: FilterState) {
        _searchFilter.value = filter
    }

    fun clearSearchAll() {
        _searchQuery.value = ""
        _searchFilter.value = FilterState()
        _searchScope.value = SearchScope.ALL
        _searchMatchMode.value = SearchMatchMode.AND
    }

    fun saveVideo(video: SavedVideo, isEdit: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = if (isEdit) {
                repository.updateVideo(video)
            } else {
                val nextOrder = (allVideos.value.maxOfOrNull { it.sortOrder } ?: -1L) + 1L
                repository.addVideo(video.copy(sortOrder = nextOrder))
            }
            _isBusy.value = false
            result.onSuccess {
                _events.emit(
                    SnackbarMessage.Info(
                        if (isEdit) "Vidéo mise à jour" else "Vidéo ajoutée à votre clipothèque",
                    ),
                )
                onDone()
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(userFriendlyFirestoreMessage(error)))
            }
        }
    }

    fun undoDeleteVideo(video: SavedVideo) {
        viewModelScope.launch {
            repository.addVideo(video).onSuccess {
                _events.emit(SnackbarMessage.Info("Vidéo restaurée"))
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(userFriendlyFirestoreMessage(error)))
            }
        }
    }

    fun deleteVideo(video: SavedVideo) {
        viewModelScope.launch {
            repository.deleteVideo(video.id).onSuccess {
                _events.emit(SnackbarMessage.DeletedVideo(video))
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(userFriendlyFirestoreMessage(error)))
            }
        }
    }

    fun toggleFavorite(video: SavedVideo) {
        viewModelScope.launch {
            repository.toggleFavorite(video.id, !video.favorite).onFailure { error ->
                _events.emit(SnackbarMessage.Info(userFriendlyFirestoreMessage(error)))
            }
        }
    }

    fun cycleWatchStatus(video: SavedVideo) {
        val next = video.statusEnum.next()
        viewModelScope.launch {
            repository.updateWatchStatus(video.id, next).onSuccess {
                _events.emit(SnackbarMessage.Info("Statut : ${next.label}"))
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(userFriendlyFirestoreMessage(error)))
            }
        }
    }

    fun setWatchStatus(video: SavedVideo, status: WatchStatus) {
        viewModelScope.launch {
            repository.updateWatchStatus(video.id, status).onFailure { error ->
                _events.emit(SnackbarMessage.Info(userFriendlyFirestoreMessage(error)))
            }
        }
    }

    fun moveVideo(index: Int, delta: Int) {
        val list = filteredLibraryVideos.value
        val targetIndex = index + delta
        if (index !in list.indices || targetIndex !in list.indices) return
        val first = list[index]
        val second = list[targetIndex]
        val orderA = if (first.sortOrder == second.sortOrder) index.toLong() else first.sortOrder
        val orderB = if (first.sortOrder == second.sortOrder) targetIndex.toLong() else second.sortOrder
        viewModelScope.launch {
            repository.swapVideoOrders(first.id, orderA, second.id, orderB).onFailure { error ->
                _events.emit(SnackbarMessage.Info(userFriendlyFirestoreMessage(error)))
            }
        }
    }

    fun seedStarterExamples() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.seedStarterExamples()
            _isBusy.value = false
            result.onSuccess {
                _events.emit(SnackbarMessage.Info("6 vidéos d'exemple ajoutées"))
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(userFriendlyFirestoreMessage(error)))
            }
        }
    }

    fun addMetaItem(kind: MetaKind, name: String, colorHex: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.addMetaItem(kind, name, colorHex).onSuccess {
                _events.emit(SnackbarMessage.Info("${kind.label} « ${name.trim()} » ajouté"))
                onDone()
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(userFriendlyFirestoreMessage(error)))
            }
        }
    }

    fun updateMetaItem(metaId: String, name: String, colorHex: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            repository.updateMetaItem(metaId, name, colorHex).onSuccess {
                _events.emit(SnackbarMessage.Info("Modification enregistrée"))
                onDone()
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(userFriendlyFirestoreMessage(error)))
            }
        }
    }

    fun deleteMetaItem(item: MetaItem) {
        viewModelScope.launch {
            repository.deleteMetaItem(item.id).onSuccess {
                _events.emit(SnackbarMessage.Info("${item.kindEnum.label} « ${item.name} » supprimé"))
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(userFriendlyFirestoreMessage(error)))
            }
        }
    }

    fun updateAppearance(
        themeMode: ThemeMode,
        colorPalette: ColorPalette,
        viewMode: VideoViewMode,
    ) {
        viewModelScope.launch {
            localPrefs.saveAppearance(themeMode, colorPalette, viewMode)
            val exists = cloudPreferences.value != null
            repository.savePreferences(themeMode, colorPalette, viewMode, exists).onFailure { error ->
                _events.emit(SnackbarMessage.Info(userFriendlyFirestoreMessage(error)))
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
