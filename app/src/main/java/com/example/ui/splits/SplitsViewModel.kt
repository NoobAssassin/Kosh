package com.example.ui.splits

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.SplitRecordEntity
import com.example.data.repositories.ExpenseRepository
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.SplitDirection
import com.example.domain.models.SplitSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class SplitsUiState(
    val splits: List<SplitRecordEntity> = emptyList(),
    val accounts: List<AccountAliasEntity> = emptyList(),
    val summary: SplitSummary = SplitSummary(),
    val showSettled: Boolean = false
) {
    val visibleSplits: List<SplitRecordEntity>
        get() = if (showSettled) splits else splits.filter { !it.isSettled }
}

class SplitsViewModel(
    private val repository: ExpenseRepository
) : ViewModel() {

    private val showSettled = MutableStateFlow(false)

    val uiState: StateFlow<SplitsUiState> = combine(
        repository.observeSplits(),
        repository.observeAccountAliases(),
        showSettled
    ) { splits, accounts, includeSettled ->
        val openSplits = splits.filter { !it.isSettled }
        val owedToYou = openSplits
            .filter { it.direction == SplitDirection.LENT }
            .sumOf { (it.totalAmountPaise - it.settledAmountPaise).coerceAtLeast(0L) }
        val youOwe = openSplits
            .filter { it.direction == SplitDirection.BORROWED }
            .sumOf { (it.totalAmountPaise - it.settledAmountPaise).coerceAtLeast(0L) }

        SplitsUiState(
            splits = splits,
            accounts = accounts,
            summary = SplitSummary(
                owedToYouPaise = owedToYou,
                youOwePaise = youOwe,
                openCount = openSplits.size
            ),
            showSettled = includeSettled
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SplitsUiState()
    )

    fun setShowSettled(show: Boolean) {
        showSettled.value = show
    }

    fun addSplit(
        personName: String,
        direction: SplitDirection,
        amountRupees: String,
        accountId: String?,
        notes: String,
        transactionId: String? = null
    ) {
        val cleanPerson = personName.trim()
        val amountPaise = IndianCurrencyFormatter.parseRupeesInputToPaise(amountRupees) ?: return
        if (cleanPerson.isBlank() || amountPaise <= 0L) return

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.upsertSplit(
                SplitRecordEntity(
                    id = UUID.randomUUID().toString(),
                    transactionId = transactionId,
                    personName = cleanPerson,
                    direction = direction,
                    totalAmountPaise = amountPaise,
                    settledAmountPaise = 0L,
                    accountId = accountId,
                    notes = notes.trim().ifBlank { null },
                    isSettled = false,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }

    fun settleSplit(
        splitId: String,
        amountRupees: String,
        accountId: String?,
        notes: String
    ) {
        val amountPaise = IndianCurrencyFormatter.parseRupeesInputToPaise(amountRupees) ?: return
        if (amountPaise <= 0L) return
        viewModelScope.launch {
            repository.settleSplit(
                splitId = splitId,
                settleAmountPaise = amountPaise,
                accountId = accountId,
                notes = notes
            )
        }
    }

    fun deleteSplit(splitId: String) {
        viewModelScope.launch {
            repository.deleteSplit(splitId)
        }
    }

    class Factory(private val repository: ExpenseRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SplitsViewModel(repository) as T
        }
    }
}
