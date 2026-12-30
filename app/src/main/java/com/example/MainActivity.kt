package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Sell
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sell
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.attemptAutoSignIn
import com.example.auth.signOut
import com.example.data.CachedAppearance
import com.example.data.ClipothequeRepository
import com.example.data.LocalPreferencesStore
import com.example.data.SavedVideo
import com.example.data.SearchScope
import com.example.data.VideoUrlUtils
import com.example.ui.ClipothequeViewModel
import com.example.ui.SnackbarMessage
import com.example.ui.components.AddEditVideoSheet
import com.example.ui.components.FilterSheet
import com.example.ui.screens.AppearanceScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ManageListsScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.ClipothequeTheme
import com.example.ui.theme.ColorPalette
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VideoViewMode
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    LIBRARY("Biblio", Icons.Rounded.VideoLibrary, Icons.Outlined.VideoLibrary),
    SEARCH("Recherche", Icons.Rounded.Search, Icons.Outlined.Search),
    LISTS("Tags", Icons.Rounded.Sell, Icons.Outlined.Sell),
    THEMES("Thèmes", Icons.Rounded.Palette, Icons.Outlined.Palette),
}

class MainActivity : ComponentActivity() {
    private var incomingSharedUrl = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        incomingSharedUrl.value = extractSharedUrl(intent)

        setContent {
            val context = LocalContext.current
            val localPrefs = remember(context) { LocalPreferencesStore(context) }
            val appearance by localPrefs.appearance.collectAsStateWithLifecycle(
                initialValue = CachedAppearance(),
            )
            val scope = rememberCoroutineScope()

            ClipothequeTheme(
                themeMode = appearance.themeMode,
                colorPalette = appearance.colorPalette,
            ) {
                AppRoot(
                    localPrefs = localPrefs,
                    appearance = appearance,
                    sharedUrl = incomingSharedUrl.value,
                    onConsumeSharedUrl = { incomingSharedUrl.value = null },
                    onQuickToggleTheme = {
                        val nextMode = if (appearance.themeMode == ThemeMode.LIGHT) {
                            ThemeMode.DARK
                        } else {
                            ThemeMode.LIGHT
                        }
                        scope.launch {
                            localPrefs.saveAppearance(
                                nextMode,
                                appearance.colorPalette,
                                appearance.viewMode,
                            )
                        }
                    },
                )
            }
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractSharedUrl(intent)?.let { incomingSharedUrl.value = it }
    }

    private fun extractSharedUrl(intent: android.content.Intent?): String? {
        if (intent?.action == android.content.Intent.ACTION_SEND && intent.type == "text/plain") {
            val text = intent.getStringExtra(android.content.Intent.EXTRA_TEXT)
            return VideoUrlUtils.extractFirstUrl(text) ?: text?.trim()?.takeIf { it.isNotEmpty() }
        }
        return null
    }
}

@Composable
private fun AppRoot(
    localPrefs: LocalPreferencesStore,
    appearance: CachedAppearance,
    sharedUrl: String?,
    onConsumeSharedUrl: () -> Unit,
    onQuickToggleTheme: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    LaunchedEffect(Unit) {
        attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
            onUnauthenticated = {},
            scope = scope,
        )
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            themeMode = appearance.themeMode,
            onToggleTheme = onQuickToggleTheme,
            onAuthSuccess = { currentUser = Firebase.auth.currentUser },
        )
    } else {
        val uid = user.uid
        key(uid) {
            ClipothequeAuthenticatedApp(
                currentUserId = uid,
                userEmail = user.email,
                localPrefs = localPrefs,
                appearance = appearance,
                sharedUrl = sharedUrl,
                onConsumeSharedUrl = onConsumeSharedUrl,
                onSignOut = {
                    signOut(credentialManager, scope) {
                        currentUser = null
                    }
                },
            )
        }
    }
}

@Composable
private fun ClipothequeAuthenticatedApp(
    currentUserId: String,
    userEmail: String?,
    localPrefs: LocalPreferencesStore,
    appearance: CachedAppearance,
    sharedUrl: String?,
    onConsumeSharedUrl: () -> Unit,
    onSignOut: () -> Unit,
) {
    val viewModel: ClipothequeViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ClipothequeViewModel(
                    repository = ClipothequeRepository(db),
                    localPrefs = localPrefs,
                    currentUserId = currentUserId,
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

    var currentTab by remember { mutableStateOf(AppTab.LIBRARY) }
    var showAddEditSheet by remember { mutableStateOf(false) }
    var editingVideo by remember { mutableStateOf<SavedVideo?>(null) }
    var prefillUrl by remember { mutableStateOf<String?>(null) }
    var showLibraryFilterSheet by remember { mutableStateOf(false) }
    var showSearchFilterSheet by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(sharedUrl) {
        if (!sharedUrl.isNullOrBlank()) {
            editingVideo = null
            prefillUrl = sharedUrl
            showAddEditSheet = true
            onConsumeSharedUrl()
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
        currentTab = AppTab.LIBRARY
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
                                onClick = { currentTab = tab },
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
                                onClick = { currentTab = tab },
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
                    Crossfade(targetState = currentTab, label = "tab_fade") { tab ->
                        when (tab) {
                            AppTab.LIBRARY -> LibraryScreen(
                                videosState = videosState,
                                filteredVideos = filteredLibraryVideos,
                                stats = stats,
                                filter = libraryFilter,
                                sortOption = sortOption,
                                viewMode = appearance.viewMode,
                                themeMode = appearance.themeMode,
                                availablePlatforms = availablePlatforms,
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
                                onToggleTag = viewModel::toggleLibraryTag,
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
                                onAddMeta = viewModel::addMetaItem,
                                onUpdateMeta = viewModel::updateMetaItem,
                                onDeleteMeta = viewModel::deleteMetaItem,
                                onFilterInLibrary = { kind, name ->
                                    viewModel.applySingleFilterFromLists(kind, name)
                                    currentTab = AppTab.LIBRARY
                                },
                            )

                            AppTab.THEMES -> AppearanceScreen(
                                themeMode = appearance.themeMode,
                                colorPalette = appearance.colorPalette,
                                viewMode = appearance.viewMode,
                                stats = stats,
                                userEmail = userEmail,
                                onSelectThemeMode = { mode ->
                                    viewModel.updateAppearance(mode, appearance.colorPalette, appearance.viewMode)
                                },
                                onSelectColorPalette = { palette ->
                                    viewModel.updateAppearance(appearance.themeMode, palette, appearance.viewMode)
                                },
                                onSelectViewMode = { vm ->
                                    viewModel.updateAppearance(appearance.themeMode, appearance.colorPalette, vm)
                                },
                                onSignOut = onSignOut,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddEditSheet) {
        AddEditVideoSheet(
            initialVideo = editingVideo,
            prefillUrl = prefillUrl,
            availablePlatforms = availablePlatforms,
            availableGenres = availableGenres,
            availableTags = availableTags,
            isBusy = isBusy,
            onDismiss = {
                showAddEditSheet = false
                editingVideo = null
                prefillUrl = null
            },
            onSave = { video ->
                viewModel.saveVideo(video, isEdit = editingVideo != null) {
                    showAddEditSheet = false
                    editingVideo = null
                    prefillUrl = null
                }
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
}
