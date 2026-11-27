package com.example.ui.analytics

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.ReportGranularity
import com.example.ui.components.CashflowAllocationStackedBar
import com.example.ui.components.CategoryDonutChart
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HorizontalBarEntry
import com.example.ui.components.HorizontalBreakdownBarChart
import com.example.ui.components.IdealCapComparisonChart
import com.example.ui.components.IncomeVsExpenseBarChart
import com.example.ui.components.KeyValueRow
import com.example.ui.theme.LocalFinancialColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InsightsScreen(
    viewModel: InsightsViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val aiCoachState by viewModel.aiCoachState.collectAsStateWithLifecycle()
    var aiQuestionInput by remember { mutableStateOf("") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val finColors = LocalFinancialColors.current

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val csv = viewModel.generateCsvReport()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(csv.toByteArray(Charsets.UTF_8))
                    }
                }.onSuccess {
                    Toast.makeText(context, "CSV report exported", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "CSV export failed", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val exportPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        viewModel.writeMonthlyPdfReport(out)
                    } ?: error("Unable to open PDF output stream")
                }.onSuccess {
                    Toast.makeText(context, "Monthly PDF statement saved", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "PDF export failed: ${it.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            val isWide = maxWidth >= 760.dp

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 960.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Insights & Reports",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = "Analytics across successful transactions",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { exportPdfLauncher.launch("kosh_statement_${System.currentTimeMillis()}.pdf") },
                                modifier = Modifier.testTag("export_pdf_button")
                            ) {
                                Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export Monthly PDF", modifier = Modifier.size(18.dp))
                                Text(" PDF", modifier = Modifier.padding(start = 4.dp))
                            }
                            OutlinedButton(
                                onClick = { exportCsvLauncher.launch("kosh_expenses_${System.currentTimeMillis()}.csv") },
                                enabled = state.allTransactionsCount > 0,
                                modifier = Modifier.testTag("export_csv_button")
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = "Export CSV", modifier = Modifier.size(18.dp))
                                Text(" CSV", modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                    }
                }

                // Ask Kosh AI Analyst Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth().testTag("ai_analyst_card"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = "Ask Kosh AI Analyst",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Text("Ask Kosh AI Analyst", style = MaterialTheme.typography.titleMedium)
                                }
                                if (aiCoachState.responseText.isNotBlank() || aiCoachState.errorMessage != null) {
                                    IconButton(
                                        onClick = { viewModel.clearAiCoach() },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Filled.Close, contentDescription = "Clear AI answer")
                                    }
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    "Analyze my 50/30/20 split",
                                    "Where can I save ₹5,000?",
                                    "Review my top spends"
                                ).forEach { preset ->
                                    AssistChip(
                                        onClick = {
                                            aiQuestionInput = preset
                                            viewModel.askFinancialCoach(preset)
                                        },
                                        label = { Text(preset) }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = aiQuestionInput,
                                    onValueChange = { aiQuestionInput = it },
                                    label = { Text("Ask about your spending, caps, or goals") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f).testTag("ai_question_input")
                                )
                                Button(
                                    onClick = { viewModel.askFinancialCoach(aiQuestionInput) },
                                    enabled = aiQuestionInput.isNotBlank() && !aiCoachState.isStreaming,
                                    modifier = Modifier.testTag("ai_ask_button")
                                ) {
                                    if (aiCoachState.isStreaming) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    } else {
                                        Text("Ask")
                                    }
                                }
                            }

                            if (aiCoachState.isStreaming && aiCoachState.responseText.isBlank()) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }

                            aiCoachState.errorMessage?.let { err ->
                                Text(
                                    text = err,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }

                            if (aiCoachState.responseText.isNotBlank()) {
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = aiCoachState.responseText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Period Granularity Tabs
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ReportGranularity.entries) { gran ->
                            FilterChip(
                                selected = state.granularity == gran,
                                onClick = { viewModel.setGranularity(gran) },
                                label = { Text(gran.name.lowercase().replaceFirstChar(Char::uppercase)) },
                                modifier = Modifier.testTag("granularity_${gran.name.lowercase()}")
                            )
                        }
                    }
                }

                if (state.totalExpensePaise == 0L && state.totalIncomePaise == 0L &&
                    state.totalInvestedPaise == 0L && state.totalSavedPaise == 0L
                ) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.BarChart,
                            title = "No analytics data yet",
                            subtitle = "Successful expenses, income, investments, and savings will generate detailed charts automatically."
                        )
                    }
                } else {
                    // Cashflow Allocation Overview Card
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Overall Wealth & Cashflow Mix", style = MaterialTheme.typography.titleMedium)
                                CashflowAllocationStackedBar(
                                    expensePaise = state.totalExpensePaise,
                                    investedPaise = state.totalInvestedPaise,
                                    savedPaise = state.totalSavedPaise,
                                    incomePaise = state.totalIncomePaise
                                )
                                if (state.totalIncomePaise > 0L) {
                                    KeyValueRow(
                                        label = "Wealth Builder Rate (Invested + Saved)",
                                        value = "${"%.1f".format(state.savingsRatePercent)}% of income",
                                        valueColor = finColors.savings
                                    )
                                }
                                if (state.totalTransferPaise > 0L) {
                                    KeyValueRow(
                                        label = "Self-Transfers (Excluded from Expenses)",
                                        value = IndianCurrencyFormatter.formatPaise(state.totalTransferPaise),
                                        valueColor = finColors.transfer
                                    )
                                }
                            }
                        }
                    }

                    // Charts Pair (Responsive 2-col on wide screens)
                    if (isWide && state.categoryBreakdown.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                IncomeVsExpenseCard(state, finColors.income, finColors.expense, Modifier.weight(1f))
                                CategoryBreakdownCard(state, Modifier.weight(1f))
                            }
                        }
                    } else {
                        item {
                            IncomeVsExpenseCard(state, finColors.income, finColors.expense, Modifier.fillMaxWidth())
                        }
                        if (state.categoryBreakdown.isNotEmpty()) {
                            item {
                                CategoryBreakdownCard(state, Modifier.fillMaxWidth())
                            }
                        }
                    }

                    // Current Month Ideal Caps Adherence Chart
                    if (state.currentMonthIdealCaps.isNotEmpty()) {
                        item {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "This Month: Ideal Expense Caps vs Actual",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    IdealCapComparisonChart(items = state.currentMonthIdealCaps)
                                }
                            }
                        }
                    }

                    // Fixed vs Variable Expenses
                    if (state.totalExpensePaise > 0L) {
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
                                    Text("Fixed vs Variable Expenses", style = MaterialTheme.typography.titleMedium)
                                    val total = (state.fixedVsVariable.fixedPaise + state.fixedVsVariable.variablePaise)
                                        .coerceAtLeast(1L)
                                    val fixedRatio = state.fixedVsVariable.fixedPaise.toFloat() / total.toFloat()
                                    val fixedPct = (fixedRatio * 100f).toInt()
                                    LinearProgressIndicator(
                                        progress = { fixedRatio },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                    )
                                    KeyValueRow(
                                        label = "Fixed (Rent, EMI, Bills, Insurance)",
                                        value = "${IndianCurrencyFormatter.formatPaise(state.fixedVsVariable.fixedPaise)} ($fixedPct%)"
                                    )
                                    KeyValueRow(
                                        label = "Variable (Food, Shopping, Travel)",
                                        value = "${IndianCurrencyFormatter.formatPaise(state.fixedVsVariable.variablePaise)} (${100 - fixedPct}%)"
                                    )
                                }
                            }
                        }
                    }

                    // Top Merchants + Payment Apps Charts
                    if (isWide && state.topMerchants.isNotEmpty() && state.paymentAppBreakdown.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                TopMerchantsCard(state, Modifier.weight(1f))
                                PaymentAppsCard(state, Modifier.weight(1f))
                            }
                        }
                    } else {
                        if (state.topMerchants.isNotEmpty()) {
                            item { TopMerchantsCard(state, Modifier.fillMaxWidth()) }
                        }
                        if (state.paymentAppBreakdown.isNotEmpty()) {
                            item { PaymentAppsCard(state, Modifier.fillMaxWidth()) }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(28.dp)) }
            }
        }
    }
}

