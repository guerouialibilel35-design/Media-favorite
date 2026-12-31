package com.example.util

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AiMode(val label: String) {
    PERSONAL_KEY("Ma clé Gmail"),
    SHARED_FIREBASE("IA intégrée"),
    DISABLED("Sans IA");

    companion object {
        fun fromRaw(raw: String?): AiMode =
            entries.firstOrNull { it.name == raw } ?: PERSONAL_KEY
    }
}

data class AiAccountConfig(
    val mode: AiMode = AiMode.PERSONAL_KEY,
    val hasPersonalKey: Boolean = false,
    val maskedKey: String = "",
    val accountLabel: String = "",
    val activeModel: String = "",
)

/**
 * Encrypts and stores each device's personal Gemini API key locally using
 * Android Keystore (AES/GCM/NoPadding). No key is bundled in the APK or sent
 * to any developer backend.
 */
class SecureAiKeyStore private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    private val _config = MutableStateFlow(loadConfig())
    val config: StateFlow<AiAccountConfig> = _config.asStateFlow()

    fun currentConfig(): AiAccountConfig = _config.value

    fun getDecryptedApiKey(): String {
        val encoded = prefs.getString(KEY_ENCRYPTED_API_KEY, null) ?: return ""
        return runCatching {
            val parts = encoded.split(":", limit = 2)
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherText), Charsets.UTF_8).trim()
        }.getOrDefault("")
    }

    fun getCachedModel(): String = prefs.getString(KEY_ACTIVE_MODEL, "").orEmpty()

    fun setCachedModel(modelId: String) {
        val clean = modelId.trim()
        prefs.edit().putString(KEY_ACTIVE_MODEL, clean).apply()
        _config.value = _config.value.copy(activeModel = clean)
    }

    fun savePersonalKey(
        rawApiKey: String,
        accountLabel: String,
        activeModel: String = getCachedModel(),
    ): Boolean {
        val cleanKey = rawApiKey.trim()
        if (!isPlausibleApiKey(cleanKey)) return false
        val encrypted = encrypt(cleanKey) ?: return false
        val cleanLabel = accountLabel.trim().take(80)
        val cleanModel = activeModel.trim().take(80)
        prefs.edit()
            .putString(KEY_ENCRYPTED_API_KEY, encrypted)
            .putString(KEY_ACCOUNT_LABEL, cleanLabel)
            .putString(KEY_MASKED_KEY, maskKey(cleanKey))
            .putString(KEY_ACTIVE_MODEL, cleanModel)
            .putString(KEY_AI_MODE, AiMode.PERSONAL_KEY.name)
            .apply()
        _config.value = loadConfig()
        return true
    }

    fun updateAccountLabel(accountLabel: String) {
        prefs.edit().putString(KEY_ACCOUNT_LABEL, accountLabel.trim().take(80)).apply()
        _config.value = loadConfig()
    }

    fun setMode(mode: AiMode) {
        prefs.edit().putString(KEY_AI_MODE, mode.name).apply()
        _config.value = loadConfig()
    }

    fun clearPersonalKey() {
        prefs.edit()
            .remove(KEY_ENCRYPTED_API_KEY)
            .remove(KEY_MASKED_KEY)
            .remove(KEY_ACCOUNT_LABEL)
            .remove(KEY_ACTIVE_MODEL)
            .apply()
        _config.value = loadConfig()
    }

    private fun loadConfig(): AiAccountConfig {
        val hasKey = !prefs.getString(KEY_ENCRYPTED_API_KEY, null).isNullOrBlank()
        val storedModeRaw = prefs.getString(KEY_AI_MODE, null)
        // Default to PERSONAL_KEY so every phone uses its own Gmail free-tier quota
        // (users can still switch to SHARED_FIREBASE or DISABLED anytime).
        val resolvedMode = AiMode.fromRaw(storedModeRaw)
        return AiAccountConfig(
            mode = resolvedMode,
            hasPersonalKey = hasKey,
            maskedKey = prefs.getString(KEY_MASKED_KEY, "").orEmpty(),
            accountLabel = prefs.getString(KEY_ACCOUNT_LABEL, "").orEmpty(),
            activeModel = prefs.getString(KEY_ACTIVE_MODEL, "").orEmpty(),
        )
    }

    private fun encrypt(plainText: String): String? = runCatching {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
        val cipherB64 = Base64.encodeToString(
            cipher.doFinal(plainText.toByteArray(Charsets.UTF_8)),
            Base64.NO_WRAP,
        )
        "$ivB64:$cipherB64"
    }.getOrNull()

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
        if (existing != null) return existing
        val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEYSTORE_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }

    companion object {
        private const val PREFS_NAME = "clipotheque_secure_ai"
        private const val KEYSTORE_ALIAS = "clipotheque_personal_ai_key_v1"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128

        private const val KEY_AI_MODE = "ai_mode"
        private const val KEY_ENCRYPTED_API_KEY = "enc_api_key"
        private const val KEY_MASKED_KEY = "masked_api_key"
        private const val KEY_ACCOUNT_LABEL = "account_label"
        private const val KEY_ACTIVE_MODEL = "active_model"

        @Volatile
        private var instance: SecureAiKeyStore? = null

        fun getInstance(context: Context): SecureAiKeyStore =
            instance ?: synchronized(this) {
                instance ?: SecureAiKeyStore(context.applicationContext).also { instance = it }
            }

        fun isPlausibleApiKey(raw: String): Boolean {
            val clean = raw.trim()
            return clean.length in 16..256 && clean.none(Char::isWhitespace)
        }

        fun maskKey(key: String): String {
            val clean = key.trim()
            return if (clean.length <= 8) "••••"
            else "${clean.take(4)}••••••${clean.takeLast(4)}"
        }
    }
}
