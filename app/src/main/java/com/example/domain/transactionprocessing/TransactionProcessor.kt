package com.example.domain.transactionprocessing

import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.DetectionEventEntity
import com.example.data.entities.TransactionEntity
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repositories.ExpenseRepository
import com.example.domain.categorization.CategorizationEngine
import com.example.domain.deduplication.DeduplicationEngine
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.models.DeduplicationResult
import com.example.domain.models.ParsedTransaction
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import com.example.notifications.CategorizationNotificationManager
import java.util.UUID

sealed class ProcessingOutcome {
    data class Created(val transaction: TransactionEntity) : ProcessingOutcome()
    data class MergedWithExisting(val existingTransactionId: String, val reason: String) : ProcessingOutcome()
    data class CreatedWithDuplicateWarning(
        val transaction: TransactionEntity,
        val candidateId: String
    ) : ProcessingOutcome()
}

class TransactionProcessor(
    private val repository: ExpenseRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val deduplicationEngine: DeduplicationEngine,
    private val categorizationEngine: CategorizationEngine,
    private val notificationManager: CategorizationNotificationManager,
    private val onLedgerChanged: (suspend () -> Unit)? = null
) {

    suspend fun process(parsed: ParsedTransaction): ProcessingOutcome {
        repository.ensureDefaultsSeeded()
        val now = System.currentTimeMillis()
        val settings = preferencesRepository.currentSettings()

        // Smart Auto-Link: match masked digits, bank name + missing suffix, or displayName before creating a new alias
        val existingAliases = repository.getAllAccountAliasesOnce()
        val matchedAccount = matchOrCreateAccount(parsed, existingAliases, now)
        val matchedAccountId = matchedAccount?.id

        // Deduplication check
        when (val dedup = deduplicationEngine.evaluate(parsed)) {
            is DeduplicationResult.ExactDuplicate -> {
                val existing = repository.getTransactionById(dedup.existingTransactionId)
                if (existing != null) {
                    val enriched = existing.copy(
                        transactionReference = existing.transactionReference ?: parsed.transactionReference,
                        accountAlias = existing.accountAlias ?: matchedAccount?.displayName ?: parsed.accountAlias,
                        accountId = existing.accountId ?: matchedAccountId,
                        merchantName = if (existing.merchantName.startsWith("Bank ") && !parsed.merchantName.startsWith("Bank ")) {
                            parsed.merchantName
                        } else existing.merchantName,
                        updatedAt = now
                    )
                    repository.saveTransactionAdjustingBalance(enriched)
                    repository.insertDetectionEvent(
                        DetectionEventEntity(
                            id = UUID.randomUUID().toString(),
                            transactionId = existing.id,
                            source = parsed.detectionSource,
                            sourcePackage = parsed.sourcePackage,
                            eventFingerprint = parsed.eventFingerprint,
                            eventTimestamp = parsed.timestamp,
                            matchingConfidence = parsed.confidence,
                            isResolved = true
                        )
                    )
                    preferencesRepository.updateLastSuccessfulDetection(now)
                    onLedgerChanged?.invoke()
                    return ProcessingOutcome.MergedWithExisting(existing.id, dedup.reason)
                }
            }
            else -> Unit
        }

        val categories = repository.getAllCategoriesOnce()
        val merchants = repository.getAllMerchantsOnce()
        val suggestion = categorizationEngine.suggest(
            merchantName = parsed.merchantName,
            direction = parsed.direction,
            status = parsed.status,
            categories = categories,
            learnedMerchants = merchants
        )

        var linkedOriginalId: String? = null
        if (parsed.status == TransactionStatus.REFUNDED || parsed.status == TransactionStatus.REVERSED) {
            val thirtyDaysAgo = parsed.timestamp - 30L * 24 * 60 * 60 * 1000L
            val candidates = repository.findRecentDebitForRefund(
                amountPaise = parsed.amountPaise,
                minTs = thirtyDaysAgo,
                maxTs = parsed.timestamp
            )
            linkedOriginalId = candidates.firstOrNull { cand ->
                ExpenseRepository.normalizeMerchantName(cand.merchantName) ==
                    ExpenseRepository.normalizeMerchantName(parsed.merchantName)
            }?.id ?: candidates.firstOrNull()?.id
        }

        val possibleDuplicateId = when (val dedup = deduplicationEngine.evaluate(parsed)) {
            is DeduplicationResult.UncertainDuplicate -> dedup.candidateTransactionId
            else -> null
        }

        val txId = UUID.randomUUID().toString()
        val entity = TransactionEntity(
            id = txId,
            amountPaise = parsed.amountPaise,
            merchantName = parsed.merchantName,
            merchantAlias = suggestion.matchedRule?.userDefinedAlias,
            categoryId = suggestion.primaryCategory.id,
            transactionDirection = parsed.direction,
            transactionType = parsed.transactionType,
            status = parsed.status,
            paymentApp = parsed.paymentApp,
            detectionSource = parsed.detectionSource,
            transactionReference = parsed.transactionReference,
            timestamp = parsed.timestamp,
            accountAlias = matchedAccount?.displayName ?: parsed.accountAlias,
            accountId = matchedAccountId,
            notes = null,
            isReviewed = false,
            isManuallyEntered = false,
            possibleDuplicateOfId = possibleDuplicateId,
            linkedOriginalTransactionId = linkedOriginalId,
            createdAt = now,
            updatedAt = now
        )

        val event = DetectionEventEntity(
            id = UUID.randomUUID().toString(),
            transactionId = txId,
            source = parsed.detectionSource,
            sourcePackage = parsed.sourcePackage,
            eventFingerprint = parsed.eventFingerprint,
            eventTimestamp = parsed.timestamp,
            matchingConfidence = parsed.confidence,
            isResolved = !parsed.needsReview && possibleDuplicateId == null
        )

        repository.saveTransactionWithEvent(entity, event)
        preferencesRepository.updateLastSuccessfulDetection(now)
        onLedgerChanged?.invoke()

        if (settings.categorizationNotificationsEnabled &&
            parsed.status == TransactionStatus.SUCCESS &&
            parsed.direction == TransactionDirection.DEBIT &&
            parsed.transactionType == TransactionType.EXPENSE
        ) {
            notificationManager.showCategorizationNotification(
                transaction = entity,
                suggestedCategories = suggestion.quickActionCategories,
                isPossibleDuplicate = possibleDuplicateId != null
            )
        }

        if (settings.budgetWarningNotificationsEnabled &&
            parsed.status == TransactionStatus.SUCCESS &&
            parsed.direction == TransactionDirection.DEBIT
        ) {
            checkAndNotifyBudgets(entity, categories)
        }

        return if (possibleDuplicateId != null) {
            ProcessingOutcome.CreatedWithDuplicateWarning(entity, possibleDuplicateId)
        } else {
            ProcessingOutcome.Created(entity)
        }
    }

    private suspend fun matchOrCreateAccount(
        parsed: ParsedTransaction,
        existingAliases: List<AccountAliasEntity>,
        now: Long
    ): AccountAliasEntity? {
        val suffix = parsed.maskedAccountSuffix?.trim()?.takeIf { it.isNotBlank() }
        val bank = parsed.bankName?.trim()?.takeIf { it.isNotBlank() }

        // 1. Exact masked last-4 digits match (with bank tie-breaker if multiple banks share last 4 digits)
        if (suffix != null) {
            val suffixMatches = existingAliases.filter {
                it.maskedAccountSuffix?.equals(suffix, ignoreCase = true) == true
            }
            if (suffixMatches.size == 1) {
                return suffixMatches.first()
            }
            if (suffixMatches.size > 1 && bank != null) {
                suffixMatches.firstOrNull {
                    it.bankName.contains(bank, ignoreCase = true) ||
                        it.displayName.contains(bank, ignoreCase = true)
                }?.let { return it }
                return suffixMatches.first()
            }
        }

        // 2. Match existing bank account by bank name when it doesn't yet have a conflicting suffix
        if (bank != null) {
            val bankMatches = existingAliases.filter {
                it.bankName.contains(bank, ignoreCase = true) ||
                    it.displayName.contains(bank, ignoreCase = true)
            }
            if (suffix != null) {
                val adoptable = bankMatches.firstOrNull { it.maskedAccountSuffix.isNullOrBlank() }
                if (adoptable != null) {
                    val updated = adoptable.copy(maskedAccountSuffix = suffix, updatedAt = now)
                    repository.upsertAccountAlias(updated)
                    return updated
                }
            } else if (bankMatches.size == 1) {
                return bankMatches.first()
            } else {
                bankMatches.firstOrNull { it.isDefault }?.let { return it }
                bankMatches.firstOrNull()?.let { return it }
            }
        }

        // 3. Create new alias when an unambiguous suffix or bank name is present
        if (bank != null || suffix != null) {
            val display = listOfNotNull(bank, suffix?.let { "XX$it" })
                .joinToString(" ")
                .ifBlank { parsed.accountAlias.orEmpty() }
            if (display.isNotBlank()) {
                existingAliases.firstOrNull { it.displayName.equals(display, ignoreCase = true) }
                    ?.let { return it }

                val newAlias = AccountAliasEntity(
                    id = UUID.randomUUID().toString(),
                    displayName = display,
                    bankName = bank ?: "Bank",
                    maskedAccountSuffix = suffix,
                    createdAt = now,
                    updatedAt = now
                )
                repository.upsertAccountAlias(newAlias)
                return newAlias
            }
        }

        // 4. Fallback to user's primary/default bank account
        return existingAliases.firstOrNull { it.isDefault }
    }

    private suspend fun checkAndNotifyBudgets(
        newTransaction: TransactionEntity,
        categories: List<com.example.data.entities.CategoryEntity>
    ) {
        val date = DateTimeFormatterUtil.toLocalDate(newTransaction.timestamp)
        val budgets = repository.getBudgetsForMonthOnce(date.monthValue, date.year)
        if (budgets.isEmpty()) return

        val (start, end) = DateTimeFormatterUtil.monthBoundsMillis(date.year, date.monthValue)
        val monthTxs = repository.getTransactionsInPeriodOnce(start, end)
            .filter {
                it.status == TransactionStatus.SUCCESS &&
                    it.transactionDirection == TransactionDirection.DEBIT &&
                    it.transactionType == TransactionType.EXPENSE
            }

        val totalSpent = monthTxs.sumOf { it.amountPaise }
        for (budget in budgets) {
            val spentForScope = if (budget.categoryId == "OVERALL") {
                totalSpent
            } else if (budget.categoryId == newTransaction.categoryId) {
                monthTxs.filter { it.categoryId == budget.categoryId }.sumOf { it.amountPaise }
            } else {
                continue
            }

            if (budget.monthlyLimitPaise > 0L) {
                val percent = ((spentForScope * 100L) / budget.monthlyLimitPaise).toInt()
                if (percent >= budget.warningThresholdPercent) {
                    val label = if (budget.categoryId == "OVERALL") {
                        "Overall Monthly Budget"
                    } else {
                        categories.firstOrNull { it.id == budget.categoryId }?.name ?: "Category Budget"
                    }
                    notificationManager.showBudgetWarningNotification(
                        budgetName = label,
                        percentUsed = percent,
                        spentPaise = spentForScope,
                        limitPaise = budget.monthlyLimitPaise
                    )
                }
            }
        }
    }
}
