package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ButtonDefaults
import com.example.data.AiTitleDetectionResult
import com.example.data.AiVideoTitleDetector
import com.example.data.SavedVideo
import com.example.data.SmartCategorySuggester
import com.example.data.StarterTagSuggestions
import com.example.data.VideoMetadataFetcher
import com.example.data.VideoUrlUtils
import com.example.data.WatchStatus
import com.example.ui.theme.parseHexColor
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
    suggestedFallbackTitle: String,
    availablePlatforms: List<String>,
    availableGenres: List<String>,
    availableTags: List<String>,
    categoryColors: Map<String, String> = emptyMap(),
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onSave: (SavedVideo) -> Unit,
    onDelete: (() -> Unit)? = null,
    onOpenAiSettings: (() -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEdit = initialVideo != null
    val scope = rememberCoroutineScope()
    val context = LocalContext.current.applicationContext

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
    var titleDetectIsError by remember { mutableStateOf(false) }
    var titleDetectIsSuccess by remember { mutableStateOf(false) }
    var titleDetectNeedsAiSetup by remember { mutableStateOf(false) }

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
        mutableStateOf(initialVideo?.genre ?: availableGenres.firstOrNull() ?: "Humour")
    }
    var genreEditedByUser by remember(initialVideo) { mutableStateOf(initialVideo != null) }
    var durationLabel by remember(initialVideo) { mutableStateOf(initialVideo?.durationLabel.orEmpty()) }
    var durationEditedByUser by remember(initialVideo) {
        mutableStateOf(initialVideo?.durationLabel?.isNotBlank() == true)
    }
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
            if (force) {
                titleDetectIsError = true
                titleDetectIsSuccess = false
                titleDetectMessage = "Entrez d'abord un lien vidéo valide."
            }
            return
        }
        if (!force && candidate == lastFetchedUrl) return
        if (!force && (isEdit || titleEditedByUser)) return

        lastFetchedUrl = candidate
        isFetchingTitle = true
        titleDetectIsError = false
        titleDetectIsSuccess = false
        titleDetectNeedsAiSetup = false
        titleDetectMessage = "Analyse du lien et détection du titre..."
        try {
            val webContext = VideoMetadataFetcher.fetchMetadataContext(candidate)
            val resolvedUrl = webContext?.resolvedUrl ?: candidate
            val webTitle = webContext?.title.orEmpty()
            val webCreator = webContext?.creator.orEmpty()
            val webDescription = webContext?.description.orEmpty()
            val webDuration = webContext?.durationLabel.orEmpty()
            val sharedHint = prefillTitle.orEmpty()

            if (webTitle.isNotBlank() && (force || !titleEditedByUser || title.isBlank())) {
                title = webTitle.take(140)
                titleEditedByUser = false
                validationError = null
            }
            if (webCreator.isNotBlank() && (creator.isBlank() || force)) {
                creator = webCreator.take(80)
            }
            if (webDuration.isNotBlank() && (force || !durationEditedByUser || durationLabel.isBlank())) {
                durationLabel = webDuration.take(20)
                durationEditedByUser = false
            }

            val shouldCallAi = force || webContext == null || !webContext.hasCleanTitle
            if (!shouldCallAi && webTitle.isNotBlank()) {
                val suggestedCat = if (!genreEditedByUser) {
                    SmartCategorySuggester.suggestCategory(
                        title = title,
                        url = resolvedUrl,
                        notes = "$webDescription $notes",
                        availableCategories = availableGenres,
                    )
                } else null
                if (suggestedCat != null) genre = suggestedCat
                titleDetectIsSuccess = true
                titleDetectIsError = false
                val durationSuffix = if (webDuration.isNotBlank()) " · $webDuration" else ""
                titleDetectMessage = if (suggestedCat != null) {
                    "Titre détecté$durationSuffix · Classée : $suggestedCat"
                } else {
                    "Titre détecté automatiquement$durationSuffix"
                }
                return
            }

            titleDetectMessage = "Renforcement du titre via l'IA..."
            when (
                val aiResult = AiVideoTitleDetector.detectTitle(
                    context = context,
                    url = resolvedUrl,
                    platform = platform,
                    rawTitle = if (force && title.isNotBlank() && title != suggestedFallbackTitle) title else webTitle,
                    rawDescription = webDescription,
                    rawCreator = webCreator.ifBlank { creator },
                    sharedCaption = sharedHint,
                )
            ) {
                is AiTitleDetectionResult.Found -> {
                    title = aiResult.title.take(140)
                    if (aiResult.creator.isNotBlank() && (creator.isBlank() || force)) {
                        creator = aiResult.creator.take(80)
                    }
                    if (aiResult.durationLabel.isNotBlank() && (force || !durationEditedByUser || durationLabel.isBlank())) {
                        durationLabel = aiResult.durationLabel.take(20)
                        durationEditedByUser = false
                    }
                    val suggestedCat = if (!genreEditedByUser) {
                        SmartCategorySuggester.suggestCategory(
                            title = title,
                            url = resolvedUrl,
                            notes = "$webDescription $notes",
                            availableCategories = availableGenres,
                        )
                    } else null
                    if (suggestedCat != null) genre = suggestedCat
                    titleEditedByUser = false
                    validationError = null
                    titleDetectIsSuccess = true
                    titleDetectIsError = false
                    val detectedDuration = durationLabel.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    titleDetectMessage = if (suggestedCat != null) {
                        "Titre affiné par l'IA$detectedDuration · Classée : $suggestedCat"
                    } else {
                        "Titre détecté et affiné par l'IA$detectedDuration"
                    }
                }
                AiTitleDetectionResult.Disabled -> {
                    titleDetectNeedsAiSetup = false
                    val durSuffix = durationLabel.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    if (webTitle.isNotBlank()) {
                        title = webTitle.take(140)
                        titleDetectIsSuccess = true
                        titleDetectIsError = false
                        titleDetectMessage = "Titre web utilisé$durSuffix (IA désactivée)"
                    } else if (title.isBlank()) {
                        title = suggestedFallbackTitle
                        titleEditedByUser = false
                        validationError = null
                        titleDetectIsSuccess = false
                        titleDetectIsError = false
                        titleDetectMessage = "IA désactivée$durSuffix — numéroté : $suggestedFallbackTitle"
                    } else {
                        titleDetectMessage = "IA désactivée dans Thèmes$durSuffix (0 token)"
                    }
                }
                is AiTitleDetectionResult.NeedsSetup -> {
                    titleDetectNeedsAiSetup = true
                    titleDetectIsError = false
                    titleDetectIsSuccess = false
                    val durSuffix = durationLabel.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    if (webTitle.isNotBlank()) {
                        title = webTitle.take(140)
                        titleDetectMessage = "Titre web utilisé$durSuffix · ${aiResult.message}"
                    } else if (title.isBlank()) {
                        title = suggestedFallbackTitle
                        titleEditedByUser = false
                        validationError = null
                        titleDetectMessage = "${aiResult.message}$durSuffix"
                    } else {
                        titleDetectMessage = "${aiResult.message}$durSuffix"
                    }
                }
                AiTitleDetectionResult.NotFound -> {
                    titleDetectNeedsAiSetup = false
                    val durSuffix = durationLabel.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                    if (webTitle.isNotBlank()) {
                        title = webTitle.take(140)
                        titleDetectIsSuccess = true
                        titleDetectIsError = false
                        titleDetectMessage = "Titre détecté automatiquement$durSuffix"
                    } else if (title.isBlank()) {
                        title = suggestedFallbackTitle
                        titleEditedByUser = false
                        validationError = null
                        titleDetectIsSuccess = false
                        titleDetectIsError = false
                        titleDetectMessage = "Titre introuvable$durSuffix — numéroté : $suggestedFallbackTitle"
                    } else {
                        titleDetectMessage = "Aucun meilleur titre trouvé par l'IA$durSuffix"
                    }
                }
                is AiTitleDetectionResult.Error -> {
                    titleDetectIsError = true
                    titleDetectIsSuccess = false
                    if (webTitle.isNotBlank()) {
                        title = webTitle.take(140)
                        titleDetectMessage = "Titre web utilisé (IA indisponible : ${aiResult.message})"
                    } else if (title.isBlank()) {
                        title = suggestedFallbackTitle
                        titleEditedByUser = false
                        validationError = null
                        titleDetectMessage = "IA indisponible (${aiResult.message}) — titre : $suggestedFallbackTitle"
                    } else {
                        titleDetectMessage = "IA indisponible : ${aiResult.message}"
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            titleDetectIsError = true
            titleDetectIsSuccess = false
            if (title.isBlank()) {
                title = suggestedFallbackTitle
                titleEditedByUser = false
                titleDetectMessage = "Détection impossible — titre par défaut : $suggestedFallbackTitle"
            } else {
                titleDetectMessage = "Détection impossible — vérifiez votre connexion"
            }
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
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (url.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    url = ""
                                    validationError = null
                                },
                                modifier = Modifier.testTag("clear_url_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Effacer le lien",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clipText = clipboard.primaryClip
                                    ?.takeIf { it.itemCount > 0 }
                                    ?.getItemAt(0)
                                    ?.coerceToText(context)
                                    ?.toString()
                                    ?.trim()
                                    .orEmpty()
                                if (clipText.isBlank()) {
                                    Toast.makeText(context, "Presse-papiers vide", Toast.LENGTH_SHORT).show()
                                } else {
                                    val extracted = VideoUrlUtils.extractFirstUrl(clipText) ?: clipText
                                    url = extracted
                                    validationError = null
                                    val detected = VideoUrlUtils.detectPlatform(extracted)
                                    if (detected != "Autre") platform = detected
                                    val suggested = VideoUrlUtils.suggestCreatorFromUrl(extracted)
                                    if (suggested.isNotBlank() && creator.isBlank()) creator = suggested
                                    if (!isEdit) {
                                        titleEditedByUser = false
                                        durationEditedByUser = false
                                        durationLabel = ""
                                        lastFetchedUrl = ""
                                    }
                                }
                            },
                            modifier = Modifier.testTag("paste_url_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = "Coller le lien",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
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
                    titleDetectIsError = false
                    titleDetectIsSuccess = false
                    validationError = null
                },
                label = { Text("Titre de la vidéo") },
                placeholder = { Text("Automatique ($suggestedFallbackTitle)") },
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
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Détecter et améliorer le titre avec l'IA",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
                singleLine = true,
                supportingText = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = titleDetectMessage ?: "Détection auto + IA (ou $suggestedFallbackTitle)",
                                color = when {
                                    titleDetectIsError -> MaterialTheme.colorScheme.error
                                    titleDetectIsSuccess -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("${title.length}/140")
                        }
                        if (titleDetectNeedsAiSetup && onOpenAiSettings != null) {
                            InputChip(
                                selected = false,
                                onClick = onOpenAiSettings,
                                label = { Text("Configurer mon compte IA") },
                                modifier = Modifier.testTag("sheet_open_ai_settings_chip"),
                            )
                        }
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

            // Genre / Category selector with smart auto-classification
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Catégorie",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    InputChip(
                        selected = false,
                        onClick = {
                            val suggested = SmartCategorySuggester.suggestCategory(
                                title = title,
                                url = url,
                                notes = "$notes ${tags.joinToString(" ")}",
                                availableCategories = availableGenres,
                            )
                            if (suggested != null) {
                                genre = suggested
                                genreEditedByUser = true
                                Toast.makeText(
                                    context,
                                    "Catégorie suggérée : $suggested",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                Toast.makeText(
                                    context,
                                    "Aucune correspondance automatique trouvée",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                        leadingIcon = {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        },
                        label = { Text("Auto-classer") },
                        modifier = Modifier.testTag("auto_classify_category_chip"),
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    availableGenres.forEach { g ->
                        val dot = parseHexColor(
                            categoryColors[g.lowercase()],
                            MaterialTheme.colorScheme.primary,
                        )
                        FilterChip(
                            selected = genre == g,
                            onClick = {
                                genre = g
                                genreEditedByUser = true
                            },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(dot),
                                )
                            },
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
                    onValueChange = {
                        durationLabel = it.take(20)
                        durationEditedByUser = it.isNotBlank()
                    },
                    label = { Text("Durée") },
                    placeholder = { Text("Auto (04:30)") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.9f)
                        .testTag("video_duration_input"),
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

            if (isEdit && onDelete != null) {
                OutlinedButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sheet_delete_video_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Supprimer cette vidéo de la liste")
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
                        if (!VideoUrlUtils.isValidHttpUrl(normalizedUrl)) {
                            validationError = "Entrez un lien valide (ex: https://youtube.com/...)."
                        } else {
                            val resolvedTitle = title.trim().ifBlank { suggestedFallbackTitle }
                            val updated = (initialVideo ?: SavedVideo()).copy(
                                title = resolvedTitle,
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
