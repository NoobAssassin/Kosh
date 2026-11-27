package com.example.ui.savings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.SavingsGoalEntity
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repositories.ExpenseRepository
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class SavingsUiState(
    val goals: List<SavingsGoalEntity> = emptyList(),
    val totalSavedPaise: Long = 0L,
    val totalTargetPaise: Long = 0L,
    val savedThisMonthPaise: Long = 0L,
    val monthlyIncomePaise: Long = 0L,
    val savingsRatePercent: Float = 0f,
    val accounts: List<AccountAliasEntity> = emptyList()
)

class SavingsViewModel(
    private val repository: ExpenseRepository,
    private val preferencesRepository: AppPreferencesRepository
) : ViewModel() {

    private val currentYm = DateTimeFormatterUtil.currentYearMonth()
    private val monthBounds = DateTimeFormatterUtil.monthBoundsMillis(currentYm.first, currentYm.second)

    val uiState: StateFlow<SavingsUiState> = combine(
        repository.observeSavingsGoals(),
        repository.observeAccountAliases(),
        repository.observeTransactionsInPeriod(monthBounds.first, monthBounds.second),
        preferencesRepository.settingsFlow
    ) { goals, accounts, monthTxs, settings ->
        val totalSaved = goals.sumOf { it.savedPaise }
        val totalTarget = goals.sumOf { it.targetPaise }

        val depositsThisMonth = monthTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionType == TransactionType.SAVINGS &&
                it.transactionDirection == TransactionDirection.DEBIT
        }.sumOf { it.amountPaise }
        val withdrawalsThisMonth = monthTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionType == TransactionType.SAVINGS &&
                it.transactionDirection == TransactionDirection.CREDIT
        }.sumOf { it.amountPaise }
        val netSavedThisMonth = (depositsThisMonth - withdrawalsThisMonth).coerceAtLeast(0L)

        val actualIncome = monthTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionType == TransactionType.INCOME &&
                it.transactionDirection == TransactionDirection.CREDIT
        }.sumOf { it.amountPaise }
        val effectiveIncome = if (actualIncome > 0L) actualIncome else settings.expectedMonthlyIncomePaise
        val savingsRate = if (effectiveIncome > 0L) {
            (netSavedThisMonth * 100f / effectiveIncome.toFloat())
        } else 0f

        SavingsUiState(
            goals = goals,
            totalSavedPaise = totalSaved,
            totalTargetPaise = totalTarget,
            savedThisMonthPaise = netSavedThisMonth,
            monthlyIncomePaise = effectiveIncome,
            savingsRatePercent = savingsRate,
            accounts = accounts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SavingsUiState()
    )

    fun saveGoal(
        existingId: String?,
        name: String,
        categoryLabel: String,
        targetRupees: String,
        savedRupees: String,
        monthlyTargetRupees: String,
        linkedAccountId: String?,
        colorHex: Long,
        notes: String
    ) {
        val cleanName = name.trim()
        val targetPaise = IndianCurrencyFormatter.parseRupeesInputToPaise(targetRupees) ?: return
        if (cleanName.isBlank() || targetPaise <= 0L) return
        val savedPaise = if (savedRupees.isBlank()) 0L else {
            IndianCurrencyFormatter.parseRupeesInputToPaise(savedRupees) ?: 0L
        }
        val monthlyPaise = if (monthlyTargetRupees.isBlank()) 0L else {
            IndianCurrencyFormatter.parseRupeesInputToPaise(monthlyTargetRupees) ?: 0L
        }

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = existingId?.let { repository.getSavingsGoalById(it) }
            val entity = SavingsGoalEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                name = cleanName,
                categoryLabel = categoryLabel.trim().ifBlank { "General" },
                targetPaise = targetPaise,
                savedPaise = savedPaise.coerceAtLeast(0L),
                monthlyTargetPaise = monthlyPaise.coerceAtLeast(0L),
                targetDateMillis = existing?.targetDateMillis,
                linkedAccountId = linkedAccountId,
                colorHex = colorHex,
                notes = notes.trim().ifBlank { null },
                isCompleted = savedPaise >= targetPaise,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            repository.upsertSavingsGoal(entity)
        }
    }

    fun contribute(
        goalId: String,
        amountRupees: String,
        isDeposit: Boolean,
        accountId: String?,
        notes: String
    ) {
        val paise = IndianCurrencyFormatter.parseRupeesInputToPaise(amountRupees) ?: return
        if (paise <= 0L) return
        viewModelScope.launch {
            repository.contributeToSavingsGoal(
                goalId = goalId,
                amountPaise = paise,
                isDeposit = isDeposit,
                accountId = accountId,
                notes = notes
            )
        }
    }

    fun deleteGoal(id: String) {
        viewModelScope.launch {
            repository.deleteSavingsGoal(id)
        }
    }

    class Factory(
        private val repository: ExpenseRepository,
        private val preferencesRepository: AppPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SavingsViewModel(repository, preferencesRepository) as T
        }
    }
}
