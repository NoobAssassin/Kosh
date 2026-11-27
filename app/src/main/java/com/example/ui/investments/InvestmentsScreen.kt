package com.example.ui.investments

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.InvestmentEntity
import com.example.domain.analytics.InvestmentMath
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.InvestmentFrequency
import com.example.domain.models.InvestmentType
import com.example.ui.components.AssetAllocationComparisonChart
import com.example.ui.components.DonutSegment
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GenericDonutChart
import com.example.ui.components.KeyValueRow
import com.example.ui.components.PortfolioValueBarChart
import com.example.ui.components.SectionHeaderRow
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun InvestmentsScreen(
    viewModel: InvestmentsViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val finColors = LocalFinancialColors.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingInvestment by remember { mutableStateOf<InvestmentEntity?>(null) }
    var payInstallmentTarget by remember { mutableStateOf<InvestmentEntity?>(null) }
    var updateValueTarget by remember { mutableStateOf<InvestmentEntity?>(null) }
    var showTargetAllocationDialog by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingInvestment = null
                    showCreateDialog = true
                },
                icon = { Icon(Icons.Filled.Add, contentDescription = "Add investment") },
                text = { Text("Add Investment") },
                modifier = Modifier.testTag("add_investment_fab")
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
                    .widthIn(max = 820.dp)
                    .testTag("investments_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Column {
                        Text(
                            text = "Investments Portfolio",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "LIC policies, SIPs, Mutual Funds, FD, PPF & Stocks",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Portfolio Hero Card
                item {
                    val gainColor = if (state.netGainPaise >= 0L) finColors.income else finColors.expense
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("investments_summary_card"),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            finColors.investmentContainer,
                                            MaterialTheme.colorScheme.primaryContainer
                                        )
                                    )
                                )
                                .padding(20.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Current Portfolio Value",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                                    ) {
                                        Text(
                                            text = "${state.investments.size} holdings",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = IndianCurrencyFormatter.formatPaise(state.totalCurrentValuePaise),
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "Invested",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = IndianCurrencyFormatter.formatPaise(state.totalInvestedPaise),
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Surface(
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Text(
                                                text = "Net Returns",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = "${IndianCurrencyFormatter.formatPaise(state.netGainPaise, showPlusSign = true)} (${"%+.1f".format(state.returnPercent)}%)",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = gainColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (state.portfolioCagrPercent != null) {
                                    KeyValueRow(
                                        label = "Weighted Portfolio CAGR",
                                        value = "${"%+.1f".format(state.portfolioCagrPercent)}% p.a.",
                                        valueColor = if ((state.portfolioCagrPercent ?: 0.0) >= 0.0) finColors.income else finColors.expense
                                    )
                                }
                                if (state.monthlyCommitmentPaise > 0L) {
                                    KeyValueRow(
                                        label = "Estimated Monthly SIP / Premium",
                                        value = IndianCurrencyFormatter.formatPaise(state.monthlyCommitmentPaise)
                                    )
                                }
                            }
                        }
                    }
                }

                // Allocation & Growth Charts
                if (state.breakdownByType.isNotEmpty() && state.totalCurrentValuePaise > 0L) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Asset Allocation",
                                        style = MaterialTheme.typography.titleMedium,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(onClick = { showTargetAllocationDialog = true }) {
                                        Text("Edit Targets")
                                    }
                                }
                                GenericDonutChart(
                                    segments = state.breakdownByType.map { item ->
                                        DonutSegment(
                                            label = item.label,
                                            color = Color(item.colorHex),
                                            valuePaise = item.currentValuePaise,
                                            percentage = (item.currentValuePaise * 100f / state.totalCurrentValuePaise.coerceAtLeast(1L))
                                        )
                                    },
                                    centerLabel = "Value",
                                    centerValue = IndianCurrencyFormatter.formatPaise(state.totalCurrentValuePaise),
                                    totalPaise = state.totalCurrentValuePaise
                                )
                                if (state.allocationComparison.isNotEmpty()) {
                                    AssetAllocationComparisonChart(slices = state.allocationComparison)
                                }
                            }
                        }
                    }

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
                                Text("Invested vs Current Value", style = MaterialTheme.typography.titleMedium)
                                PortfolioValueBarChart(items = state.breakdownByType)
                            }
                        }
                    }
                }

                // Filter chips
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = state.selectedTypeFilter == null,
                                onClick = { viewModel.setTypeFilter(null) },
                                label = { Text("All") }
                            )
                        }
                        items(InvestmentType.entries) { type ->
                            FilterChip(
                                selected = state.selectedTypeFilter == type,
                                onClick = {
                                    viewModel.setTypeFilter(if (state.selectedTypeFilter == type) null else type)
                                },
                                label = { Text(type.label) }
                            )
                        }
                    }
                }

                item {
                    SectionHeaderRow(title = "Holdings & Policies")
                }

                if (state.filteredInvestments.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Filled.TrendingUp,
                            title = "No investments tracked yet",
                            subtitle = "Add your LIC policies, monthly Mutual Fund SIPs, PPF, NPS, Fixed Deposits, or Stocks to track returns and pay installments from your bank accounts.",
                            actionLabel = "Add First Investment",
                            onAction = {
                                editingInvestment = null
                                showCreateDialog = true
                            }
                        )
                    }
                } else {
                    items(state.filteredInvestments, key = { it.id }) { inv ->
                        InvestmentItemCard(
                            investment = inv,
                            onPayInstallment = { payInstallmentTarget = inv },
                            onUpdateValue = { updateValueTarget = inv },
                            onEdit = {
                                editingInvestment = inv
                                showCreateDialog = true
                            },
                            onDelete = { viewModel.deleteInvestment(inv.id) }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(78.dp)) }
            }
        }
    }

    if (showCreateDialog) {
        AddEditInvestmentDialog(
            existing = editingInvestment,
            accounts = state.accounts,
            onDismiss = { showCreateDialog = false },
            onSave = { name, type, invested, current, installment, freq, accountId, folio, notes ->
                viewModel.saveInvestment(
                    existingId = editingInvestment?.id,
                    name = name,
                    type = type,
                    investedRupees = invested,
                    currentValueRupees = current,
                    installmentRupees = installment,
                    frequency = freq,
                    accountId = accountId,
                    folioOrPolicyNumber = folio,
                    notes = notes
                )
                showCreateDialog = false
            }
        )
    }

    payInstallmentTarget?.let { inv ->
        PayInstallmentDialog(
            investment = inv,
            accounts = state.accounts,
            onDismiss = { payInstallmentTarget = null },
            onConfirm = { amountStr, accountId, notes ->
                viewModel.payInstallment(inv.id, amountStr, accountId, notes)
                payInstallmentTarget = null
            }
        )
    }

    updateValueTarget?.let { inv ->
        var valInput by remember(inv.id) {
            mutableStateOf(IndianCurrencyFormatter.paiseToEditableRupees(inv.currentValuePaise))
        }
        AlertDialog(
            onDismissRequest = { updateValueTarget = null },
            title = { Text("Update ${inv.name} Valuation") },
            text = {
                OutlinedTextField(
                    value = valInput,
                    onValueChange = { valInput = it },
                    label = { Text("Current Market / Surrender Value (INR ₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateCurrentValue(inv.id, valInput)
                        updateValueTarget = null
                    }
                ) { Text("Update") }
            },
            dismissButton = {
                TextButton(onClick = { updateValueTarget = null }) { Text("Cancel") }
            }
        )
    }

    if (showTargetAllocationDialog) {
        TargetAllocationDialog(
            currentTargets = state.targetAllocations,
            onDismiss = { showTargetAllocationDialog = false },
            onSave = { updated ->
                viewModel.saveTargetAllocations(updated)
                showTargetAllocationDialog = false
            }
        )
    }
}

