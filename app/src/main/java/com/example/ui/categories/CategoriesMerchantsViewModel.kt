package com.example.ui.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.entities.CategoryEntity
import com.example.data.entities.MerchantEntity
import com.example.data.repositories.ExpenseRepository
import com.example.domain.models.BudgetBucket
import com.example.domain.models.CategoryType
import com.example.domain.models.MatchRule
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class CategoriesMerchantsUiState(
    val categories: List<CategoryEntity> = emptyList(),
    val spendingByCategory: Map<String, Long> = emptyMap(),
    val merchants: List<MerchantEntity> = emptyList()
)

class CategoriesMerchantsViewModel(
    private val repository: ExpenseRepository
) : ViewModel() {

    val uiState: StateFlow<CategoriesMerchantsUiState> = combine(
        repository.observeAllCategories(),
        repository.observeAllTransactions(),
        repository.observeMerchants()
    ) { cats, txs, merchants ->
        val spendMap = txs
            .filter { it.status == TransactionStatus.SUCCESS }
            .groupBy { it.categoryId ?: "cat_uncategorised" }
            .mapValues { (_, list) ->
                list.sumOf { tx ->
                    if (tx.transactionDirection == TransactionDirection.DEBIT) tx.amountPaise else tx.amountPaise
                }
            }
        CategoriesMerchantsUiState(
            categories = cats,
            spendingByCategory = spendMap,
            merchants = merchants
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = CategoriesMerchantsUiState()
    )

    fun saveCategory(
        existing: CategoryEntity?,
        name: String,
        type: CategoryType,
        iconKey: String,
        colorHex: Long,
        bucket: BudgetBucket = BudgetBucket.WANTS
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val entity = existing?.copy(
                name = name.trim(),
                type = type,
                icon = iconKey,
                colour = colorHex,
                bucket = bucket
            ) ?: CategoryEntity(
                id = "custom_${UUID.randomUUID().toString().take(8)}",
                name = name.trim(),
                type = type,
                icon = iconKey,
                colour = colorHex,
                isDefault = false,
                isActive = true,
                sortOrder = uiState.value.categories.size + 1,
                createdAt = now,
                bucket = bucket
            )
            repository.upsertCategory(entity)
        }
    }

    fun moveCategory(index: Int, delta: Int) {
        val list = uiState.value.categories.toMutableList()
        val targetIndex = index + delta
        if (index !in list.indices || targetIndex !in list.indices) return
        val item = list.removeAt(index)
        list.add(targetIndex, item)
        viewModelScope.launch {
            repository.reorderCategories(list)
        }
    }

    fun deleteCustomCategory(categoryId: String) {
        viewModelScope.launch {
            repository.deleteCustomCategory(categoryId)
        }
    }

    fun saveMerchantRule(
        existing: MerchantEntity?,
        displayName: String,
        preferredCategoryId: String,
        alias: String,
        matchRule: MatchRule
    ) {
        if (displayName.isBlank()) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val normalized = ExpenseRepository.normalizeMerchantName(displayName)
            if (normalized.isBlank()) return@launch
            val entity = existing?.copy(
                normalizedName = normalized,
                displayName = displayName.trim(),
                preferredCategoryId = preferredCategoryId,
                userDefinedAlias = alias.trim().ifBlank { null },
                matchRule = matchRule,
                updatedAt = now
            ) ?: MerchantEntity(
                id = UUID.randomUUID().toString(),
                normalizedName = normalized,
                displayName = displayName.trim(),
                preferredCategoryId = preferredCategoryId,
                userDefinedAlias = alias.trim().ifBlank { null },
                matchRule = matchRule,
                correctionCount = 1,
                createdAt = now,
                updatedAt = now
            )
            repository.upsertMerchant(entity)
        }
    }

    fun deleteMerchantRule(id: String) {
        viewModelScope.launch {
            repository.deleteMerchant(id)
        }
    }

    class Factory(private val repository: ExpenseRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return CategoriesMerchantsViewModel(repository) as T
        }
    }
}
