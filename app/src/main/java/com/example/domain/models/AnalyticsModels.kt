package com.example.domain.models

import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.CategoryEntity
import com.example.data.entities.TransactionEntity

data class CategorySpend(
    val category: CategoryEntity?,
    val categoryId: String,
    val categoryName: String,
    val colorHex: Long,
    val amountPaise: Long,
    val transactionCount: Int,
    val percentageOfTotal: Float
)

data class MerchantSpend(
    val merchantName: String,
    val amountPaise: Long,
    val transactionCount: Int
)

data class TagSpendSummary(
    val tag: String,
    val amountPaise: Long,
    val transactionCount: Int
)

data class PeriodBarPoint(
    val label: String,
    val expensePaise: Long,
    val incomePaise: Long
)

data class PaymentAppSpend(
    val paymentApp: String,
    val amountPaise: Long,
    val transactionCount: Int
)

data class FixedVsVariableSpend(
    val fixedPaise: Long,
    val variablePaise: Long
)

data class BudgetProgress(
    val budgetId: String,
    val categoryId: String,
    val categoryName: String,
    val colorHex: Long,
    val limitPaise: Long,
    val spentPaise: Long,
    val previousMonthSpentPaise: Long,
    val warningThresholdPercent: Int
) {
    val remainingPaise: Long get() = limitPaise - spentPaise
    val ratio: Float get() = if (limitPaise > 0L) spentPaise.toFloat() / limitPaise.toFloat() else 0f
    val isOverBudget: Boolean get() = spentPaise > limitPaise
    val isWarningReached: Boolean get() = limitPaise > 0L && (spentPaise * 100L / limitPaise) >= warningThresholdPercent
}

data class IdealCapProgress(
    val categoryId: String,
    val categoryName: String,
    val colorHex: Long,
    val targetPercent: Float,
    val capLimitPaise: Long,
    val spentPaise: Long,
    val actualPercentOfIncome: Float
) {
    val remainingPaise: Long get() = capLimitPaise - spentPaise
    val remainingPercent: Float get() = targetPercent - actualPercentOfIncome
    val ratioOfCap: Float get() = if (capLimitPaise > 0L) spentPaise.toFloat() / capLimitPaise.toFloat() else 0f
    val isOverCap: Boolean get() = capLimitPaise > 0L && spentPaise > capLimitPaise
}

data class NeedsWantsFutureSummary(
    val needsPaise: Long = 0L,
    val wantsPaise: Long = 0L,
    val futurePaise: Long = 0L,
    val baseIncomePaise: Long = 0L
) {
    private val denominator: Float
        get() = maxOf(baseIncomePaise, needsPaise + wantsPaise + futurePaise).coerceAtLeast(1L).toFloat()

    val needsPercent: Float get() = (needsPaise * 100f) / denominator
    val wantsPercent: Float get() = (wantsPaise * 100f) / denominator
    val futurePercent: Float get() = (futurePaise * 100f) / denominator
}

data class NetWorthSummary(
    val bankBalancesPaise: Long = 0L,
    val investmentsValuePaise: Long = 0L,
    val savingsCorpusPaise: Long = 0L,
    val receivablesPaise: Long = 0L,
    val liabilitiesPaise: Long = 0L
) {
    val totalAssetsPaise: Long
        get() = bankBalancesPaise + investmentsValuePaise + savingsCorpusPaise + receivablesPaise
    val netWorthPaise: Long
        get() = totalAssetsPaise - liabilitiesPaise
}

data class SplitSummary(
    val owedToYouPaise: Long = 0L,
    val youOwePaise: Long = 0L,
    val openCount: Int = 0
)

data class AnomalyAlert(
    val id: String,
    val title: String,
    val subtitle: String,
    val isCritical: Boolean = false
)

data class InvestmentBreakdownItem(
    val type: InvestmentType,
    val label: String,
    val colorHex: Long,
    val investedPaise: Long,
    val currentValuePaise: Long,
    val count: Int
)

data class DashboardSummary(
    val totalExpensePaise: Long,
    val totalIncomePaise: Long,
    val netDifferencePaise: Long,
    val successfulTransactionCount: Int,
    val awaitingCategorizationCount: Int,
    val pendingOrFailedCount: Int,
    val categoryBreakdown: List<CategorySpend>,
    val dailyTrend: List<PeriodBarPoint>,
    val recentTransactions: List<TransactionEntity>,
    val awaitingTransactions: List<TransactionEntity>,
    val overallBudgetProgress: BudgetProgress?,
    val totalBankBalancePaise: Long = 0L,
    val monthlyInvestedPaise: Long = 0L,
    val monthlySavedPaise: Long = 0L,
    val monthlyTransferPaise: Long = 0L,
    val effectiveMonthlyIncomePaise: Long = 0L,
    val bankAccounts: List<AccountAliasEntity> = emptyList(),
    val idealCapPreview: List<IdealCapProgress> = emptyList(),
    val netWorth: NetWorthSummary = NetWorthSummary(),
    val splitSummary: SplitSummary = SplitSummary(),
    val needsWantsFuture: NeedsWantsFutureSummary = NeedsWantsFutureSummary(),
    val anomalyAlerts: List<AnomalyAlert> = emptyList()
)

enum class ReportGranularity {
    DAILY,
    WEEKLY,
    MONTHLY,
    YEARLY
}
