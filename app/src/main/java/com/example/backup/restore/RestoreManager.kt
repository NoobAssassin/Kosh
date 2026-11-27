package com.example.backup.restore

import android.content.Context
import com.example.backup.encryption.BackupCryptoManager
import com.example.backup.googledrive.DriveFileItem
import com.example.backup.googledrive.GoogleDriveClient
import com.example.backup.serialization.BackupBundle
import com.example.backup.serialization.BackupSerializer
import com.example.backup.serialization.EncryptedBackupEnvelope
import com.example.data.entities.BackupMetadataEntity
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repositories.ExpenseRepository
import com.example.domain.models.BackupStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class RestoreMode {
    MERGE,
    REPLACE
}

data class RestorePreview(
    val sourceLabel: String,
    val backupCreatedAt: Long,
    val transactionCount: Int,
    val categoryCount: Int,
    val merchantRuleCount: Int,
    val budgetCount: Int,
    val recurringCount: Int,
    val bundle: BackupBundle,
    val checksumSha256: String
)

class RestoreManager(
    private val context: Context,
    private val repository: ExpenseRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val driveClient: GoogleDriveClient
) {

    suspend fun buildCurrentBackupEnvelope(passphrase: CharArray): Pair<EncryptedBackupEnvelope, ByteArray> =
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val settings = preferencesRepository.currentSettings()
            val bundle = BackupBundle(
                backupVersion = BackupBundle.CURRENT_BACKUP_VERSION,
                databaseVersion = 3,
                createdAt = now,
                transactions = repository.getAllTransactionsOnce(),
                categories = repository.getAllCategoriesOnce(),
                merchants = repository.getAllMerchantsOnce(),
                budgets = repository.getAllBudgetsOnce(),
                recurringExpenses = repository.getAllRecurringOnce(),
                accountAliases = repository.getAllAccountAliasesOnce(),
                idealExpenseCaps = repository.getAllIdealCapsOnce(),
                investments = repository.getAllInvestmentsOnce(),
                savingsGoals = repository.getAllSavingsGoalsOnce(),
                loanLiabilities = repository.getAllLoansOnce(),
                splitRecords = repository.getAllSplitsOnce(),
                preferencesSnapshot = settings.copy(
                    connectedGoogleEmail = null,
                    googleOAuthWebClientId = ""
                )
            )
            val envelope = BackupSerializer.createEncryptedEnvelope(bundle, passphrase)
            val bytes = BackupSerializer.serializeEnvelope(envelope)
            envelope to bytes
        }

    suspend fun uploadEncryptedBackupToDrive(
        accessToken: String,
        passphrase: CharArray
    ): BackupMetadataEntity = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val settings = preferencesRepository.currentSettings()
        val backupId = UUID.randomUUID().toString()
        val (envelope, bytes) = buildCurrentBackupEnvelope(passphrase)

        return@withContext try {
            val folderId = driveClient.findOrCreateBackupFolder(accessToken)
            val fileName = "kosh_backup_${now}.upibak"
            val uploaded = driveClient.uploadBackupFile(accessToken, folderId, fileName, bytes)

            val metadata = BackupMetadataEntity(
                backupId = backupId,
                createdAt = now,
                backupVersion = envelope.backupVersion,
                fileId = uploaded.id,
                backupStatus = BackupStatus.SUCCESS,
                accountIdentifier = settings.connectedGoogleEmail,
                transactionCount = envelope.transactionCount,
                checksum = envelope.checksumSha256
            )
            repository.recordBackupMetadata(metadata)
            preferencesRepository.updateLastBackupTimestamp(now)
            metadata
        } catch (e: Exception) {
            val failed = BackupMetadataEntity(
                backupId = backupId,
                createdAt = now,
                backupVersion = envelope.backupVersion,
                fileId = null,
                backupStatus = BackupStatus.FAILED,
                accountIdentifier = settings.connectedGoogleEmail,
                transactionCount = envelope.transactionCount,
                checksum = envelope.checksumSha256
            )
            repository.recordBackupMetadata(failed)
            throw e
        }
    }

    suspend fun downloadAndVerifyDriveBackup(
        accessToken: String,
        driveFile: DriveFileItem,
        passphrase: CharArray
    ): RestorePreview = withContext(Dispatchers.IO) {
        val rawBytes = driveClient.downloadBackupFile(accessToken, driveFile.id)
        verifyAndPreviewBytes(rawBytes, driveFile.name, passphrase)
    }

    fun verifyAndPreviewBytes(
        rawBytes: ByteArray,
        sourceLabel: String,
        passphrase: CharArray
    ): RestorePreview {
        val envelope = BackupSerializer.parseEnvelope(rawBytes)
        val bundle = BackupSerializer.decryptBundle(envelope, passphrase)
        return RestorePreview(
            sourceLabel = sourceLabel,
            backupCreatedAt = bundle.createdAt,
            transactionCount = bundle.transactions.size,
            categoryCount = bundle.categories.size,
            merchantRuleCount = bundle.merchants.size,
            budgetCount = bundle.budgets.size,
            recurringCount = bundle.recurringExpenses.size,
            bundle = bundle,
            checksumSha256 = envelope.checksumSha256
        )
    }

    suspend fun createLocalSafetySnapshot(): File = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val bundle = BackupBundle(
            backupVersion = BackupBundle.CURRENT_BACKUP_VERSION,
            databaseVersion = 4,
            createdAt = now,
            transactions = repository.getAllTransactionsOnce(),
            categories = repository.getAllCategoriesOnce(),
            merchants = repository.getAllMerchantsOnce(),
            budgets = repository.getAllBudgetsOnce(),
            recurringExpenses = repository.getAllRecurringOnce(),
            accountAliases = repository.getAllAccountAliasesOnce(),
            idealExpenseCaps = repository.getAllIdealCapsOnce(),
            investments = repository.getAllInvestmentsOnce(),
            savingsGoals = repository.getAllSavingsGoalsOnce(),
            loanLiabilities = repository.getAllLoansOnce(),
            splitRecords = repository.getAllSplitsOnce(),
            preferencesSnapshot = null
        )
        val dir = File(context.filesDir, "safety_backups").apply { mkdirs() }
        val file = File(dir, "safety_snapshot_$now.json.gz")
        val jsonBytes = BackupSerializer.json.encodeToString(BackupBundle.serializer(), bundle)
            .toByteArray(Charsets.UTF_8)
        file.writeBytes(BackupCryptoManager.gzipCompress(jsonBytes))
        file
    }

    suspend fun applyRestore(preview: RestorePreview, mode: RestoreMode): Int =
        withContext(Dispatchers.IO) {
            // Mandatory pre-restore safety backup of current local data
            createLocalSafetySnapshot()

            val bundle = preview.bundle
            val count = when (mode) {
                RestoreMode.MERGE -> repository.mergeFromRestore(
                    transactions = bundle.transactions,
                    categories = bundle.categories,
                    merchants = bundle.merchants,
                    budgets = bundle.budgets,
                    recurring = bundle.recurringExpenses,
                    accountAliases = bundle.accountAliases,
                    idealCaps = bundle.idealExpenseCaps,
                    investments = bundle.investments,
                    savingsGoals = bundle.savingsGoals,
                    loans = bundle.loanLiabilities,
                    splits = bundle.splitRecords
                )
                RestoreMode.REPLACE -> {
                    repository.replaceAllFromRestore(
                        transactions = bundle.transactions,
                        categories = bundle.categories,
                        merchants = bundle.merchants,
                        budgets = bundle.budgets,
                        recurring = bundle.recurringExpenses,
                        accountAliases = bundle.accountAliases,
                        idealCaps = bundle.idealExpenseCaps,
                        investments = bundle.investments,
                        savingsGoals = bundle.savingsGoals,
                        loans = bundle.loanLiabilities,
                        splits = bundle.splitRecords
                    )
                    bundle.transactions.size
                }
            }

            bundle.preferencesSnapshot?.let { snapshot ->
                preferencesRepository.restorePreferences(snapshot)
            }

            val settings = preferencesRepository.currentSettings()
            repository.recordBackupMetadata(
                BackupMetadataEntity(
                    backupId = UUID.randomUUID().toString(),
                    createdAt = System.currentTimeMillis(),
                    backupVersion = bundle.backupVersion,
                    fileId = null,
                    backupStatus = BackupStatus.RESTORED,
                    accountIdentifier = settings.connectedGoogleEmail,
                    transactionCount = count,
                    checksum = preview.checksumSha256
                )
            )
            count
        }
}
