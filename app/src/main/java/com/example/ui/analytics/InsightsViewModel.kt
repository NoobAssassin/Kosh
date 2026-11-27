package com.example.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.KoshAiService
import com.example.data.database.DefaultCategorySeeder
import com.example.data.entities.TransactionEntity
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.AppSettingsState
import com.example.data.repositories.ExpenseRepository
import com.example.domain.export.CsvExporter
import com.example.domain.export.MonthlyPdfReportData
import com.example.domain.export.PdfReportGenerator
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.BankAccountType
import com.example.domain.models.BudgetBucket
import com.example.domain.models.CategorySpend
import com.example.domain.models.FixedVsVariableSpend
import com.example.domain.models.IdealCapProgress
import com.example.domain.models.MerchantSpend
import com.example.domain.models.NeedsWantsFutureSummary
import com.example.domain.models.NetWorthSummary
import com.example.domain.models.PaymentAppSpend
import com.example.domain.models.PeriodBarPoint
import com.example.domain.models.ReportGranularity
import com.example.domain.models.SplitDirection
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters

data class InsightsUiState(
    val granularity: ReportGranularity = ReportGranularity.MONTHLY,
    val totalExpensePaise: Long = 0L,
    val totalIncomePaise: Long = 0L,
    val totalInvestedPaise: Long = 0L,
    val totalSavedPaise: Long = 0L,
    val totalTransferPaise: Long = 0L,
    val savingsRatePercent: Float = 0f,
    val periodSeries: List<PeriodBarPoint> = emptyList(),
    val categoryBreakdown: List<CategorySpend> = emptyList(),
    val topMerchants: List<MerchantSpend> = emptyList(),
    val paymentAppBreakdown: List<PaymentAppSpend> = emptyList(),
    val fixedVsVariable: FixedVsVariableSpend = FixedVsVariableSpend(0L, 0L),
    val currentMonthIdealCaps: List<IdealCapProgress> = emptyList(),
    val allTransactionsCount: Int = 0
)

data class AiCoachUiState(
    val question: String = "",
    val responseText: String = "",
    val isStreaming: Boolean = false,
    val errorMessage: String? = null
)

