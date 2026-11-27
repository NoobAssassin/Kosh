package com.example.ui.budgets

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.database.DefaultCategorySeeder
import com.example.data.entities.BudgetEntity
import com.example.data.entities.CategoryEntity
import com.example.data.entities.IdealExpenseCapEntity
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repositories.ExpenseRepository
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.BudgetBucket
import com.example.domain.models.BudgetProgress
import com.example.domain.models.CategoryType
import com.example.domain.models.IdealCapProgress
import com.example.domain.models.NeedsWantsFutureSummary
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.YearMonth
import java.util.UUID

data class BudgetsUiState(
    val selectedYear: Int,
    val selectedMonth: Int,
    val actualMonthlyIncomePaise: Long = 0L,
    val expectedMonthlyIncomePaise: Long = 0L,
    val effectiveIncomeBasisPaise: Long = 0L,
    val totalMonthlyExpensePaise: Long = 0L,
    val totalIdealAllocatedPercent: Float = 0f,
    val idealCaps: List<IdealCapProgress> = emptyList(),
    val needsWantsFuture: NeedsWantsFutureSummary = NeedsWantsFutureSummary(),
    val overallBudget: BudgetProgress? = null,
    val categoryBudgets: List<BudgetProgress> = emptyList(),
    val expenseCategories: List<CategoryEntity> = emptyList()
)