@Composable
private fun InvestmentItemCard(
    investment: InvestmentEntity,
    onPayInstallment: () -> Unit,
    onUpdateValue: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val gainPaise = investment.currentValuePaise - investment.investedPaise
    val gainPct = if (investment.investedPaise > 0L) (gainPaise * 100f / investment.investedPaise) else 0f
    val gainColor = if (gainPaise >= 0L) finColors.income else finColors.expense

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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = finColors.investmentContainer
                        ) {
                            Text(
                                text = investment.type.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = finColors.investment,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = investment.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!investment.folioOrPolicyNumber.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "Folio/Policy: ${investment.folioOrPolicyNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = IndianCurrencyFormatter.formatPaise(investment.currentValuePaise),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        textAlign = TextAlign.End,
                        softWrap = false
                    )
                    Text(
                        text = "${IndianCurrencyFormatter.formatPaise(gainPaise, showPlusSign = true)} (${"%+.1f".format(gainPct)}%)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = gainColor,
                        softWrap = false
                    )
                }
            }

            KeyValueRow(
                label = "Total Invested",
                value = IndianCurrencyFormatter.formatPaise(investment.investedPaise)
            )
            InvestmentMath.calculateCagrPercent(investment)?.let { cagr ->
                KeyValueRow(
                    label = "Annualized Return (CAGR)",
                    value = "${"%+.1f".format(cagr)}% p.a.",
                    valueColor = if (cagr >= 0.0) finColors.income else finColors.expense
                )
            }
            if (investment.installmentPaise > 0L) {
                KeyValueRow(
                    label = "${investment.frequency.label} Installment",
                    value = IndianCurrencyFormatter.formatPaise(investment.installmentPaise)
                )
            }
            investment.nextDueDate?.let { due ->
                KeyValueRow(
                    label = "Next Due Date",
                    value = DateTimeFormatterUtil.formatShortDate(due),
                    useMonoValue = false
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onPayInstallment,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pay / Add", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onUpdateValue,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Update Value", maxLines = 1)
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit investment")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete investment")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddEditInvestmentDialog(
    existing: InvestmentEntity?,
    accounts: List<AccountAliasEntity>,
    onDismiss: () -> Unit,
    onSave: (String, InvestmentType, String, String, String, InvestmentFrequency, String?, String, String) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var type by remember { mutableStateOf(existing?.type ?: InvestmentType.SIP) }
    var invested by remember {
        mutableStateOf(existing?.let { IndianCurrencyFormatter.paiseToEditableRupees(it.investedPaise) }.orEmpty())
    }
    var currentVal by remember {
        mutableStateOf(existing?.let { IndianCurrencyFormatter.paiseToEditableRupees(it.currentValuePaise) }.orEmpty())
    }
    var installment by remember {
        mutableStateOf(
            existing?.takeIf { it.installmentPaise > 0L }
                ?.let { IndianCurrencyFormatter.paiseToEditableRupees(it.installmentPaise) }
                .orEmpty()
        )
    }
    var frequency by remember { mutableStateOf(existing?.frequency ?: InvestmentFrequency.MONTHLY) }
    var selectedAccountId by remember {
        mutableStateOf(existing?.accountId ?: accounts.firstOrNull { it.isDefault }?.id ?: accounts.firstOrNull()?.id)
    }
    var folio by remember { mutableStateOf(existing?.folioOrPolicyNumber.orEmpty()) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Investment" else "Edit Investment") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Name (e.g. LIC Jeevan Anand, Nifty 50 SIP)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("investment_name_input")
                )
                Text("Instrument Type", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    InvestmentType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = invested,
                        onValueChange = { invested = it },
                        label = { Text("Invested (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("investment_invested_input")
                    )
                    OutlinedTextField(
                        value = currentVal,
                        onValueChange = { currentVal = it },
                        label = { Text("Current Value (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = installment,
                    onValueChange = { installment = it },
                    label = { Text("Installment / SIP Amount (₹, optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Installment Frequency", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    InvestmentFrequency.entries.forEach { f ->
                        FilterChip(
                            selected = frequency == f,
                            onClick = { frequency = f },
                            label = { Text(f.label) }
                        )
                    }
                }
                if (accounts.isNotEmpty()) {
                    Text("Source Bank Account", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        accounts.forEach { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = { selectedAccountId = if (selectedAccountId == acc.id) null else acc.id },
                                label = { Text(acc.displayName) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = folio,
                    onValueChange = { folio = it },
                    label = { Text("Policy / Folio Number (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = "Enter an investment name."
                        return@TextButton
                    }
                    onSave(name, type, invested, currentVal, installment, frequency, selectedAccountId, folio, notes)
                },
                modifier = Modifier.testTag("save_investment_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PayInstallmentDialog(
    investment: InvestmentEntity,
    accounts: List<AccountAliasEntity>,
    onDismiss: () -> Unit,
    onConfirm: (String, String?, String) -> Unit
) {
    var amountText by remember(investment.id) {
        mutableStateOf(
            if (investment.installmentPaise > 0L) {
                IndianCurrencyFormatter.paiseToEditableRupees(investment.installmentPaise)
            } else {
                ""
            }
        )
    }
    var accountId by remember(investment.id) {
        mutableStateOf(investment.accountId ?: accounts.firstOrNull { it.isDefault }?.id ?: accounts.firstOrNull()?.id)
    }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay Installment • ${investment.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Contribution Amount (INR ₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (accounts.isNotEmpty()) {
                    Text("Debit Bank Account", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        accounts.forEach { acc ->
                            FilterChip(
                                selected = accountId == acc.id,
                                onClick = { accountId = if (accountId == acc.id) null else acc.id },
                                label = { Text("${acc.displayName} (${IndianCurrencyFormatter.formatPaise(acc.currentBalancePaise)})") }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(amountText, accountId, notes) }) { Text("Record Payment") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun TargetAllocationDialog(
    currentTargets: Map<InvestmentType, Float>,
    onDismiss: () -> Unit,
    onSave: (Map<InvestmentType, Float>) -> Unit
) {
    val editableTypes = listOf(
        InvestmentType.SIP,
        InvestmentType.MUTUAL_FUND,
        InvestmentType.STOCKS,
        InvestmentType.PPF,
        InvestmentType.FD,
        InvestmentType.GOLD,
        InvestmentType.LIC,
        InvestmentType.NPS
    )
    var inputs by remember {
        mutableStateOf(
            editableTypes.associateWith { type ->
                (currentTargets[type] ?: 0f).let { if (it > 0f) "%.0f".format(it) else "" }
            }
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Target Asset Allocation (%)") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Set your ideal % split across asset classes (aim for 100% total).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                editableTypes.forEach { type ->
                    OutlinedTextField(
                        value = inputs[type].orEmpty(),
                        onValueChange = { value ->
                            inputs = inputs.toMutableMap().apply { put(type, value) }
                        },
                        label = { Text("${type.label} Target %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val result = inputs.mapValues { (_, str) ->
                        (str.trim().toFloatOrNull() ?: 0f).coerceIn(0f, 100f)
                    }
                    onSave(result)
                }
            ) { Text("Save Targets") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
