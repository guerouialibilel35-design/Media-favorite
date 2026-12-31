package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.CachedAppearance
import com.example.data.ClipothequeRepository
import com.example.data.LocalDatabase
import com.example.data.LocalPreferencesStore
import com.example.data.SavedVideo
import com.example.data.SearchScope
import com.example.data.VideoUrlUtils
import com.example.data.WatchStatus
import com.example.ui.ClipothequeViewModel
import com.example.ui.SnackbarMessage
import com.example.ui.components.AddEditVideoSheet
import com.example.ui.components.FilterSheet
import com.example.ui.components.MetaEditorDialog
import com.example.ui.components.QuickCategoryPickerDialog
import com.example.ui.components.SurpriseVideoDialog
import com.example.ui.screens.AppearanceScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ManageListsScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.ClipothequeTheme
import com.example.ui.theme.PresetTagHexColors
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VideoViewMode
import com.example.util.configureAppCheck

private enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    LIBRARY("Biblio", Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
    SEARCH("Recherche", Icons.Rounded.Search, Icons.Outlined.Search),
    LISTS("Catégories", Icons.Rounded.Category, Icons.Outlined.Category),
    THEMES("Thèmes", Icons.Rounded.Palette, Icons.Outlined.Palette),
}

private data class SharedVideoPayload(
    val url: String,
    val title: String? = null,
)

class MainActivity : ComponentActivity() {
    private var incomingShared = mutableStateOf<SharedVideoPayload?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI, ViewModels, or AI calls
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        incomingShared.value = extractSharedPayload(intent)

        setContent {
            val context = LocalContext.current
            val localPrefs = remember(context) { LocalPreferencesStore(context) }
            val appearance by localPrefs.appearance.collectAsStateWithLifecycle(
                initialValue = CachedAppearance(),
            )
            ClipothequeTheme(
                themeMode = appearance.themeMode,
                colorPalette = appearance.colorPalette,
            ) {
                ClipothequeApp(
                    localPrefs = localPrefs,
                    appearance = appearance,
                    sharedPayload = incomingShared.value,
                    onConsumeShared = { incomingShared.value = null },
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedPayload(intent)?.let { incomingShared.value = it }
    }

    private fun extractSharedPayload(intent: android.content.Intent?): SharedVideoPayload? {
        if (intent?.action != android.content.Intent.ACTION_SEND || intent.type != "text/plain") {
            return null
        }
        val text = intent.getStringExtra(android.content.Intent.EXTRA_TEXT).orEmpty()
        val url = VideoUrlUtils.extractFirstUrl(text) ?: text.trim().takeIf { it.isNotEmpty() } ?: return null
        val subject = intent.getStringExtra(android.content.Intent.EXTRA_SUBJECT)
            ?.trim()
            ?.takeIf { it.isNotBlank() && !it.startsWith("http", ignoreCase = true) }
        val textWithoutUrl = text.replace(url, "").trim()
            .trim('"', '\'', '-', '—', '–', ':', ' ')
            .takeIf { it.length >= 3 && !it.startsWith("http", ignoreCase = true) }
        return SharedVideoPayload(
            url = url,
            title = (subject ?: textWithoutUrl)?.take(140),
        )
    }
}

@Composable
private fun ClipothequeApp(
    localPrefs: LocalPreferencesStore,
    appearance: CachedAppearance,
    sharedPayload: SharedVideoPayload?,
    onConsumeShared: () -> Unit,
) {
    val viewModel: ClipothequeViewModel = viewModel(
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val db = LocalDatabase.getInstance(app)
                ClipothequeViewModel(
                    repository = ClipothequeRepository(db.clipothequeDao()),
                    localPrefs = localPrefs,
                )
            }
        },
    )

