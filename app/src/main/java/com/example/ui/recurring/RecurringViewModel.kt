package com.example.ui.recurring

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.database.DefaultCategorySeeder
import com.example.data.entities.CategoryEntity
import com.example.data.entities.DetectionEventEntity
import com.example.data.entities.RecurringExpenseEntity
import com.example.data.entities.TransactionEntity
import com.example.data.repositories.ExpenseRepository
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.CategoryType
import com.example.domain.models.DetectionSource
import com.example.domain.models.RecurrenceFrequency
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

data class RecurringUiState(
    val items: List<RecurringExpenseEntity> = emptyList(),
    val expenseCategories: List<CategoryEntity> = emptyList(),
    val categoriesById: Map<String, CategoryEntity> = emptyMap()
)

class RecurringViewModel(
    private val repository: ExpenseRepository
) : ViewModel() {

    val uiState: StateFlow<RecurringUiState> = combine(
        repository.observeRecurringExpenses(),
        repository.observeActiveCategories()
    ) { items, categories ->
        RecurringUiState(
            items = items,
            expenseCategories = categories.filter { it.type == CategoryType.EXPENSE },
            categoriesById = categories.associateBy { it.id }
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = RecurringUiState()
    )

    fun saveRecurring(
        existing: RecurringExpenseEntity?,
        title: String,
        amountRupees: String,
        categoryId: String,
        frequency: RecurrenceFrequency,
        customDays: Int?,
        daysUntilFirstDue: Int,
        reminderEnabled: Boolean
    ) {
        val paise = IndianCurrencyFormatter.parseRupeesInputToPaise(amountRupees) ?: return
        if (title.isBlank() || paise <= 0L) return

        val dueMillis = existing?.nextDueDate
            ?: (System.currentTimeMillis() + daysUntilFirstDue.coerceAtLeast(0) * 24L * 60 * 60 * 1000L)

        viewModelScope.launch {
            val entity = RecurringExpenseEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                title = title.trim(),
                amountPaise = paise,
                categoryId = categoryId.ifBlank { DefaultCategorySeeder.CAT_BILLS_UTILITIES },
                frequency = frequency,
                customIntervalDays = if (frequency == RecurrenceFrequency.CUSTOM_DAYS) customDays?.coerceAtLeast(1) else null,
                nextDueDate = dueMillis,
                reminderEnabled = reminderEnabled,
                isActive = existing?.isActive ?: true,
                lastConfirmedPaidAt = existing?.lastConfirmedPaidAt
            )
            repository.upsertRecurring(entity)
        }
    }

    /**
     * Only records a completed transaction when the user explicitly confirms it.
     */
    fun confirmPaidAndAdvance(item: RecurringExpenseEntity) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val txId = UUID.randomUUID().toString()
            val tx = TransactionEntity(
                id = txId,
                amountPaise = item.amountPaise,
                merchantName = item.title,
                categoryId = item.categoryId ?: DefaultCategorySeeder.CAT_BILLS_UTILITIES,
                transactionDirection = TransactionDirection.DEBIT,
                transactionType = TransactionType.EXPENSE,
                status = TransactionStatus.SUCCESS,
                paymentApp = "Manual",
                detectionSource = DetectionSource.MANUAL,
                timestamp = now,
                notes = "Confirmed recurring payment (${item.frequency.name})",
                isReviewed = true,
                isManuallyEntered = true,
                createdAt = now,
                updatedAt = now
            )
            repository.saveTransactionWithEvent(
                tx,
                DetectionEventEntity(
                    id = UUID.randomUUID().toString(),
                    transactionId = txId,
                    source = DetectionSource.MANUAL,
                    sourcePackage = "com.expensemanager.upi",
                    eventFingerprint = "recurring_${txId}",
                    eventTimestamp = now,
                    matchingConfidence = 1.0f,
                    isResolved = true
                )
            )
            val nextDue = computeNextDueDate(item.nextDueDate, item.frequency, item.customIntervalDays)
            repository.upsertRecurring(
                item.copy(
                    nextDueDate = nextDue,
                    lastConfirmedPaidAt = now
                )
            )
        }
    }

    fun toggleReminder(item: RecurringExpenseEntity) {
        viewModelScope.launch {
            repository.upsertRecurring(item.copy(reminderEnabled = !item.reminderEnabled))
        }
    }

    fun deleteRecurring(id: String) {
        viewModelScope.launch {
            repository.deleteRecurring(id)
        }
    }

    private fun computeNextDueDate(
        currentDueMillis: Long,
        frequency: RecurrenceFrequency,
        customDays: Int?
    ): Long {
        val zone = ZoneId.systemDefault()
        val dt = Instant.ofEpochMilli(currentDueMillis).atZone(zone)
        val next = when (frequency) {
            RecurrenceFrequency.WEEKLY -> dt.plusWeeks(1)
            RecurrenceFrequency.MONTHLY -> dt.plusMonths(1)
            RecurrenceFrequency.YEARLY -> dt.plusYears(1)
            RecurrenceFrequency.CUSTOM_DAYS -> dt.plusDays((customDays ?: 30).toLong())
        }
        return next.toInstant().toEpochMilli()
    }

    class Factory(private val repository: ExpenseRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return RecurringViewModel(repository) as T
        }
    }
}
