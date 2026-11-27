package com.example.data.database

import androidx.room.TypeConverter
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

class DatabaseConverters {
    @TypeConverter fun fromDirection(value: TransactionDirection): String = value.name
    @TypeConverter fun toDirection(value: String): TransactionDirection = TransactionDirection.valueOf(value)

    @TypeConverter fun fromTransactionType(value: TransactionType): String = value.name
    @TypeConverter fun toTransactionType(value: String): TransactionType = TransactionType.valueOf(value)

    @TypeConverter fun fromStatus(value: TransactionStatus): String = value.name
    @TypeConverter fun toStatus(value: String): TransactionStatus = TransactionStatus.valueOf(value)

    @TypeConverter fun fromCategoryType(value: CategoryType): String = value.name
    @TypeConverter fun toCategoryType(value: String): CategoryType = CategoryType.valueOf(value)

    @TypeConverter fun fromDetectionSource(value: DetectionSource): String = value.name
    @TypeConverter fun toDetectionSource(value: String): DetectionSource = DetectionSource.valueOf(value)

    @TypeConverter fun fromMatchRule(value: MatchRule): String = value.name
    @TypeConverter fun toMatchRule(value: String): MatchRule = MatchRule.valueOf(value)

    @TypeConverter fun fromRecurrence(value: RecurrenceFrequency): String = value.name
    @TypeConverter fun toRecurrence(value: String): RecurrenceFrequency = RecurrenceFrequency.valueOf(value)

    @TypeConverter fun fromBackupStatus(value: BackupStatus): String = value.name
    @TypeConverter fun toBackupStatus(value: String): BackupStatus = BackupStatus.valueOf(value)

    @TypeConverter fun fromBankAccountType(value: BankAccountType): String = value.name
    @TypeConverter fun toBankAccountType(value: String): BankAccountType = BankAccountType.valueOf(value)

    @TypeConverter fun fromInvestmentType(value: InvestmentType): String = value.name
    @TypeConverter fun toInvestmentType(value: String): InvestmentType = InvestmentType.valueOf(value)

    @TypeConverter fun fromInvestmentFrequency(value: InvestmentFrequency): String = value.name
    @TypeConverter fun toInvestmentFrequency(value: String): InvestmentFrequency = InvestmentFrequency.valueOf(value)

    @TypeConverter fun fromBudgetBucket(value: BudgetBucket): String = value.name
    @TypeConverter fun toBudgetBucket(value: String): BudgetBucket =
        BudgetBucket.entries.firstOrNull { it.name == value } ?: BudgetBucket.WANTS

    @TypeConverter fun fromSplitDirection(value: SplitDirection): String = value.name
    @TypeConverter fun toSplitDirection(value: String): SplitDirection =
        SplitDirection.entries.firstOrNull { it.name == value } ?: SplitDirection.LENT

    @TypeConverter fun fromLoanType(value: LoanType): String = value.name
    @TypeConverter fun toLoanType(value: String): LoanType =
        LoanType.entries.firstOrNull { it.name == value } ?: LoanType.PERSONAL_LOAN
}
