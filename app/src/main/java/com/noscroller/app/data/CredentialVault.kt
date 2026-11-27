package com.noscroller.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class CredentialVault(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("noscroller_credentials", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    fun save(accountId: String, username: String, password: String): Boolean {
        if (username.isBlank() && password.isBlank()) {
            delete(accountId)
            return true
        }
        return try {
            val payload = json.encodeToString(SavedCredentials(username = username, password = password))
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.ENCRYPT_MODE, key)
            val encrypted = cipher.doFinal(payload.toByteArray(Charsets.UTF_8))
            val stored = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" +
                Base64.encodeToString(encrypted, Base64.NO_WRAP)
            prefs.edit().putString(accountId, stored).apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun load(accountId: String): SavedCredentials? {
        val stored = prefs.getString(accountId, null) ?: return null
        return try {
            val parts = stored.split(":", limit = 2)
            if (parts.size != 2) return null
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val payload = Base64.decode(parts[1], Base64.NO_WRAP)
            val key = getOrCreateKey()
            val cipher = Cipher.getInstance(TRANSFORM)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            val decoded = cipher.doFinal(payload)
            json.decodeFromString<SavedCredentials>(decoded.toString(Charsets.UTF_8))
        } catch (_: Exception) {
            null
        }
    }

    fun has(accountId: String): Boolean = load(accountId)?.let {
        it.username.isNotBlank() || it.password.isNotBlank()
    } == true

    fun delete(accountId: String) {
        prefs.edit().remove(accountId).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "noscroller_credentials_v1"
        private const val TRANSFORM = "AES/GCM/NoPadding"
    }
}