@OptIn(ExperimentalCoroutinesApi::class)
class BudgetsViewModel(
    private val repository: ExpenseRepository,
    private val preferencesRepository: AppPreferencesRepository
) : ViewModel() {

    private val initialYm = DateTimeFormatterUtil.currentYearMonth()
    private val selectedPeriod = MutableStateFlow(YearMonth.of(initialYm.first, initialYm.second))

    val uiState: StateFlow<BudgetsUiState> = selectedPeriod
        .flatMapLatest { ym ->
            val (start, end) = DateTimeFormatterUtil.monthBoundsMillis(ym.year, ym.monthValue)
            val prevYm = ym.minusMonths(1)
            val (prevStart, prevEnd) = DateTimeFormatterUtil.monthBoundsMillis(prevYm.year, prevYm.monthValue)

            combine(
                repository.observeBudgetsForMonth(ym.monthValue, ym.year),
                repository.observeTransactionsInPeriod(start, end),
                repository.observeTransactionsInPeriod(prevStart, prevEnd),
                repository.observeActiveCategories(),
                repository.observeIdealCaps(),
                preferencesRepository.settingsFlow
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val budgets = values[0] as List<BudgetEntity>
                @Suppress("UNCHECKED_CAST")
                val monthTxs = values[1] as List<com.example.data.entities.TransactionEntity>
                @Suppress("UNCHECKED_CAST")
                val prevTxs = values[2] as List<com.example.data.entities.TransactionEntity>
                @Suppress("UNCHECKED_CAST")
                val categories = values[3] as List<CategoryEntity>
                @Suppress("UNCHECKED_CAST")
                val caps = values[4] as List<IdealExpenseCapEntity>
                val settings = values[5] as com.example.data.preferences.AppSettingsState

                val expenseCats = categories.filter { it.type == CategoryType.EXPENSE }
                val catMap = expenseCats.associateBy { it.id }

                val currentExpenses = monthTxs.filter {
                    it.status == TransactionStatus.SUCCESS &&
                        it.transactionDirection == TransactionDirection.DEBIT &&
                        it.transactionType == TransactionType.EXPENSE
                }
                val previousExpenses = prevTxs.filter {
                    it.status == TransactionStatus.SUCCESS &&
                        it.transactionDirection == TransactionDirection.DEBIT &&
                        it.transactionType == TransactionType.EXPENSE
                }
                val actualIncome = monthTxs.filter {
                    it.status == TransactionStatus.SUCCESS &&
                        it.transactionDirection == TransactionDirection.CREDIT &&
                        it.transactionType == TransactionType.INCOME
                }.sumOf { it.amountPaise }

                val expectedIncome = settings.expectedMonthlyIncomePaise
                val incomeBasis = if (expectedIncome > 0L) expectedIncome else actualIncome

                val currentTotal = currentExpenses.sumOf { it.amountPaise }
                val prevTotal = previousExpenses.sumOf { it.amountPaise }

                val spentByCat = currentExpenses.groupBy { it.categoryId ?: DefaultCategorySeeder.CAT_UNCATEGORISED }
                    .mapValues { (_, list) -> list.sumOf { it.amountPaise } }

                val idealCapProgress = caps.mapNotNull { cap ->
                    val cat = catMap[cap.categoryId] ?: return@mapNotNull null
                    val spent = spentByCat[cap.categoryId] ?: 0L
                    val capPaise = if (incomeBasis > 0L) {
                        ((incomeBasis.toDouble() * cap.targetPercent.toDouble()) / 100.0).toLong()
                    } else 0L
                    val actualPct = if (incomeBasis > 0L) {
                        ((spent.toDouble() * 100.0) / incomeBasis.toDouble()).toFloat()
                    } else 0f
                    IdealCapProgress(
                        categoryId = cap.categoryId,
                        categoryName = cat.name,
                        colorHex = cat.colour,
                        targetPercent = cap.targetPercent,
                        capLimitPaise = capPaise,
                        spentPaise = spent,
                        actualPercentOfIncome = actualPct
                    )
                }.sortedByDescending { it.targetPercent }

                val overall = budgets.firstOrNull { it.categoryId == "OVERALL" }?.let { b ->
                    BudgetProgress(
                        budgetId = b.id,
                        categoryId = "OVERALL",
                        categoryName = "Overall Monthly Budget",
                        colorHex = 0xFF4F46E5,
                        limitPaise = b.monthlyLimitPaise,
                        spentPaise = currentTotal,
                        previousMonthSpentPaise = prevTotal,
                        warningThresholdPercent = b.warningThresholdPercent
                    )
                }

                val perCategory = budgets.filter { it.categoryId != "OVERALL" }.map { b ->
                    val cat = catMap[b.categoryId]
                    val spent = spentByCat[b.categoryId] ?: 0L
                    val prevSpent = previousExpenses.filter { it.categoryId == b.categoryId }.sumOf { it.amountPaise }
                    BudgetProgress(
                        budgetId = b.id,
                        categoryId = b.categoryId,
                        categoryName = cat?.name ?: "Category",
                        colorHex = cat?.colour ?: 0xFF64748B,
                        limitPaise = b.monthlyLimitPaise,
                        spentPaise = spent,
                        previousMonthSpentPaise = prevSpent,
                        warningThresholdPercent = b.warningThresholdPercent
                    )
                }.sortedByDescending { it.ratio }

                var needsPaise = 0L
                var wantsPaise = 0L
                var futurePaise = 0L
                for (tx in monthTxs) {
                    if (tx.status != TransactionStatus.SUCCESS) continue
                    when {
                        tx.transactionType == TransactionType.INVESTMENT ||
                            (tx.transactionType == TransactionType.SAVINGS && tx.transactionDirection == TransactionDirection.DEBIT) -> {
                            futurePaise += tx.amountPaise
                        }
                        tx.transactionDirection == TransactionDirection.DEBIT && tx.transactionType == TransactionType.EXPENSE -> {
                            when (catMap[tx.categoryId]?.bucket ?: BudgetBucket.WANTS) {
                                BudgetBucket.NEEDS -> needsPaise += tx.amountPaise
                                BudgetBucket.WANTS -> wantsPaise += tx.amountPaise
                                BudgetBucket.SAVINGS_INVESTING -> futurePaise += tx.amountPaise
                            }
                        }
                    }
                }
                val needsWantsFuture = NeedsWantsFutureSummary(
                    needsPaise = needsPaise,
                    wantsPaise = wantsPaise,
                    futurePaise = futurePaise,
                    baseIncomePaise = incomeBasis
                )

                BudgetsUiState(
                    selectedYear = ym.year,
                    selectedMonth = ym.monthValue,
                    actualMonthlyIncomePaise = actualIncome,
                    expectedMonthlyIncomePaise = expectedIncome,
                    effectiveIncomeBasisPaise = incomeBasis,
                    totalMonthlyExpensePaise = currentTotal,
                    totalIdealAllocatedPercent = caps.sumOf { it.targetPercent.toDouble() }.toFloat(),
                    idealCaps = idealCapProgress,
                    needsWantsFuture = needsWantsFuture,
                    overallBudget = overall,
                    categoryBudgets = perCategory,
                    expenseCategories = expenseCats
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = BudgetsUiState(initialYm.first, initialYm.second)
        )

    fun previousMonth() {
        selectedPeriod.value = selectedPeriod.value.minusMonths(1)
    }

    fun nextMonth() {
        selectedPeriod.value = selectedPeriod.value.plusMonths(1)
    }

    fun updateExpectedIncome(rupeesInput: String) {
        val paise = if (rupeesInput.isBlank()) 0L else {
            IndianCurrencyFormatter.parseRupeesInputToPaise(rupeesInput) ?: return
        }
        viewModelScope.launch {
            preferencesRepository.setExpectedMonthlyIncomePaise(paise)
        }
    }

    fun saveIdealCap(categoryId: String, percentInput: String) {
        val pct = percentInput.trim().toFloatOrNull() ?: return
        if (pct <= 0f || pct > 100f) return
        viewModelScope.launch {
            repository.upsertIdealCap(
                IdealExpenseCapEntity(
                    categoryId = categoryId,
                    targetPercent = pct,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteIdealCap(categoryId: String) {
        viewModelScope.launch {
            repository.deleteIdealCap(categoryId)
        }
    }

    fun applyStarterIdealCapsPreset() {
        val now = System.currentTimeMillis()
        val preset = listOf(
            IdealExpenseCapEntity(DefaultCategorySeeder.CAT_RENT, 25f, now),
            IdealExpenseCapEntity(DefaultCategorySeeder.CAT_GROCERIES, 12f, now),
            IdealExpenseCapEntity(DefaultCategorySeeder.CAT_FOOD, 8f, now),
            IdealExpenseCapEntity(DefaultCategorySeeder.CAT_BILLS_UTILITIES, 8f, now),
            IdealExpenseCapEntity(DefaultCategorySeeder.CAT_FUEL_TRANSPORT, 6f, now),
            IdealExpenseCapEntity(DefaultCategorySeeder.CAT_SHOPPING, 6f, now),
            IdealExpenseCapEntity(DefaultCategorySeeder.CAT_MEDICAL, 5f, now)
        )
        viewModelScope.launch {
            repository.upsertIdealCaps(preset)
        }
    }

    fun saveBudget(categoryId: String, limitRupees: String, warningPercent: Int) {
        val limitPaise = IndianCurrencyFormatter.parseRupeesInputToPaise(limitRupees) ?: return
        if (limitPaise <= 0L) return
        val ym = selectedPeriod.value
        viewModelScope.launch {
            val existing = repository.getBudgetsForMonthOnce(ym.monthValue, ym.year)
                .firstOrNull { it.categoryId == categoryId }
            val entity = BudgetEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                categoryId = categoryId,
                monthlyLimitPaise = limitPaise,
                month = ym.monthValue,
                year = ym.year,
                warningThresholdPercent = warningPercent.coerceIn(50, 100),
                createdAt = existing?.createdAt ?: System.currentTimeMillis()
            )
            repository.upsertBudget(entity)
        }
    }

    fun deleteBudget(id: String) {
        viewModelScope.launch {
            repository.deleteBudget(id)
        }
    }

    class Factory(
        private val repository: ExpenseRepository,
        private val preferencesRepository: AppPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BudgetsViewModel(repository, preferencesRepository) as T
        }
    }
}
