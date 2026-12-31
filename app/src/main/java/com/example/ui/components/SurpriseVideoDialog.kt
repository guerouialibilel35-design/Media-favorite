package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.SavedVideo
import com.example.data.WatchStatus
import com.example.ui.theme.parseHexColor
import com.example.ui.theme.platformBrandColor
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SurpriseVideoDialog(
    candidates: List<SavedVideo>,
    categoryColors: Map<String, String>,
    onDismiss: () -> Unit,
    onMarkWatched: (SavedVideo) -> Unit,
) {
    if (candidates.isEmpty()) return

    val context = LocalContext.current
    val toWatchPool = remember(candidates) {
        candidates.filter { it.statusEnum == WatchStatus.TO_WATCH }.ifEmpty { candidates }
    }

    var spinTrigger by remember { mutableIntStateOf(0) }
    var lastPickedId by remember { mutableStateOf<String?>(null) }
    var isSpinning by remember { mutableStateOf(true) }
    var currentVideo by remember(toWatchPool) { mutableStateOf(toWatchPool.random()) }

    LaunchedEffect(spinTrigger, toWatchPool) {
        isSpinning = true
        val finalCandidates = if (toWatchPool.size > 1 && lastPickedId != null) {
            toWatchPool.filter { it.id != lastPickedId }
        } else {
            toWatchPool
        }
        val winner = finalCandidates.random()
        if (toWatchPool.size > 1) {
            val steps = 6
            for (step in 0 until steps) {
                currentVideo = toWatchPool.random()
                delay(65L + step * 20L)
            }
        } else {
            delay(220L)
        }
        currentVideo = winner
        lastPickedId = winner.id
        isSpinning = false
    }

    val brandColor = platformBrandColor(currentVideo.platform)
    val categoryColor = parseHexColor(
        categoryColors[currentVideo.genre.lowercase()],
        MaterialTheme.colorScheme.primary,
    )
    val fromToWatch = candidates.any { it.statusEnum == WatchStatus.TO_WATCH }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .border(
                    0.8.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                    MaterialTheme.shapes.extraLarge,
                )
                .testTag("surprise_video_dialog"),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Header banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    brandColor.copy(alpha = 0.88f),
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.72f),
                                    MaterialTheme.colorScheme.surfaceContainerHighest,
                                ),
                            ),
                        )
                        .padding(start = 18.dp, end = 8.dp, top = 12.dp, bottom = 14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.35f),
                                    shape = CircleShape,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Casino,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text(
                                            text = if (isSpinning) "Tirage en cours..." else "Surprends-moi",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                            IconButton(onClick = onDismiss) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Fermer",
                                    tint = Color.White,
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.45f),
                                shape = CircleShape,
                            ) {
                                Text(
                                    text = currentVideo.platform,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                            Surface(
                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                shape = CircleShape,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(categoryColor),
                                    )
                                    Text(
                                        text = currentVideo.genre,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                            if (currentVideo.durationLabel.isNotBlank()) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.45f),
                                    shape = CircleShape,
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = currentVideo.durationLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AnimatedContent(
                        targetState = currentVideo,
                        transitionSpec = {
                            (fadeIn() + scaleIn(
                                initialScale = 0.94f,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                            )) togetherWith fadeOut()
                        },
                        label = "surprise_card",
                    ) { video ->
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = video.title,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (video.creator.isNotBlank()) {
                                Text(
                                    text = video.creator,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (video.notes.isNotBlank()) {
                                Text(
                                    text = video.notes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (video.tags.isNotEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    video.tags.take(4).forEach { tag ->
                                        Surface(
                                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                                            shape = CircleShape,
                                        ) {
                                            Text(
                                                text = "#$tag",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = if (fromToWatch) {
                            "Sélectionnée parmi vos ${toWatchPool.size} vidéo(s) « À voir »."
                        } else {
                            "Sélectionnée parmi les ${toWatchPool.size} vidéo(s) affichées."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    // Actions
                    Button(
                        onClick = {
                            openVideoUrl(context, currentVideo.url)
                            onDismiss()
                        },
                        enabled = !isSpinning,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("surprise_open_button"),
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Ouvrir cette vidéo")
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                onMarkWatched(currentVideo)
                                onDismiss()
                            },
                            enabled = !isSpinning && currentVideo.statusEnum != WatchStatus.WATCHED,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("surprise_watched_button"),
                        ) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Marquer Vu")
                        }
                        if (toWatchPool.size > 1) {
                            OutlinedButton(
                                onClick = { spinTrigger++ },
                                enabled = !isSpinning,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("surprise_reroll_button"),
                            ) {
                                Icon(
                                    Icons.Rounded.Casino,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Autre idée")
                            }
                        }
                    }
                }
            }
        }
    }
}
