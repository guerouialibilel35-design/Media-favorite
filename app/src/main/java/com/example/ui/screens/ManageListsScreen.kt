package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.DefaultPlatforms
import com.example.data.MetaItem
import com.example.data.MetaKind
import com.example.data.QuickCategoryIdeas
import com.example.data.SavedVideo
import com.example.ui.components.BulkAssignCategoryDialog
import com.example.ui.components.DeleteCategoryConfirmDialog
import com.example.ui.components.MetaEditorDialog
import com.example.ui.theme.PresetTagHexColors
import com.example.ui.theme.parseHexColor

private enum class MetaSortMode(val label: String) {
    COUNT_DESC("Plus de vidéos"),
    NAME_ASC("A → Z"),
    COUNT_ASC("Moins de vidéos"),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManageListsScreen(
    allVideos: List<SavedVideo>,
    metaItems: List<MetaItem>,
    availableGenres: List<String>,
    onAddMeta: (MetaKind, String, String, () -> Unit) -> Unit,
    onUpdateMeta: (String, String, String, () -> Unit) -> Unit,
    onDeleteMeta: (MetaItem) -> Unit,
    onDeleteCategory: (MetaItem, String) -> Unit,
    onBulkAssignCategory: (String, List<String>) -> Unit,
    onShareCategory: (String) -> Unit,
    onFilterInLibrary: (MetaKind, String) -> Unit,
) {
    var selectedKind by remember { mutableStateOf(MetaKind.GENRE) }
    var sortMode by remember { mutableStateOf(MetaSortMode.COUNT_DESC) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<MetaItem?>(null) }
    var deletingCategory by remember { mutableStateOf<MetaItem?>(null) }
    var organizingCategory by remember { mutableStateOf<MetaItem?>(null) }

    val builtInLabels = remember(selectedKind) {
        when (selectedKind) {
            MetaKind.GENRE -> emptyList()
            MetaKind.TAG -> emptyList()
            MetaKind.PLATFORM -> DefaultPlatforms
        }
    }

    val usageCount: (String) -> Int = remember(allVideos, selectedKind) {
        { name ->
            when (selectedKind) {
                MetaKind.TAG -> allVideos.count { v -> v.tags.any { it.equals(name, ignoreCase = true) } }
                MetaKind.GENRE -> allVideos.count { it.genre.equals(name, ignoreCase = true) }
                MetaKind.PLATFORM -> allVideos.count { it.platform.equals(name, ignoreCase = true) }
            }
        }
    }

    val itemsForKind = remember(metaItems, selectedKind, sortMode, usageCount) {
        val base = metaItems.filter { it.kindEnum == selectedKind }
        when (sortMode) {
            MetaSortMode.COUNT_DESC -> base.sortedWith(
                compareByDescending<MetaItem> { usageCount(it.name) }
                    .thenBy { it.name.lowercase() },
            )
            MetaSortMode.NAME_ASC -> base.sortedBy { it.name.lowercase() }
            MetaSortMode.COUNT_ASC -> base.sortedWith(
                compareBy<MetaItem> { usageCount(it.name) }
                    .thenBy { it.name.lowercase() },
            )
        }
    }

    val missingCategoryIdeas = remember(itemsForKind, selectedKind) {
        if (selectedKind != MetaKind.GENRE) {
            emptyList()
        } else {
            val existing = itemsForKind.map { it.name.lowercase() }.toSet()
            QuickCategoryIdeas.filter { (name, _) -> name.lowercase() !in existing }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Catégories & Listes",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Créez, modifiez, supprimez et triez vos vidéos",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Button(
                onClick = { showAddDialog = true },
                modifier = Modifier.testTag("add_meta_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Créer")
            }
        }

        PrimaryTabRow(
            selectedTabIndex = selectedKind.ordinal,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            MetaKind.entries.forEach { kind ->
                Tab(
                    selected = selectedKind == kind,
                    onClick = { selectedKind = kind },
                    text = { Text(kind.pluralLabel) },
                    icon = {
                        Icon(
                            imageVector = when (kind) {
                                MetaKind.GENRE -> Icons.Rounded.Category
                                MetaKind.TAG -> Icons.Rounded.Sell
                                MetaKind.PLATFORM -> Icons.Rounded.Public
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                )
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (selectedKind == MetaKind.GENRE) {
                            "Vos catégories (${itemsForKind.size}) · toutes modifiables et supprimables"
                        } else {
                            "Vos ${selectedKind.pluralLabel.lowercase()} personnalisés (${itemsForKind.size})"
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (itemsForKind.size > 1) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            MetaSortMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = sortMode == mode,
                                    onClick = { sortMode = mode },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.testTag("category_sort_${mode.name.lowercase()}"),
                                )
                            }
                        }
                    }
                }
            }

            if (itemsForKind.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = when (selectedKind) {
                                MetaKind.GENRE -> "Créez vos propres catégories (ex : Humour, Études, Gaming, Recettes...) pour classer et retrouver vos vidéos en 1 geste."
                                MetaKind.TAG -> "Créez vos propres tags colorés (ex : #design, #recettes, #inspiration) pour affiner vos recherches."
                                MetaKind.PLATFORM -> "Ajoutez vos réseaux favoris (ex : Kick, Mastodon, PeerTube, Threads...)."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            } else {
                items(itemsForKind, key = { it.id }) { item ->
                    val dotColor = parseHexColor(item.colorHex, MaterialTheme.colorScheme.primary)
                    val count = usageCount(item.name)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                0.6.dp,
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                MaterialTheme.shapes.medium,
                            )
                            .clickable { onFilterInLibrary(selectedKind, item.name) }
                            .testTag("meta_item_${item.name}"),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(CircleShape)
                                        .background(dotColor),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (selectedKind == MetaKind.TAG) "#${item.name}" else item.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "$count vidéo(s) · toucher pour voir dans la Biblio",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (selectedKind != MetaKind.GENRE) {
                                    IconButton(onClick = { editingItem = item }) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Modifier",
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                    IconButton(onClick = { onDeleteMeta(item) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Supprimer",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                            if (selectedKind == MetaKind.GENRE) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    IconButton(
                                        onClick = { organizingCategory = item },
                                        modifier = Modifier.testTag("organize_category_${item.name}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Checklist,
                                            contentDescription = "Trier des vidéos dans ${item.name}",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { onShareCategory(item.name) },
                                        enabled = count > 0,
                                        modifier = Modifier.testTag("share_category_${item.name}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Share,
                                            contentDescription = "Partager la liste ${item.name}",
                                            tint = if (count > 0) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                                            },
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { editingItem = item },
                                        modifier = Modifier.testTag("edit_category_${item.name}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Edit,
                                            contentDescription = "Renommer ou changer la couleur",
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                    IconButton(
                                        onClick = { deletingCategory = item },
                                        modifier = Modifier.testTag("delete_category_${item.name}"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Supprimer la catégorie",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier.size(19.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (missingCategoryIdeas.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Idées rapides (1 geste pour ajouter)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        missingCategoryIdeas.forEach { (ideaName, ideaHex) ->
                            val dot = parseHexColor(ideaHex, MaterialTheme.colorScheme.primary)
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = CircleShape,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .border(
                                        0.6.dp,
                                        dot.copy(alpha = 0.5f),
                                        CircleShape,
                                    )
                                    .clickable {
                                        onAddMeta(MetaKind.GENRE, ideaName, ideaHex) {}
                                    }
                                    .testTag("quick_idea_$ideaName"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(dot),
                                    )
                                    Text(
                                        text = "+ $ideaName",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (builtInLabels.isNotEmpty()) {
                item {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "${selectedKind.pluralLabel} intégrés",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 4.dp),
                    )
                }
                item {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        builtInLabels.forEach { name ->
                            val count = usageCount(name)
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                shape = CircleShape,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .border(
                                        0.6.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                        CircleShape,
                                    )
                                    .clickable { onFilterInLibrary(selectedKind, name) },
                            ) {
                                Text(
                                    text = "$name ($count)",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        MetaEditorDialog(
            title = if (selectedKind == MetaKind.GENRE) {
                "Nouvelle catégorie"
            } else {
                "Nouveau ${selectedKind.label.lowercase()}"
            },
            initialName = "",
            initialHex = PresetTagHexColors.random(),
            onDismiss = { showAddDialog = false },
            onConfirm = { name, hex ->
                onAddMeta(selectedKind, name, hex) { showAddDialog = false }
            },
        )
    }

    editingItem?.let { item ->
        MetaEditorDialog(
            title = if (item.kindEnum == MetaKind.GENRE) {
                "Modifier la catégorie"
            } else {
                "Modifier ${item.kindEnum.label.lowercase()}"
            },
            initialName = item.name,
            initialHex = item.colorHex,
            onDismiss = { editingItem = null },
            onConfirm = { name, hex ->
                onUpdateMeta(item.id, name, hex) { editingItem = null }
            },
        )
    }

    deletingCategory?.let { cat ->
        DeleteCategoryConfirmDialog(
            category = cat,
            videoCount = usageCount(cat.name),
            fallbackOptions = availableGenres,
            onConfirm = { moveTo -> onDeleteCategory(cat, moveTo) },
            onDismiss = { deletingCategory = null },
        )
    }

    organizingCategory?.let { cat ->
        BulkAssignCategoryDialog(
            categoryName = cat.name,
            allVideos = allVideos,
            onConfirm = { ids -> onBulkAssignCategory(cat.name, ids) },
            onDismiss = { organizingCategory = null },
        )
    }
}
