package com.example.ui.budgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.BudgetProgress
import com.example.domain.models.IdealCapProgress
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.IdealCapComparisonChart
import com.example.ui.components.KeyValueRow
import com.example.ui.components.MonthSelectorBar
import com.example.ui.components.NeedsWantsFutureChart
import com.example.ui.components.SectionHeaderRow
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BudgetsScreen(
    viewModel: BudgetsViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val finColors = LocalFinancialColors.current

    var showCreateBudgetDialog by remember { mutableStateOf(false) }
    var showCreateCapDialog by remember { mutableStateOf(false) }
    var editingCapCategory by remember { mutableStateOf<Pair<String, Float>?>(null) }
    var showIncomeDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Budgets & Ideal Caps") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingCapCategory = null
                    showCreateCapDialog = true
                },
                icon = { Icon(Icons.Filled.Add, contentDescription = "Add ideal cap") },
                text = { Text("Add % Cap") },
                modifier = Modifier.testTag("add_budget_fab")
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 780.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    MonthSelectorBar(
                        year = state.selectedYear,
                        month = state.selectedMonth,
                        onPreviousMonth = viewModel::previousMonth,
                        onNextMonth = viewModel::nextMonth
                    )
                }

                // Income Basis Card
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
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Monthly Income Basis",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = if (state.expectedMonthlyIncomePaise > 0L) {
                                            "Using expected monthly income baseline"
                                        } else if (state.actualMonthlyIncomePaise > 0L) {
                                            "Auto-calculated from this month's detected income"
                                        } else {
                                            "Set expected monthly income to compute exact ₹ caps"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                TextButton(onClick = { showIncomeDialog = true }) {
                                    Icon(Icons.Filled.Edit, contentDescription = "Set income")
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Set")
                                }
                            }
                            KeyValueRow(
                                label = "Effective Income Basis",
                                value = IndianCurrencyFormatter.formatPaise(state.effectiveIncomeBasisPaise),
                                valueColor = finColors.income
                            )
                            KeyValueRow(
                                label = "Actual Recorded Income",
                                value = IndianCurrencyFormatter.formatPaise(state.actualMonthlyIncomePaise)
                            )
                            KeyValueRow(
                                label = "Total Ideal Caps Allocated",
                                value = "${"%.0f".format(state.totalIdealAllocatedPercent)}% of income",
                                valueColor = if (state.totalIdealAllocatedPercent > 100f) finColors.expense else MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                // 50 / 30 / 20 Needs-Wants-Future Rule Card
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
                            Text("50 / 30 / 20 Needs • Wants • Future", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Compares your Essentials (Needs), Discretionary (Wants), and SIP/Savings (Future) against the classic 50/30/20 benchmark.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            NeedsWantsFutureChart(summary = state.needsWantsFuture)
                        }
                    }
                }

                // Ideal Expense Caps Section
                item {
                    SectionHeaderRow(
                        title = "Ideal Expense Caps (% of Income)",
                        actionLabel = "Add Cap",
                        onAction = {
                            editingCapCategory = null
                            showCreateCapDialog = true
                        }
                    )
                }

                if (state.idealCaps.isEmpty()) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.PieChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Cap each expense as a % of income",
                                    style = MaterialTheme.typography.titleMedium,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "See exactly how much ₹ and % is left individually in Food, Groceries, Rent, Bills & Shopping before overspending.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Button(onClick = viewModel::applyStarterIdealCapsPreset) {
                                        Icon(Icons.Filled.AutoAwesome, contentDescription = null)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Apply Starter Caps")
                                    }
                                    OutlinedButton(onClick = { showCreateCapDialog = true }) {
                                        Text("Custom Cap")
                                    }
                                }
                            }
                        }
                    }
                } else {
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
                                Text("Ideal vs Actual % of Income", style = MaterialTheme.typography.titleMedium)
                                IdealCapComparisonChart(items = state.idealCaps)
                            }
                        }
                    }

                    items(state.idealCaps, key = { "cap_${it.categoryId}" }) { cap ->
                        IdealCapProgressCard(
                            cap = cap,
                            hasIncomeBasis = state.effectiveIncomeBasisPaise > 0L,
                            onEdit = {
                                editingCapCategory = cap.categoryId to cap.targetPercent
                                showCreateCapDialog = true
                            },
                            onDelete = { viewModel.deleteIdealCap(cap.categoryId) }
                        )
                    }
                }

                // Fixed Monthly Rupee Budgets Section
                item {
                    SectionHeaderRow(
                        title = "Fixed Rupee Budgets",
                        actionLabel = "Add Fixed",
                        onAction = { showCreateBudgetDialog = true }
                    )
                }

                state.overallBudget?.let { overall ->
                    item {
                        BudgetProgressCard(
                            progress = overall,
                            onDelete = { viewModel.deleteBudget(overall.budgetId) }
                        )
                    }
                }

                if (state.overallBudget == null && state.categoryBudgets.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Savings,
                            title = "No fixed rupee limits this month",
                            subtitle = "Optionally set hard monthly ₹ limits alongside your percentage caps for automated alert notifications.",
                            actionLabel = "Set Fixed Limit",
                            onAction = { showCreateBudgetDialog = true }
                        )
                    }
                } else {
                    items(state.categoryBudgets, key = { it.budgetId }) { bp ->
                        BudgetProgressCard(
                            progress = bp,
                            onDelete = { viewModel.deleteBudget(bp.budgetId) }
                        )
                    }
                }
                item { Spacer(modifier = Modifier.height(78.dp)) }
            }
        }
    }

    if (showIncomeDialog) {
        var incomeInput by remember {
            mutableStateOf(
                if (state.expectedMonthlyIncomePaise > 0L) {
                    IndianCurrencyFormatter.paiseToEditableRupees(state.expectedMonthlyIncomePaise)
                } else ""
            )
        }
        AlertDialog(
            onDismissRequest = { showIncomeDialog = false },
            title = { Text("Expected Monthly Income") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Used as the baseline for % expense caps. Leave blank to auto-use recorded income for each month.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = incomeInput,
                        onValueChange = { incomeInput = it },
                        label = { Text("Monthly Income (INR ₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateExpectedIncome(incomeInput)
                        showIncomeDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showIncomeDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCreateCapDialog) {
        val defaultCat = editingCapCategory?.first
            ?: state.expenseCategories.firstOrNull()?.id.orEmpty()
        var selectedCatId by remember(editingCapCategory) { mutableStateOf(defaultCat) }
        var percentText by remember(editingCapCategory) {
            mutableStateOf(editingCapCategory?.second?.let { "%.0f".format(it) } ?: "10")
        }

        AlertDialog(
            onDismissRequest = { showCreateCapDialog = false },
            title = { Text(if (editingCapCategory == null) "Set Ideal Expense Cap (%)" else "Edit Ideal Expense Cap") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = percentText,
                        onValueChange = { percentText = it },
                        label = { Text("Max % of Monthly Income (e.g. 15)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("ideal_cap_percent_input")
                    )
                    val pctFloat = percentText.toFloatOrNull() ?: 0f
                    if (state.effectiveIncomeBasisPaise > 0L && pctFloat > 0f) {
                        val previewPaise = ((state.effectiveIncomeBasisPaise.toDouble() * pctFloat) / 100.0).toLong()
                        Text(
                            text = "= ${IndianCurrencyFormatter.formatPaise(previewPaise)} / month cap",
                            style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Text("Category", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.expenseCategories.take(12).forEach { cat ->
                            FilterChip(
                                selected = selectedCatId == cat.id,
                                onClick = { selectedCatId = cat.id },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.saveIdealCap(selectedCatId, percentText)
                        showCreateCapDialog = false
                    },
                    modifier = Modifier.testTag("save_ideal_cap_button")
                ) { Text("Save Cap") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateCapDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCreateBudgetDialog) {
        var selectedScope by remember { mutableStateOf("OVERALL") }
        var limitText by remember { mutableStateOf("") }
        var threshold by remember { mutableIntStateOf(80) }

        AlertDialog(
            onDismissRequest = { showCreateBudgetDialog = false },
            title = { Text("Set Fixed Monthly Budget") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = limitText,
                        onValueChange = { limitText = it },
                        label = { Text("Monthly Limit (INR ₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Scope", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedScope == "OVERALL",
                            onClick = { selectedScope = "OVERALL" },
                            label = { Text("Overall Monthly") }
                        )
                        state.expenseCategories.take(8).forEach { cat ->
                            FilterChip(
                                selected = selectedScope == cat.id,
                                onClick = { selectedScope = cat.id },
                                label = { Text(cat.name) }
                            )
                        }
                    }
                    Text("Warning Alert At", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(75, 80, 90).forEach { pct ->
                            FilterChip(
                                selected = threshold == pct,
                                onClick = { threshold = pct },
                                label = { Text("$pct%") }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.saveBudget(selectedScope, limitText, threshold)
                        showCreateBudgetDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateBudgetDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun IdealCapProgressCard(
    cap: IdealCapProgress,
    hasIncomeBasis: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val accent = if (cap.isOverCap) finColors.expense else Color(cap.colorHex)

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cap.categoryName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (hasIncomeBasis) {
                            "Ideal Cap: ${"%.0f".format(cap.targetPercent)}% (${IndianCurrencyFormatter.formatPaise(cap.capLimitPaise)})"
                        } else {
                            "Ideal Cap: ${"%.0f".format(cap.targetPercent)}% of income"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (cap.isOverCap) finColors.expenseContainer else MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "${"%.1f".format(cap.actualPercentOfIncome)}% used",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = if (cap.isOverCap) finColors.expense else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit cap")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete cap")
                }
            }

            LinearProgressIndicator(
                progress = { cap.ratioOfCap.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = accent
            )

            KeyValueRow(
                label = "Spent this month",
                value = IndianCurrencyFormatter.formatPaise(cap.spentPaise)
            )
            if (hasIncomeBasis) {
                KeyValueRow(
                    label = if (cap.remainingPaise >= 0L) "Individually Left" else "Over Cap By",
                    value = "${IndianCurrencyFormatter.formatPaise(kotlin.math.abs(cap.remainingPaise))} (${"%.1f".format(kotlin.math.abs(cap.remainingPercent))}%)",
                    valueColor = if (cap.isOverCap) finColors.expense else finColors.income
                )
            }
        }
    }
}

@Composable
private fun BudgetProgressCard(
    progress: BudgetProgress,
    onDelete: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val barColor = when {
        progress.isOverBudget -> finColors.expense
        progress.isWarningReached -> finColors.pending
        else -> Color(progress.colorHex)
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = progress.categoryName,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${IndianCurrencyFormatter.formatPaise(progress.spentPaise)} of ${IndianCurrencyFormatter.formatPaise(progress.limitPaise)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = MonoFontFamily)
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete budget")
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress.ratio.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = barColor
            )
            Spacer(modifier = Modifier.height(8.dp))
            KeyValueRow(
                label = if (progress.remainingPaise >= 0) "Remaining" else "Over by",
                value = IndianCurrencyFormatter.formatPaise(kotlin.math.abs(progress.remainingPaise)),
                valueColor = if (progress.isOverBudget) finColors.expense else finColors.income
            )
            Spacer(modifier = Modifier.height(4.dp))
            KeyValueRow(
                label = "Previous Month",
                value = IndianCurrencyFormatter.formatPaise(progress.previousMonthSpentPaise),
                valueColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
