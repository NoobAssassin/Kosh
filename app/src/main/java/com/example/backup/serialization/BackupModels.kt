package com.example.backup.serialization

import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.BudgetEntity
import com.example.data.entities.CategoryEntity
import com.example.data.entities.IdealExpenseCapEntity
import com.example.data.entities.InvestmentEntity
import com.example.data.entities.LoanLiabilityEntity
import com.example.data.entities.MerchantEntity
import com.example.data.entities.RecurringExpenseEntity
import com.example.data.entities.SavingsGoalEntity
import com.example.data.entities.SplitRecordEntity
import com.example.data.entities.TransactionEntity
import com.example.data.preferences.AppSettingsState
import kotlinx.serialization.Serializable

@Serializable
data class BackupBundle(
    val backupVersion: Int = CURRENT_BACKUP_VERSION,
    val databaseVersion: Int = 4,
    val createdAt: Long,
    val appVersion: String = "1.1.0",
    val transactions: List<TransactionEntity>,
    val categories: List<CategoryEntity>,
    val merchants: List<MerchantEntity>,
    val budgets: List<BudgetEntity>,
    val recurringExpenses: List<RecurringExpenseEntity>,
    val accountAliases: List<AccountAliasEntity>,
    val idealExpenseCaps: List<IdealExpenseCapEntity> = emptyList(),
    val investments: List<InvestmentEntity> = emptyList(),
    val savingsGoals: List<SavingsGoalEntity> = emptyList(),
    val loanLiabilities: List<LoanLiabilityEntity> = emptyList(),
    val splitRecords: List<SplitRecordEntity> = emptyList(),
    val preferencesSnapshot: AppSettingsState? = null
) {
    companion object {
        const val CURRENT_BACKUP_VERSION = 3
    }
}

@Serializable
data class EncryptedBackupEnvelope(
    val envelopeVersion: Int = 1,
    val backupVersion: Int = BackupBundle.CURRENT_BACKUP_VERSION,
    val databaseVersion: Int = 4,
    val createdAt: Long,
    val transactionCount: Int,
    val algorithm: String,
    val kdfIterations: Int,
    val saltBase64: String,
    val ivBase64: String,
    val checksumSha256: String,
    val ciphertextBase64: String
)
