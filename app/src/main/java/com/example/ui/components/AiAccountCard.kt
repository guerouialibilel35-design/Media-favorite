package com.example.ui.components

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AiVideoTitleDetector
import com.example.util.AiMode
import com.example.util.SecureAiKeyStore
import kotlinx.coroutines.launch

private const val GOOGLE_AI_STUDIO_KEYS_URL = "https://aistudio.google.com/apikey"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAccountCard() {
    val context = LocalContext.current
    val keyStore = remember(context) { SecureAiKeyStore.getInstance(context) }
    val config by keyStore.config.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var keyInput by remember { mutableStateOf("") }
    var accountLabelInput by remember(config.accountLabel) { mutableStateOf(config.accountLabel) }
    var showKey by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var statusIsError by remember { mutableStateOf(false) }
    var showEditor by remember(config.hasPersonalKey) { mutableStateOf(!config.hasPersonalKey) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier
            .fillMaxWidth()
            .border(
                0.6.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                MaterialTheme.shapes.large,
            )
            .testTag("ai_account_card"),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AccountCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp),
                    )
                    Text(
                        text = "Mon compte IA personnel",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                val badgeText = when {
                    config.mode == AiMode.PERSONAL_KEY && config.hasPersonalKey -> "Connecté"
                    config.mode == AiMode.PERSONAL_KEY -> "À configurer"
                    config.mode == AiMode.SHARED_FIREBASE -> "Partagée"
                    else -> "Coupée"
                }
                val badgeColor = when {
                    config.mode == AiMode.PERSONAL_KEY && config.hasPersonalKey -> MaterialTheme.colorScheme.primaryContainer
                    config.mode == AiMode.PERSONAL_KEY -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                }
                val badgeTextColor = when {
                    config.mode == AiMode.PERSONAL_KEY && config.hasPersonalKey -> MaterialTheme.colorScheme.onPrimaryContainer
                    config.mode == AiMode.PERSONAL_KEY -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(color = badgeColor, shape = CircleShape) {
                    Text(
                        text = badgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = badgeTextColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Text(
                text = "Chaque téléphone peut utiliser son propre compte Gmail gratuit (via une clé personnelle Google AI Studio) pour avoir son propre quota indépendant.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Mode selector
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                AiMode.entries.forEach { mode ->
                    FilterChip(
                        selected = config.mode == mode,
                        onClick = {
                            keyStore.setMode(mode)
                            statusMessage = null
                            statusIsError = false
                        },
                        label = { Text(mode.label) },
                        modifier = Modifier.testTag("ai_mode_${mode.name.lowercase()}"),
                    )
                }
            }

            when (config.mode) {
                AiMode.PERSONAL_KEY -> {
                    if (config.hasPersonalKey && !showEditor) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Text(
                                        text = config.accountLabel.ifBlank { "Compte Google AI Studio" },
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Text(
                                    text = "Clé chiffrée : ${config.maskedKey}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (config.activeModel.isNotBlank()) {
                                    Text(
                                        text = "Modèle actif : ${config.activeModel}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedButton(
                                onClick = { showEditor = true },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Modifier")
                            }
                            OutlinedButton(
                                onClick = {
                                    keyStore.clearPersonalKey()
                                    keyInput = ""
                                    accountLabelInput = ""
                                    statusMessage = "Clé personnelle effacée de cet appareil."
                                    statusIsError = false
                                    showEditor = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("clear_personal_ai_key_button"),
                            ) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Déconnecter", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    } else {
                        // Guided 3-step onboarding for creating a free personal key with any Gmail
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "En 30 secondes, 100 % gratuit :",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "1. Ouvrez Google AI Studio et connectez-vous avec votre Gmail.\n2. Appuyez sur « Create API key » (aucune carte bancaire).\n3. Copiez la clé puis collez-la ci-dessous.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(GOOGLE_AI_STUDIO_KEYS_URL)),
                                            )
                                        }.onFailure {
                                            Toast.makeText(
                                                context,
                                                "Ouvrez aistudio.google.com/apikey",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("open_aistudio_keys_button"),
                                ) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text("Ouvrir Google AI Studio")
                                }
                            }
                        }

                        OutlinedTextField(
                            value = accountLabelInput,
                            onValueChange = { accountLabelInput = it.take(80) },
                            label = { Text("Adresse Gmail ou prénom (repère local)") },
                            placeholder = { Text("ex : marie@gmail.com") },
                            leadingIcon = { Icon(Icons.Rounded.AccountCircle, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("personal_ai_label_input"),
                        )

                        OutlinedTextField(
                            value = keyInput,
                            onValueChange = {
                                keyInput = it.trim()
                                statusMessage = null
                                statusIsError = false
                            },
                            label = { Text("Clé API Google AI Studio") },
                            placeholder = { Text("AIza...") },
                            leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                            visualTransformation = if (showKey) {
                                VisualTransformation.None
                            } else {
                                PasswordVisualTransformation()
                            },
                            trailingIcon = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { showKey = !showKey }) {
                                        Icon(
                                            imageVector = if (showKey) {
                                                Icons.Rounded.VisibilityOff
                                            } else {
                                                Icons.Rounded.Visibility
                                            },
                                            contentDescription = if (showKey) "Masquer" else "Afficher",
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                            val pasted = clipboard.primaryClip
                                                ?.takeIf { it.itemCount > 0 }
                                                ?.getItemAt(0)
                                                ?.coerceToText(context)
                                                ?.toString()
                                                ?.trim()
                                                .orEmpty()
                                            if (pasted.isBlank()) {
                                                Toast.makeText(context, "Presse-papiers vide", Toast.LENGTH_SHORT).show()
                                            } else {
                                                keyInput = pasted
                                                statusMessage = null
                                                statusIsError = false
                                            }
                                        },
                                        modifier = Modifier.testTag("paste_personal_ai_key_button"),
                                    ) {
                                        Icon(
                                            Icons.Rounded.ContentPaste,
                                            contentDescription = "Coller la clé",
                                            tint = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("personal_ai_key_input"),
                        )

                        Button(
                            onClick = {
                                val trimmedKey = keyInput.trim()
                                if (!SecureAiKeyStore.isPlausibleApiKey(trimmedKey)) {
                                    statusIsError = true
                                    statusMessage = "Format de clé invalide. Collez la clé complète depuis Google AI Studio."
                                    return@Button
                                }
                                isTesting = true
                                statusMessage = "Vérification auprès de Google..."
                                statusIsError = false
                                scope.launch {
                                    val result = AiVideoTitleDetector.testAndDiscoverPersonalKey(trimmedKey)
                                    isTesting = false
                                    result.onSuccess { modelId ->
                                        val saved = keyStore.savePersonalKey(
                                            rawApiKey = trimmedKey,
                                            accountLabel = accountLabelInput,
                                            activeModel = modelId,
                                        )
                                        if (saved) {
                                            keyInput = ""
                                            showEditor = false
                                            statusIsError = false
                                            statusMessage = "Compte IA connecté ($modelId) !"
                                        } else {
                                            statusIsError = true
                                            statusMessage = "Impossible de chiffrer la clé sur cet appareil."
                                        }
                                    }.onFailure { err ->
                                        statusIsError = true
                                        statusMessage = err.message ?: "Clé refusée par Google."
                                    }
                                }
                            },
                            enabled = !isTesting && keyInput.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("save_personal_ai_key_button"),
                        ) {
                            if (isTesting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Vérification...")
                            } else {
                                Icon(Icons.Rounded.Lock, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Tester & enregistrer ma clé")
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = "Clé chiffrée localement via Android Keystore — jamais partagée.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                AiMode.SHARED_FIREBASE -> {
                    Text(
                        text = "Utilise l'IA intégrée de Clipothèque (aucune clé à saisir). Basculez sur « Ma clé Gmail » si vous préférez utiliser votre propre quota gratuit.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                AiMode.DISABLED -> {
                    Text(
                        text = "Aucun appel IA ne sera effectué : 0 token consommé. Les titres, durées et catégories continuent d'être détectés gratuitement via le web et localement.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            statusMessage?.let { msg ->
                Surface(
                    color = if (statusIsError) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (statusIsError) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        },
                        modifier = Modifier.padding(10.dp),
                    )
                }
            }
        }
    }
}
