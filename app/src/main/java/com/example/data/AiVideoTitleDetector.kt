package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.util.ensureFirebaseInitialized
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiVideoTitleDetector"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface AiTitleDetectionResult {
    data class Found(
        val title: String,
        val creator: String = "",
        val durationLabel: String = "",
    ) : AiTitleDetectionResult
    data object NotFound : AiTitleDetectionResult
    data class Error(val message: String) : AiTitleDetectionResult
}

object AiVideoTitleDetector {
    private val titleSchema = Schema.obj(
        properties = mapOf(
            "found" to Schema.boolean(
                description = "true si un titre pertinent de vidéo peut être déterminé avec certitude à partir des indices, false sinon",
            ),
            "title" to Schema.string(
                description = "Titre clair, court et naturel de la vidéo (sans hashtags excessifs, sans suffixe de plateforme, max 120 caractères). Chaîne vide si found=false.",
            ),
            "creator" to Schema.string(
                description = "Nom ou @pseudo du créateur si identifiable dans les indices, sinon chaîne vide.",
            ),
            "duration" to Schema.string(
                description = "Durée au format MM:SS ou H:MM:SS UNIQUEMENT si elle est explicitement présente dans les indices (ex: '4:30', '1:05:10'), sinon chaîne vide. Ne jamais inventer.",
            ),
        ),
    )

    private fun modelConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = titleSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = modelConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = modelConfig(ThinkingLevel.MINIMAL),
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun detectTitle(
        context: Context,
        url: String,
        platform: String,
        rawTitle: String = "",
        rawDescription: String = "",
        rawCreator: String = "",
        sharedCaption: String = "",
    ): AiTitleDetectionResult {
        if (!ensureFirebaseInitialized(context)) {
            return AiTitleDetectionResult.Error(
                "Firebase absent de cet APK (exportez depuis AI Studio ou ajoutez le secret GOOGLE_SERVICES_JSON sur GitHub).",
            )
        }

        val prompt = buildString {
            appendLine("Tu es un assistant qui extrait et nettoie le titre d'une vidéo à partir des informations disponibles.")
            appendLine("Règles strictes :")
            appendLine("1. Ne JAMAIS inventer un titre si aucun indice sémantique ne décrit la vidéo (par ex. seulement un ID aléatoire comme 'dQw4w9WgXcQ' ou 'reel/C9xAbc123'). Dans ce cas, renvoie found=false et title=\"\".")
            appendLine("2. Si un titre brut, une description, un texte partagé ou un slug lisible d'URL contient le sujet de la vidéo, produis un titre propre, concis et naturel (max 120 caractères) sans suffixes '- YouTube', '| TikTok', 'sur Instagram', sans bruit promotionnel ni suite de hashtags.")
            appendLine("3. Conserve la langue d'origine du titre (français ou autre).")
            appendLine("4. Renseigne creator uniquement s'il est visible dans les indices.")
            appendLine("5. Renseigne duration (MM:SS ou H:MM:SS) uniquement si une durée est explicitement indiquée dans les indices ; ne jamais deviner.")
            appendLine()
            appendLine("Plateforme : $platform")
            appendLine("URL : $url")
            if (rawTitle.isNotBlank()) appendLine("Titre brut détecté : $rawTitle")
            if (rawCreator.isNotBlank()) appendLine("Créateur brut : $rawCreator")
            if (sharedCaption.isNotBlank()) appendLine("Texte partagé avec le lien : $sharedCaption")
            if (rawDescription.isNotBlank()) appendLine("Description / extrait de page : ${rawDescription.take(600)}")
        }

        return try {
            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonString.isBlank()) {
                return AiTitleDetectionResult.Error("Réponse IA vide.")
            }
            val json = JSONObject(jsonString)
            val found = json.optBoolean("found", false)
            val aiTitle = json.optString("title", "").trim().take(140)
            val aiCreator = json.optString("creator", "").trim().take(80)
            val rawAiDuration = json.optString("duration", "").trim()
            val aiDuration = VideoMetadataFetcher.parseAnyDurationToLabel(rawAiDuration).orEmpty()
            if (found && aiTitle.length >= 2) {
                AiTitleDetectionResult.Found(
                    title = aiTitle,
                    creator = aiCreator,
                    durationLabel = aiDuration,
                )
            } else {
                AiTitleDetectionResult.NotFound
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI title detection timed out after fallback", e)
            AiTitleDetectionResult.Error("Délai d'analyse IA dépassé.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            Log.e(TAG, "FirebaseApp unavailable during AI detection", e)
            AiTitleDetectionResult.Error(
                "Firebase non initialisé dans cet APK (exportez depuis AI Studio ou ajoutez GOOGLE_SERVICES_JSON sur GitHub).",
            )
        } catch (e: Exception) {
            Log.e(TAG, "AI title detection failed", e)
            val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Erreur lors de l'analyse IA."
            val friendly = when {
                raw.contains("AppCheck", ignoreCase = true) ||
                    raw.contains("app check", ignoreCase = true) ||
                    raw.contains("403") ->
                    if (BuildConfig.DEBUG) {
                        "App Check refusé (ajoutez le jeton de l'onglet Thèmes dans Firebase Console)."
                    } else {
                        "App Check (reCAPTCHA) refusé : $raw"
                    }
                else -> raw
            }
            AiTitleDetectionResult.Error(friendly)
        }
    }
}
