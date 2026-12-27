package com.crystaln.vpn.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * At-rest encryption for the profile store using a key that never leaves the
 * Android Keystore. Protects saved server credentials from being read off a
 * rooted/lost device's app-private files.
 */
object ProfileStoreCrypto {

    private const val ALIAS = "crystaln_profile_store"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    /** Кэш ключа в памяти, чтобы encrypt/decrypt в одной сессии использовали один ключ. */
    @Volatile
    private var cachedKey: SecretKey? = null

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val blob = ByteArray(iv.size + data.size)
        System.arraycopy(iv, 0, blob, 0, iv.size)
        System.arraycopy(data, 0, blob, iv.size, data.size)
        return Base64.encodeToString(blob, Base64.NO_WRAP)
    }

    fun decrypt(blob: String): String {
        val bytes = Base64.decode(blob, Base64.NO_WRAP)
        require(bytes.size >= IV_BYTES + TAG_BITS / 8) { "bad blob" }
        val iv = bytes.copyOfRange(0, IV_BYTES)
        val data = bytes.copyOfRange(IV_BYTES, bytes.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(TAG_BITS, iv))
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }

    /** A plaintext JSON store always starts with '{'; encrypted blobs are base64 of iv+tag+data. */
    fun isEncrypted(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("{")) return false
        return try {
            Base64.decode(trimmed, Base64.NO_WRAP).size >= IV_BYTES + TAG_BITS / 8
        } catch (_: Throwable) { false }
    }

    private fun key(): SecretKey {
        cachedKey?.let { return it }
        // Android Keystore is the production path. An in-memory fallback key
        // may be used ONLY when the AndroidKeyStore provider is unavailable
        // (Robolectric/JVM tests): any other failure (invalidated key,
        // StrongBox error, locked device) must propagate instead of silently
        // encrypting the store with an ephemeral software key that becomes
        // useless on the next process start.
        return try {
            androidKeystoreKey()
        } catch (e: Exception) {
            if (!isProviderUnavailable(e)) throw e
            val kg = KeyGenerator.getInstance("AES")
            kg.init(256)
            val key = kg.generateKey()
            cachedKey = key
            key
        }
    }

    private fun androidKeystoreKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        ks.getKey(ALIAS, null)?.let { return it as SecretKey }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        val key = kg.generateKey()
        cachedKey = key
        return key
    }

    /** True when [e] (or a cause) says the AndroidKeyStore provider itself is missing. */
    private fun isProviderUnavailable(e: Throwable): Boolean {
        var cur: Throwable? = e
        while (cur != null) {
            if (cur is java.security.NoSuchAlgorithmException) return true
            cur = cur.cause
        }
        return false
    }
}