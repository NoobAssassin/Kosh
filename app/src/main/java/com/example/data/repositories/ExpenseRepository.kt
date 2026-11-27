package com.example.data.repositories

import androidx.room.withTransaction
import com.example.data.database.AppDatabase
import com.example.data.database.DefaultCategorySeeder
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
import com.example.domain.models.DetectionSource
import com.example.domain.models.InvestmentFrequency
import com.example.domain.models.MatchRule
import com.example.domain.models.SplitDirection
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class ExpenseRepository(private val db: AppDatabase) {

    private val transactionDao = db.transactionDao()
    private val categoryDao = db.categoryDao()
    private val merchantDao = db.merchantDao()
    private val detectionEventDao = db.detectionEventDao()
    private val accountAliasDao = db.accountAliasDao()
    private val budgetDao = db.budgetDao()
    private val recurringDao = db.recurringExpenseDao()
    private val backupMetadataDao = db.backupMetadataDao()
    private val idealCapDao = db.idealExpenseCapDao()
    private val investmentDao = db.investmentDao()
    private val savingsGoalDao = db.savingsGoalDao()
    private val loanDao = db.loanLiabilityDao()
    private val splitDao = db.splitRecordDao()

    fun observeAllTransactions(): Flow<List<TransactionEntity>> = transactionDao.observeAll()
    fun observeTransactionsInPeriod(startMillis: Long, endMillis: Long): Flow<List<TransactionEntity>> =
        transactionDao.observeInPeriod(startMillis, endMillis)
    fun observeTransactionById(id: String): Flow<TransactionEntity?> = transactionDao.observeById(id)
    fun observeAwaitingCategorization(): Flow<List<TransactionEntity>> = transactionDao.observeAwaitingCategorization()
    fun observeTransactionCount(): Flow<Int> = transactionDao.observeCount()

    fun observeActiveCategories(): Flow<List<CategoryEntity>> = categoryDao.observeActive()
    fun observeAllCategories(): Flow<List<CategoryEntity>> = categoryDao.observeAll()

    fun observeMerchants(): Flow<List<MerchantEntity>> = merchantDao.observeAll()
    fun observeDetectionEvents(): Flow<List<DetectionEventEntity>> = detectionEventDao.observeAll()
    fun observeDetectionEventsForTransaction(txId: String): Flow<List<DetectionEventEntity>> =
        detectionEventDao.observeForTransaction(txId)
    fun observeUnresolvedEventCount(): Flow<Int> = detectionEventDao.observeUnresolvedCount()

    fun observeAccountAliases(): Flow<List<AccountAliasEntity>> = accountAliasDao.observeAll()
    fun observeBudgetsForMonth(month: Int, year: Int): Flow<List<BudgetEntity>> = budgetDao.observeForMonth(month, year)
    fun observeRecurringExpenses(): Flow<List<RecurringExpenseEntity>> = recurringDao.observeAll()
    fun observeBackupMetadata(): Flow<List<BackupMetadataEntity>> = backupMetadataDao.observeAll()
    fun observeLatestSuccessfulBackup(): Flow<BackupMetadataEntity?> = backupMetadataDao.observeLatestSuccessful()
    fun observeIdealCaps(): Flow<List<IdealExpenseCapEntity>> = idealCapDao.observeAll()
    fun observeInvestments(): Flow<List<InvestmentEntity>> = investmentDao.observeAll()
    fun observeSavingsGoals(): Flow<List<SavingsGoalEntity>> = savingsGoalDao.observeAll()
    fun observeLoans(): Flow<List<LoanLiabilityEntity>> = loanDao.observeAll()
    fun observeSplits(): Flow<List<SplitRecordEntity>> = splitDao.observeAll()

    suspend fun ensureDefaultsSeeded() {
        if (categoryDao.getAllOnce().isEmpty()) {
            AppDatabase.seedDefaults(db)
        }
    }

    suspend fun getAllTransactionsOnce(): List<TransactionEntity> = transactionDao.getAllOnce()
    suspend fun getTransactionsInPeriodOnce(start: Long, end: Long): List<TransactionEntity> =
        transactionDao.getInPeriodOnce(start, end)
    suspend fun getTransactionById(id: String): TransactionEntity? = transactionDao.getById(id)
    suspend fun findByReference(reference: String): TransactionEntity? = transactionDao.findByReference(reference)
    suspend fun findSimilarCandidates(
        amountPaise: Long,
        direction: String,
        minTs: Long,
        maxTs: Long
    ): List<TransactionEntity> = transactionDao.findSimilarCandidates(amountPaise, direction, minTs, maxTs)

    suspend fun findRecentDebitForRefund(amountPaise: Long, minTs: Long, maxTs: Long): List<TransactionEntity> =
        transactionDao.findRecentDebitForRefund(amountPaise, minTs, maxTs)

    suspend fun upsertTransaction(transaction: TransactionEntity) = transactionDao.upsert(transaction)
    suspend fun deleteTransaction(id: String) = deleteTransactionAdjustingBalance(id)

    suspend fun saveTransactionAdjustingBalance(
        transaction: TransactionEntity,
        event: DetectionEventEntity? = null
    ) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val existing = transactionDao.getById(transaction.id)
            if (existing != null) {
                applyBalanceEffect(existing, multiplier = -1L, now = now)
            }
            transactionDao.upsert(transaction)
            if (event != null) {
                detectionEventDao.insertIgnore(event)
            }
            applyBalanceEffect(transaction, multiplier = 1L, now = now)
        }
    }

    suspend fun deleteTransactionAdjustingBalance(id: String) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val existing = transactionDao.getById(id)
            if (existing != null) {
                applyBalanceEffect(existing, multiplier = -1L, now = now)
            }
            transactionDao.deleteById(id)
        }
    }

    private suspend fun applyBalanceEffect(
        tx: TransactionEntity,
        multiplier: Long,
        now: Long
    ) {
        val settlesAccount = tx.status == TransactionStatus.SUCCESS ||
            tx.status == TransactionStatus.REFUNDED ||
            tx.status == TransactionStatus.REVERSED
        if (!settlesAccount) return

        if (tx.transactionType == TransactionType.TRANSFER) {
            tx.accountId?.let { fromId ->
                accountAliasDao.adjustBalance(fromId, -tx.amountPaise * multiplier, now)
            }
            tx.toAccountId?.let { toId ->
                accountAliasDao.adjustBalance(toId, tx.amountPaise * multiplier, now)
            }
        } else {
            val signedDelta = if (tx.transactionDirection == TransactionDirection.CREDIT) {
                tx.amountPaise
            } else {
                -tx.amountPaise
            }
            tx.accountId?.let { accId ->
                accountAliasDao.adjustBalance(accId, signedDelta * multiplier, now)
            }
        }
    }

    suspend fun recordSelfTransfer(
        fromAccountId: String,
        toAccountId: String,
        amountPaise: Long,
        notes: String?,
        timestampMillis: Long = System.currentTimeMillis()
    ): TransactionEntity? {
        if (fromAccountId == toAccountId || amountPaise <= 0L) return null
        val now = System.currentTimeMillis()
        var createdTx: TransactionEntity? = null
        db.withTransaction {
            val fromAcc = accountAliasDao.getById(fromAccountId) ?: return@withTransaction
            val toAcc = accountAliasDao.getById(toAccountId) ?: return@withTransaction
            val txId = UUID.randomUUID().toString()
            val tx = TransactionEntity(
                id = txId,
                amountPaise = amountPaise,
                merchantName = "${fromAcc.displayName} → ${toAcc.displayName}",
                merchantAlias = null,
                categoryId = DefaultCategorySeeder.CAT_PERSONAL_TRANSFER,
                transactionDirection = TransactionDirection.DEBIT,
                transactionType = TransactionType.TRANSFER,
                status = TransactionStatus.SUCCESS,
                paymentApp = "Self Transfer",
                detectionSource = DetectionSource.MANUAL,
                transactionReference = null,
                timestamp = timestampMillis,
                accountAlias = "${fromAcc.displayName} → ${toAcc.displayName}",
                accountId = fromAccountId,
                toAccountId = toAccountId,
                notes = notes?.trim()?.ifBlank { null },
                isReviewed = true,
                isManuallyEntered = true,
                createdAt = now,
                updatedAt = now
            )
            transactionDao.upsert(tx)
            detectionEventDao.insertIgnore(
                DetectionEventEntity(
                    id = UUID.randomUUID().toString(),
                    transactionId = txId,
                    source = DetectionSource.MANUAL,
                    sourcePackage = "com.expensemanager.upi",
                    eventFingerprint = "transfer_$txId",
                    eventTimestamp = timestampMillis,
                    matchingConfidence = 1.0f,
                    isResolved = true
                )
            )
            accountAliasDao.adjustBalance(fromAccountId, -amountPaise, now)
            accountAliasDao.adjustBalance(toAccountId, amountPaise, now)
            createdTx = tx
        }
        return createdTx
    }

    suspend fun recordInvestmentInstallment(
        investmentId: String,
        amountPaise: Long,
        currentValueIncreasePaise: Long = amountPaise,
        accountId: String?,
        notes: String? = null,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        if (amountPaise <= 0L) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            val inv = investmentDao.getById(investmentId) ?: return@withTransaction
            val nextDue = inv.nextDueDate?.let { advanceInvestmentDate(it, inv.frequency) }
            investmentDao.upsert(
                inv.copy(
                    investedPaise = inv.investedPaise + amountPaise,
                    currentValuePaise = (inv.currentValuePaise + currentValueIncreasePaise).coerceAtLeast(0L),
                    nextDueDate = nextDue,
                    updatedAt = now
                )
            )
            val resolvedAccount = accountId?.let { accountAliasDao.getById(it) }
            if (resolvedAccount != null) {
                accountAliasDao.adjustBalance(resolvedAccount.id, -amountPaise, now)
            }
            val txId = UUID.randomUUID().toString()
            transactionDao.upsert(
                TransactionEntity(
                    id = txId,
                    amountPaise = amountPaise,
                    merchantName = inv.name,
                    categoryId = DefaultCategorySeeder.CAT_OTHER,
                    transactionDirection = TransactionDirection.DEBIT,
                    transactionType = TransactionType.INVESTMENT,
                    status = TransactionStatus.SUCCESS,
                    paymentApp = inv.type.label,
                    detectionSource = DetectionSource.MANUAL,
                    timestamp = timestampMillis,
                    accountAlias = resolvedAccount?.displayName,
                    accountId = resolvedAccount?.id,
                    notes = notes?.trim()?.ifBlank { "${inv.type.label} contribution" },
                    isReviewed = true,
                    isManuallyEntered = true,
                    createdAt = now,
                    updatedAt = now
                )
            )
            detectionEventDao.insertIgnore(
                DetectionEventEntity(
                    id = UUID.randomUUID().toString(),
                    transactionId = txId,
                    source = DetectionSource.MANUAL,
                    sourcePackage = "com.expensemanager.upi",
                    eventFingerprint = "investment_$txId",
                    eventTimestamp = timestampMillis,
                    matchingConfidence = 1.0f,
                    isResolved = true
                )
            )
        }
    }

    suspend fun contributeToSavingsGoal(
        goalId: String,
        amountPaise: Long,
        isDeposit: Boolean,
        accountId: String?,
        notes: String? = null,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        if (amountPaise <= 0L) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            val goal = savingsGoalDao.getById(goalId) ?: return@withTransaction
            val newSaved = if (isDeposit) {
                goal.savedPaise + amountPaise
            } else {
                (goal.savedPaise - amountPaise).coerceAtLeast(0L)
            }
            savingsGoalDao.upsert(
                goal.copy(
                    savedPaise = newSaved,
                    isCompleted = goal.targetPaise > 0L && newSaved >= goal.targetPaise,
                    updatedAt = now
                )
            )
            val resolvedAccount = accountId?.let { accountAliasDao.getById(it) }
            if (resolvedAccount != null) {
                val delta = if (isDeposit) -amountPaise else amountPaise
                accountAliasDao.adjustBalance(resolvedAccount.id, delta, now)
            }
            val txId = UUID.randomUUID().toString()
            transactionDao.upsert(
                TransactionEntity(
                    id = txId,
                    amountPaise = amountPaise,
                    merchantName = if (isDeposit) "Saved: ${goal.name}" else "Withdrew: ${goal.name}",
                    categoryId = DefaultCategorySeeder.CAT_OTHER,
                    transactionDirection = if (isDeposit) TransactionDirection.DEBIT else TransactionDirection.CREDIT,
                    transactionType = TransactionType.SAVINGS,
                    status = TransactionStatus.SUCCESS,
                    paymentApp = "Savings Goal",
                    detectionSource = DetectionSource.MANUAL,
                    timestamp = timestampMillis,
                    accountAlias = resolvedAccount?.displayName,
                    accountId = resolvedAccount?.id,
                    notes = notes?.trim()?.ifBlank { goal.categoryLabel },
                    isReviewed = true,
                    isManuallyEntered = true,
                    createdAt = now,
                    updatedAt = now
                )
            )
            detectionEventDao.insertIgnore(
                DetectionEventEntity(
                    id = UUID.randomUUID().toString(),
                    transactionId = txId,
                    source = DetectionSource.MANUAL,
                    sourcePackage = "com.expensemanager.upi",
                    eventFingerprint = "savings_$txId",
                    eventTimestamp = timestampMillis,
                    matchingConfidence = 1.0f,
                    isResolved = true
                )
            )
        }
    }

    suspend fun categorizeTransaction(
        transactionId: String,
        categoryId: String,
        learnMerchantRule: Boolean
    ) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val tx = transactionDao.getById(transactionId) ?: return@withTransaction
            val wasAlreadyReviewedWithSameCategory = tx.isReviewed && tx.categoryId == categoryId
            transactionDao.updateCategoryAndReview(transactionId, categoryId, now)
            detectionEventDao.markResolvedForTransaction(transactionId)

            if (learnMerchantRule && !wasAlreadyReviewedWithSameCategory && tx.merchantName.isNotBlank()) {
                learnMerchantCategoryInternal(tx.merchantName, categoryId, now)
            }
        }
    }

    suspend fun learnMerchantCategory(merchantDisplayName: String, categoryId: String) {
        learnMerchantCategoryInternal(merchantDisplayName, categoryId, System.currentTimeMillis())
    }

    private suspend fun learnMerchantCategoryInternal(
        merchantDisplayName: String,
        categoryId: String,
        now: Long
    ) {
        val normalized = normalizeMerchantName(merchantDisplayName)
        if (normalized.length < 2 || normalized == "unknown" || normalized == "upi merchant") return
        val existing = merchantDao.findByNormalizedName(normalized)
        if (existing == null) {
            merchantDao.upsert(
                MerchantEntity(
                    id = UUID.randomUUID().toString(),
                    normalizedName = normalized,
                    displayName = merchantDisplayName.trim(),
                    preferredCategoryId = categoryId,
                    userDefinedAlias = null,
                    matchRule = MatchRule.CONTAINS,
                    correctionCount = 1,
                    createdAt = now,
                    updatedAt = now
                )
            )
        } else {
            val newCount = if (existing.preferredCategoryId == categoryId) {
                existing.correctionCount + 1
            } else {
                1
            }
            merchantDao.upsert(
                existing.copy(
                    preferredCategoryId = categoryId,
                    correctionCount = newCount,
                    updatedAt = now
                )
            )
        }
    }

    suspend fun resolvePossibleDuplicateKeepBoth(transactionId: String) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            transactionDao.clearPossibleDuplicate(transactionId, now)
            detectionEventDao.markResolvedForTransaction(transactionId)
        }
    }

    suspend fun mergeDuplicateIntoTarget(duplicateTransactionId: String, targetTransactionId: String) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val dup = transactionDao.getById(duplicateTransactionId) ?: return@withTransaction
            val target = transactionDao.getById(targetTransactionId) ?: return@withTransaction
            applyBalanceEffect(dup, multiplier = -1L, now = now)
            val mergedTarget = target.copy(
                transactionReference = target.transactionReference ?: dup.transactionReference,
                accountAlias = target.accountAlias ?: dup.accountAlias,
                accountId = target.accountId ?: dup.accountId,
                notes = listOfNotNull(target.notes?.takeIf { it.isNotBlank() }, dup.notes?.takeIf { it.isNotBlank() })
                    .distinct()
                    .joinToString(" | ")
                    .ifBlank { null },
                updatedAt = now
            )
            transactionDao.upsert(mergedTarget)
            detectionEventDao.reassignTransaction(duplicateTransactionId, targetTransactionId)
            transactionDao.deleteById(duplicateTransactionId)
        }
    }

    suspend fun findDetectionEventByFingerprint(fingerprint: String): DetectionEventEntity? =
        detectionEventDao.findByFingerprint(fingerprint)

    suspend fun insertDetectionEvent(event: DetectionEventEntity) = detectionEventDao.insertIgnore(event)

    suspend fun saveTransactionWithEvent(transaction: TransactionEntity, event: DetectionEventEntity) {
        saveTransactionAdjustingBalance(transaction, event)
    }

    // Categories
    suspend fun getAllCategoriesOnce(): List<CategoryEntity> = categoryDao.getAllOnce()
    suspend fun getCategoryById(id: String): CategoryEntity? = categoryDao.getById(id)
    suspend fun upsertCategory(category: CategoryEntity) = categoryDao.upsert(category)
    suspend fun deleteCustomCategory(categoryId: String) = categoryDao.deleteCustomById(categoryId)

    suspend fun reorderCategories(ordered: List<CategoryEntity>) {
        db.withTransaction {
            ordered.forEachIndexed { idx, cat ->
                categoryDao.upsert(cat.copy(sortOrder = idx + 1))
            }
        }
    }

    // Merchants
    suspend fun getAllMerchantsOnce(): List<MerchantEntity> = merchantDao.getAllOnce()
    suspend fun upsertMerchant(merchant: MerchantEntity) = merchantDao.upsert(merchant)
    suspend fun deleteMerchant(id: String) = merchantDao.deleteById(id)

    // Budgets
    suspend fun getBudgetsForMonthOnce(month: Int, year: Int): List<BudgetEntity> = budgetDao.getForMonthOnce(month, year)
    suspend fun getAllBudgetsOnce(): List<BudgetEntity> = budgetDao.getAllOnce()
    suspend fun upsertBudget(budget: BudgetEntity) = budgetDao.upsert(budget)
    suspend fun deleteBudget(id: String) = budgetDao.deleteById(id)

    // Ideal Expense Caps
    suspend fun getAllIdealCapsOnce(): List<IdealExpenseCapEntity> = idealCapDao.getAllOnce()
    suspend fun upsertIdealCap(cap: IdealExpenseCapEntity) = idealCapDao.upsert(cap)
    suspend fun upsertIdealCaps(caps: List<IdealExpenseCapEntity>) = idealCapDao.upsertAll(caps)
    suspend fun deleteIdealCap(categoryId: String) = idealCapDao.deleteByCategoryId(categoryId)

    // Investments
    suspend fun getAllInvestmentsOnce(): List<InvestmentEntity> = investmentDao.getAllOnce()
    suspend fun getInvestmentById(id: String): InvestmentEntity? = investmentDao.getById(id)
    suspend fun upsertInvestment(investment: InvestmentEntity) = investmentDao.upsert(investment)
    suspend fun deleteInvestment(id: String) = investmentDao.deleteById(id)

    // Savings Goals
    suspend fun getAllSavingsGoalsOnce(): List<SavingsGoalEntity> = savingsGoalDao.getAllOnce()
    suspend fun getSavingsGoalById(id: String): SavingsGoalEntity? = savingsGoalDao.getById(id)
    suspend fun upsertSavingsGoal(goal: SavingsGoalEntity) = savingsGoalDao.upsert(goal)
    suspend fun deleteSavingsGoal(id: String) = savingsGoalDao.deleteById(id)

    // Loans & Liabilities
    suspend fun getAllLoansOnce(): List<LoanLiabilityEntity> = loanDao.getAllOnce()
    suspend fun getLoanById(id: String): LoanLiabilityEntity? = loanDao.getById(id)
    suspend fun upsertLoan(loan: LoanLiabilityEntity) = loanDao.upsert(loan)
    suspend fun deleteLoan(id: String) = loanDao.deleteById(id)

    suspend fun recordLoanEmiPayment(
        loanId: String,
        amountPaise: Long,
        accountId: String?,
        notes: String? = null,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        if (amountPaise <= 0L) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            val loan = loanDao.getById(loanId) ?: return@withTransaction
            val newOutstanding = (loan.outstandingPaise - amountPaise).coerceAtLeast(0L)
            val nextDue = loan.nextDueDate?.let { advanceInvestmentDate(it, InvestmentFrequency.MONTHLY) }
            loanDao.upsert(
                loan.copy(
                    outstandingPaise = newOutstanding,
                    nextDueDate = nextDue,
                    isActive = newOutstanding > 0L,
                    updatedAt = now
                )
            )
            val resolvedAccount = accountId?.let { accountAliasDao.getById(it) }
            if (resolvedAccount != null) {
                accountAliasDao.adjustBalance(resolvedAccount.id, -amountPaise, now)
            }
            val txId = UUID.randomUUID().toString()
            transactionDao.upsert(
                TransactionEntity(
                    id = txId,
                    amountPaise = amountPaise,
                    merchantName = "EMI: ${loan.name}",
                    categoryId = DefaultCategorySeeder.CAT_EMI_LOANS,
                    transactionDirection = TransactionDirection.DEBIT,
                    transactionType = TransactionType.EXPENSE,
                    status = TransactionStatus.SUCCESS,
                    paymentApp = loan.lenderName.ifBlank { "Loan EMI" },
                    detectionSource = DetectionSource.MANUAL,
                    timestamp = timestampMillis,
                    accountAlias = resolvedAccount?.displayName,
                    accountId = resolvedAccount?.id,
                    notes = notes?.trim()?.ifBlank { "Loan EMI payment" },
                    isReviewed = true,
                    isManuallyEntered = true,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }

    // Split Bills & Lend/Borrow IOU Ledger
    suspend fun getAllSplitsOnce(): List<SplitRecordEntity> = splitDao.getAllOnce()
    suspend fun getSplitById(id: String): SplitRecordEntity? = splitDao.getById(id)
    suspend fun upsertSplit(split: SplitRecordEntity) = splitDao.upsert(split)
    suspend fun deleteSplit(id: String) = splitDao.deleteById(id)

    suspend fun settleSplit(
        splitId: String,
        settleAmountPaise: Long,
        accountId: String?,
        notes: String? = null,
        timestampMillis: Long = System.currentTimeMillis()
    ) {
        if (settleAmountPaise <= 0L) return
        val now = System.currentTimeMillis()
        db.withTransaction {
            val split = splitDao.getById(splitId) ?: return@withTransaction
            val remaining = (split.totalAmountPaise - split.settledAmountPaise).coerceAtLeast(0L)
            val applied = settleAmountPaise.coerceAtMost(remaining).coerceAtLeast(1L)
            val newSettled = (split.settledAmountPaise + applied).coerceAtMost(split.totalAmountPaise)
            val done = newSettled >= split.totalAmountPaise
            splitDao.upsert(
                split.copy(
                    settledAmountPaise = newSettled,
                    isSettled = done,
                    updatedAt = now
                )
            )
            val resolvedAccount = accountId?.let { accountAliasDao.getById(it) }
            val isReceiving = split.direction == SplitDirection.LENT
            if (resolvedAccount != null) {
                val delta = if (isReceiving) applied else -applied
                accountAliasDao.adjustBalance(resolvedAccount.id, delta, now)
            }
            val txId = UUID.randomUUID().toString()
            transactionDao.upsert(
                TransactionEntity(
                    id = txId,
                    amountPaise = applied,
                    merchantName = if (isReceiving) "Settled by ${split.personName}" else "Paid back ${split.personName}",
                    categoryId = if (isReceiving) DefaultCategorySeeder.CAT_INC_TRANSFER else DefaultCategorySeeder.CAT_PERSONAL_TRANSFER,
                    transactionDirection = if (isReceiving) TransactionDirection.CREDIT else TransactionDirection.DEBIT,
                    transactionType = if (isReceiving) TransactionType.INCOME else TransactionType.EXPENSE,
                    status = TransactionStatus.SUCCESS,
                    paymentApp = "Split / IOU",
                    detectionSource = DetectionSource.MANUAL,
                    timestamp = timestampMillis,
                    accountAlias = resolvedAccount?.displayName,
                    accountId = resolvedAccount?.id,
                    notes = notes?.trim()?.ifBlank { split.notes ?: "Split settlement" },
                    isReviewed = true,
                    isManuallyEntered = true,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }

    suspend fun payCreditCardBill(
        fromAccountId: String,
        cardAccountId: String,
        amountPaise: Long,
        notes: String? = null,
        timestampMillis: Long = System.currentTimeMillis()
    ): TransactionEntity? {
        if (fromAccountId == cardAccountId || amountPaise <= 0L) return null
        val now = System.currentTimeMillis()
        var createdTx: TransactionEntity? = null
        db.withTransaction {
            val fromAcc = accountAliasDao.getById(fromAccountId) ?: return@withTransaction
            val cardAcc = accountAliasDao.getById(cardAccountId) ?: return@withTransaction
            val txId = UUID.randomUUID().toString()
            val tx = TransactionEntity(
                id = txId,
                amountPaise = amountPaise,
                merchantName = "Card Bill: ${cardAcc.displayName}",
                categoryId = DefaultCategorySeeder.CAT_PERSONAL_TRANSFER,
                transactionDirection = TransactionDirection.DEBIT,
                transactionType = TransactionType.TRANSFER,
                status = TransactionStatus.SUCCESS,
                paymentApp = "Credit Card Bill",
                detectionSource = DetectionSource.MANUAL,
                timestamp = timestampMillis,
                accountAlias = "${fromAcc.displayName} → ${cardAcc.displayName}",
                accountId = fromAccountId,
                toAccountId = cardAccountId,
                notes = notes?.trim()?.ifBlank { "Credit card bill payment" },
                isReviewed = true,
                isManuallyEntered = true,
                createdAt = now,
                updatedAt = now
            )
            transactionDao.upsert(tx)
            accountAliasDao.adjustBalance(fromAccountId, -amountPaise, now)
            accountAliasDao.adjustBalance(cardAccountId, amountPaise, now)
            createdTx = tx
        }
        return createdTx
    }

    // Recurring
    suspend fun getActiveRecurringOnce(): List<RecurringExpenseEntity> = recurringDao.getActiveOnce()
    suspend fun getAllRecurringOnce(): List<RecurringExpenseEntity> = recurringDao.getAllOnce()
    suspend fun upsertRecurring(item: RecurringExpenseEntity) = recurringDao.upsert(item)
    suspend fun deleteRecurring(id: String) = recurringDao.deleteById(id)

    // Account aliases / Bank accounts
    suspend fun getAllAccountAliasesOnce(): List<AccountAliasEntity> = accountAliasDao.getAllOnce()
    suspend fun getAccountAliasById(id: String): AccountAliasEntity? = accountAliasDao.getById(id)
    suspend fun upsertAccountAlias(alias: AccountAliasEntity) = accountAliasDao.upsert(alias)
    suspend fun setAccountBalance(id: String, balancePaise: Long) =
        accountAliasDao.setBalance(id, balancePaise, System.currentTimeMillis())
    suspend fun setDefaultAccount(accountId: String) {
        val now = System.currentTimeMillis()
        db.withTransaction {
            val all = accountAliasDao.getAllOnce()
            all.forEach { acc ->
                val shouldBeDefault = acc.id == accountId
                if (acc.isDefault != shouldBeDefault) {
                    accountAliasDao.upsert(acc.copy(isDefault = shouldBeDefault, updatedAt = now))
                }
            }
        }
    }
    suspend fun deleteAccountAlias(id: String) = accountAliasDao.deleteById(id)

    // Backup metadata
    suspend fun recordBackupMetadata(metadata: BackupMetadataEntity) = backupMetadataDao.upsert(metadata)

    // Full snapshot export/restore helpers
    suspend fun replaceAllFromRestore(
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        merchants: List<MerchantEntity>,
        budgets: List<BudgetEntity>,
        recurring: List<RecurringExpenseEntity>,
        accountAliases: List<AccountAliasEntity>,
        idealCaps: List<IdealExpenseCapEntity> = emptyList(),
        investments: List<InvestmentEntity> = emptyList(),
        savingsGoals: List<SavingsGoalEntity> = emptyList(),
        loans: List<LoanLiabilityEntity> = emptyList(),
        splits: List<SplitRecordEntity> = emptyList()
    ) {
        db.withTransaction {
            transactionDao.deleteAll()
            merchantDao.deleteAll()
            budgetDao.deleteAll()
            recurringDao.deleteAll()
            accountAliasDao.deleteAll()
            idealCapDao.deleteAll()
            investmentDao.deleteAll()
            savingsGoalDao.deleteAll()
            loanDao.deleteAll()
            splitDao.deleteAll()
            categoryDao.deleteAll()

            val seededCategories = categories.ifEmpty { DefaultCategorySeeder.defaultCategories() }
            categoryDao.upsertAll(seededCategories)
            merchantDao.upsertAll(merchants)
            transactionDao.upsertAll(transactions)
            budgetDao.upsertAll(budgets)
            recurringDao.upsertAll(recurring)
            accountAliasDao.upsertAll(accountAliases)
            idealCapDao.upsertAll(idealCaps)
            investmentDao.upsertAll(investments)
            savingsGoalDao.upsertAll(savingsGoals)
            loanDao.upsertAll(loans)
            splitDao.upsertAll(splits)
        }
    }

    suspend fun mergeFromRestore(
        transactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        merchants: List<MerchantEntity>,
        budgets: List<BudgetEntity>,
        recurring: List<RecurringExpenseEntity>,
        accountAliases: List<AccountAliasEntity>,
        idealCaps: List<IdealExpenseCapEntity> = emptyList(),
        investments: List<InvestmentEntity> = emptyList(),
        savingsGoals: List<SavingsGoalEntity> = emptyList(),
        loans: List<LoanLiabilityEntity> = emptyList(),
        splits: List<SplitRecordEntity> = emptyList()
    ): Int {
        var mergedCount = 0
        db.withTransaction {
            categoryDao.insertIgnoreAll(categories)
            for (m in merchants) {
                if (merchantDao.findByNormalizedName(m.normalizedName) == null) {
                    merchantDao.upsert(m)
                }
            }
            for (tx in transactions) {
                val existing = transactionDao.getById(tx.id)
                if (existing == null) {
                    transactionDao.upsert(tx)
                    mergedCount++
                } else if (tx.updatedAt > existing.updatedAt) {
                    transactionDao.upsert(tx)
                    mergedCount++
                }
            }
            val existingBudgets = budgetDao.getAllOnce().associateBy { "${it.categoryId}_${it.month}_${it.year}" }
            for (b in budgets) {
                val key = "${b.categoryId}_${b.month}_${b.year}"
                if (!existingBudgets.containsKey(key)) {
                    budgetDao.upsert(b)
                }
            }
            val existingRecurring = recurringDao.getAllOnce().associateBy { it.id }
            for (r in recurring) {
                if (!existingRecurring.containsKey(r.id)) {
                    recurringDao.upsert(r)
                }
            }
            val existingAliases = accountAliasDao.getAllOnce().associateBy { it.displayName }
            for (a in accountAliases) {
                if (!existingAliases.containsKey(a.displayName)) {
                    accountAliasDao.upsert(a)
                }
            }
            val existingCaps = idealCapDao.getAllOnce().associateBy { it.categoryId }
            for (cap in idealCaps) {
                if (!existingCaps.containsKey(cap.categoryId)) {
                    idealCapDao.upsert(cap)
                }
            }
            val existingInv = investmentDao.getAllOnce().associateBy { it.id }
            for (inv in investments) {
                if (!existingInv.containsKey(inv.id)) {
                    investmentDao.upsert(inv)
                }
            }
            val existingGoals = savingsGoalDao.getAllOnce().associateBy { it.id }
            for (goal in savingsGoals) {
                if (!existingGoals.containsKey(goal.id)) {
                    savingsGoalDao.upsert(goal)
                }
            }
            val existingLoans = loanDao.getAllOnce().associateBy { it.id }
            for (loan in loans) {
                if (!existingLoans.containsKey(loan.id)) {
                    loanDao.upsert(loan)
                }
            }
            val existingSplits = splitDao.getAllOnce().associateBy { it.id }
            for (split in splits) {
                if (!existingSplits.containsKey(split.id)) {
                    splitDao.upsert(split)
                }
            }
        }
        return mergedCount
    }

    companion object {
        fun normalizeMerchantName(raw: String): String {
            return raw.lowercase()
                .replace(Regex("@[a-z0-9._-]+"), "")
                .replace(Regex("[^a-z0-9 ]"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        private fun advanceInvestmentDate(currentMillis: Long, frequency: InvestmentFrequency): Long? {
            if (frequency == InvestmentFrequency.ONE_TIME) return null
            val zone = ZoneId.systemDefault()
            val currentDate = Instant.ofEpochMilli(currentMillis).atZone(zone).toLocalDate()
            val nextDate = when (frequency) {
                InvestmentFrequency.MONTHLY -> currentDate.plusMonths(1)
                InvestmentFrequency.QUARTERLY -> currentDate.plusMonths(3)
                InvestmentFrequency.HALF_YEARLY -> currentDate.plusMonths(6)
                InvestmentFrequency.YEARLY -> currentDate.plusYears(1)
                InvestmentFrequency.ONE_TIME -> return null
            }
            return nextDate.atStartOfDay(zone).toInstant().toEpochMilli()
        }
    }
}
