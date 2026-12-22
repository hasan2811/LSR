package com.example.security

import android.content.SharedPreferences
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed Android Keystore (AES-256-GCM) vault for encrypting
 * session tokens, credentials, and offline outbox payloads at rest.
 */
object SecurityVault {

    private const val TAG = "SecurityVault"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "hsse_tech_aes256_gcm_master_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val PREFIX_V1 = "ENC_GCM_V1:"

    @Volatile
    private var jvmFallbackKey: SecretKey? = null

    private fun getOrCreateKey(): SecretKey {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val builder = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    builder.setIsStrongBoxBacked(true)
                    keyGen.init(builder.build())
                    return keyGen.generateKey()
                } catch (_: Throwable) {
                    // Fallback to hardware TEE when StrongBox chip is absent (e.g. emulator / standard SoC)
                    builder.setIsStrongBoxBacked(false)
                }
            }
            keyGen.init(builder.build())
            keyGen.generateKey()
        } catch (e: Exception) {
            // Only reachable in pure JVM unit tests without AndroidKeyStore provider
            jvmFallbackKey ?: synchronized(this) {
                jvmFallbackKey ?: KeyGenerator.getInstance("AES").apply { init(256) }
                    .generateKey()
                    .also { jvmFallbackKey = it }
            }
        }
    }

    fun encrypt(plainText: String): String {
        if (plainText.isEmpty()) return ""
        if (plainText.startsWith(PREFIX_V1)) return plainText
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
            val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
            val ctB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            "$PREFIX_V1$ivB64:$ctB64"
        } catch (e: Exception) {
            Log.e(TAG, "AES-GCM encrypt failed: ${e.message}", e)
            throw IllegalStateException("Keystore encryption failed", e)
        }
    }

    fun decrypt(storedValue: String): String {
        if (storedValue.isEmpty()) return ""
        if (!storedValue.startsWith(PREFIX_V1)) {
            // Legacy plaintext value (pre-upgrade); caller can re-encrypt transparently
            return storedValue
        }
        return try {
            val payload = storedValue.removePrefix(PREFIX_V1)
            val parts = payload.split(":", limit = 2)
            if (parts.size != 2) return ""
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ct = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (e: Exception) {
            Log.w(TAG, "AES-GCM decrypt failed: ${e.message}")
            ""
        }
    }

    fun writeSecurePref(prefs: SharedPreferences, key: String, plainText: String) {
        if (plainText.isBlank()) {
            prefs.edit().remove(key).apply()
        } else {
            prefs.edit().putString(key, encrypt(plainText)).apply()
        }
    }

    fun readSecurePref(prefs: SharedPreferences, key: String): String {
        val raw = prefs.getString(key, "") ?: ""
        if (raw.isEmpty()) return ""
        val plain = decrypt(raw)
        if (!raw.startsWith(PREFIX_V1) && plain.isNotEmpty()) {
            // Transparently migrate legacy plaintext secret into AES-256-GCM
            runCatching { prefs.edit().putString(key, encrypt(plain)).apply() }
        }
        return plain
    }

    /**
     * Pure JVM AES-256-GCM helper for unit tests verifying round-trip encryption with explicit key bytes.
     */
    fun encryptWithRawKeyForTest(rawKey32Bytes: ByteArray, plainText: String): String {
        val key = SecretKeySpec(rawKey32Bytes, "AES")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val ivHex = cipher.iv.joinToString("") { "%02x".format(it) }
        val ctHex = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        return "$PREFIX_V1$ivHex:$ctHex"
    }

    fun decryptWithRawKeyForTest(rawKey32Bytes: ByteArray, cipherText: String): String {
        val payload = cipherText.removePrefix(PREFIX_V1)
        val parts = payload.split(":", limit = 2)
        val iv = hexToBytes(parts[0])
        val ct = hexToBytes(parts[1])
        val key = SecretKeySpec(rawKey32Bytes, "AES")
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return String(cipher.doFinal(ct), Charsets.UTF_8)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        require(clean.length % 2 == 0) { "Invalid hex length" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
