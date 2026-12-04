package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import com.example.domain.ProviderType
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val TAG = "EncryptedCredsStore"
private const val PREFS_NAME = "master_studio_secure_providers"
private const val KEY_ALIAS = "master_ai_studio_provider_aes_key"
private const val ANDROID_KEYSTORE = "AndroidKeyStore"
private const val AES_MODE = "AES/GCM/NoPadding"

class EncryptedCredentialsStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        } catch (e: Exception) {
            Log.w(TAG, "AndroidKeyStore unavailable in current runtime: ${e.message}")
            null
        }
    }

    fun saveApiKey(provider: ProviderType, apiKey: String) {
        val trimmed = apiKey.trim()
        val keyPref = "key_${provider.name}"
        if (trimmed.isEmpty()) {
            prefs.edit().remove(keyPref).apply()
            return
        }
        val secretKey = getOrCreateKey()
        if (secretKey != null) {
            try {
                val cipher = Cipher.getInstance(AES_MODE)
                cipher.init(Cipher.ENCRYPT_MODE, secretKey)
                val iv = cipher.iv
                val encrypted = cipher.doFinal(trimmed.toByteArray(StandardCharsets.UTF_8))
                val packed = Base64.encodeToString(iv, Base64.NO_WRAP) + ":" +
                    Base64.encodeToString(encrypted, Base64.NO_WRAP)
                prefs.edit().putString(keyPref, packed).apply()
                return
            } catch (e: Exception) {
                Log.e(TAG, "Encryption failed for ${provider.name}", e)
            }
        }
        // Fallback only when KeyStore hardware/emulator provider is unavailable (e.g. JVM unit tests)
        prefs.edit().putString(keyPref, "plain:" + Base64.encodeToString(trimmed.toByteArray(StandardCharsets.UTF_8), Base64.NO_WRAP)).apply()
    }

    fun getApiKey(provider: ProviderType): String {
        val stored = prefs.getString("key_${provider.name}", null) ?: return ""
        if (stored.startsWith("plain:")) {
            return try {
                String(Base64.decode(stored.removePrefix("plain:"), Base64.NO_WRAP), StandardCharsets.UTF_8)
            } catch (_: Exception) {
                ""
            }
        }
        val parts = stored.split(":", limit = 2)
        if (parts.size != 2) return ""
        val secretKey = getOrCreateKey() ?: return ""
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherText = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(AES_MODE)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherText), StandardCharsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Decryption failed for ${provider.name}", e)
            ""
        }
    }

    fun hasApiKey(provider: ProviderType): Boolean = getApiKey(provider).isNotBlank()

    fun clearApiKey(provider: ProviderType) {
        prefs.edit().remove("key_${provider.name}").apply()
    }

    fun saveEndpoint(provider: ProviderType, endpoint: String) {
        prefs.edit().putString("endpoint_${provider.name}", endpoint.trim()).apply()
    }

    fun getEndpoint(provider: ProviderType, defaultUrl: String): String =
        prefs.getString("endpoint_${provider.name}", null)?.takeIf { it.isNotBlank() } ?: defaultUrl

    fun setProviderEnabled(provider: ProviderType, enabled: Boolean) {
        prefs.edit().putBoolean("enabled_${provider.name}", enabled).apply()
    }

    fun isProviderEnabled(provider: ProviderType, defaultEnabled: Boolean = true): Boolean =
        prefs.getBoolean("enabled_${provider.name}", defaultEnabled)
}
