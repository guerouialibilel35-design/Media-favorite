package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.DateFilter
import com.example.data.FilterState
import com.example.data.SavedVideo
import com.example.data.SortOption
import com.example.data.UiState
import com.example.data.WatchStatus
import com.example.ui.LibraryStats
import com.example.ui.components.EmptyLibraryState
import com.example.ui.components.VideoCardCompact
import com.example.ui.components.VideoCardRich
import com.example.ui.components.VideoGridTile
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.VideoViewMode
import com.example.ui.theme.parseHexColor
import com.example.ui.theme.platformBrandColor

@Composable
fun LibraryScreen(
    videosState: UiState<List<SavedVideo>>,
    filteredVideos: List<SavedVideo>,
    stats: LibraryStats,
    filter: FilterState,
    sortOption: SortOption,
    viewMode: VideoViewMode,
    themeMode: ThemeMode,
    availablePlatforms: List<String>,
    availableGenres: List<String>,
    categoryColors: Map<String, String>,
    tagColors: Map<String, String>,
    isBusy: Boolean,
    onToggleTheme: () -> Unit,
    onCycleViewMode: () -> Unit,
    onSelectSort: (SortOption) -> Unit,
    onOpenFilters: () -> Unit,
    onTogglePlatform: (String) -> Unit,
    onToggleGenre: (String) -> Unit,
    onToggleTag: (String) -> Unit,
    onQuickAddCategory: () -> Unit,
    onSurpriseClick: () -> Unit,
    onPickVideoCategory: (SavedVideo) -> Unit,
    onUpdateFilter: (FilterState) -> Unit,
    onClearFilters: () -> Unit,
    onAddClick: () -> Unit,
    onEditVideo: (SavedVideo) -> Unit,
    onDeleteVideo: (SavedVideo) -> Unit,
    onToggleFavorite: (SavedVideo) -> Unit,
    onCycleStatus: (SavedVideo) -> Unit,
    onMoveVideo: (Int, Int) -> Unit,
    onSeedExamples: () -> Unit,
) {
    var sortExpanded by remember { mutableStateOf(false) }
    var reorderMode by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        // Header bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Clipothèque",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                val durationSuffix = if (stats.toWatchDurationLabel.isNotBlank()) {
                    " · ~${stats.toWatchDurationLabel} à voir"
                } else ""
                Text(
                    text = "${stats.total} vidéo(s) · ${stats.favorites} favoris$durationSuffix",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (stats.total > 0) {
                    IconButton(
                        onClick = onSurpriseClick,
                        modifier = Modifier.testTag("surprise_video_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Casino,
                            contentDescription = "Surprends-moi : choisir une vidéo au hasard",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
                IconButton(
                    onClick = onCycleViewMode,
                    modifier = Modifier.testTag("toggle_view_mode_button"),
                ) {
                    Icon(
                        imageVector = when (viewMode) {
                            VideoViewMode.CARDS -> Icons.Rounded.ViewAgenda
                            VideoViewMode.COMPACT -> Icons.AutoMirrored.Rounded.ViewList
                            VideoViewMode.GRID -> Icons.Rounded.GridView
                        },
                        contentDescription = "Changer la vue (${viewMode.label})",
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.testTag("quick_theme_toggle"),
                ) {
                    Icon(
                        imageVector = if (themeMode == ThemeMode.LIGHT) {
                            Icons.Rounded.DarkMode
                        } else {
                            Icons.Rounded.LightMode
                        },
                        contentDescription = "Mode clair/sombre",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Quick stat strip when library has videos
        AnimatedVisibility(visible = stats.total > 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatPill(
                    label = "À voir",
                    value = stats.toWatch.toString(),
                    selected = WatchStatus.TO_WATCH in filter.statuses,
                    onClick = {
                        val next = if (WatchStatus.TO_WATCH in filter.statuses) {
                            filter.statuses - WatchStatus.TO_WATCH
                        } else setOf(WatchStatus.TO_WATCH)
                        onUpdateFilter(filter.copy(statuses = next))
                    },
                    modifier = Modifier.weight(1f),
                )
                StatPill(
                    label = "Vus",
                    value = stats.watched.toString(),
                    selected = WatchStatus.WATCHED in filter.statuses,
                    onClick = {
                        val next = if (WatchStatus.WATCHED in filter.statuses) {
                            filter.statuses - WatchStatus.WATCHED
                        } else setOf(WatchStatus.WATCHED)
                        onUpdateFilter(filter.copy(statuses = next))
                    },
                    modifier = Modifier.weight(1f),
                )
                StatPill(
                    label = "Favoris",
                    value = stats.favorites.toString(),
                    selected = filter.favoritesOnly,
                    onClick = { onUpdateFilter(filter.copy(favoritesOnly = !filter.favoritesOnly)) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Controls row: Filter, Sort, Reorder + quick platforms
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = filter.hasAny,
                    onClick = onOpenFilters,
                    leadingIcon = {
                        BadgedBox(
                            badge = {
                                if (filter.activeCount > 0) {
                                    Badge { Text(filter.activeCount.toString()) }
                                }
                            },
                        ) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    },
                    label = { Text("Filtres") },
                    modifier = Modifier.testTag("open_filters_button"),
                )
                Spacer(Modifier.width(8.dp))
                Box {
                    FilterChip(
                        selected = sortOption != SortOption.NEWEST,
                        onClick = { sortExpanded = true },
                        leadingIcon = {
                            Icon(
                                Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = { Text(sortOption.label) },
                        modifier = Modifier.testTag("sort_dropdown_button"),
                    )
                    DropdownMenu(
                        expanded = sortExpanded,
                        onDismissRequest = { sortExpanded = false },
                    ) {
                        SortOption.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.label) },
                                onClick = {
                                    onSelectSort(option)
                                    if (option != SortOption.MANUAL) reorderMode = false
                                    sortExpanded = false
                                },
                            )
                        }
                    }
                }
            }

            if (stats.total > 1) {
                IconButton(
                    onClick = {
                        val next = !reorderMode
                        reorderMode = next
                        if (next) onSelectSort(SortOption.MANUAL)
                    },
                    modifier = Modifier.testTag("toggle_reorder_mode_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapVert,
                        contentDescription = "Réorganiser la liste",
                        tint = if (reorderMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Horizontal quick category filter pills
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 2.dp),
        ) {
            items(availableGenres, key = { "cat_$it" }) { genre ->
                val selected = genre in filter.genres
                val dot = parseHexColor(categoryColors[genre.lowercase()], MaterialTheme.colorScheme.primary)
                val count = stats.categoryCounts[genre] ?: 0
                FilterChip(
                    selected = selected,
                    onClick = { onToggleGenre(genre) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dot),
                        )
                    },
                    label = {
                        Text(if (count > 0) "$genre ($count)" else genre)
                    },
                    modifier = Modifier.testTag("filter_category_$genre"),
                )
            }
            item {
                InputChip(
                    selected = false,
                    onClick = onQuickAddCategory,
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                    },
                    label = { Text("Catégorie") },
                    modifier = Modifier.testTag("library_add_category_chip"),
                )
            }
        }

        // Horizontal quick platform filter pills
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(vertical = 2.dp),
        ) {
            items(availablePlatforms.take(9)) { platform ->
                val selected = platform in filter.platforms
                val dot = platformBrandColor(platform)
                FilterChip(
                    selected = selected,
                    onClick = { onTogglePlatform(platform) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(dot),
                        )
                    },
                    label = { Text(platform) },
                )
            }
        }

        // Active filters summary strip
        AnimatedVisibility(visible = filter.hasAny) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (filter.dateFilter != DateFilter.ALL) {
                    item {
                        InputChip(
                            selected = true,
                            onClick = { onUpdateFilter(filter.copy(dateFilter = DateFilter.ALL)) },
                            label = { Text(filter.dateFilter.label) },
                            trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        )
                    }
                }
                items(filter.genres.toList()) { genre ->
                    InputChip(
                        selected = true,
                        onClick = { onUpdateFilter(filter.copy(genres = filter.genres - genre)) },
                        label = { Text(genre) },
                        trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    )
                }
                items(filter.tags.toList()) { tag ->
                    InputChip(
                        selected = true,
                        onClick = { onToggleTag(tag) },
                        label = { Text("#$tag") },
                        trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp)) },
                    )
                }
                item {
                    InputChip(
                        selected = false,
                        onClick = onClearFilters,
                        label = { Text("Effacer tout") },
                    )
                }
            }
        }

        // Main content
        when (videosState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = MaterialTheme.shapes.large,
                    ) {
                        Text(
                            text = videosState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                }
            }

            is UiState.Success -> {
                if (filteredVideos.isEmpty()) {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 104.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        item {
                            EmptyLibraryState(
                                hasFilters = filter.hasAny,
                                onAddClick = onAddClick,
                                onSeedExamples = onSeedExamples,
                                onClearFilters = onClearFilters,
                                isBusy = isBusy,
                            )
                        }
                    }
                } else {
                    when (viewMode) {
                        VideoViewMode.CARDS -> {
                            LazyColumn(
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                itemsIndexed(filteredVideos, key = { _, v -> v.id }) { idx, video ->
                                    VideoCardRich(
                                        video = video,
                                        tagColors = tagColors,
                                        categoryColorHex = categoryColors[video.genre.lowercase()],
                                        reorderMode = reorderMode,
                                        canMoveUp = idx > 0,
                                        canMoveDown = idx < filteredVideos.lastIndex,
                                        onMoveUp = { onMoveVideo(idx, -1) },
                                        onMoveDown = { onMoveVideo(idx, 1) },
                                        onToggleFavorite = { onToggleFavorite(video) },
                                        onCycleStatus = { onCycleStatus(video) },
                                        onCategoryClick = { onPickVideoCategory(video) },
                                        onEdit = { onEditVideo(video) },
                                        onDelete = { onDeleteVideo(video) },
                                        onTagClick = onToggleTag,
                                    )
                                }
                            }
                        }

                        VideoViewMode.COMPACT -> {
                            LazyColumn(
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                itemsIndexed(filteredVideos, key = { _, v -> v.id }) { idx, video ->
                                    VideoCardCompact(
                                        video = video,
                                        reorderMode = reorderMode,
                                        canMoveUp = idx > 0,
                                        canMoveDown = idx < filteredVideos.lastIndex,
                                        onMoveUp = { onMoveVideo(idx, -1) },
                                        onMoveDown = { onMoveVideo(idx, 1) },
                                        onToggleFavorite = { onToggleFavorite(video) },
                                        onCycleStatus = { onCycleStatus(video) },
                                        onCategoryClick = { onPickVideoCategory(video) },
                                        onEdit = { onEditVideo(video) },
                                        onDelete = { onDeleteVideo(video) },
                                    )
                                }
                            }
                        }

                        VideoViewMode.GRID -> {
                            val pairs = filteredVideos.chunked(2)
                            LazyColumn(
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 104.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(pairs) { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        rowItems.forEach { video ->
                                            VideoGridTile(
                                                video = video,
                                                onToggleFavorite = { onToggleFavorite(video) },
                                                onEdit = { onEditVideo(video) },
                                                onDelete = { onDeleteVideo(video) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (rowItems.size == 1) {
                                            Spacer(Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatPill(
    label: String,
    value: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val bgBrush = if (selected) {
        Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.secondaryContainer,
            ),
        )
    } else {
        Brush.linearGradient(
            listOf(
                MaterialTheme.colorScheme.surfaceContainer,
                MaterialTheme.colorScheme.surfaceContainer,
            ),
        )
    }
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .background(bgBrush)
            .border(
                width = if (selected) 1.dp else 0.5.dp,
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                shape = MaterialTheme.shapes.medium,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
