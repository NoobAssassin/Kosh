package com.example.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.BudgetEntity
import com.example.data.entities.CategoryEntity
import com.example.data.entities.IdealExpenseCapEntity
import com.example.data.entities.InvestmentEntity
import com.example.data.entities.LoanLiabilityEntity
import com.example.data.entities.SavingsGoalEntity
import com.example.data.entities.SplitRecordEntity
import com.example.data.entities.TransactionEntity
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.AppSettingsState
import com.example.data.repositories.ExpenseRepository
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.AnomalyAlert
import com.example.domain.models.BankAccountType
import com.example.domain.models.BudgetBucket
import com.example.domain.models.BudgetProgress
import com.example.domain.models.CategorySpend
import com.example.domain.models.DashboardSummary
import com.example.domain.models.IdealCapProgress
import com.example.domain.models.NeedsWantsFutureSummary
import com.example.domain.models.NetWorthSummary
import com.example.domain.models.PeriodBarPoint
import com.example.domain.models.SplitDirection
import com.example.domain.models.SplitSummary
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

data class DashboardUiState(
    val selectedYear: Int,
    val selectedMonth: Int,
    val summary: DashboardSummary,
    val categoriesById: Map<String, CategoryEntity>,
    val onboardingCompleted: Boolean = true,
    val isLoading: Boolean = false
)

