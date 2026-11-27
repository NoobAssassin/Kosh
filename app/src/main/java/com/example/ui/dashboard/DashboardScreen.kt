package com.example.ui.dashboard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.DefaultCategorySeeder
import com.example.data.entities.AccountAliasEntity
import com.example.detection.notifications.NotificationPermissionHelper
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.ui.components.CashflowAllocationStackedBar
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.SpendingTrendLineChart
import com.example.ui.components.TransactionRowCard
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onAddTransaction: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    onOpenAllTransactions: () -> Unit,
    onOpenAccounts: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenRecurring: () -> Unit,
    onOpenDetectionSetup: () -> Unit,
    onOpenSplits: () -> Unit = {},
    onOpenStatementImport: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var listenerEnabled by remember {
        mutableStateOf(NotificationPermissionHelper.isNotificationListenerEnabled(context))
    }
    val finColors = LocalFinancialColors.current

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                listenerEnabled = NotificationPermissionHelper.isNotificationListenerEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddTransaction,
                icon = { Icon(Icons.Filled.Add, contentDescription = "Add transaction") },
                text = { Text("Add Expense") },
                modifier = Modifier.testTag("add_transaction_fab")
            )
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWideLayout = maxWidth >= 760.dp

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 980.dp)
                    .testTag("dashboard_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                if (!listenerEnabled) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("enable_detection_banner")
                                .clickable(onClick = onOpenDetectionSetup),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NotificationsActive,
                                    contentDescription = "Notification detection",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Enable automatic UPI & WhatsApp Pay detection",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = "Grant Notification Access to detect GPay, PhonePe, Paytm, BHIM, WhatsApp Pay & bank alerts.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    MonthSelectorBar(
                        year = state.selectedYear,
                        month = state.selectedMonth,
                        onPreviousMonth = viewModel::previousMonth,
                        onNextMonth = viewModel::nextMonth
                    )
                }

                // Hero Cashflow & Bank Liquidity Card
                item {
                    val summary = state.summary
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("dashboard_summary_card"),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            MaterialTheme.colorScheme.primaryContainer,
                                            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                                        )
                                    )
                                )
                                .padding(20.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Total Spent This Month",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                                    ) {
                                        Text(
                                            text = "${summary.successfulTransactionCount} txns",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = IndianCurrencyFormatter.formatPaise(summary.totalExpensePaise),
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    MetricTile(
                                        label = "Income",
                                        value = IndianCurrencyFormatter.formatPaise(summary.totalIncomePaise),
                                        color = finColors.income,
                                        modifier = Modifier.weight(1f)
                                    )
                                    MetricTile(
                                        label = "Net Worth",
                                        value = IndianCurrencyFormatter.formatPaise(summary.netWorth.netWorthPaise),
                                        color = if (summary.netWorth.netWorthPaise >= 0L) finColors.income else finColors.expense,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable(onClick = onOpenAccounts)
                                    )
                                    if (summary.bankAccounts.isNotEmpty()) {
                                        MetricTile(
                                            label = "Bank Total",
                                            value = IndianCurrencyFormatter.formatPaise(summary.totalBankBalancePaise),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable(onClick = onOpenAccounts)
                                        )
                                    }
                                }

                                if (summary.totalExpensePaise > 0L || summary.monthlyInvestedPaise > 0L || summary.monthlySavedPaise > 0L) {
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "Monthly Money Allocation",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            CashflowAllocationStackedBar(
                                                expensePaise = summary.totalExpensePaise,
                                                investedPaise = summary.monthlyInvestedPaise,
                                                savedPaise = summary.monthlySavedPaise,
                                                incomePaise = summary.effectiveMonthlyIncomePaise
                                            )
                                        }
                                    }
                                }

                                if (summary.pendingOrFailedCount > 0) {
                                    Text(
                                        text = "${summary.pendingOrFailedCount} pending/failed payment(s) excluded from totals",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = finColors.pending
                                    )
                                }
                            }
                        }
                    }
                }

                // Bank Accounts Strip
                item {
                    SectionHeaderRow(
                        title = "Bank Accounts",
                        actionLabel = if (state.summary.bankAccounts.isEmpty()) "Add Bank" else "Manage / Transfer",
                        onAction = onOpenAccounts
                    )
                }

                if (state.summary.bankAccounts.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenAccounts),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccountBalance,
                                    contentDescription = "Add bank accounts",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Track live bank balances & self-transfers", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Add your bank accounts with current balance to auto-update on payments and self-transfers.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(state.summary.bankAccounts, key = { it.id }) { acc ->
                                AccountMiniCard(account = acc, onClick = onOpenAccounts)
                            }
                        }
                    }
                }

                // Quick Navigation Shortcuts (3x2 clean grid, never squished)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickShortcutTile(
                                icon = Icons.Filled.SwapHoriz,
                                label = "Accounts & Loans",
                                onClick = onOpenAccounts,
                                modifier = Modifier.weight(1f).testTag("shortcut_accounts")
                            )
                            QuickShortcutTile(
                                icon = Icons.Filled.PieChart,
                                label = "50/30/20 & Caps",
                                onClick = onOpenBudgets,
                                modifier = Modifier.weight(1f).testTag("shortcut_budgets")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickShortcutTile(
                                icon = Icons.Filled.Group,
                                label = if (state.summary.splitSummary.openCount > 0) {
                                    "Splits (${state.summary.splitSummary.openCount})"
                                } else {
                                    "Splits & IOUs"
                                },
                                onClick = onOpenSplits,
                                modifier = Modifier.weight(1f).testTag("shortcut_splits")
                            )
                            QuickShortcutTile(
                                icon = Icons.Filled.FileUpload,
                                label = "Import CSV",
                                onClick = onOpenStatementImport,
                                modifier = Modifier.weight(1f).testTag("shortcut_import_csv")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            QuickShortcutTile(
                                icon = Icons.Filled.Category,
                                label = "Categories",
                                onClick = onOpenCategories,
                                modifier = Modifier.weight(1f).testTag("shortcut_categories")
                            )
                            QuickShortcutTile(
                                icon = Icons.Filled.Autorenew,
                                label = "Recurring Bills",
                                onClick = onOpenRecurring,
                                modifier = Modifier.weight(1f).testTag("shortcut_recurring")
                            )
                        }
                    }
                }

                // Smart Alerts / Upcoming Dues
                if (state.summary.anomalyAlerts.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("Smart Alerts & Reminders", style = MaterialTheme.typography.titleSmall)
                                state.summary.anomalyAlerts.forEach { alert ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Warning,
                                            contentDescription = alert.title,
                                            tint = if (alert.isCritical) finColors.expense else finColors.pending,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = alert.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = alert.subtitle,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Ideal Expense Caps Preview
                if (state.summary.idealCapPreview.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenBudgets),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SectionHeaderRow(
                                    title = "Ideal Expense Caps",
                                    actionLabel = "Configure",
                                    onAction = onOpenBudgets
                                )
                                state.summary.idealCapPreview.take(4).forEach { cap ->
                                    val barColor = if (cap.isOverCap) finColors.expense else Color(cap.colorHex)
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${cap.categoryName} (${"%.0f".format(cap.targetPercent)}% cap)",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = if (state.summary.effectiveMonthlyIncomePaise > 0L) {
                                                    if (cap.remainingPaise >= 0L) {
                                                        "${IndianCurrencyFormatter.formatPaise(cap.remainingPaise)} left"
                                                    } else {
                                                        "Over ${IndianCurrencyFormatter.formatPaise(-cap.remainingPaise)}"
                                                    }
                                                } else {
                                                    "${"%.1f".format(cap.actualPercentOfIncome)}% used"
                                                },
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = if (cap.isOverCap) finColors.expense else finColors.income,
                                                textAlign = TextAlign.End,
                                                softWrap = false
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        LinearProgressIndicator(
                                            progress = { cap.ratioOfCap.coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp)),
                                            color = barColor
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Awaiting Categorisation Section
                if (state.summary.awaitingTransactions.isNotEmpty()) {
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("awaiting_categorization_card"),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                SectionHeaderRow(
                                    title = "Awaiting Categorisation (${state.summary.awaitingCategorizationCount})",
                                    actionLabel = "Review All",
                                    onAction = onOpenAllTransactions
                                )
                                state.summary.awaitingTransactions.take(3).forEach { tx ->
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onOpenTransaction(tx.id) },
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = tx.merchantName,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = tx.paymentApp,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = IndianCurrencyFormatter.formatPaise(tx.amountPaise),
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = MonoFontFamily),
                                            color = finColors.expense,
                                            softWrap = false
                                        )
                                    }
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(top = 4.dp)
                                    ) {
                                        val suggested = listOfNotNull(
                                            tx.categoryId?.let { state.categoriesById[it] },
                                            state.categoriesById[DefaultCategorySeeder.CAT_FOOD],
                                            state.categoriesById[DefaultCategorySeeder.CAT_GROCERIES],
                                            state.categoriesById[DefaultCategorySeeder.CAT_SHOPPING]
                                        ).distinctBy { it.id }.take(3)

                                        items(suggested, key = { it.id }) { cat ->
                                            AssistChip(
                                                onClick = { viewModel.quickCategorize(tx.id, cat.id) },
                                                label = { Text(cat.name) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Budget Progress Card (if monthly budget set)
                state.summary.overallBudgetProgress?.let { bp ->
                    item {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenBudgets),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                KeyValueRow(
                                    label = "Monthly Budget Progress",
                                    value = "${(bp.ratio * 100).toInt()}% used",
                                    valueColor = if (bp.isOverBudget) finColors.expense else MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { bp.ratio.coerceIn(0f, 1f) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp)),
                                    color = if (bp.isOverBudget) finColors.expense else MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                KeyValueRow(
                                    label = "${IndianCurrencyFormatter.formatPaise(bp.spentPaise)} of ${IndianCurrencyFormatter.formatPaise(bp.limitPaise)}",
                                    value = "Left: ${IndianCurrencyFormatter.formatPaise(bp.remainingPaise)}"
                                )
                            }
                        }
                    }
                }

                // Category Breakdown & Daily Trend (Adaptive 2-column on wide screens!)
                if (state.summary.categoryBreakdown.isNotEmpty()) {
                    if (isWideLayout) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                CategoryChartCard(
                                    summary = state.summary,
                                    onOpenCategories = onOpenCategories,
                                    modifier = Modifier.weight(1f)
                                )
                                TrendChartCard(
                                    summary = state.summary,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    } else {
                        item {
                            CategoryChartCard(
                                summary = state.summary,
                                onOpenCategories = onOpenCategories,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        item {
                            TrendChartCard(
                                summary = state.summary,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Recent Transactions
                item {
                    SectionHeaderRow(
                        title = "Recent Activity",
                        actionLabel = if (state.summary.recentTransactions.isNotEmpty()) "See All" else null,
                        onAction = onOpenAllTransactions
                    )
                }

                if (state.summary.recentTransactions.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.AccountBalanceWallet,
                            title = "No transactions recorded yet",
                            subtitle = "Make a UPI payment via Google Pay, PhonePe, Paytm, BHIM, or WhatsApp Pay with Notification Access enabled, or add an expense manually.",
                            actionLabel = "Add First Transaction",
                            onAction = onAddTransaction
                        )
                    }
                } else {
                    items(state.summary.recentTransactions, key = { it.id }) { tx ->
                        TransactionRowCard(
                            transaction = tx,
                            category = tx.categoryId?.let { state.categoriesById[it] },
                            onClick = { onOpenTransaction(tx.id) }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(78.dp)) }
            }
        }
    }
}

@Composable
private fun CategoryChartCard(
    summary: com.example.domain.models.DashboardSummary,
    onOpenCategories: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            SectionHeaderRow(
                title = "Category Spending",
                actionLabel = "Manage",
                onAction = onOpenCategories
            )
            Spacer(modifier = Modifier.height(10.dp))
            CategoryDonutChart(
                items = summary.categoryBreakdown,
                totalPaise = summary.totalExpensePaise
            )
        }
    }
}

@Composable
private fun TrendChartCard(
    summary: com.example.domain.models.DashboardSummary,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = "Monthly Spending Trend",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(10.dp))
            SpendingTrendLineChart(points = summary.dailyTrend)
        }
    }
}

@Composable
private fun AccountMiniCard(
    account: AccountAliasEntity,
    onClick: () -> Unit
) {
    val accent = Color(account.colorHex)
    Card(
        modifier = Modifier
            .width(168.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = account.displayName,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = IndianCurrencyFormatter.formatPaise(account.currentBalancePaise),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = account.maskedAccountSuffix?.let { "••$it • ${account.accountType.label}" } ?: account.accountType.label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
    ) {
        Column(modifier = Modifier.padding(11.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = MonoFontFamily,
                    fontWeight = FontWeight.Bold
                ),
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickShortcutTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
