package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.FilterState
import com.example.data.SavedVideo
import com.example.data.SearchMatchMode
import com.example.data.SearchScope
import com.example.ui.components.VideoCardRich
import com.example.ui.parseAdvancedQuery

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    query: String,
    scope: SearchScope,
    matchMode: SearchMatchMode,
    filter: FilterState,
    results: List<SavedVideo>,
    recentSearches: List<String>,
    tagColors: Map<String, String>,
    onQueryChange: (String) -> Unit,
    onCommitSearch: (String) -> Unit,
    onRemoveRecent: (String) -> Unit,
    onClearRecent: () -> Unit,
    onScopeChange: (SearchScope) -> Unit,
    onMatchModeChange: (SearchMatchMode) -> Unit,
    onOpenFilters: () -> Unit,
    onClearAll: () -> Unit,
    onToggleFavorite: (SavedVideo) -> Unit,
    onCycleStatus: (SavedVideo) -> Unit,
    onEditVideo: (SavedVideo) -> Unit,
    onDeleteVideo: (SavedVideo) -> Unit,
    onTagClick: (String) -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val parsed = remember(query) { parseAdvancedQuery(query) }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Recherche avancée",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                if (query.isNotBlank() || filter.hasAny) {
                    TextButton(onClick = onClearAll) {
                        Text("Réinitialiser")
                    }
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Ex: \"ramen maison\" -épicé japon") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Effacer")
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.large,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        onCommitSearch(query)
                        focusManager.clearFocus()
                    },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("advanced_search_input"),
            )

            // Search mode + filters toggle
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SearchMatchMode.entries.forEach { mode ->
                    FilterChip(
                        selected = matchMode == mode,
                        onClick = { onMatchModeChange(mode) },
                        label = { Text(if (mode == SearchMatchMode.AND) "ET (tous)" else "OU (un)") },
                    )
                }
                Spacer(Modifier.weight(1f))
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
                            Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    },
                    label = { Text("Filtres") },
                    modifier = Modifier.testTag("search_open_filters_button"),
                )
            }

            // Scope chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(SearchScope.entries) { item ->
                    FilterChip(
                        selected = scope == item,
                        onClick = { onScopeChange(item) },
                        label = { Text(item.label) },
                    )
                }
            }

            // Syntax guide
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "Astuces :  \"phrase exacte\"  ·  -mot pour exclure  ·  combine mots-clés, dates et tags",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }

            // Recent searches
            AnimatedVisibility(visible = query.isBlank() && recentSearches.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.History,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "Recherches récentes",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = onClearRecent) {
                            Text("Vider")
                        }
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        recentSearches.forEach { term ->
                            InputChip(
                                selected = false,
                                onClick = { onQueryChange(term) },
                                label = { Text(term) },
                                trailingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .clickable { onRemoveRecent(term) }
                                            .padding(4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Close,
                                            contentDescription = "Supprimer $term",
                                            modifier = Modifier.size(14.dp),
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
            }

            // Match counter
            Text(
                text = "${results.size} résultat(s)" +
                    if (parsed.excludedTerms.isNotEmpty()) {
                        " · exclu : ${parsed.excludedTerms.joinToString(", ")}"
                    } else "",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }

        if (results.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "Aucune vidéo trouvée",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Essayez le mode OU, élargissez le champ à « Tout » ou retirez une exclusion.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                if (query.isNotBlank() || filter.hasAny) {
                    Spacer(Modifier.height(14.dp))
                    OutlinedButton(onClick = onClearAll) {
                        Text("Tout réinitialiser")
                    }
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(results, key = { it.id }) { video ->
                    VideoCardRich(
                        video = video,
                        tagColors = tagColors,
                        highlightTerms = parsed.positiveTerms,
                        onToggleFavorite = { onToggleFavorite(video) },
                        onCycleStatus = { onCycleStatus(video) },
                        onEdit = { onEditVideo(video) },
                        onDelete = { onDeleteVideo(video) },
                        onTagClick = { tag ->
                            onQueryChange(tag)
                            onCommitSearch(tag)
                            onTagClick(tag)
                        },
                    )
                }
            }
        }
    }
}
