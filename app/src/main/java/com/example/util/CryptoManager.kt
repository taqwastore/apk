package com.example.util

import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM authenticated encryption for backups and PBKDF2-HMAC-SHA256 hashing for PIN lock.
 * Payload binary format: [1 byte version=1][16 bytes salt][12 bytes IV][ciphertext + 16 bytes GCM auth tag]
 */
object CryptoManager {

    private const val VERSION_BYTE: Byte = 1
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128
    private const val KEY_BITS = 256
    private const val PBKDF2_ITERATIONS = 100_000
    private const val PIN_ITERATIONS = 120_000
    private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"

    private val secureRandom = SecureRandom()

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun encryptAesGcm(plainText: String, secretMaterial: String): String {
        require(secretMaterial.isNotBlank()) { "Encryption key material must not be blank" }
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }

        val key = deriveAesKey(secretMaterial, salt)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))

        val combined = ByteArray(1 + SALT_BYTES + IV_BYTES + cipherBytes.size)
        combined[0] = VERSION_BYTE
        System.arraycopy(salt, 0, combined, 1, SALT_BYTES)
        System.arraycopy(iv, 0, combined, 1 + SALT_BYTES, IV_BYTES)
        System.arraycopy(cipherBytes, 0, combined, 1 + SALT_BYTES + IV_BYTES, cipherBytes.size)

        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun decryptAesGcm(base64Payload: String, secretMaterial: String): String {
        require(secretMaterial.isNotBlank()) { "Decryption key material must not be blank" }
        val combined = Base64.decode(base64Payload.trim(), Base64.DEFAULT)
        require(combined.size > 1 + SALT_BYTES + IV_BYTES + 16) { "Invalid encrypted backup payload" }
        require(combined[0] == VERSION_BYTE) { "Unsupported backup encryption version" }

        val salt = combined.copyOfRange(1, 1 + SALT_BYTES)
        val iv = combined.copyOfRange(1 + SALT_BYTES, 1 + SALT_BYTES + IV_BYTES)
        val cipherBytes = combined.copyOfRange(1 + SALT_BYTES + IV_BYTES, combined.size)

        val key = deriveAesKey(secretMaterial, salt)
        val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val plainBytes = cipher.doFinal(cipherBytes)
        return String(plainBytes, Charsets.UTF_8)
    }

    fun hashPin(pin: String): Pair<String, String> {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val spec = PBEKeySpec(pin.toCharArray(), salt, PIN_ITERATIONS, KEY_BITS)
        val hash = SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        return Pair(
            Base64.encodeToString(hash, Base64.NO_WRAP),
            Base64.encodeToString(salt, Base64.NO_WRAP)
        )
    }

    fun verifyPin(pin: String, storedHashBase64: String, storedSaltBase64: String): Boolean {
        return try {
            val salt = Base64.decode(storedSaltBase64, Base64.NO_WRAP)
            val expectedHash = Base64.decode(storedHashBase64, Base64.NO_WRAP)
            val spec = PBEKeySpec(pin.toCharArray(), salt, PIN_ITERATIONS, KEY_BITS)
            val actualHash = SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
            MessageDigest.isEqual(actualHash, expectedHash)
        } catch (_: Exception) {
            false
        }
    }

    private fun deriveAesKey(secretMaterial: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(secretMaterial.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        val keyBytes = SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
        return SecretKeySpec(keyBytes, "AES")
    }
}