@Composable
private fun IncomeVsExpenseCard(
    state: InsightsUiState,
    incomeColor: Color,
    expenseColor: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Income vs Expenses (${state.granularity.name.lowercase().replaceFirstChar(Char::uppercase)})",
                style = MaterialTheme.typography.titleMedium
            )
            KeyValueRow(
                label = "Total Income",
                value = IndianCurrencyFormatter.formatPaise(state.totalIncomePaise),
                valueColor = incomeColor
            )
            KeyValueRow(
                label = "Total Expense",
                value = IndianCurrencyFormatter.formatPaise(state.totalExpensePaise),
                valueColor = expenseColor
            )
            Spacer(modifier = Modifier.height(4.dp))
            IncomeVsExpenseBarChart(points = state.periodSeries)
        }
    }
}

@Composable
private fun CategoryBreakdownCard(
    state: InsightsUiState,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Category-wise Expenses", style = MaterialTheme.typography.titleMedium)
            CategoryDonutChart(
                items = state.categoryBreakdown,
                totalPaise = state.totalExpensePaise
            )
            state.categoryBreakdown.forEach { cat ->
                KeyValueRow(
                    label = "${cat.categoryName} (${cat.transactionCount} txns)",
                    value = "${IndianCurrencyFormatter.formatPaise(cat.amountPaise)} • ${cat.percentageOfTotal.toInt()}%"
                )
            }
        }
    }
}

@Composable
private fun TopMerchantsCard(
    state: InsightsUiState,
    modifier: Modifier = Modifier
) {
    val barColor = MaterialTheme.colorScheme.primary
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Top Merchants", style = MaterialTheme.typography.titleMedium)
            HorizontalBreakdownBarChart(
                entries = state.topMerchants.map { m ->
                    HorizontalBarEntry(
                        label = m.merchantName,
                        subtitle = "${m.transactionCount}x",
                        valuePaise = m.amountPaise,
                        color = barColor
                    )
                }
            )
        }
    }
}

@Composable
private fun PaymentAppsCard(
    state: InsightsUiState,
    modifier: Modifier = Modifier
) {
    val palette = listOf(
        Color(0xFF0D9488),
        Color(0xFF4F46E5),
        Color(0xFF0284C7),
        Color(0xFF16A34A),
        Color(0xFFD97706),
        Color(0xFF7C3AED)
    )
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("By Payment Application", style = MaterialTheme.typography.titleMedium)
            HorizontalBreakdownBarChart(
                entries = state.paymentAppBreakdown.mapIndexed { idx, app ->
                    HorizontalBarEntry(
                        label = app.paymentApp,
                        subtitle = "${app.transactionCount} txns",
                        valuePaise = app.amountPaise,
                        color = palette[idx % palette.size]
                    )
                }
            )
        }
    }
}