class InsightsViewModel(
    private val repository: ExpenseRepository,
    private val preferencesRepository: AppPreferencesRepository? = null,
    private val aiService: KoshAiService? = null
) : ViewModel() {

    private val granularityFlow = MutableStateFlow(ReportGranularity.MONTHLY)
    private val _aiCoachState = MutableStateFlow(AiCoachUiState())
    val aiCoachState: StateFlow<AiCoachUiState> = _aiCoachState.asStateFlow()
    private var aiJob: Job? = null

    private val fixedCategoryIds = setOf(
        DefaultCategorySeeder.CAT_RENT,
        DefaultCategorySeeder.CAT_EMI_LOANS,
        DefaultCategorySeeder.CAT_INSURANCE,
        DefaultCategorySeeder.CAT_BILLS_UTILITIES,
        DefaultCategorySeeder.CAT_SUBSCRIPTIONS,
        DefaultCategorySeeder.CAT_EDUCATION
    )

    val uiState: StateFlow<InsightsUiState> = combine(
        repository.observeAllTransactions(),
        repository.observeActiveCategories(),
        repository.observeIdealCaps(),
        preferencesRepository?.settingsFlow ?: flowOf(AppSettingsState()),
        granularityFlow
    ) { allTxs, categories, caps, settings, granularity ->
        val catMap = categories.associateBy { it.id }

        val successfulExpenses = allTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionDirection == TransactionDirection.DEBIT &&
                it.transactionType == TransactionType.EXPENSE
        }
        val successfulIncome = allTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionDirection == TransactionDirection.CREDIT &&
                it.transactionType == TransactionType.INCOME
        }
        val successfulInvested = allTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionType == TransactionType.INVESTMENT &&
                it.transactionDirection == TransactionDirection.DEBIT
        }
        val savingsDeposits = allTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionType == TransactionType.SAVINGS &&
                it.transactionDirection == TransactionDirection.DEBIT
        }.sumOf { it.amountPaise }
        val savingsWithdrawals = allTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionType == TransactionType.SAVINGS &&
                it.transactionDirection == TransactionDirection.CREDIT
        }.sumOf { it.amountPaise }
        val totalSaved = (savingsDeposits - savingsWithdrawals).coerceAtLeast(0L)
        val totalTransfer = allTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionType == TransactionType.TRANSFER
        }.sumOf { it.amountPaise }

        val totalExpense = successfulExpenses.sumOf { it.amountPaise }
        val totalIncome = successfulIncome.sumOf { it.amountPaise }
        val totalInvested = successfulInvested.sumOf { it.amountPaise }
        val wealthBuilderRatio = if (totalIncome > 0L) {
            ((totalInvested + totalSaved) * 100f / totalIncome.toFloat())
        } else 0f

        val periodSeries = buildPeriodSeries(successfulExpenses, successfulIncome, granularity)

        val categoryBreakdown = successfulExpenses
            .groupBy { it.categoryId ?: DefaultCategorySeeder.CAT_UNCATEGORISED }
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

        val topMerchants = successfulExpenses
            .groupBy { it.merchantAlias ?: it.merchantName }
            .map { (name, txs) ->
                MerchantSpend(
                    merchantName = name,
                    amountPaise = txs.sumOf { it.amountPaise },
                    transactionCount = txs.size
                )
            }
            .sortedByDescending { it.amountPaise }
            .take(8)

        val appBreakdown = successfulExpenses
            .groupBy { it.paymentApp }
            .map { (app, txs) ->
                PaymentAppSpend(
                    paymentApp = app,
                    amountPaise = txs.sumOf { it.amountPaise },
                    transactionCount = txs.size
                )
            }
            .sortedByDescending { it.amountPaise }

        val fixedPaise = successfulExpenses
            .filter { it.categoryId in fixedCategoryIds }
            .sumOf { it.amountPaise }
        val variablePaise = (totalExpense - fixedPaise).coerceAtLeast(0L)

        // Current month ideal cap adherence
        val (ymYear, ymMonth) = DateTimeFormatterUtil.currentYearMonth()
        val (monthStart, monthEnd) = DateTimeFormatterUtil.monthBoundsMillis(ymYear, ymMonth)
        val monthExpenses = successfulExpenses.filter { it.timestamp in monthStart..monthEnd }
        val monthActualIncome = successfulIncome.filter { it.timestamp in monthStart..monthEnd }.sumOf { it.amountPaise }
        val monthIncomeBasis = if (monthActualIncome > 0L) monthActualIncome else settings.expectedMonthlyIncomePaise
        val monthSpentByCat = monthExpenses.groupBy { it.categoryId ?: DefaultCategorySeeder.CAT_UNCATEGORISED }
            .mapValues { (_, list) -> list.sumOf { it.amountPaise } }

        val idealCapsProgress = caps.mapNotNull { cap ->
            val cat = catMap[cap.categoryId] ?: return@mapNotNull null
            val spent = monthSpentByCat[cap.categoryId] ?: 0L
            val capLimit = if (monthIncomeBasis > 0L) {
                (monthIncomeBasis * cap.targetPercent / 100.0).toLong()
            } else 0L
            val actualPct = if (monthIncomeBasis > 0L) {
                (spent * 100f / monthIncomeBasis.toFloat())
            } else 0f
            IdealCapProgress(
                categoryId = cap.categoryId,
                categoryName = cat.name,
                colorHex = cat.colour,
                targetPercent = cap.targetPercent,
                capLimitPaise = capLimit,
                spentPaise = spent,
                actualPercentOfIncome = actualPct
            )
        }.sortedByDescending { it.targetPercent }

        InsightsUiState(
            granularity = granularity,
            totalExpensePaise = totalExpense,
            totalIncomePaise = totalIncome,
            totalInvestedPaise = totalInvested,
            totalSavedPaise = totalSaved,
            totalTransferPaise = totalTransfer,
            savingsRatePercent = wealthBuilderRatio,
            periodSeries = periodSeries,
            categoryBreakdown = categoryBreakdown,
            topMerchants = topMerchants,
            paymentAppBreakdown = appBreakdown,
            fixedVsVariable = FixedVsVariableSpend(fixedPaise, variablePaise),
            currentMonthIdealCaps = idealCapsProgress,
            allTransactionsCount = allTxs.size
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = InsightsUiState()
    )

    fun setGranularity(granularity: ReportGranularity) {
        granularityFlow.value = granularity
    }

    suspend fun generateCsvReport(): String {
        val txs = repository.getAllTransactionsOnce()
        val cats = repository.getAllCategoriesOnce().associateBy { it.id }
        return CsvExporter.exportTransactionsToCsv(txs, cats)
    }

    suspend fun writeMonthlyPdfReport(outputStream: OutputStream) {
        val (year, month) = DateTimeFormatterUtil.currentYearMonth()
        val (start, end) = DateTimeFormatterUtil.monthBoundsMillis(year, month)
        val monthTxs = repository.getTransactionsInPeriodOnce(start, end)
        val categories = repository.getAllCategoriesOnce()
        val catMap = categories.associateBy { it.id }
        val accounts = repository.getAllAccountAliasesOnce()
        val investments = repository.getAllInvestmentsOnce()
        val savingsGoals = repository.getAllSavingsGoalsOnce()
        val loans = repository.getAllLoansOnce()
        val splits = repository.getAllSplitsOnce()
        val expectedIncome = preferencesRepository?.currentSettings()?.expectedMonthlyIncomePaise ?: 0L

        val expenses = monthTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionDirection == TransactionDirection.DEBIT &&
                it.transactionType == TransactionType.EXPENSE
        }
        val income = monthTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionDirection == TransactionDirection.CREDIT &&
                it.transactionType == TransactionType.INCOME
        }.sumOf { it.amountPaise }
        val invested = monthTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionType == TransactionType.INVESTMENT &&
                it.transactionDirection == TransactionDirection.DEBIT
        }.sumOf { it.amountPaise }
        val savedDeposits = monthTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionType == TransactionType.SAVINGS &&
                it.transactionDirection == TransactionDirection.DEBIT
        }.sumOf { it.amountPaise }
        val savedWithdrawals = monthTxs.filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionType == TransactionType.SAVINGS &&
                it.transactionDirection == TransactionDirection.CREDIT
        }.sumOf { it.amountPaise }
        val saved = (savedDeposits - savedWithdrawals).coerceAtLeast(0L)
        val totalExp = expenses.sumOf { it.amountPaise }

        val topCategories = expenses
            .groupBy { it.categoryId ?: DefaultCategorySeeder.CAT_UNCATEGORISED }
            .map { (catId, list) ->
                val cat = catMap[catId]
                val sum = list.sumOf { it.amountPaise }
                CategorySpend(
                    category = cat,
                    categoryId = catId,
                    categoryName = cat?.name ?: "Uncategorised",
                    colorHex = cat?.colour ?: 0xFF64748B,
                    amountPaise = sum,
                    transactionCount = list.size,
                    percentageOfTotal = if (totalExp > 0L) (sum * 100f / totalExp) else 0f
                )
            }
            .sortedByDescending { it.amountPaise }

        val needsPaise = expenses.filter {
            (catMap[it.categoryId]?.bucket ?: BudgetBucket.WANTS) == BudgetBucket.NEEDS
        }.sumOf { it.amountPaise }
        val wantsPaise = expenses.filter {
            (catMap[it.categoryId]?.bucket ?: BudgetBucket.WANTS) == BudgetBucket.WANTS
        }.sumOf { it.amountPaise }
        val futurePaise = expenses.filter {
            catMap[it.categoryId]?.bucket == BudgetBucket.SAVINGS_INVESTING
        }.sumOf { it.amountPaise } + invested + saved

        val nonCardAccounts = accounts.filter { it.accountType != BankAccountType.CREDIT_CARD }
        val cardAccounts = accounts.filter { it.accountType == BankAccountType.CREDIT_CARD }
        val liquidBank = nonCardAccounts.sumOf { it.currentBalancePaise } +
            cardAccounts.filter { it.currentBalancePaise > 0L }.sumOf { it.currentBalancePaise }
        val cardDebt = cardAccounts.filter { it.currentBalancePaise < 0L }.sumOf { -it.currentBalancePaise }
        val loanDebt = loans.filter { it.isActive }.sumOf { it.outstandingPaise.coerceAtLeast(0L) }
        val borrowedSplits = splits.filter { !it.isSettled && it.direction == SplitDirection.BORROWED }
            .sumOf { (it.totalAmountPaise - it.settledAmountPaise).coerceAtLeast(0L) }
        val lentSplits = splits.filter { !it.isSettled && it.direction == SplitDirection.LENT }
            .sumOf { (it.totalAmountPaise - it.settledAmountPaise).coerceAtLeast(0L) }

        val reportData = MonthlyPdfReportData(
            year = year,
            month = month,
            totalIncomePaise = income,
            totalExpensePaise = totalExp,
            monthlyInvestedPaise = invested,
            monthlySavedPaise = saved,
            netWorth = NetWorthSummary(
                bankBalancesPaise = liquidBank,
                investmentsValuePaise = investments.sumOf { it.currentValuePaise.coerceAtLeast(0L) },
                savingsCorpusPaise = savingsGoals.sumOf { it.savedPaise.coerceAtLeast(0L) },
                receivablesPaise = lentSplits,
                liabilitiesPaise = loanDebt + cardDebt + borrowedSplits
            ),
            needsWantsFuture = NeedsWantsFutureSummary(
                needsPaise = needsPaise,
                wantsPaise = wantsPaise,
                futurePaise = futurePaise,
                baseIncomePaise = maxOf(income, expectedIncome)
            ),
            topCategories = topCategories,
            accounts = accounts
        )

        withContext(Dispatchers.IO) {
            PdfReportGenerator.writeMonthlyReport(outputStream, reportData)
        }
    }

    fun askFinancialCoach(question: String) {
        val trimmed = question.trim()
        if (trimmed.isBlank()) return
        val service = aiService ?: run {
            _aiCoachState.update {
                it.copy(
                    question = trimmed,
                    isStreaming = false,
                    errorMessage = "AI service is not configured."
                )
            }
            return
        }

        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            _aiCoachState.value = AiCoachUiState(
                question = trimmed,
                responseText = "",
                isStreaming = true,
                errorMessage = null
            )

            val summary = buildFinancialContextSummary()
            service.streamFinancialInsights(trimmed, summary)
                .catch { e ->
                    _aiCoachState.update {
                        it.copy(
                            isStreaming = false,
                            errorMessage = e.message ?: "Unable to reach Kosh AI Analyst."
                        )
                    }
                }
                .collect { accumulated ->
                    _aiCoachState.update {
                        it.copy(responseText = accumulated, isStreaming = true, errorMessage = null)
                    }
                }

            _aiCoachState.update { it.copy(isStreaming = false) }
        }
    }

    fun clearAiCoach() {
        aiJob?.cancel()
        _aiCoachState.value = AiCoachUiState()
    }

    private suspend fun buildFinancialContextSummary(): String {
        val s = uiState.value
        val accounts = repository.getAllAccountAliasesOnce()
        val investments = repository.getAllInvestmentsOnce()
        val savingsGoals = repository.getAllSavingsGoalsOnce()
        val loans = repository.getAllLoansOnce()
        val categories = repository.getAllCategoriesOnce().associateBy { it.id }
        val (year, month) = DateTimeFormatterUtil.currentYearMonth()
        val (start, end) = DateTimeFormatterUtil.monthBoundsMillis(year, month)
        val monthExpenses = repository.getTransactionsInPeriodOnce(start, end).filter {
            it.status == TransactionStatus.SUCCESS &&
                it.transactionDirection == TransactionDirection.DEBIT &&
                it.transactionType == TransactionType.EXPENSE
        }
        val needsPaise = monthExpenses.filter {
            (categories[it.categoryId]?.bucket ?: BudgetBucket.WANTS) == BudgetBucket.NEEDS
        }.sumOf { it.amountPaise }
        val wantsPaise = monthExpenses.filter {
            (categories[it.categoryId]?.bucket ?: BudgetBucket.WANTS) == BudgetBucket.WANTS
        }.sumOf { it.amountPaise }

        val nonCardBank = accounts.filter { it.accountType != BankAccountType.CREDIT_CARD }.sumOf { it.currentBalancePaise }
        val cardDebt = accounts.filter { it.accountType == BankAccountType.CREDIT_CARD && it.currentBalancePaise < 0L }
            .sumOf { -it.currentBalancePaise }
        val loanDebt = loans.filter { it.isActive }.sumOf { it.outstandingPaise.coerceAtLeast(0L) }
        val invValue = investments.sumOf { it.currentValuePaise.coerceAtLeast(0L) }
        val savValue = savingsGoals.sumOf { it.savedPaise.coerceAtLeast(0L) }

        return buildString {
            appendLine("Ledger Totals (${s.allTransactionsCount} transactions):")
            appendLine("- Total Income: ${IndianCurrencyFormatter.formatPaise(s.totalIncomePaise)}")
            appendLine("- Total Expenses: ${IndianCurrencyFormatter.formatPaise(s.totalExpensePaise)}")
            appendLine("- Total Invested: ${IndianCurrencyFormatter.formatPaise(s.totalInvestedPaise)}")
            appendLine("- Total Saved to Goals: ${IndianCurrencyFormatter.formatPaise(s.totalSavedPaise)}")
            appendLine("- Wealth Builder Rate: ${"%.1f".format(s.savingsRatePercent)}% of income")
            appendLine("- Fixed vs Variable: Fixed ${IndianCurrencyFormatter.formatPaise(s.fixedVsVariable.fixedPaise)}, Variable ${IndianCurrencyFormatter.formatPaise(s.fixedVsVariable.variablePaise)}")
            appendLine("- Current Month Needs vs Wants: Needs ${IndianCurrencyFormatter.formatPaise(needsPaise)}, Wants ${IndianCurrencyFormatter.formatPaise(wantsPaise)}")
            appendLine("- Assets: Liquid Bank ${IndianCurrencyFormatter.formatPaise(nonCardBank)}, Investments ${IndianCurrencyFormatter.formatPaise(invValue)}, Savings Goals ${IndianCurrencyFormatter.formatPaise(savValue)}")
            appendLine("- Liabilities: Loans ${IndianCurrencyFormatter.formatPaise(loanDebt)}, Credit Cards ${IndianCurrencyFormatter.formatPaise(cardDebt)}")
            if (s.categoryBreakdown.isNotEmpty()) {
                appendLine("Top Expense Categories:")
                s.categoryBreakdown.take(6).forEach { cat ->
                    appendLine("  * ${cat.categoryName}: ${IndianCurrencyFormatter.formatPaise(cat.amountPaise)} (${cat.percentageOfTotal.toInt()}%)")
                }
            }
            if (s.topMerchants.isNotEmpty()) {
                appendLine("Top Merchants:")
                s.topMerchants.take(5).forEach { m ->
                    appendLine("  * ${m.merchantName}: ${IndianCurrencyFormatter.formatPaise(m.amountPaise)} (${m.transactionCount}x)")
                }
            }
            if (s.currentMonthIdealCaps.isNotEmpty()) {
                appendLine("Ideal Caps This Month:")
                s.currentMonthIdealCaps.forEach { cap ->
                    appendLine("  * ${cap.categoryName}: spent ${IndianCurrencyFormatter.formatPaise(cap.spentPaise)} vs cap ${IndianCurrencyFormatter.formatPaise(cap.capLimitPaise)} (target ${cap.targetPercent.toInt()}%, actual ${"%.1f".format(cap.actualPercentOfIncome)}%)")
                }
            }
        }
    }

    private fun buildPeriodSeries(
        expenses: List<TransactionEntity>,
        income: List<TransactionEntity>,
        granularity: ReportGranularity
    ): List<PeriodBarPoint> {
        return when (granularity) {
            ReportGranularity.DAILY -> {
                val expByDay = expenses.groupBy { DateTimeFormatterUtil.toLocalDate(it.timestamp) }
                val incByDay = income.groupBy { DateTimeFormatterUtil.toLocalDate(it.timestamp) }
                val dates = (expByDay.keys + incByDay.keys).distinct().sorted().takeLast(14)
                dates.map { d ->
                    PeriodBarPoint(
                        label = "${d.dayOfMonth}/${d.monthValue}",
                        expensePaise = expByDay[d]?.sumOf { it.amountPaise } ?: 0L,
                        incomePaise = incByDay[d]?.sumOf { it.amountPaise } ?: 0L
                    )
                }
            }
            ReportGranularity.WEEKLY -> {
                val expByWeek = expenses.groupBy {
                    DateTimeFormatterUtil.toLocalDate(it.timestamp).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                }
                val incByWeek = income.groupBy {
                    DateTimeFormatterUtil.toLocalDate(it.timestamp).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                }
                val weeks = (expByWeek.keys + incByWeek.keys).distinct().sorted().takeLast(8)
                weeks.map { w ->
                    PeriodBarPoint(
                        label = "${w.dayOfMonth}/${w.monthValue}",
                        expensePaise = expByWeek[w]?.sumOf { it.amountPaise } ?: 0L,
                        incomePaise = incByWeek[w]?.sumOf { it.amountPaise } ?: 0L
                    )
                }
            }
            ReportGranularity.MONTHLY -> {
                val expByMonth = expenses.groupBy {
                    val d = DateTimeFormatterUtil.toLocalDate(it.timestamp)
                    d.year * 100 + d.monthValue
                }
                val incByMonth = income.groupBy {
                    val d = DateTimeFormatterUtil.toLocalDate(it.timestamp)
                    d.year * 100 + d.monthValue
                }
                val months = (expByMonth.keys + incByMonth.keys).distinct().sorted().takeLast(8)
                months.map { ymKey ->
                    val y = ymKey / 100
                    val m = ymKey % 100
                    val monthShort = java.time.Month.of(m).name.take(3).lowercase().replaceFirstChar(Char::uppercase)
                    PeriodBarPoint(
                        label = "$monthShort ${y % 100}",
                        expensePaise = expByMonth[ymKey]?.sumOf { it.amountPaise } ?: 0L,
                        incomePaise = incByMonth[ymKey]?.sumOf { it.amountPaise } ?: 0L
                    )
                }
            }
            ReportGranularity.YEARLY -> {
                val expByYear = expenses.groupBy { DateTimeFormatterUtil.toLocalDate(it.timestamp).year }
                val incByYear = income.groupBy { DateTimeFormatterUtil.toLocalDate(it.timestamp).year }
                val years = (expByYear.keys + incByYear.keys).distinct().sorted()
                years.map { y ->
                    PeriodBarPoint(
                        label = y.toString(),
                        expensePaise = expByYear[y]?.sumOf { it.amountPaise } ?: 0L,
                        incomePaise = incByYear[y]?.sumOf { it.amountPaise } ?: 0L
                    )
                }
            }
        }
    }

    class Factory(
        private val repository: ExpenseRepository,
        private val preferencesRepository: AppPreferencesRepository? = null,
        private val aiService: KoshAiService? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InsightsViewModel(repository, preferencesRepository, aiService) as T
        }
    }
}
