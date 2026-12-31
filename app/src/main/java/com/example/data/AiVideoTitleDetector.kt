package com.example.data

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.util.AiMode
import com.example.util.SecureAiKeyStore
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
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AiVideoTitleDetector"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private const val REST_CONNECT_TIMEOUT_MS = 10_000
private const val REST_READ_TIMEOUT_MS = 20_000
private const val GEMINI_REST_BASE = "https://generativelanguage.googleapis.com/v1beta"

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
    data object Disabled : AiTitleDetectionResult
    data class NeedsSetup(val message: String) : AiTitleDetectionResult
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

    suspend fun testAndDiscoverPersonalKey(apiKey: String): Result<String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        if (!SecureAiKeyStore.isPlausibleApiKey(cleanKey)) {
            return@withContext Result.failure(IllegalArgumentException("Format de clé invalide."))
        }
        var connection: HttpURLConnection? = null
        try {
            connection = (URL("$GEMINI_REST_BASE/models?pageSize=100").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = REST_CONNECT_TIMEOUT_MS
                readTimeout = REST_READ_TIMEOUT_MS
                setRequestProperty("x-goog-api-key", cleanKey)
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader(Charsets.UTF_8)
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) {
                val friendly = when (code) {
                    400, 401, 403 -> "Clé API invalide ou refusée par Google. Vérifiez que la clé complète est collée."
                    429 -> "Quota gratuit temporairement atteint sur ce compte Google."
                    else -> "Erreur Google ($code) lors de la vérification."
                }
                return@withContext Result.failure(IllegalStateException(friendly))
            }
            val modelId = pickBestFlashModel(body) ?: "gemini-2.5-flash-lite"
            Result.success(modelId)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.failure(IllegalStateException("Connexion impossible à Google. Vérifiez Internet."))
        } finally {
            connection?.disconnect()
        }
    }

    private fun pickBestFlashModel(modelsJson: String): String? = runCatching {
        val arr = JSONObject(modelsJson).optJSONArray("models") ?: return null
        val excludedTokens = listOf(
            "embedding", "tts", "image", "audio", "live", "native", "robotics",
            "computer-use", "whisper", "imagen", "veo", "lyria", "aqa", "exp", "preview-tts",
        )
        val candidates = mutableListOf<String>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name").removePrefix("models/").trim()
            if (!name.startsWith("gemini-", ignoreCase = true)) continue
            val lower = name.lowercase()
            if (excludedTokens.any { it in lower }) continue
            val methods = obj.optJSONArray("supportedGenerationMethods") ?: continue
            var supportsGenerate = false
            for (m in 0 until methods.length()) {
                if (methods.optString(m) == "generateContent") {
                    supportsGenerate = true
                    break
                }
            }
            if (supportsGenerate) candidates.add(name)
        }
        if (candidates.isEmpty()) return null
        // Prefer flash-lite (fastest, highest free-tier limits), then flash, then any gemini model
        candidates
            .sortedWith(
                compareByDescending<String> { it.contains("flash-lite", ignoreCase = true) }
                    .thenByDescending { it.contains("flash", ignoreCase = true) }
                    .thenBy { it.contains("preview", ignoreCase = true) }
                    .thenByDescending { it },
            )
            .firstOrNull()
    }.getOrNull()

    suspend fun detectTitle(
        context: Context,
        url: String,
        platform: String,
        rawTitle: String = "",
        rawDescription: String = "",
        rawCreator: String = "",
        sharedCaption: String = "",
    ): AiTitleDetectionResult {
        val keyStore = SecureAiKeyStore.getInstance(context)
        val aiConfig = keyStore.currentConfig()

        if (aiConfig.mode == AiMode.DISABLED) {
            return AiTitleDetectionResult.Disabled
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

        if (aiConfig.mode == AiMode.PERSONAL_KEY) {
            val personalKey = keyStore.getDecryptedApiKey()
            if (personalKey.isBlank()) {
                return AiTitleDetectionResult.NeedsSetup(
                    "Ajoutez votre clé IA personnelle (onglet Thèmes) pour activer votre compte Gmail gratuit.",
                )
            }
            return detectWithPersonalKey(keyStore, personalKey, prompt)
        }

        if (!ensureFirebaseInitialized(context)) {
            return AiTitleDetectionResult.NeedsSetup(
                "Configurez votre clé IA personnelle (onglet Thèmes) pour utiliser votre compte Gmail gratuit.",
            )
        }

        return try {
            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            parseAiJsonResult(jsonString)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI title detection timed out after fallback", e)
            AiTitleDetectionResult.Error("Délai d'analyse IA dépassé.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: IllegalStateException) {
            Log.e(TAG, "FirebaseApp unavailable during AI detection", e)
            AiTitleDetectionResult.NeedsSetup(
                "Configurez votre clé IA personnelle dans l'onglet Thèmes.",
            )
        } catch (e: Exception) {
            Log.e(TAG, "AI title detection failed", e)
            val raw = e.localizedMessage?.takeIf { it.isNotBlank() } ?: "Erreur lors de l'analyse IA."
            val friendly = when {
                raw.contains("AppCheck", ignoreCase = true) ||
                    raw.contains("app check", ignoreCase = true) ||
                    raw.contains("403") ->
                    if (BuildConfig.DEBUG) {
                        "App Check refusé (ou passez sur « Ma clé Gmail » dans Thèmes)."
                    } else {
                        "IA intégrée indisponible (passez sur « Ma clé Gmail » dans Thèmes)."
                    }
                else -> raw
            }
            AiTitleDetectionResult.Error(friendly)
        }
    }

    private suspend fun detectWithPersonalKey(
        keyStore: SecureAiKeyStore,
        apiKey: String,
        prompt: String,
    ): AiTitleDetectionResult = withContext(Dispatchers.IO) {
        val candidates = buildList {
            keyStore.getCachedModel().takeIf { it.isNotBlank() }?.let(this::add)
            add("gemini-2.5-flash-lite")
            add("gemini-2.5-flash")
        }.distinct()

        val payload = buildRestRequestBody(prompt)
        var lastError = "Erreur lors de l'analyse IA."

        for (modelId in candidates) {
            var connection: HttpURLConnection? = null
            try {
                val endpoint = "$GEMINI_REST_BASE/models/$modelId:generateContent"
                connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = REST_CONNECT_TIMEOUT_MS
                    readTimeout = REST_READ_TIMEOUT_MS
                    setRequestProperty("x-goog-api-key", apiKey)
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Accept", "application/json")
                }
                connection.outputStream.use { out ->
                    out.write(payload.toByteArray(Charsets.UTF_8))
                }
                val code = connection.responseCode
                val body = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() }
                    .orEmpty()

                if (code in 200..299) {
                    val text = extractCandidateText(body)
                    if (text.isBlank()) {
                        return@withContext AiTitleDetectionResult.Error("Réponse IA vide.")
                    }
                    if (modelId != keyStore.getCachedModel()) {
                        keyStore.setCachedModel(modelId)
                    }
                    return@withContext parseAiJsonResult(text)
                }

                when (code) {
                    400, 401, 403 -> {
                        return@withContext AiTitleDetectionResult.Error(
                            "Clé IA personnelle invalide ou refusée (vérifiez dans Thèmes).",
                        )
                    }
                    404 -> {
                        lastError = "Modèle IA indisponible sur ce compte."
                        continue
                    }
                    429 -> {
                        lastError = "Quota gratuit temporairement atteint sur ce compte Gmail."
                        continue
                    }
                    503, 504 -> {
                        lastError = "Service IA temporairement surchargé."
                        continue
                    }
                    else -> {
                        lastError = "Erreur Google ($code)."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                lastError = "Délai ou erreur réseau lors de l'appel à votre compte IA."
            } finally {
                connection?.disconnect()
            }
        }
        AiTitleDetectionResult.Error(lastError)
    }

    private fun buildRestRequestBody(prompt: String): String {
        val schema = JSONObject().apply {
            put("type", "OBJECT")
            put(
                "properties",
                JSONObject().apply {
                    put("found", JSONObject().put("type", "BOOLEAN"))
                    put("title", JSONObject().put("type", "STRING"))
                    put("creator", JSONObject().put("type", "STRING"))
                    put("duration", JSONObject().put("type", "STRING"))
                },
            )
            put("required", JSONArray(listOf("found", "title", "creator", "duration")))
        }
        val genConfig = JSONObject().apply {
            put("responseMimeType", "application/json")
            put("responseSchema", schema)
            put("maxOutputTokens", 512)
        }
        val content = JSONObject().apply {
            put("parts", JSONArray().put(JSONObject().put("text", prompt)))
        }
        return JSONObject().apply {
            put("contents", JSONArray().put(content))
            put("generationConfig", genConfig)
        }.toString()
    }

    private fun extractCandidateText(responseBody: String): String = runCatching {
        val root = JSONObject(responseBody)
        val candidates = root.optJSONArray("candidates") ?: return ""
        val first = candidates.optJSONObject(0) ?: return ""
        val parts = first.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            sb.append(parts.optJSONObject(i)?.optString("text").orEmpty())
        }
        sb.toString().trim()
    }.getOrDefault("")

    private fun parseAiJsonResult(jsonString: String): AiTitleDetectionResult {
        if (jsonString.isBlank()) {
            return AiTitleDetectionResult.Error("Réponse IA vide.")
        }
        return try {
            val cleaned = jsonString
                .trim()
                .removePrefix("```json")
                .removePrefix("```")
                .removeSuffix("```")
                .trim()
            val json = JSONObject(cleaned)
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
        } catch (_: Exception) {
            AiTitleDetectionResult.Error("Réponse IA illisible.")
        }
    }
}
