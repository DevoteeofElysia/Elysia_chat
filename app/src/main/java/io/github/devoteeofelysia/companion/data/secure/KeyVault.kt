package io.github.devoteeofelysia.companion.data.secure

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * API Key 用 Android Keystore 里的 AES-256-GCM 密钥加密后存本地。
 * 不用已弃用的 EncryptedSharedPreferences。
 */
class KeyVault(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(apiKey: String) = saveSecret(KEY_CIPHER, apiKey)

    fun load(): String? = loadSecret(KEY_CIPHER)

    fun clear() {
        prefs.edit().remove(KEY_CIPHER).apply()
    }

    fun hasKey(): Boolean = !load().isNullOrBlank()

    fun saveMiniMaxKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            prefs.edit().remove(KEY_MINIMAX_CIPHER).apply()
        } else {
            saveSecret(KEY_MINIMAX_CIPHER, trimmed)
        }
    }

    fun loadMiniMaxKey(): String? = loadSecret(KEY_MINIMAX_CIPHER)

    fun hasMiniMaxKey(): Boolean = !loadMiniMaxKey().isNullOrBlank()

    fun clearMiniMaxKey() {
        prefs.edit().remove(KEY_MINIMAX_CIPHER).apply()
    }

    private fun saveSecret(prefKey: String, value: String) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        val payload = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
            Base64.encodeToString(encrypted, Base64.NO_WRAP)
        prefs.edit().putString(prefKey, payload).apply()
    }

    private fun loadSecret(prefKey: String): String? {
        val payload = prefs.getString(prefKey, null) ?: return null
        return try {
            val parts = payload.split(":")
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val data = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(data), Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    companion object {
        private const val PREFS = "elysia_secure"
        private const val KEY_CIPHER = "api_key_cipher"
        private const val KEY_MINIMAX_CIPHER = "minimax_key_cipher"
        private const val ALIAS = "elysia_api_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