@OptIn(ExperimentalCoroutinesApi::class)
class DashboardViewModel(
    private val repository: ExpenseRepository,
    private val preferencesRepository: AppPreferencesRepository
) : ViewModel() {

    private val initialYm = DateTimeFormatterUtil.currentYearMonth()
    private val selectedPeriod = MutableStateFlow(YearMonth.of(initialYm.first, initialYm.second))

    val uiState: StateFlow<DashboardUiState> = selectedPeriod
        .flatMapLatest { ym ->
            val (start, end) = DateTimeFormatterUtil.monthBoundsMillis(ym.year, ym.monthValue)
            val prevYm = ym.minusMonths(1)
            val (prevStart, prevEnd) = DateTimeFormatterUtil.monthBoundsMillis(prevYm.year, prevYm.monthValue)

            combine(
                repository.observeTransactionsInPeriod(start, end),
                repository.observeTransactionsInPeriod(prevStart, prevEnd),
                repository.observeAwaitingCategorization(),
                repository.observeActiveCategories(),
                repository.observeBudgetsForMonth(ym.monthValue, ym.year),
                repository.observeAccountAliases(),
                repository.observeIdealCaps(),
                repository.observeInvestments(),
                repository.observeSavingsGoals(),
                repository.observeLoans(),
                repository.observeSplits(),
                preferencesRepository.settingsFlow
            ) { values ->
                @Suppress("UNCHECKED_CAST")
                val monthTxs = values[0] as List<TransactionEntity>
                @Suppress("UNCHECKED_CAST")
                val prevMonthTxs = values[1] as List<TransactionEntity>
                @Suppress("UNCHECKED_CAST")
                val awaitingAll = values[2] as List<TransactionEntity>
                @Suppress("UNCHECKED_CAST")
                val categories = values[3] as List<CategoryEntity>
                @Suppress("UNCHECKED_CAST")
                val budgets = values[4] as List<BudgetEntity>
                @Suppress("UNCHECKED_CAST")
                val accounts = values[5] as List<AccountAliasEntity>
                @Suppress("UNCHECKED_CAST")
                val idealCaps = values[6] as List<IdealExpenseCapEntity>
                @Suppress("UNCHECKED_CAST")
                val investments = values[7] as List<InvestmentEntity>
                @Suppress("UNCHECKED_CAST")
                val savingsGoals = values[8] as List<SavingsGoalEntity>
                @Suppress("UNCHECKED_CAST")
                val loans = values[9] as List<LoanLiabilityEntity>
                @Suppress("UNCHECKED_CAST")
                val splits = values[10] as List<SplitRecordEntity>
                val settings = values[11] as AppSettingsState

                val catMap = categories.associateBy { it.id }

                val successfulExpenses = monthTxs.filter {
                    it.status == TransactionStatus.SUCCESS &&
                        it.transactionDirection == TransactionDirection.DEBIT &&
                        it.transactionType == TransactionType.EXPENSE
                }
                val successfulIncome = monthTxs.filter {
                    it.status == TransactionStatus.SUCCESS &&
                        it.transactionDirection == TransactionDirection.CREDIT &&
                        it.transactionType == TransactionType.INCOME
                }
                val monthlyInvested = monthTxs.filter {
                    it.status == TransactionStatus.SUCCESS &&
                        it.transactionType == TransactionType.INVESTMENT
                }.sumOf { it.amountPaise }
                val monthlySavedDeposits = monthTxs.filter {
                    it.status == TransactionStatus.SUCCESS &&
                        it.transactionType == TransactionType.SAVINGS &&
                        it.transactionDirection == TransactionDirection.DEBIT
                }.sumOf { it.amountPaise }
                val monthlySavedWithdrawals = monthTxs.filter {
                    it.status == TransactionStatus.SUCCESS &&
                        it.transactionType == TransactionType.SAVINGS &&
                        it.transactionDirection == TransactionDirection.CREDIT
                }.sumOf { it.amountPaise }
                val monthlySaved = (monthlySavedDeposits - monthlySavedWithdrawals).coerceAtLeast(0L)
                val monthlyTransfers = monthTxs.filter {
                    it.status == TransactionStatus.SUCCESS &&
                        it.transactionType == TransactionType.TRANSFER
                }.sumOf { it.amountPaise }

                val pendingOrFailed = monthTxs.count {
                    it.status == TransactionStatus.PENDING || it.status == TransactionStatus.FAILED
                }

                val totalExpense = successfulExpenses.sumOf { it.amountPaise }
                val totalIncome = successfulIncome.sumOf { it.amountPaise }
                val effectiveIncome = if (settings.expectedMonthlyIncomePaise > 0L) {
                    settings.expectedMonthlyIncomePaise
                } else {
                    totalIncome
                }

                val categoryBreakdown = successfulExpenses
                    .groupBy { it.categoryId ?: "cat_uncategorised" }
                    .map { (catId, txs) ->
                        val cat = catMap[catId]
                        val sum = txs.sumOf { it.amountPaise }
                        CategorySpend(
                            category = cat,
                            categoryId = catId,
                            categoryName = cat?.name ?: "Uncategorised",
                            colorHex = cat?.colour ?: 0xFF64748B,
                            amountPaise = sum,
                            transactionCount = txs.size,
                            percentageOfTotal = if (totalExpense > 0L) (sum * 100f / totalExpense) else 0f
                        )
                    }
                    .sortedByDescending { it.amountPaise }

                val spentByCat = categoryBreakdown.associateBy({ it.categoryId }, { it.amountPaise })
                val idealCapPreview = idealCaps.mapNotNull { cap ->
                    val cat = catMap[cap.categoryId] ?: return@mapNotNull null
                    val spent = spentByCat[cap.categoryId] ?: 0L
                    val capPaise = if (effectiveIncome > 0L) {
                        ((effectiveIncome.toDouble() * cap.targetPercent.toDouble()) / 100.0).toLong()
                    } else 0L
                    val actualPct = if (effectiveIncome > 0L) {
                        ((spent.toDouble() * 100.0) / effectiveIncome.toDouble()).toFloat()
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
                }.sortedByDescending { it.ratioOfCap }

                var needsPaise = 0L
                var wantsPaise = 0L
                for (tx in successfulExpenses) {
                    when (catMap[tx.categoryId]?.bucket ?: BudgetBucket.WANTS) {
                        BudgetBucket.NEEDS -> needsPaise += tx.amountPaise
                        BudgetBucket.WANTS -> wantsPaise += tx.amountPaise
                        BudgetBucket.SAVINGS_INVESTING -> Unit
                    }
                }
                val futurePaise = monthlyInvested + monthlySaved + successfulExpenses.filter {
                    catMap[it.categoryId]?.bucket == BudgetBucket.SAVINGS_INVESTING
                }.sumOf { it.amountPaise }
                val needsWantsFuture = NeedsWantsFutureSummary(
                    needsPaise = needsPaise,
                    wantsPaise = wantsPaise,
                    futurePaise = futurePaise,
                    baseIncomePaise = effectiveIncome
                )

                val nonCardAccounts = accounts.filter { it.accountType != BankAccountType.CREDIT_CARD }
                val cardAccounts = accounts.filter { it.accountType == BankAccountType.CREDIT_CARD }
                val liquidBankBalance = nonCardAccounts.sumOf { it.currentBalancePaise } +
                    cardAccounts.filter { it.currentBalancePaise > 0L }.sumOf { it.currentBalancePaise }
                val cardDebt = cardAccounts.filter { it.currentBalancePaise < 0L }.sumOf { -it.currentBalancePaise }
                val loanDebt = loans.filter { it.isActive }.sumOf { it.outstandingPaise.coerceAtLeast(0L) }

                val openSplits = splits.filter { !it.isSettled }
                val owedToYou = openSplits.filter { it.direction == SplitDirection.LENT }
                    .sumOf { (it.totalAmountPaise - it.settledAmountPaise).coerceAtLeast(0L) }
                val youOwe = openSplits.filter { it.direction == SplitDirection.BORROWED }
                    .sumOf { (it.totalAmountPaise - it.settledAmountPaise).coerceAtLeast(0L) }
                val splitSummary = SplitSummary(
                    owedToYouPaise = owedToYou,
                    youOwePaise = youOwe,
                    openCount = openSplits.size
                )

                val netWorth = NetWorthSummary(
                    bankBalancesPaise = liquidBankBalance,
                    investmentsValuePaise = investments.sumOf { it.currentValuePaise.coerceAtLeast(0L) },
                    savingsCorpusPaise = savingsGoals.sumOf { it.savedPaise.coerceAtLeast(0L) },
                    receivablesPaise = owedToYou,
                    liabilitiesPaise = loanDebt + cardDebt + youOwe
                )

                val nowMs = System.currentTimeMillis()
                val alerts = mutableListOf<AnomalyAlert>()
                idealCapPreview.firstOrNull { it.isOverCap }?.let { over ->
                    alerts += AnomalyAlert(
                        id = "over_${over.categoryId}",
                        title = "${over.categoryName} exceeded ideal cap",
                        subtitle = "Over by ${IndianCurrencyFormatter.formatPaise(-over.remainingPaise)} (${"%.1f".format(over.actualPercentOfIncome)}% vs ${"%.0f".format(over.targetPercent)}% target)",
                        isCritical = true
                    )
                }
                val upcomingWindowEnd = nowMs + 48L * 60 * 60 * 1000L
                val upcomingWindowStart = nowMs - 12L * 60 * 60 * 1000L
                investments.firstOrNull {
                    it.isActive && it.installmentPaise > 0L && it.nextDueDate != null &&
                        it.nextDueDate in upcomingWindowStart..upcomingWindowEnd
                }?.let { inv ->
                    alerts += AnomalyAlert(
                        id = "inv_due_${inv.id}",
                        title = "${inv.type.label} due: ${inv.name}",
                        subtitle = "Installment of ${IndianCurrencyFormatter.formatPaise(inv.installmentPaise)} is due on ${DateTimeFormatterUtil.formatShortDate(inv.nextDueDate!!)}"
                    )
                }
                loans.firstOrNull {
                    it.isActive && it.emiPaise > 0L && it.nextDueDate != null &&
                        it.nextDueDate in upcomingWindowStart..upcomingWindowEnd
                }?.let { loan ->
                    alerts += AnomalyAlert(
                        id = "loan_due_${loan.id}",
                        title = "EMI due: ${loan.name}",
                        subtitle = "${IndianCurrencyFormatter.formatPaise(loan.emiPaise)} due ${DateTimeFormatterUtil.formatShortDate(loan.nextDueDate!!)}"
                    )
                }
                if (successfulExpenses.size >= 4) {
                    val sortedAmounts = successfulExpenses.map { it.amountPaise }.sorted()
                    val median = sortedAmounts[sortedAmounts.size / 2]
                    val outlier = successfulExpenses.maxByOrNull { it.amountPaise }
                    if (outlier != null && median > 0L && outlier.amountPaise >= (median * 3L).coerceAtLeast(250_000L)) {
                        alerts += AnomalyAlert(
                            id = "spike_${outlier.id}",
                            title = "Unusual high spend: ${outlier.merchantName}",
                            subtitle = "${IndianCurrencyFormatter.formatPaise(outlier.amountPaise)} is >3× your typical payment this month"
                        )
                    }
                }

                val daysInMonth = ym.lengthOfMonth()
                val dailyMap = successfulExpenses.groupBy {
                    DateTimeFormatterUtil.toLocalDate(it.timestamp).dayOfMonth
                }
                val dailyTrend = (1..daysInMonth).map { day ->
                    val daySpent = dailyMap[day]?.sumOf { it.amountPaise } ?: 0L
                    PeriodBarPoint(
                        label = "$day ${ym.month.name.take(3).lowercase().replaceFirstChar(Char::uppercase)}",
                        expensePaise = daySpent,
                        incomePaise = 0L
                    )
                }

                val overallBudget = budgets.firstOrNull { it.categoryId == "OVERALL" }
                val prevTotalExpense = prevMonthTxs.filter {
                    it.status == TransactionStatus.SUCCESS &&
                        it.transactionDirection == TransactionDirection.DEBIT &&
                        it.transactionType == TransactionType.EXPENSE
                }.sumOf { it.amountPaise }

                val overallBudgetProgress = overallBudget?.let { b ->
                    BudgetProgress(
                        budgetId = b.id,
                        categoryId = "OVERALL",
                        categoryName = "Monthly Budget",
                        colorHex = 0xFF4F46E5,
                        limitPaise = b.monthlyLimitPaise,
                        spentPaise = totalExpense,
                        previousMonthSpentPaise = prevTotalExpense,
                        warningThresholdPercent = b.warningThresholdPercent
                    )
                }

                val summary = DashboardSummary(
                    totalExpensePaise = totalExpense,
                    totalIncomePaise = totalIncome,
                    netDifferencePaise = totalIncome - totalExpense,
                    successfulTransactionCount = successfulExpenses.size + successfulIncome.size,
                    awaitingCategorizationCount = awaitingAll.size,
                    pendingOrFailedCount = pendingOrFailed,
                    categoryBreakdown = categoryBreakdown,
                    dailyTrend = dailyTrend,
                    recentTransactions = monthTxs.take(8),
                    awaitingTransactions = awaitingAll.take(5),
                    overallBudgetProgress = overallBudgetProgress,
                    totalBankBalancePaise = liquidBankBalance,
                    monthlyInvestedPaise = monthlyInvested,
                    monthlySavedPaise = monthlySaved,
                    monthlyTransferPaise = monthlyTransfers,
                    effectiveMonthlyIncomePaise = effectiveIncome,
                    bankAccounts = accounts,
                    idealCapPreview = idealCapPreview,
                    netWorth = netWorth,
                    splitSummary = splitSummary,
                    needsWantsFuture = needsWantsFuture,
                    anomalyAlerts = alerts
                )

                DashboardUiState(
                    selectedYear = ym.year,
                    selectedMonth = ym.monthValue,
                    summary = summary,
                    categoriesById = catMap,
                    onboardingCompleted = settings.onboardingCompleted,
                    isLoading = false
                )
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DashboardUiState(
                selectedYear = initialYm.first,
                selectedMonth = initialYm.second,
                summary = DashboardSummary(
                    0L, 0L, 0L, 0, 0, 0,
                    emptyList(), emptyList(), emptyList(), emptyList(), null
                ),
                categoriesById = emptyMap(),
                onboardingCompleted = true,
                isLoading = true
            )
        )

    fun previousMonth() {
        selectedPeriod.value = selectedPeriod.value.minusMonths(1)
    }

    fun nextMonth() {
        selectedPeriod.value = selectedPeriod.value.plusMonths(1)
    }

    fun quickCategorize(transactionId: String, categoryId: String) {
        viewModelScope.launch {
            val settings = preferencesRepository.currentSettings()
            repository.categorizeTransaction(
                transactionId = transactionId,
                categoryId = categoryId,
                learnMerchantRule = settings.merchantLearningEnabled
            )
        }
    }

    class Factory(
        private val repository: ExpenseRepository,
        private val preferencesRepository: AppPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(repository, preferencesRepository) as T
        }
    }
}
