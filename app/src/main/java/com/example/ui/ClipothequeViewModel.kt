package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ClipothequeRepository
import com.example.data.DateFilter
import com.example.data.DefaultGenres
import com.example.data.DefaultPlatforms
import com.example.data.FilterState
import com.example.data.LibraryBackupCodec
import com.example.data.LocalPreferencesStore
import com.example.data.MetaItem
import com.example.data.MetaKind
import com.example.data.SavedVideo
import com.example.data.SearchMatchMode
import com.example.data.SearchScope
import com.example.data.SmartCategorySuggester
import com.example.data.SortOption
import com.example.data.UiState
import com.example.data.WatchStatus
import com.example.ui.theme.ColorPalette
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VideoViewMode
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
import kotlinx.coroutines.flow.first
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
    val categoryCounts: Map<String, Int> = emptyMap(),
    val toWatchDurationLabel: String = "",
)

class ClipothequeViewModel(
    private val repository: ClipothequeRepository,
    private val localPrefs: LocalPreferencesStore,
) : ViewModel() {

    private val _events = MutableSharedFlow<SnackbarMessage>(extraBufferCapacity = 8)
    val events: SharedFlow<SnackbarMessage> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            if (!localPrefs.categoriesSeeded.first()) {
                val existingGenres = repository.observeVideos().first().map { it.genre }
                repository.ensureStarterCategories(existingGenres)
                localPrefs.markCategoriesSeeded()
            }
        }
    }

    val videosState: StateFlow<UiState<List<SavedVideo>>> = repository.observeVideos()
        .map<List<SavedVideo>, UiState<List<SavedVideo>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(UiState.Error(localErrorMessage(error)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
        )

    val metaItemsState: StateFlow<UiState<List<MetaItem>>> = repository.observeMetaItems()
        .map<List<MetaItem>, UiState<List<MetaItem>>> { UiState.Success(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            emit(UiState.Error(localErrorMessage(error)))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading,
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

    val categoryMetaItems: StateFlow<List<MetaItem>> = customMetaItems.map { meta ->
        meta.filter { it.kindEnum == MetaKind.GENRE }.sortedBy { it.name.lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

    val availableGenres: StateFlow<List<String>> = combine(
        allVideos,
        metaItemsState,
    ) { videos, metaState ->
        val storedCategories = if (metaState is UiState.Success) {
            metaState.data
                .filter { it.kindEnum == MetaKind.GENRE }
                .sortedBy { it.name.lowercase() }
                .map { it.name }
        } else {
            DefaultGenres
        }
        val fromVideos = videos.map { it.genre }
        (storedCategories + fromVideos)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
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

    val categoryColors: StateFlow<Map<String, String>> = customMetaItems.map { meta ->
        meta.filter { it.kindEnum == MetaKind.GENRE }
            .associate { it.name.lowercase() to it.colorHex }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyMap())

    val stats: StateFlow<LibraryStats> = allVideos.map { videos ->
        val counts = videos.groupingBy { it.platform }.eachCount()
        val genreCounts = videos.groupingBy { it.genre }.eachCount()
        val toWatchSeconds = videos
            .filter { it.statusEnum == WatchStatus.TO_WATCH }
            .sumOf { SmartCategorySuggester.parseDurationSeconds(it.durationLabel) ?: 0 }
        LibraryStats(
            total = videos.size,
            toWatch = videos.count { it.statusEnum == WatchStatus.TO_WATCH },
            watching = videos.count { it.statusEnum == WatchStatus.WATCHING },
            watched = videos.count { it.statusEnum == WatchStatus.WATCHED },
            favorites = videos.count { it.favorite },
            topPlatform = counts.maxByOrNull { it.value }?.key,
            topGenre = genreCounts.maxByOrNull { it.value }?.key,
            platformCounts = counts,
            categoryCounts = genreCounts,
            toWatchDurationLabel = SmartCategorySuggester.formatTotalDuration(toWatchSeconds),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LibraryStats())

    val filteredLibraryVideos: StateFlow<List<SavedVideo>> = combine(
        allVideos,
        _libraryFilter,
        _sortOption,
    ) { videos, filter, sort ->
        val filtered = applyFilter(videos, filter)
        when (sort) {
            SortOption.NEWEST -> filtered.sortedByDescending { it.createdAt }
            SortOption.OLDEST -> filtered.sortedBy { it.createdAt }
            SortOption.MANUAL -> filtered.sortedWith(
                compareBy<SavedVideo> { it.sortOrder }.thenByDescending { it.createdAt },
            )
            SortOption.GENRE -> filtered.sortedWith(
                compareBy<SavedVideo> { it.genre.lowercase() }.thenBy { it.title.lowercase() },
            )
            SortOption.FAVORITES -> filtered.sortedWith(
                compareByDescending<SavedVideo> { it.favorite }.thenByDescending { it.createdAt },
            )
            SortOption.DURATION_SHORT -> filtered.sortedWith(
                compareBy<SavedVideo> { SmartCategorySuggester.parseDurationSeconds(it.durationLabel) ?: Int.MAX_VALUE }
                    .thenByDescending { it.createdAt },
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
            .sortedByDescending { it.createdAt }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), emptyList())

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

    fun toggleLibraryGenre(genre: String) {
        _libraryFilter.update { current ->
            val next = if (genre in current.genres) current.genres - genre else current.genres + genre
            current.copy(genres = next)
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

    fun nextVideoTitle(): String {
        val videos = allVideos.value
        val maxNumbered = videos.mapNotNull { video ->
            NUMBERED_TITLE_REGEX.matchEntire(video.title.trim())
                ?.groupValues?.getOrNull(1)
                ?.toIntOrNull()
        }.maxOrNull() ?: 0
        val nextNumber = maxOf(videos.size, maxNumbered) + 1
        return "Vidéo $nextNumber"
    }

    fun saveVideo(video: SavedVideo, isEdit: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val finalVideo = if (video.title.isBlank()) {
                video.copy(title = nextVideoTitle())
            } else {
                video
            }
            val result = if (isEdit) {
                repository.updateVideo(finalVideo)
            } else {
                val nextOrder = (allVideos.value.maxOfOrNull { it.sortOrder } ?: -1L) + 1L
                repository.addVideo(finalVideo.copy(sortOrder = nextOrder))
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
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
            }
        }
    }

    fun undoDeleteVideo(video: SavedVideo) {
        viewModelScope.launch {
            repository.addVideo(video).onSuccess {
                _events.emit(SnackbarMessage.Info("Vidéo restaurée"))
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
            }
        }
    }

    fun deleteVideo(video: SavedVideo) {
        viewModelScope.launch {
            repository.deleteVideo(video.id).onSuccess {
                _events.emit(SnackbarMessage.DeletedVideo(video))
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
            }
        }
    }

    fun toggleFavorite(video: SavedVideo) {
        viewModelScope.launch {
            repository.toggleFavorite(video.id, !video.favorite).onFailure { error ->
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
            }
        }
    }

    fun cycleWatchStatus(video: SavedVideo) {
        val next = video.statusEnum.next()
        viewModelScope.launch {
            repository.updateWatchStatus(video.id, next).onSuccess {
                _events.emit(SnackbarMessage.Info("Statut : ${next.label}"))
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
            }
        }
    }

    fun setWatchStatus(video: SavedVideo, status: WatchStatus) {
        viewModelScope.launch {
            repository.updateWatchStatus(video.id, status).onFailure { error ->
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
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
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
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
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
            }
        }
    }

    fun addMetaItem(kind: MetaKind, name: String, colorHex: String, onDone: () -> Unit = {}) {
        val clean = name.trim()
        val duplicate = customMetaItems.value.any {
            it.kindEnum == kind && it.name.equals(clean, ignoreCase = true)
        }
        if (duplicate) {
            _events.tryEmit(SnackbarMessage.Info("${kind.label} « $clean » existe déjà"))
            return
        }
        viewModelScope.launch {
            repository.addMetaItem(kind, clean, colorHex).onSuccess {
                _events.emit(SnackbarMessage.Info("${kind.label} « $clean » ajouté(e)"))
                onDone()
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
            }
        }
    }

    fun addCategory(name: String, colorHex: String, onDone: () -> Unit = {}) {
        addMetaItem(MetaKind.GENRE, name, colorHex, onDone)
    }

    fun updateMetaItem(metaId: String, name: String, colorHex: String, onDone: () -> Unit = {}) {
        val existing = customMetaItems.value.firstOrNull { it.id == metaId }
        viewModelScope.launch {
            val result = if (existing?.kindEnum == MetaKind.GENRE) {
                repository.updateCategory(metaId, existing.name, name, colorHex)
            } else {
                repository.updateMetaItem(metaId, name, colorHex)
            }
            result.onSuccess {
                val clean = name.trim()
                if (existing?.kindEnum == MetaKind.GENRE && !existing.name.equals(clean, ignoreCase = false)) {
                    _libraryFilter.update { current ->
                        if (existing.name in current.genres) {
                            current.copy(genres = (current.genres - existing.name) + clean)
                        } else current
                    }
                }
                _events.emit(SnackbarMessage.Info("Modification enregistrée"))
                onDone()
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
            }
        }
    }

    fun updateCategory(item: MetaItem, newName: String, colorHex: String, onDone: () -> Unit = {}) {
        updateMetaItem(item.id, newName, colorHex, onDone)
    }

    fun deleteMetaItem(item: MetaItem) {
        viewModelScope.launch {
            repository.deleteMetaItem(item.id).onSuccess {
                _events.emit(SnackbarMessage.Info("${item.kindEnum.label} « ${item.name} » supprimé(e)"))
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
            }
        }
    }

    fun deleteCategory(item: MetaItem, moveVideosTo: String = "Autre") {
        viewModelScope.launch {
            repository.deleteCategory(item, moveVideosTo).onSuccess {
                _libraryFilter.update { current ->
                    current.copy(genres = current.genres - item.name)
                }
                _events.emit(SnackbarMessage.Info("Catégorie « ${item.name} » supprimée"))
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
            }
        }
    }

    fun moveVideoToCategory(video: SavedVideo, categoryName: String) {
        if (video.genre.equals(categoryName, ignoreCase = false)) return
        viewModelScope.launch {
            repository.assignVideoCategory(video.id, categoryName).onSuccess {
                _events.emit(SnackbarMessage.Info("Classée dans « $categoryName »"))
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
            }
        }
    }

    fun bulkAssignToCategory(categoryName: String, videoIds: List<String>) {
        if (videoIds.isEmpty()) return
        viewModelScope.launch {
            repository.assignVideosToCategory(videoIds, categoryName).onSuccess {
                _events.emit(
                    SnackbarMessage.Info("${videoIds.size} vidéo(s) déplacée(s) dans « $categoryName »"),
                )
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
            }
        }
    }

    fun buildCategoryShareText(categoryName: String): String {
        val videos = allVideos.value.filter { it.genre.equals(categoryName, ignoreCase = true) }
        return SmartCategorySuggester.formatCategoryShareText(categoryName, videos)
    }

    fun exportBackupJson(): String =
        LibraryBackupCodec.exportJson(allVideos.value, customMetaItems.value)

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val parsed = LibraryBackupCodec.parseJson(rawJson)
            if (parsed.isFailure) {
                _isBusy.value = false
                _events.emit(SnackbarMessage.Info("Fichier de sauvegarde invalide."))
                return@launch
            }
            val payload = parsed.getOrThrow()
            val existingUrls = allVideos.value.map { it.url.trim().lowercase() }.toSet()
            val existingMetaKeys = customMetaItems.value
                .map { "${it.kindEnum.name}:${it.name.trim().lowercase()}" }
                .toSet()
            val result = repository.importBackupData(
                videos = payload.videos,
                metaItems = payload.metaItems,
                existingUrls = existingUrls,
                existingMetaKeys = existingMetaKeys,
            )
            _isBusy.value = false
            result.onSuccess { (videoCount, metaCount) ->
                val message = if (videoCount == 0 && metaCount == 0) {
                    "Tout est déjà à jour (aucun doublon ajouté)"
                } else {
                    "Import réussi : $videoCount vidéo(s) et $metaCount élément(s)"
                }
                _events.emit(SnackbarMessage.Info(message))
            }.onFailure { error ->
                _events.emit(SnackbarMessage.Info(localErrorMessage(error)))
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
        }
    }

    private fun localErrorMessage(error: Throwable): String =
        error.message?.takeIf { it.isNotBlank() } ?: "Une erreur locale est survenue."

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
        val NUMBERED_TITLE_REGEX = Regex("^Vidéo\\s+(\\d+)$", RegexOption.IGNORE_CASE)
    }
}
