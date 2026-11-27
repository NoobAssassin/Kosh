package com.example.backup.serialization

import com.example.backup.encryption.BackupCryptoException
import com.example.backup.encryption.BackupCryptoManager
import com.example.backup.encryption.EncryptedPayload
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object BackupSerializer {

    val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }

    fun createEncryptedEnvelope(
        bundle: BackupBundle,
        passphrase: CharArray
    ): EncryptedBackupEnvelope {
        val rawJson = json.encodeToString(bundle).toByteArray(Charsets.UTF_8)
        val encrypted = BackupCryptoManager.encrypt(rawJson, passphrase)
        return EncryptedBackupEnvelope(
            envelopeVersion = 1,
            backupVersion = bundle.backupVersion,
            databaseVersion = bundle.databaseVersion,
            createdAt = bundle.createdAt,
            transactionCount = bundle.transactions.size,
            algorithm = encrypted.algorithm,
            kdfIterations = encrypted.kdfIterations,
            saltBase64 = encrypted.saltBase64,
            ivBase64 = encrypted.ivBase64,
            checksumSha256 = encrypted.checksumSha256,
            ciphertextBase64 = encrypted.ciphertextBase64
        )
    }

    fun serializeEnvelope(envelope: EncryptedBackupEnvelope): ByteArray {
        return json.encodeToString(envelope).toByteArray(Charsets.UTF_8)
    }

    fun parseEnvelope(bytes: ByteArray): EncryptedBackupEnvelope {
        return try {
            json.decodeFromString<EncryptedBackupEnvelope>(bytes.toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw BackupCryptoException("Invalid or unrecognized backup file format", e)
        }
    }

    fun decryptBundle(
        envelope: EncryptedBackupEnvelope,
        passphrase: CharArray
    ): BackupBundle {
        val payload = EncryptedPayload(
            algorithm = envelope.algorithm,
            kdfIterations = envelope.kdfIterations,
            saltBase64 = envelope.saltBase64,
            ivBase64 = envelope.ivBase64,
            checksumSha256 = envelope.checksumSha256,
            ciphertextBase64 = envelope.ciphertextBase64
        )
        val plainBytes = BackupCryptoManager.decrypt(payload, passphrase)
        return try {
            json.decodeFromString<BackupBundle>(plainBytes.toString(Charsets.UTF_8))
        } catch (e: Exception) {
            throw BackupCryptoException("Decrypted backup JSON is malformed", e)
        }
    }
}
