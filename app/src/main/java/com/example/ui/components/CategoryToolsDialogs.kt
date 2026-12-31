package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.MetaItem
import com.example.data.SavedVideo
import com.example.ui.theme.PresetTagHexColors
import com.example.ui.theme.parseHexColor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickCategoryPickerDialog(
    video: SavedVideo,
    categories: List<String>,
    categoryColors: Map<String, String>,
    categoryCounts: Map<String, Int>,
    onSelectCategory: (String) -> Unit,
    onCreateCategory: (name: String, colorHex: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var showCreate by remember { mutableStateOf(false) }

    if (showCreate) {
        MetaEditorDialog(
            title = "Nouvelle catégorie",
            initialName = "",
            initialHex = PresetTagHexColors.random(),
            onDismiss = { showCreate = false },
            onConfirm = { name, hex ->
                onCreateCategory(name, hex)
                onSelectCategory(name)
                showCreate = false
                onDismiss()
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Classer la vidéo")
                Text(
                    text = video.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(categories) { category ->
                    val isCurrent = video.genre.equals(category, ignoreCase = true)
                    val dotColor = parseHexColor(
                        categoryColors[category.lowercase()],
                        MaterialTheme.colorScheme.primary,
                    )
                    val count = categoryCounts[category] ?: 0
                    Surface(
                        color = if (isCurrent) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                width = if (isCurrent) 1.5.dp else 0.5.dp,
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                },
                                shape = MaterialTheme.shapes.medium,
                            )
                            .clickable {
                                onSelectCategory(category)
                                onDismiss()
                            }
                            .testTag("pick_category_$category"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .clip(CircleShape)
                                    .background(dotColor),
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = category,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                ),
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "$count",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (isCurrent) {
                                Spacer(Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Catégorie actuelle",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCreate = true }
                            .testTag("quick_create_category_from_picker"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Créer une nouvelle catégorie",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fermer")
            }
        },
    )
}

@Composable
fun BulkAssignCategoryDialog(
    categoryName: String,
    allVideos: List<SavedVideo>,
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    var selectedIds by remember {
        mutableStateOf(
            allVideos
                .filter { it.genre.equals(categoryName, ignoreCase = true) }
                .map { it.id }
                .toSet(),
        )
    }

    val filtered = remember(allVideos, query) {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) {
            allVideos
        } else {
            allVideos.filter {
                it.title.lowercase().contains(needle) ||
                    it.platform.lowercase().contains(needle) ||
                    it.genre.lowercase().contains(needle) ||
                    it.creator.lowercase().contains(needle)
            }
        }
    }

    val newlySelected = remember(selectedIds, allVideos, categoryName) {
        selectedIds.filter { id ->
            allVideos.firstOrNull { it.id == id }?.genre?.equals(categoryName, ignoreCase = true) == false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Trier dans « $categoryName »") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Rechercher une vidéo...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${newlySelected.size} vidéo(s) à déplacer",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(
                        onClick = {
                            val allFilteredIds = filtered.map { it.id }.toSet()
                            selectedIds = if (allFilteredIds.all { it in selectedIds }) {
                                selectedIds - allFilteredIds
                            } else {
                                selectedIds + allFilteredIds
                            }
                        },
                    ) {
                        val allChecked = filtered.isNotEmpty() && filtered.all { it.id in selectedIds }
                        Text(if (allChecked) "Tout décocher" else "Tout cocher")
                    }
                }

                if (filtered.isEmpty()) {
                    Text(
                        text = "Aucune vidéo trouvée.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(filtered, key = { it.id }) { video ->
                            val isAlreadyIn = video.genre.equals(categoryName, ignoreCase = true)
                            val checked = video.id in selectedIds
                            Surface(
                                color = if (checked) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (!isAlreadyIn) {
                                            selectedIds = if (checked) {
                                                selectedIds - video.id
                                            } else {
                                                selectedIds + video.id
                                            }
                                        }
                                    },
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(
                                        checked = checked,
                                        enabled = !isAlreadyIn,
                                        onCheckedChange = { isChecked ->
                                            if (!isAlreadyIn) {
                                                selectedIds = if (isChecked) {
                                                    selectedIds + video.id
                                                } else {
                                                    selectedIds - video.id
                                                }
                                            }
                                        },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = video.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = if (isAlreadyIn) {
                                                "${video.platform} · déjà dans $categoryName"
                                            } else {
                                                "${video.platform} · actuellement : ${video.genre}"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(newlySelected)
                    onDismiss()
                },
                enabled = newlySelected.isNotEmpty(),
                modifier = Modifier.testTag("confirm_bulk_assign_button"),
            ) {
                Text("Déplacer (${newlySelected.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeleteCategoryConfirmDialog(
    category: MetaItem,
    videoCount: Int,
    fallbackOptions: List<String>,
    onConfirm: (moveTo: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val cleanOptions = remember(fallbackOptions, category.name) {
        (fallbackOptions.filterNot { it.equals(category.name, ignoreCase = true) } + "Autre")
            .distinctBy { it.lowercase() }
            .take(8)
    }
    var targetCategory by remember(cleanOptions) {
        mutableStateOf(
            cleanOptions.firstOrNull { it.equals("Autre", ignoreCase = true) }
                ?: cleanOptions.firstOrNull()
                ?: "Autre",
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
            )
        },
        title = { Text("Supprimer « ${category.name} » ?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (videoCount > 0) {
                        "$videoCount vidéo(s) utilisent actuellement cette catégorie. Choisissez où les déplacer avant suppression :"
                    } else {
                        "Cette catégorie ne contient aucune vidéo. Elle sera retirée de vos listes."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (videoCount > 0) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        cleanOptions.forEach { opt ->
                            FilterChip(
                                selected = targetCategory.equals(opt, ignoreCase = true),
                                onClick = { targetCategory = opt },
                                label = { Text(opt) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(targetCategory)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
                modifier = Modifier.testTag("confirm_delete_category_button"),
            ) {
                Text("Supprimer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MetaEditorDialog(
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("meta_editor_name_input"),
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
                modifier = Modifier.testTag("meta_editor_confirm_button"),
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
