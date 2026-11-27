package com.example.data.entities

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.example.domain.models.BackupStatus
import com.example.domain.models.BankAccountType
import com.example.domain.models.BudgetBucket
import com.example.domain.models.CategoryType
import com.example.domain.models.DetectionSource
import com.example.domain.models.InvestmentFrequency
import com.example.domain.models.InvestmentType
import com.example.domain.models.LoanType
import com.example.domain.models.MatchRule
import com.example.domain.models.RecurrenceFrequency
import com.example.domain.models.SplitDirection
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import kotlinx.serialization.Serializable

@Serializable
@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["timestamp"]),
        Index(value = ["categoryId"]),
        Index(value = ["transactionReference"]),
        Index(value = ["status"]),
        Index(value = ["isReviewed"]),
        Index(value = ["possibleDuplicateOfId"]),
        Index(value = ["linkedOriginalTransactionId"])
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val amountPaise: Long,
    val merchantName: String,
    val merchantAlias: String? = null,
    val categoryId: String? = null,
    val transactionDirection: TransactionDirection,
    val transactionType: TransactionType,
    val status: TransactionStatus,
    val paymentApp: String,
    val detectionSource: DetectionSource,
    val transactionReference: String? = null,
    val timestamp: Long,
    val accountAlias: String? = null,
    val accountId: String? = null,
    val toAccountId: String? = null,
    val notes: String? = null,
    val tagsCsv: String? = null,
    val receiptUri: String? = null,
    val isReviewed: Boolean = false,
    val isManuallyEntered: Boolean = false,
    val possibleDuplicateOfId: String? = null,
    val linkedOriginalTransactionId: String? = null,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "categories",
    indices = [
        Index(value = ["type"]),
        Index(value = ["sortOrder"])
    ]
)
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: CategoryType,
    val icon: String,
    val colour: Long,
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val sortOrder: Int = 0,
    val createdAt: Long,
    val bucket: BudgetBucket = BudgetBucket.WANTS
)

@Serializable
@Entity(
    tableName = "merchants",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["preferredCategoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["normalizedName"], unique = true),
        Index(value = ["preferredCategoryId"])
    ]
)
data class MerchantEntity(
    @PrimaryKey val id: String,
    val normalizedName: String,
    val displayName: String,
    val preferredCategoryId: String? = null,
    val userDefinedAlias: String? = null,
    val matchRule: MatchRule = MatchRule.CONTAINS,
    val correctionCount: Int = 0,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "detection_events",
    foreignKeys = [
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["transactionId"]),
        Index(value = ["eventFingerprint"], unique = true),
        Index(value = ["eventTimestamp"])
    ]
)
data class DetectionEventEntity(
    @PrimaryKey val id: String,
    val transactionId: String? = null,
    val source: DetectionSource,
    val sourcePackage: String,
    val eventFingerprint: String,
    val eventTimestamp: Long,
    val matchingConfidence: Float,
    val isResolved: Boolean = true
)

@Serializable
@Entity(
    tableName = "account_aliases",
    indices = [Index(value = ["displayName"], unique = true)]
)
data class AccountAliasEntity(
    @PrimaryKey val id: String,
    val displayName: String,
    val bankName: String,
    val maskedAccountSuffix: String? = null,
    val accountType: BankAccountType = BankAccountType.SAVINGS,
    val currentBalancePaise: Long = 0L,
    val creditLimitPaise: Long = 0L,
    val billingDayOfMonth: Int? = null,
    val dueDayOfMonth: Int? = null,
    val isDefault: Boolean = false,
    val colorHex: Long = 0xFF18181B,
    val createdAt: Long,
    val updatedAt: Long = createdAt
)

@Serializable
@Entity(
    tableName = "budgets",
    indices = [
        Index(value = ["categoryId", "month", "year"], unique = true)
    ]
)
data class BudgetEntity(
    @PrimaryKey val id: String,
    val categoryId: String,
    val monthlyLimitPaise: Long,
    val month: Int,
    val year: Int,
    val warningThresholdPercent: Int = 80,
    val createdAt: Long
)

@Serializable
@Entity(
    tableName = "recurring_expenses",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index(value = ["categoryId"]),
        Index(value = ["nextDueDate"])
    ]
)
data class RecurringExpenseEntity(
    @PrimaryKey val id: String,
    val title: String,
    val amountPaise: Long,
    val categoryId: String? = null,
    val frequency: RecurrenceFrequency,
    val customIntervalDays: Int? = null,
    val nextDueDate: Long,
    val reminderEnabled: Boolean = true,
    val isActive: Boolean = true,
    val lastConfirmedPaidAt: Long? = null
)

@Serializable
@Entity(
    tableName = "backup_metadata",
    indices = [Index(value = ["createdAt"])]
)
data class BackupMetadataEntity(
    @PrimaryKey val backupId: String,
    val createdAt: Long,
    val backupVersion: Int,
    val fileId: String? = null,
    val backupStatus: BackupStatus,
    val accountIdentifier: String? = null,
    val transactionCount: Int = 0,
    val checksum: String? = null
)

@Serializable
@Entity(tableName = "ideal_expense_caps")
data class IdealExpenseCapEntity(
    @PrimaryKey val categoryId: String,
    val targetPercent: Float,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "investments",
    indices = [
        Index(value = ["type"]),
        Index(value = ["nextDueDate"])
    ]
)
data class InvestmentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: InvestmentType,
    val investedPaise: Long,
    val currentValuePaise: Long,
    val installmentPaise: Long = 0L,
    val frequency: InvestmentFrequency = InvestmentFrequency.MONTHLY,
    val nextDueDate: Long? = null,
    val accountId: String? = null,
    val folioOrPolicyNumber: String? = null,
    val notes: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "savings_goals",
    indices = [Index(value = ["isCompleted"])]
)
data class SavingsGoalEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categoryLabel: String = "General",
    val targetPaise: Long,
    val savedPaise: Long = 0L,
    val monthlyTargetPaise: Long = 0L,
    val targetDateMillis: Long? = null,
    val linkedAccountId: String? = null,
    val colorHex: Long = 0xFF0D9488,
    val notes: String? = null,
    val isCompleted: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "loan_liabilities",
    indices = [
        Index(value = ["isActive"]),
        Index(value = ["nextDueDate"])
    ]
)
data class LoanLiabilityEntity(
    @PrimaryKey val id: String,
    val name: String,
    val lenderName: String,
    val type: LoanType = LoanType.PERSONAL_LOAN,
    val principalPaise: Long,
    val outstandingPaise: Long,
    val emiPaise: Long = 0L,
    val interestRatePercent: Float = 0f,
    val nextDueDate: Long? = null,
    val linkedAccountId: String? = null,
    val notes: String? = null,
    val isActive: Boolean = true,
    val createdAt: Long,
    val updatedAt: Long
)

@Serializable
@Entity(
    tableName = "split_records",
    indices = [
        Index(value = ["isSettled"]),
        Index(value = ["transactionId"])
    ]
)
data class SplitRecordEntity(
    @PrimaryKey val id: String,
    val transactionId: String? = null,
    val personName: String,
    val direction: SplitDirection = SplitDirection.LENT,
    val totalAmountPaise: Long,
    val settledAmountPaise: Long = 0L,
    val accountId: String? = null,
    val notes: String? = null,
    val isSettled: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)
