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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.DefaultGenres
import com.example.data.DefaultPlatforms
import com.example.data.MetaItem
import com.example.data.MetaKind
import com.example.data.SavedVideo
import com.example.ui.theme.PresetTagHexColors
import com.example.ui.theme.parseHexColor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManageListsScreen(
    allVideos: List<SavedVideo>,
    metaItems: List<MetaItem>,
    onAddMeta: (MetaKind, String, String, () -> Unit) -> Unit,
    onUpdateMeta: (String, String, String, () -> Unit) -> Unit,
    onDeleteMeta: (MetaItem) -> Unit,
    onFilterInLibrary: (MetaKind, String) -> Unit,
) {
    var selectedKind by remember { mutableStateOf(MetaKind.TAG) }
    var showAddDialog by remember { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<MetaItem?>(null) }

    val customForKind = remember(metaItems, selectedKind) {
        metaItems.filter { it.kindEnum == selectedKind }.sortedBy { it.name.lowercase() }
    }

    val builtInLabels = remember(selectedKind) {
        when (selectedKind) {
            MetaKind.TAG -> emptyList()
            MetaKind.GENRE -> DefaultGenres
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
                    text = "Tags & Listes",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Personnalisez vos tags, genres et réseaux sociaux",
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
                Text("Ajouter")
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
                                MetaKind.TAG -> Icons.Rounded.Sell
                                MetaKind.GENRE -> Icons.Rounded.Category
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
                Text(
                    text = "Vos ${selectedKind.pluralLabel.lowercase()} personnalisés (${customForKind.size})",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }

            if (customForKind.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = when (selectedKind) {
                                MetaKind.TAG -> "Créez vos propres tags colorés (ex: #design, #recettes, #inspiration) pour classer vos vidéos."
                                MetaKind.GENRE -> "Ajoutez des genres sur mesure (ex: Podcast, DIY, Documentaire) en plus des genres intégrés."
                                MetaKind.PLATFORM -> "Ajoutez vos réseaux favoris (ex: Kick, Mastodon, PeerTube, Threads...)."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }
            } else {
                items(customForKind, key = { it.id }) { item ->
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
                            .clickable { onFilterInLibrary(selectedKind, item.name) },
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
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
                                    text = "$count vidéo(s) · toucher pour filtrer",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { editingItem = item }) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Modifier", modifier = Modifier.size(19.dp))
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
            title = "Nouveau ${selectedKind.label.lowercase()}",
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
            title = "Modifier ${item.kindEnum.label.lowercase()}",
            initialName = item.name,
            initialHex = item.colorHex,
            onDismiss = { editingItem = null },
            onConfirm = { name, hex ->
                onUpdateMeta(item.id, name, hex) { editingItem = null }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaEditorDialog(
    title: String,
    initialName: String,
    initialHex: String,
    onDismiss: () -> Unit,
    onConfirm: (String, String) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var selectedHex by remember { mutableStateOf(initialHex) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text("Nom") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Couleur d'accent", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        PresetTagHexColors.forEach { hex ->
                            val color = parseHexColor(hex)
                            val isSelected = selectedHex.equals(hex, ignoreCase = true)
                            Box(
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape,
                                    )
                                    .clickable { selectedHex = hex },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (isSelected) {
                                    Icon(
                                        Icons.Rounded.Check,
                                        contentDescription = "Sélectionnée",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(name.trim(), selectedHex) },
                enabled = name.trim().isNotEmpty(),
            ) {
                Text("Valider")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        },
    )
}
