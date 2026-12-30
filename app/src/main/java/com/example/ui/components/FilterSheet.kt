package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.DateFilter
import com.example.data.FilterState
import com.example.data.WatchStatus

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FilterSheet(
    currentFilter: FilterState,
    availablePlatforms: List<String>,
    availableGenres: List<String>,
    availableTags: List<String>,
    onDismiss: () -> Unit,
    onApply: (FilterState) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(currentFilter) { mutableStateOf(currentFilter) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Filtres avancés",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (draft.hasAny) {
                    Text(
                        text = "${draft.activeCount} actif(s)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            // Date filter
            FilterSection("Date d'ajout") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DateFilter.entries.forEach { df ->
                        FilterChip(
                            selected = draft.dateFilter == df,
                            onClick = { draft = draft.copy(dateFilter = df) },
                            label = { Text(df.label) },
                        )
                    }
                }
            }

            // Status & favorites
            FilterSection("Statut & Favoris") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WatchStatus.entries.forEach { status ->
                        val selected = status in draft.statuses
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) draft.statuses - status else draft.statuses + status
                                draft = draft.copy(statuses = next)
                            },
                            label = { Text(status.label) },
                        )
                    }
                    FilterChip(
                        selected = draft.favoritesOnly,
                        onClick = { draft = draft.copy(favoritesOnly = !draft.favoritesOnly) },
                        leadingIcon = { Icon(Icons.Rounded.Favorite, contentDescription = null) },
                        label = { Text("Favoris") },
                    )
                }
            }

            // Social platforms
            FilterSection("Réseaux sociaux") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    availablePlatforms.forEach { platform ->
                        val selected = platform in draft.platforms
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) draft.platforms - platform else draft.platforms + platform
                                draft = draft.copy(platforms = next)
                            },
                            label = { Text(platform) },
                        )
                    }
                }
            }

            // Genres
            FilterSection("Genres") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    availableGenres.forEach { genre ->
                        val selected = genre in draft.genres
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) draft.genres - genre else draft.genres + genre
                                draft = draft.copy(genres = next)
                            },
                            label = { Text(genre) },
                        )
                    }
                }
            }

            // Tags
            if (availableTags.isNotEmpty()) {
                FilterSection("Tags") {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        availableTags.forEach { tag ->
                            val selected = tag in draft.tags
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    val next = if (selected) draft.tags - tag else draft.tags + tag
                                    draft = draft.copy(tags = next)
                                },
                                label = { Text("#$tag") },
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = { draft = FilterState() },
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Tout effacer")
                }
                Button(
                    onClick = {
                        onApply(draft)
                        onDismiss()
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("apply_filters_button"),
                ) {
                    Text("Appliquer")
                }
            }
        }
    }
}

@Composable
private fun FilterSection(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        content()
    }
}
