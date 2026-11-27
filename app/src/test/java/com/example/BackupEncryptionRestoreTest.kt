package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.backup.encryption.BackupCryptoException
import com.example.backup.googledrive.GoogleDriveClient
import com.example.backup.restore.RestoreManager
import com.example.backup.restore.RestoreMode
import com.example.backup.serialization.BackupBundle
import com.example.backup.serialization.BackupSerializer
import com.example.data.database.AppDatabase
import com.example.data.database.DefaultCategorySeeder
import com.example.data.entities.TransactionEntity
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repositories.ExpenseRepository
import com.example.domain.models.DetectionSource
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupEncryptionRestoreTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: ExpenseRepository
    private lateinit var restoreManager: RestoreManager

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = ExpenseRepository(db)
        restoreManager = RestoreManager(
            context = context,
            repository = repository,
            preferencesRepository = AppPreferencesRepository(context),
            driveClient = GoogleDriveClient()
        )
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `encrypts decrypts and validates wrong passphrase and corruption`() = runTest {
        repository.ensureDefaultsSeeded()
        val now = 1_700_000_000_000L
        repository.upsertTransaction(
            TransactionEntity(
                id = "tx_bak_1",
                amountPaise = 95000L,
                merchantName = "DMart",
                categoryId = DefaultCategorySeeder.CAT_GROCERIES,
                transactionDirection = TransactionDirection.DEBIT,
                transactionType = TransactionType.EXPENSE,
                status = TransactionStatus.SUCCESS,
                paymentApp = "Google Pay",
                detectionSource = DetectionSource.UPI_NOTIFICATION,
                timestamp = now,
                isReviewed = true,
                createdAt = now,
                updatedAt = now
            )
        )

        val (envelope, bytes) = restoreManager.buildCurrentBackupEnvelope("StrongPass#2026".toCharArray())
        val (envelope2, _) = restoreManager.buildCurrentBackupEnvelope("StrongPass#2026".toCharArray())

        // Unique salt and unique nonce per backup
        assertNotEquals(envelope.saltBase64, envelope2.saltBase64)
        assertNotEquals(envelope.ivBase64, envelope2.ivBase64)

        val preview = restoreManager.verifyAndPreviewBytes(bytes, "local.upibak", "StrongPass#2026".toCharArray())
        assertEquals(1, preview.transactionCount)

        // Wrong passphrase must fail
        var wrongPassFailed = false
        try {
            restoreManager.verifyAndPreviewBytes(bytes, "local.upibak", "WrongPass!".toCharArray())
        } catch (_: BackupCryptoException) {
            wrongPassFailed = true
        }
        assertTrue(wrongPassFailed)

        // Tampered ciphertext / checksum must fail
        val tampered = envelope.copy(ciphertextBase64 = "AAAA" + envelope.ciphertextBase64.drop(4))
        val tamperedBytes = BackupSerializer.serializeEnvelope(tampered)
        var corruptedFailed = false
        try {
            restoreManager.verifyAndPreviewBytes(tamperedBytes, "tampered.upibak", "StrongPass#2026".toCharArray())
        } catch (_: BackupCryptoException) {
            corruptedFailed = true
        }
        assertTrue(corruptedFailed)
    }

    @Test
    fun `restore merge preserves newer local transactions and avoids duplicates`() = runTest {
        repository.ensureDefaultsSeeded()
        val tOld = 1_700_000_000_000L
        val tNew = 1_700_000_500_000L

        val backupTx = TransactionEntity(
            id = "tx_shared",
            amountPaise = 50000L,
            merchantName = "Old Merchant",
            categoryId = DefaultCategorySeeder.CAT_OTHER,
            transactionDirection = TransactionDirection.DEBIT,
            transactionType = TransactionType.EXPENSE,
            status = TransactionStatus.SUCCESS,
            paymentApp = "PhonePe",
            detectionSource = DetectionSource.UPI_NOTIFICATION,
            timestamp = tOld,
            isReviewed = false,
            createdAt = tOld,
            updatedAt = tOld
        )
        val backupBundle = BackupBundle(
            createdAt = tOld,
            transactions = listOf(backupTx),
            categories = DefaultCategorySeeder.defaultCategories(tOld),
            merchants = emptyList(),
            budgets = emptyList(),
            recurringExpenses = emptyList(),
            accountAliases = emptyList()
        )
        val envelope = BackupSerializer.createEncryptedEnvelope(backupBundle, "Pass123!".toCharArray())
        val bytes = BackupSerializer.serializeEnvelope(envelope)

        // Newer local edit on same UUID
        val newerLocal = backupTx.copy(
            merchantName = "Updated Local Merchant",
            categoryId = DefaultCategorySeeder.CAT_GROCERIES,
            isReviewed = true,
            updatedAt = tNew
        )
        repository.upsertTransaction(newerLocal)

        val preview = restoreManager.verifyAndPreviewBytes(bytes, "bak.upibak", "Pass123!".toCharArray())
        restoreManager.applyRestore(preview, RestoreMode.MERGE)
        // Duplicate restore run should stay idempotent
        restoreManager.applyRestore(preview, RestoreMode.MERGE)

        val stored = repository.getAllTransactionsOnce()
        assertEquals(1, stored.size)
        assertEquals("Updated Local Merchant", stored.first().merchantName)

        // Replace mode overwrites with backup state
        restoreManager.applyRestore(preview, RestoreMode.REPLACE)
        val replaced = repository.getAllTransactionsOnce()
        assertEquals(1, replaced.size)
        assertEquals("Old Merchant", replaced.first().merchantName)
    }
}
