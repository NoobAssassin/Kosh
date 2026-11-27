package com.example.backup.encryption

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class EncryptedPayload(
    val algorithm: String,
    val kdfIterations: Int,
    val saltBase64: String,
    val ivBase64: String,
    val checksumSha256: String,
    val ciphertextBase64: String
)

class BackupCryptoException(message: String, cause: Throwable? = null) : Exception(message, cause)

object BackupCryptoManager {
    const val ALGORITHM_ID = "PBKDF2-HMAC-SHA256/AES-256-GCM/GZIP"
    const val DEFAULT_ITERATIONS = 150_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256
    private const val GCM_TAG_BITS = 128

    private val secureRandom = SecureRandom()

    fun encrypt(
        plainJsonUtf8: ByteArray,
        passphrase: CharArray,
        iterations: Int = DEFAULT_ITERATIONS
    ): EncryptedPayload {
        if (passphrase.isEmpty()) {
            throw BackupCryptoException("Backup passphrase cannot be empty")
        }
        val compressed = gzipCompress(plainJsonUtf8)
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { secureRandom.nextBytes(it) }

        val key = deriveKey(passphrase, salt, iterations)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(compressed)

        val checksum = sha256Hex(ciphertext)
        val encoder = Base64.getEncoder()

        return EncryptedPayload(
            algorithm = ALGORITHM_ID,
            kdfIterations = iterations,
            saltBase64 = encoder.encodeToString(salt),
            ivBase64 = encoder.encodeToString(iv),
            checksumSha256 = checksum,
            ciphertextBase64 = encoder.encodeToString(ciphertext)
        )
    }

    fun decrypt(
        payload: EncryptedPayload,
        passphrase: CharArray
    ): ByteArray {
        if (passphrase.isEmpty()) {
            throw BackupCryptoException("Backup passphrase cannot be empty")
        }
        val decoder = Base64.getDecoder()
        val salt = runCatching { decoder.decode(payload.saltBase64) }
            .getOrElse { throw BackupCryptoException("Corrupted backup salt", it) }
        val iv = runCatching { decoder.decode(payload.ivBase64) }
            .getOrElse { throw BackupCryptoException("Corrupted backup nonce", it) }
        val ciphertext = runCatching { decoder.decode(payload.ciphertextBase64) }
            .getOrElse { throw BackupCryptoException("Corrupted backup payload", it) }

        val actualChecksum = sha256Hex(ciphertext)
        if (!actualChecksum.equals(payload.checksumSha256, ignoreCase = true)) {
            throw BackupCryptoException("Backup integrity check failed (checksum mismatch)")
        }

        val key = deriveKey(passphrase, salt, payload.kdfIterations)
        val compressed = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(ciphertext)
        } catch (e: Exception) {
            throw BackupCryptoException("Incorrect passphrase or tampered backup data", e)
        }

        return try {
            gzipDecompress(compressed)
        } catch (e: Exception) {
            throw BackupCryptoException("Failed to decompress decrypted backup", e)
        }
    }

    fun deriveKey(passphrase: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        val secret = factory.generateSecret(spec)
        return SecretKeySpec(secret.encoded, "AES")
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun gzipCompress(input: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(input) }
        return out.toByteArray()
    }

    fun gzipDecompress(input: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPInputStream(ByteArrayInputStream(input)).use { gz ->
            gz.copyTo(out)
        }
        return out.toByteArray()
    }
}