    val videosState by viewModel.videosState.collectAsStateWithLifecycle()
    val allVideos by viewModel.allVideos.collectAsStateWithLifecycle()
    val filteredLibraryVideos by viewModel.filteredLibraryVideos.collectAsStateWithLifecycle()
    val metaItems by viewModel.customMetaItems.collectAsStateWithLifecycle()
    val availablePlatforms by viewModel.availablePlatforms.collectAsStateWithLifecycle()
    val availableGenres by viewModel.availableGenres.collectAsStateWithLifecycle()
    val availableTags by viewModel.availableTags.collectAsStateWithLifecycle()
    val tagColors by viewModel.tagColors.collectAsStateWithLifecycle()
    val categoryColors by viewModel.categoryColors.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val libraryFilter by viewModel.libraryFilter.collectAsStateWithLifecycle()
    val sortOption by viewModel.sortOption.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchScope by viewModel.searchScope.collectAsStateWithLifecycle()
    val searchMatchMode by viewModel.searchMatchMode.collectAsStateWithLifecycle()
    val searchFilter by viewModel.searchFilter.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val pagerState = rememberPagerState(
        initialPage = AppTab.LIBRARY.ordinal,
        pageCount = { AppTab.entries.size },
    )
    val currentTab = AppTab.entries[pagerState.currentPage]
    val navigateToTab: (AppTab) -> Unit = { tab ->
        coroutineScope.launch {
            pagerState.animateScrollToPage(tab.ordinal)
        }
    }
    var showAddEditSheet by remember { mutableStateOf(false) }
    var editingVideo by remember { mutableStateOf<SavedVideo?>(null) }
    var prefillUrl by remember { mutableStateOf<String?>(null) }
    var prefillTitle by remember { mutableStateOf<String?>(null) }
    var showLibraryFilterSheet by remember { mutableStateOf(false) }
    var showSearchFilterSheet by remember { mutableStateOf(false) }
    var showSurpriseDialog by remember { mutableStateOf(false) }
    var pickingCategoryVideo by remember { mutableStateOf<SavedVideo?>(null) }
    var showQuickAddCategoryDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(sharedPayload) {
        if (sharedPayload != null) {
            editingVideo = null
            prefillUrl = sharedPayload.url
            prefillTitle = sharedPayload.title
            showAddEditSheet = true
            onConsumeShared()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is SnackbarMessage.Info -> snackbarHostState.showSnackbar(event.text)
                is SnackbarMessage.DeletedVideo -> {
                    val result = snackbarHostState.showSnackbar(
                        message = "Vidéo supprimée",
                        actionLabel = "Annuler",
                        duration = SnackbarDuration.Short,
                    )
                    if (result == SnackbarResult.ActionPerformed) {
                        viewModel.undoDeleteVideo(event.video)
                    }
                }
            }
        }
    }

    BackHandler(enabled = currentTab != AppTab.LIBRARY) {
        navigateToTab(AppTab.LIBRARY)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (currentTab == AppTab.LIBRARY || currentTab == AppTab.SEARCH) {
                    FloatingActionButton(
                        onClick = {
                            editingVideo = null
                            prefillUrl = null
                            showAddEditSheet = true
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.testTag("fab_add_video"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Ajouter une vidéo")
                    }
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        windowInsets = WindowInsets.navigationBars,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
                    ) {
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateToTab(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label,
                                    )
                                },
                                label = { Text(tab.label) },
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { page ->
                        when (AppTab.entries[page]) {
                            AppTab.LIBRARY -> LibraryScreen(
                                videosState = videosState,
                                filteredVideos = filteredLibraryVideos,
                                stats = stats,
                                filter = libraryFilter,
                                sortOption = sortOption,
                                viewMode = appearance.viewMode,
                                themeMode = appearance.themeMode,
                                availablePlatforms = availablePlatforms,
                                availableGenres = availableGenres,
                                categoryColors = categoryColors,
                                tagColors = tagColors,
                                isBusy = isBusy,
                                onToggleTheme = {
                                    val next = if (appearance.themeMode == ThemeMode.LIGHT) ThemeMode.DARK else ThemeMode.LIGHT
                                    viewModel.updateAppearance(next, appearance.colorPalette, appearance.viewMode)
                                },
                                onCycleViewMode = {
                                    val next = when (appearance.viewMode) {
                                        VideoViewMode.CARDS -> VideoViewMode.COMPACT
                                        VideoViewMode.COMPACT -> VideoViewMode.GRID
                                        VideoViewMode.GRID -> VideoViewMode.CARDS
                                    }
                                    viewModel.updateAppearance(appearance.themeMode, appearance.colorPalette, next)
                                },
                                onSelectSort = viewModel::setSortOption,
                                onOpenFilters = { showLibraryFilterSheet = true },
                                onTogglePlatform = viewModel::toggleLibraryPlatform,
                                onToggleGenre = viewModel::toggleLibraryGenre,
                                onToggleTag = viewModel::toggleLibraryTag,
                                onQuickAddCategory = { showQuickAddCategoryDialog = true },
                                onSurpriseClick = { showSurpriseDialog = true },
                                onPickVideoCategory = { pickingCategoryVideo = it },
                                onUpdateFilter = viewModel::updateLibraryFilter,
                                onClearFilters = viewModel::clearLibraryFilters,
                                onAddClick = {
                                    editingVideo = null
                                    prefillUrl = null
                                    showAddEditSheet = true
                                },
                                onEditVideo = { video ->
                                    editingVideo = video
                                    prefillUrl = null
                                    showAddEditSheet = true
                                },
                                onDeleteVideo = viewModel::deleteVideo,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onCycleStatus = viewModel::cycleWatchStatus,
                                onMoveVideo = viewModel::moveVideo,
                                onSeedExamples = viewModel::seedStarterExamples,
                            )

                            AppTab.SEARCH -> SearchScreen(
                                query = searchQuery,
                                scope = searchScope,
                                matchMode = searchMatchMode,
                                filter = searchFilter,
                                results = searchResults,
                                recentSearches = recentSearches,
                                tagColors = tagColors,
                                onQueryChange = viewModel::setSearchQuery,
                                onCommitSearch = viewModel::commitRecentSearch,
                                onRemoveRecent = viewModel::removeRecentSearch,
                                onClearRecent = viewModel::clearRecentSearches,
                                onScopeChange = viewModel::setSearchScope,
                                onMatchModeChange = viewModel::setSearchMatchMode,
                                onOpenFilters = { showSearchFilterSheet = true },
                                onClearAll = viewModel::clearSearchAll,
                                onToggleFavorite = viewModel::toggleFavorite,
                                onCycleStatus = viewModel::cycleWatchStatus,
                                onEditVideo = { video ->
                                    editingVideo = video
                                    prefillUrl = null
                                    showAddEditSheet = true
                                },
                                onDeleteVideo = viewModel::deleteVideo,
                                onTagClick = { viewModel.setSearchScope(com.example.data.SearchScope.TAGS) },
                            )

                            AppTab.LISTS -> ManageListsScreen(
                                allVideos = allVideos,
                                metaItems = metaItems,
                                availableGenres = availableGenres,
                                onAddMeta = viewModel::addMetaItem,
                                onUpdateMeta = viewModel::updateMetaItem,
                                onDeleteMeta = viewModel::deleteMetaItem,
                                onDeleteCategory = viewModel::deleteCategory,
                                onBulkAssignCategory = viewModel::bulkAssignToCategory,
                                onShareCategory = { categoryName ->
                                    val shareText = viewModel.buildCategoryShareText(categoryName)
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Clipothèque — $categoryName")
                                        putExtra(Intent.EXTRA_TEXT, shareText)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, "Partager la catégorie $categoryName"),
                                    )
                                },
                                onFilterInLibrary = { kind, name ->
                                    viewModel.applySingleFilterFromLists(kind, name)
                                    navigateToTab(AppTab.LIBRARY)
                                },
                            )

                            AppTab.THEMES -> AppearanceScreen(
                                themeMode = appearance.themeMode,
                                colorPalette = appearance.colorPalette,
                                viewMode = appearance.viewMode,
                                stats = stats,
                                categoryColors = categoryColors,
                                onExportBackupJson = viewModel::exportBackupJson,
                                onImportBackupJson = viewModel::importBackupJson,
                                onSelectThemeMode = { mode ->
                                    viewModel.updateAppearance(mode, appearance.colorPalette, appearance.viewMode)
                                },
                                onSelectColorPalette = { palette ->
                                    viewModel.updateAppearance(appearance.themeMode, palette, appearance.viewMode)
                                },
                                onSelectViewMode = { vm ->
                                    viewModel.updateAppearance(appearance.themeMode, appearance.colorPalette, vm)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddEditSheet) {
        val suggestedFallbackTitle = remember(allVideos, editingVideo) {
            editingVideo?.title?.takeIf { it.isNotBlank() } ?: viewModel.nextVideoTitle()
        }
        AddEditVideoSheet(
            initialVideo = editingVideo,
            prefillUrl = prefillUrl,
            prefillTitle = prefillTitle,
            suggestedFallbackTitle = suggestedFallbackTitle,
            availablePlatforms = availablePlatforms,
            availableGenres = availableGenres,
            availableTags = availableTags,
            categoryColors = categoryColors,
            isBusy = isBusy,
            onDismiss = {
                showAddEditSheet = false
                editingVideo = null
                prefillUrl = null
                prefillTitle = null
            },
            onSave = { video ->
                viewModel.saveVideo(video, isEdit = editingVideo != null) {
                    showAddEditSheet = false
                    editingVideo = null
                    prefillUrl = null
                    prefillTitle = null
                }
            },
            onDelete = editingVideo?.let { videoToDelete ->
                {
                    viewModel.deleteVideo(videoToDelete)
                    showAddEditSheet = false
                    editingVideo = null
                    prefillUrl = null
                    prefillTitle = null
                }
            },
            onOpenAiSettings = {
                showAddEditSheet = false
                editingVideo = null
                prefillUrl = null
                prefillTitle = null
                navigateToTab(AppTab.THEMES)
            },
        )
    }

    if (showLibraryFilterSheet) {
        FilterSheet(
            currentFilter = libraryFilter,
            availablePlatforms = availablePlatforms,
            availableGenres = availableGenres,
            availableTags = availableTags,
            onDismiss = { showLibraryFilterSheet = false },
            onApply = viewModel::updateLibraryFilter,
        )
    }

    if (showSearchFilterSheet) {
        FilterSheet(
            currentFilter = searchFilter,
            availablePlatforms = availablePlatforms,
            availableGenres = availableGenres,
            availableTags = availableTags,
            onDismiss = { showSearchFilterSheet = false },
            onApply = viewModel::updateSearchFilter,
        )
    }

    if (showSurpriseDialog) {
        SurpriseVideoDialog(
            candidates = filteredLibraryVideos.ifEmpty { allVideos },
            categoryColors = categoryColors,
            onDismiss = { showSurpriseDialog = false },
            onMarkWatched = { video -> viewModel.setWatchStatus(video, WatchStatus.WATCHED) },
        )
    }

    pickingCategoryVideo?.let { video ->
        QuickCategoryPickerDialog(
            video = video,
            categories = availableGenres,
            categoryColors = categoryColors,
            categoryCounts = stats.categoryCounts,
            onSelectCategory = { cat -> viewModel.moveVideoToCategory(video, cat) },
            onCreateCategory = { name, hex -> viewModel.addCategory(name, hex) },
            onDismiss = { pickingCategoryVideo = null },
        )
    }

    if (showQuickAddCategoryDialog) {
        MetaEditorDialog(
            title = "Nouvelle catégorie",
            initialName = "",
            initialHex = PresetTagHexColors.random(),
            onDismiss = { showQuickAddCategoryDialog = false },
            onConfirm = { name, hex ->
                viewModel.addCategory(name, hex) { showQuickAddCategoryDialog = false }
            },
        )
    }
}
