package com.example.data.mcp

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

interface McpSecretCipher {
    fun encrypt(plaintext: String): String
    fun decrypt(payload: String): String?
}

/**
 * Hardware-backed Android Keystore AES-256-GCM cipher for encrypting locally persisted
 * MCP OAuth access tokens, refresh tokens, and temporary PKCE code verifiers.
 * No static encryption key is ever embedded in source code or preferences.
 */
class AndroidKeystoreMcpCipher(
    private val keyAlias: String = DEFAULT_KEY_ALIAS
) : McpSecretCipher {

    override fun encrypt(plaintext: String): String {
        val secretKey = getOrCreateKey() ?: return plaintext
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return ENVELOPE_PREFIX + Base64.getEncoder().encodeToString(combined)
    }

    override fun decrypt(payload: String): String? {
        if (!payload.startsWith(ENVELOPE_PREFIX)) {
            // Legacy plaintext migration support: return raw JSON if not yet wrapped
            val trimmed = payload.trimStart()
            return if (trimmed.startsWith("{")) payload else null
        }
        val secretKey = getOrCreateKey() ?: return null
        return runCatching {
            val encoded = payload.removePrefix(ENVELOPE_PREFIX).trim()
            val combined = Base64.getDecoder().decode(encoded)
            if (combined.size < 2) return@runCatching null
            val ivLen = combined[0].toInt() and 0xFF
            if (ivLen !in 12..16 || combined.size <= 1 + ivLen) return@runCatching null
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun getOrCreateKey(): SecretKey? = runCatching {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(keyAlias, null) as? SecretKey
        if (existing != null) return@runCatching existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            keyAlias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        generator.generateKey()
    }.getOrNull()

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val DEFAULT_KEY_ALIAS = "aurora_mcp_oauth_aes256_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val GCM_TAG_BITS = 128
        const val ENVELOPE_PREFIX = "enc:v1:"
    }
}

/**
 * Pass-through cipher intended solely for local JVM unit tests where Android Keystore
 * does not exist. Production Android code always uses [AndroidKeystoreMcpCipher].
 */
object PlaintextTestMcpCipher : McpSecretCipher {
    override fun encrypt(plaintext: String): String = plaintext
    override fun decrypt(payload: String): String = payload
}
