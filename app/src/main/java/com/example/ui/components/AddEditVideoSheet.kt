package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.SavedVideo
import com.example.data.StarterTagSuggestions
import com.example.data.VideoMetadataFetcher
import com.example.data.VideoUrlUtils
import com.example.data.WatchStatus
import com.example.ui.theme.platformBrandColor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditVideoSheet(
    initialVideo: SavedVideo?,
    prefillUrl: String? = null,
    prefillTitle: String? = null,
    availablePlatforms: List<String>,
    availableGenres: List<String>,
    availableTags: List<String>,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (SavedVideo) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = initialVideo != null
    val scope = rememberCoroutineScope()

    var url by remember(initialVideo, prefillUrl) {
        mutableStateOf(initialVideo?.url ?: prefillUrl.orEmpty())
    }
    var title by remember(initialVideo, prefillTitle) {
        mutableStateOf(initialVideo?.title ?: prefillTitle.orEmpty())
    }
    var titleEditedByUser by remember(initialVideo) { mutableStateOf(initialVideo != null) }
    var lastFetchedUrl by remember(initialVideo) { mutableStateOf(initialVideo?.url.orEmpty()) }
    var isFetchingTitle by remember { mutableStateOf(false) }
    var titleDetectMessage by remember { mutableStateOf<String?>(null) }

    var platform by remember(initialVideo, prefillUrl) {
        mutableStateOf(
            initialVideo?.platform
                ?: if (!prefillUrl.isNullOrBlank()) VideoUrlUtils.detectPlatform(prefillUrl)
                else availablePlatforms.firstOrNull() ?: "YouTube",
        )
    }
    var creator by remember(initialVideo, prefillUrl) {
        mutableStateOf(
            initialVideo?.creator
                ?: if (!prefillUrl.isNullOrBlank()) VideoUrlUtils.suggestCreatorFromUrl(prefillUrl)
                else "",
        )
    }
    var genre by remember(initialVideo) {
        mutableStateOf(initialVideo?.genre ?: availableGenres.firstOrNull() ?: "Divertissement")
    }
    var durationLabel by remember(initialVideo) { mutableStateOf(initialVideo?.durationLabel.orEmpty()) }
    var notes by remember(initialVideo) { mutableStateOf(initialVideo?.notes.orEmpty()) }
    var watchStatus by remember(initialVideo) {
        mutableStateOf(initialVideo?.statusEnum ?: WatchStatus.TO_WATCH)
    }
    var favorite by remember(initialVideo) { mutableStateOf(initialVideo?.favorite ?: false) }
    var tags by remember(initialVideo) { mutableStateOf(initialVideo?.tags ?: emptyList()) }
    var tagInput by remember { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }

    val quickTags = remember(availableTags) {
        (availableTags + StarterTagSuggestions).distinct().take(12)
    }

    suspend fun detectMetadata(rawUrl: String, force: Boolean) {
        val candidate = VideoUrlUtils.normalizeUrl(VideoUrlUtils.extractFirstUrl(rawUrl) ?: rawUrl)
        if (!VideoUrlUtils.isValidHttpUrl(candidate)) {
            if (force) titleDetectMessage = "Entrez d'abord un lien vidéo valide."
            return
        }
        if (!force && candidate == lastFetchedUrl) return
        if (!force && (isEdit || titleEditedByUser)) return

        lastFetchedUrl = candidate
        isFetchingTitle = true
        titleDetectMessage = "Détection automatique du titre..."
        try {
            val metadata = VideoMetadataFetcher.fetchMetadata(candidate)
            if (metadata != null) {
                if (force || !titleEditedByUser || title.isBlank()) {
                    title = metadata.title.take(140)
                    titleEditedByUser = false
                    validationError = null
                }
                if (metadata.creator.isNotBlank() && (creator.isBlank() || force)) {
                    creator = metadata.creator.take(80)
                }
                titleDetectMessage = "Titre détecté automatiquement"
            } else {
                titleDetectMessage = "Titre introuvable automatiquement — saisissez-le"
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            titleDetectMessage = "Détection impossible — vérifiez votre connexion"
        } finally {
            isFetchingTitle = false
        }
    }

    LaunchedEffect(url) {
        val candidate = VideoUrlUtils.normalizeUrl(VideoUrlUtils.extractFirstUrl(url) ?: url)
        if (!VideoUrlUtils.isValidHttpUrl(candidate)) return@LaunchedEffect
        if (isEdit || titleEditedByUser) return@LaunchedEffect
        if (candidate == lastFetchedUrl) return@LaunchedEffect
        delay(650L)
        detectMetadata(url, force = false)
    }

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isEdit) "Modifier la vidéo" else "Sauvegarder une vidéo",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = { favorite = !favorite }) {
                    Icon(
                        imageVector = if (favorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = "Favori",
                        tint = if (favorite) Color(0xFFFF4D6D) else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // URL Field with live platform auto-detection
            OutlinedTextField(
                value = url,
                onValueChange = { input ->
                    url = input
                    validationError = null
                    val extracted = VideoUrlUtils.extractFirstUrl(input) ?: input
                    if (extracted.contains('.')) {
                        val detected = VideoUrlUtils.detectPlatform(extracted)
                        if (detected != "Autre") platform = detected
                        if (creator.isBlank()) {
                            val suggested = VideoUrlUtils.suggestCreatorFromUrl(extracted)
                            if (suggested.isNotBlank()) creator = suggested
                        }
                    }
                },
                label = { Text("Lien vidéo (YouTube, TikTok, Instagram...)") },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_url_input"),
            )

            // Title Field with automatic detection status and manual refresh button
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it.take(140)
                    titleEditedByUser = it.isNotBlank()
                    titleDetectMessage = null
                    validationError = null
                },
                label = { Text("Titre de la vidéo *") },
                leadingIcon = { Icon(Icons.Rounded.Title, contentDescription = null) },
                trailingIcon = {
                    if (isFetchingTitle) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        IconButton(
                            onClick = { scope.launch { detectMetadata(url, force = true) } },
                            modifier = Modifier.testTag("detect_title_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoFixHigh,
                                contentDescription = "Détecter le titre automatiquement",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                singleLine = true,
                supportingText = {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = titleDetectMessage ?: "Détection auto depuis le lien",
                            color = if (titleDetectMessage == "Titre détecté automatiquement") {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("${title.length}/140")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("video_title_input"),
            )

            // Platform selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Réseau social",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    availablePlatforms.forEach { p ->
                        val brand = platformBrandColor(p)
                        FilterChip(
                            selected = platform == p,
                            onClick = { platform = p },
                            label = { Text(p) },
                            leadingIcon = if (platform == p) {
                                {
                                    Surface(
                                        color = brand,
                                        shape = MaterialTheme.shapes.extraLarge,
                                        modifier = Modifier.size(10.dp),
                                    ) {}
                                }
                            } else null,
                        )
                    }
                }
            }

            // Genre selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Genre / Catégorie",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    availableGenres.forEach { g ->
                        FilterChip(
                            selected = genre == g,
                            onClick = { genre = g },
                            label = { Text(g) },
                        )
                    }
                }
            }

            // Watch status selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Statut de visionnage",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    WatchStatus.entries.forEach { status ->
                        FilterChip(
                            selected = watchStatus == status,
                            onClick = { watchStatus = status },
                            label = { Text(status.shortLabel) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Creator & Duration
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = creator,
                    onValueChange = { creator = it.take(80) },
                    label = { Text("Créateur") },
                    placeholder = { Text("@nom") },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f),
                )
                OutlinedTextField(
                    value = durationLabel,
                    onValueChange = { durationLabel = it.take(20) },
                    label = { Text("Durée") },
                    placeholder = { Text("04:30") },
                    singleLine = true,
                    modifier = Modifier.weight(0.9f),
                )
            }

            // Tags input + chips
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tags (${tags.size}/15)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = tagInput,
                        onValueChange = { tagInput = it.take(32) },
                        placeholder = { Text("Ajouter un tag...") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                val cleaned = tagInput.trim().removePrefix("#")
                                if (cleaned.isNotEmpty() && tags.size < 15 && tags.none { it.equals(cleaned, true) }) {
                                    tags = tags + cleaned
                                }
                                tagInput = ""
                            },
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    OutlinedButton(
                        onClick = {
                            val cleaned = tagInput.trim().removePrefix("#")
                            if (cleaned.isNotEmpty() && tags.size < 15 && tags.none { it.equals(cleaned, true) }) {
                                tags = tags + cleaned
                            }
                            tagInput = ""
                        },
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Ajouter tag", modifier = Modifier.size(18.dp))
                    }
                }
                if (tags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        tags.forEach { tag ->
                            InputChip(
                                selected = true,
                                onClick = { tags = tags - tag },
                                label = { Text("#$tag") },
                                trailingIcon = {
                                    Icon(
                                        Icons.Rounded.Close,
                                        contentDescription = "Retirer $tag",
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                        }
                    }
                }
                val suggestions = quickTags.filter { sug -> tags.none { it.equals(sug, true) } }
                if (suggestions.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        suggestions.forEach { sug ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    if (tags.size < 15) tags = tags + sug
                                },
                                label = { Text("+ $sug") },
                            )
                        }
                    }
                }
            }

            // Notes
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it.take(1000) },
                label = { Text("Notes / mots-clés personnels") },
                placeholder = { Text("Pourquoi revoir cette vidéo, moments clés...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )

            if (validationError != null) {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Annuler")
                }
                Button(
                    onClick = {
                        val normalizedUrl = VideoUrlUtils.normalizeUrl(
                            VideoUrlUtils.extractFirstUrl(url) ?: url,
                        )
                        when {
                            !VideoUrlUtils.isValidHttpUrl(normalizedUrl) ->
                                validationError = "Entrez un lien valide (ex: https://youtube.com/...)."
                            title.trim().isEmpty() ->
                                validationError = "Ajoutez un titre pour retrouver facilement la vidéo."
                            else -> {
                                val updated = (initialVideo ?: SavedVideo()).copy(
                                    title = title.trim(),
                                    url = normalizedUrl,
                                    platform = platform,
                                    creator = creator.trim(),
                                    genre = genre,
                                    durationLabel = durationLabel.trim(),
                                    notes = notes.trim(),
                                    tags = tags,
                                    watchStatus = watchStatus.name,
                                    favorite = favorite,
                                )
                                onSave(updated)
                            }
                        }
                    },
                    enabled = !isBusy,
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("save_video_button"),
                ) {
                    Text(if (isEdit) "Enregistrer" else "Sauvegarder")
                }
            }
        }
    }
}
