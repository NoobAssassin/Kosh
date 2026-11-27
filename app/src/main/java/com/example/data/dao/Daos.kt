package com.example.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.BackupMetadataEntity
import com.example.data.entities.BudgetEntity
import com.example.data.entities.CategoryEntity
import com.example.data.entities.DetectionEventEntity
import com.example.data.entities.IdealExpenseCapEntity
import com.example.data.entities.InvestmentEntity
import com.example.data.entities.LoanLiabilityEntity
import com.example.data.entities.MerchantEntity
import com.example.data.entities.RecurringExpenseEntity
import com.example.data.entities.SavingsGoalEntity
import com.example.data.entities.SplitRecordEntity
import com.example.data.entities.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestamp DESC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE timestamp BETWEEN :startMillis AND :endMillis ORDER BY timestamp DESC")
    fun observeInPeriod(startMillis: Long, endMillis: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE timestamp BETWEEN :startMillis AND :endMillis ORDER BY timestamp DESC")
    suspend fun getInPeriodOnce(startMillis: Long, endMillis: Long): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id")
    fun observeById(id: String): Flow<TransactionEntity?>

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE isReviewed = 0 AND status = 'SUCCESS' ORDER BY timestamp DESC")
    fun observeAwaitingCategorization(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE transactionReference = :reference LIMIT 1")
    suspend fun findByReference(reference: String): TransactionEntity?

    @Query(
        "SELECT * FROM transactions WHERE amountPaise = :amountPaise " +
            "AND transactionDirection = :direction " +
            "AND timestamp BETWEEN :minTimestamp AND :maxTimestamp " +
            "ORDER BY timestamp DESC"
    )
    suspend fun findSimilarCandidates(
        amountPaise: Long,
        direction: String,
        minTimestamp: Long,
        maxTimestamp: Long
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE transactionDirection = 'DEBIT' " +
            "AND status = 'SUCCESS' AND amountPaise = :amountPaise " +
            "AND timestamp BETWEEN :minTimestamp AND :maxTimestamp " +
            "ORDER BY timestamp DESC LIMIT 5"
    )
    suspend fun findRecentDebitForRefund(
        amountPaise: Long,
        minTimestamp: Long,
        maxTimestamp: Long
    ): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(transactions: List<TransactionEntity>)

    @Update
    suspend fun update(transaction: TransactionEntity)

    @Query("UPDATE transactions SET categoryId = :categoryId, isReviewed = 1, updatedAt = :updatedAt WHERE id = :transactionId")
    suspend fun updateCategoryAndReview(transactionId: String, categoryId: String, updatedAt: Long)

    @Query("UPDATE transactions SET possibleDuplicateOfId = NULL, isReviewed = 1, updatedAt = :updatedAt WHERE id = :transactionId")
    suspend fun clearPossibleDuplicate(transactionId: String, updatedAt: Long)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query("SELECT COUNT(*) FROM transactions")
    fun observeCount(): Flow<Int>
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories WHERE isActive = 1 ORDER BY type ASC, sortOrder ASC, name ASC")
    fun observeActive(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY type ASC, sortOrder ASC, name ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories ORDER BY type ASC, sortOrder ASC, name ASC")
    suspend fun getAllOnce(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreAll(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(category: CategoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(categories: List<CategoryEntity>)

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("DELETE FROM categories WHERE id = :id AND isDefault = 0")
    suspend fun deleteCustomById(id: String)

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}

@Dao
interface MerchantDao {
    @Query("SELECT * FROM merchants ORDER BY correctionCount DESC, displayName ASC")
    fun observeAll(): Flow<List<MerchantEntity>>

    @Query("SELECT * FROM merchants")
    suspend fun getAllOnce(): List<MerchantEntity>

    @Query("SELECT * FROM merchants WHERE normalizedName = :normalizedName LIMIT 1")
    suspend fun findByNormalizedName(normalizedName: String): MerchantEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnoreAll(merchants: List<MerchantEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(merchant: MerchantEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(merchants: List<MerchantEntity>)

    @Query("DELETE FROM merchants WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM merchants")
    suspend fun deleteAll()
}

@Dao
interface DetectionEventDao {
    @Query("SELECT * FROM detection_events ORDER BY eventTimestamp DESC")
    fun observeAll(): Flow<List<DetectionEventEntity>>

    @Query("SELECT * FROM detection_events WHERE transactionId = :transactionId ORDER BY eventTimestamp DESC")
    fun observeForTransaction(transactionId: String): Flow<List<DetectionEventEntity>>

    @Query("SELECT * FROM detection_events WHERE eventFingerprint = :fingerprint LIMIT 1")
    suspend fun findByFingerprint(fingerprint: String): DetectionEventEntity?

    @Query("SELECT COUNT(*) FROM detection_events WHERE isResolved = 0")
    fun observeUnresolvedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(event: DetectionEventEntity)

    @Query("UPDATE detection_events SET transactionId = :targetTransactionId, isResolved = 1 WHERE transactionId = :sourceTransactionId")
    suspend fun reassignTransaction(sourceTransactionId: String, targetTransactionId: String)

    @Query("UPDATE detection_events SET isResolved = 1 WHERE transactionId = :transactionId")
    suspend fun markResolvedForTransaction(transactionId: String)
}

@Dao
interface AccountAliasDao {
    @Query("SELECT * FROM account_aliases ORDER BY isDefault DESC, displayName ASC")
    fun observeAll(): Flow<List<AccountAliasEntity>>

    @Query("SELECT * FROM account_aliases ORDER BY isDefault DESC, displayName ASC")
    suspend fun getAllOnce(): List<AccountAliasEntity>

    @Query("SELECT * FROM account_aliases WHERE id = :id")
    suspend fun getById(id: String): AccountAliasEntity?

    @Query("UPDATE account_aliases SET currentBalancePaise = currentBalancePaise + :deltaPaise, updatedAt = :updatedAt WHERE id = :id")
    suspend fun adjustBalance(id: String, deltaPaise: Long, updatedAt: Long)

    @Query("UPDATE account_aliases SET currentBalancePaise = :balancePaise, updatedAt = :updatedAt WHERE id = :id")
    suspend fun setBalance(id: String, balancePaise: Long, updatedAt: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(alias: AccountAliasEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(aliases: List<AccountAliasEntity>)

    @Query("DELETE FROM account_aliases WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM account_aliases")
    suspend fun deleteAll()
}

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets WHERE month = :month AND year = :year ORDER BY categoryId ASC")
    fun observeForMonth(month: Int, year: Int): Flow<List<BudgetEntity>>

    @Query("SELECT * FROM budgets WHERE month = :month AND year = :year")
    suspend fun getForMonthOnce(month: Int, year: Int): List<BudgetEntity>

    @Query("SELECT * FROM budgets")
    suspend fun getAllOnce(): List<BudgetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(budgets: List<BudgetEntity>)

    @Query("DELETE FROM budgets WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM budgets")
    suspend fun deleteAll()
}

@Dao
interface RecurringExpenseDao {
    @Query("SELECT * FROM recurring_expenses ORDER BY isActive DESC, nextDueDate ASC")
    fun observeAll(): Flow<List<RecurringExpenseEntity>>

    @Query("SELECT * FROM recurring_expenses WHERE isActive = 1")
    suspend fun getActiveOnce(): List<RecurringExpenseEntity>

    @Query("SELECT * FROM recurring_expenses")
    suspend fun getAllOnce(): List<RecurringExpenseEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(recurring: RecurringExpenseEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<RecurringExpenseEntity>)

    @Query("DELETE FROM recurring_expenses WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM recurring_expenses")
    suspend fun deleteAll()
}

@Dao
interface BackupMetadataDao {
    @Query("SELECT * FROM backup_metadata ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<BackupMetadataEntity>>

    @Query("SELECT * FROM backup_metadata WHERE backupStatus = 'SUCCESS' ORDER BY createdAt DESC LIMIT 1")
    fun observeLatestSuccessful(): Flow<BackupMetadataEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(metadata: BackupMetadataEntity)
}

@Dao
interface IdealExpenseCapDao {
    @Query("SELECT * FROM ideal_expense_caps ORDER BY targetPercent DESC")
    fun observeAll(): Flow<List<IdealExpenseCapEntity>>

    @Query("SELECT * FROM ideal_expense_caps ORDER BY targetPercent DESC")
    suspend fun getAllOnce(): List<IdealExpenseCapEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(cap: IdealExpenseCapEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(caps: List<IdealExpenseCapEntity>)

    @Query("DELETE FROM ideal_expense_caps WHERE categoryId = :categoryId")
    suspend fun deleteByCategoryId(categoryId: String)

    @Query("DELETE FROM ideal_expense_caps")
    suspend fun deleteAll()
}

@Dao
interface InvestmentDao {
    @Query("SELECT * FROM investments ORDER BY isActive DESC, currentValuePaise DESC, name ASC")
    fun observeAll(): Flow<List<InvestmentEntity>>

    @Query("SELECT * FROM investments ORDER BY isActive DESC, name ASC")
    suspend fun getAllOnce(): List<InvestmentEntity>

    @Query("SELECT * FROM investments WHERE id = :id")
    suspend fun getById(id: String): InvestmentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(investment: InvestmentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(investments: List<InvestmentEntity>)

    @Query("DELETE FROM investments WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM investments")
    suspend fun deleteAll()
}

@Dao
interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals ORDER BY isCompleted ASC, targetDateMillis ASC, name ASC")
    fun observeAll(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals ORDER BY name ASC")
    suspend fun getAllOnce(): List<SavingsGoalEntity>

    @Query("SELECT * FROM savings_goals WHERE id = :id")
    suspend fun getById(id: String): SavingsGoalEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(goal: SavingsGoalEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(goals: List<SavingsGoalEntity>)

    @Query("DELETE FROM savings_goals WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM savings_goals")
    suspend fun deleteAll()
}

@Dao
interface LoanLiabilityDao {
    @Query("SELECT * FROM loan_liabilities ORDER BY isActive DESC, nextDueDate ASC, name ASC")
    fun observeAll(): Flow<List<LoanLiabilityEntity>>

    @Query("SELECT * FROM loan_liabilities ORDER BY isActive DESC, name ASC")
    suspend fun getAllOnce(): List<LoanLiabilityEntity>

    @Query("SELECT * FROM loan_liabilities WHERE id = :id")
    suspend fun getById(id: String): LoanLiabilityEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(loan: LoanLiabilityEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(loans: List<LoanLiabilityEntity>)

    @Query("DELETE FROM loan_liabilities WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM loan_liabilities")
    suspend fun deleteAll()
}

@Dao
interface SplitRecordDao {
    @Query("SELECT * FROM split_records ORDER BY isSettled ASC, updatedAt DESC")
    fun observeAll(): Flow<List<SplitRecordEntity>>

    @Query("SELECT * FROM split_records ORDER BY updatedAt DESC")
    suspend fun getAllOnce(): List<SplitRecordEntity>

    @Query("SELECT * FROM split_records WHERE id = :id")
    suspend fun getById(id: String): SplitRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(split: SplitRecordEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(splits: List<SplitRecordEntity>)

    @Query("DELETE FROM split_records WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM split_records")
    suspend fun deleteAll()
}
