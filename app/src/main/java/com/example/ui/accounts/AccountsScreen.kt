package com.example.ui.accounts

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.example.data.entities.LoanLiabilityEntity
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.BankAccountType
import com.example.domain.models.LoanType
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.HorizontalBarEntry
import com.example.ui.components.HorizontalBreakdownBarChart
import com.example.ui.components.KeyValueRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.components.TransactionRowCard
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.MonoFontFamily
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AccountsScreen(
    viewModel: AccountsViewModel,
    onBack: () -> Unit,
    onOpenTransaction: (String) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val finColors = LocalFinancialColors.current

    var editingAccount by remember { mutableStateOf<AccountAliasEntity?>(null) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var balanceEditAccount by remember { mutableStateOf<AccountAliasEntity?>(null) }
    var payCardTarget by remember { mutableStateOf<AccountAliasEntity?>(null) }
    var showTransferDialog by remember { mutableStateOf(false) }

    var editingLoan by remember { mutableStateOf<LoanLiabilityEntity?>(null) }
    var showLoanDialog by remember { mutableStateOf(false) }
    var payEmiTarget by remember { mutableStateOf<LoanLiabilityEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Accounts, Cards & Loans") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.accounts.size >= 2) {
                        TextButton(
                            onClick = { showTransferDialog = true },
                            modifier = Modifier.testTag("top_transfer_button")
                        ) {
                            Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Transfer")
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingAccount = null
                    showAccountDialog = true
                },
                icon = { Icon(Icons.Filled.Add, contentDescription = "Add bank account") },
                text = { Text("Add Account") },
                modifier = Modifier.testTag("add_account_fab")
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
                    .widthIn(max = 780.dp)
                    .testTag("accounts_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Hero Balance & Net Worth Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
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
                                            MaterialTheme.colorScheme.secondaryContainer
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
                                        text = "Liquid Bank Balance",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.72f)
                                    ) {
                                        Text(
                                            text = "${state.accounts.size} accounts • ${state.loans.count { it.isActive }} loans",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = IndianCurrencyFormatter.formatPaise(state.totalLiquidBalancePaise),
                                    style = MaterialTheme.typography.displaySmall.copy(
                                        fontFamily = MonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )

                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        KeyValueRow(
                                            label = "Net Worth (Assets − Liabilities)",
                                            value = IndianCurrencyFormatter.formatPaise(state.netWorth.netWorthPaise),
                                            valueColor = if (state.netWorth.netWorthPaise >= 0L) finColors.income else finColors.expense
                                        )
                                        KeyValueRow(
                                            label = "Total Assets (Banks + Invest + Savings + IOUs)",
                                            value = IndianCurrencyFormatter.formatPaise(state.netWorth.totalAssetsPaise)
                                        )
                                        if (state.netWorth.liabilitiesPaise > 0L) {
                                            KeyValueRow(
                                                label = "Liabilities (Loans + Card Dues)",
                                                value = "- ${IndianCurrencyFormatter.formatPaise(state.netWorth.liabilitiesPaise)}",
                                                valueColor = finColors.expense
                                            )
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { showTransferDialog = true },
                                        enabled = state.accounts.size >= 2,
                                        modifier = Modifier.weight(1f).testTag("self_transfer_button")
                                    ) {
                                        Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Self Transfer", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            editingAccount = null
                                            showAccountDialog = true
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Add Bank", maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }

                // Balance Distribution Chart
                if (state.accounts.any { it.currentBalancePaise > 0L }) {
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
                                Text("Balance Distribution", style = MaterialTheme.typography.titleMedium)
                                HorizontalBreakdownBarChart(
                                    entries = state.accounts
                                        .filter { it.currentBalancePaise > 0L }
                                        .sortedByDescending { it.currentBalancePaise }
                                        .map { acc ->
                                            HorizontalBarEntry(
                                                label = acc.displayName,
                                                subtitle = acc.accountType.label,
                                                valuePaise = acc.currentBalancePaise,
                                                color = Color(acc.colorHex)
                                            )
                                        }
                                )
                            }
                        }
                    }
                }

                item {
                    SectionHeaderRow(title = "Bank Accounts & Credit Cards")
                }

                if (state.accounts.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.AccountBalance,
                            title = "No bank accounts added yet",
                            subtitle = "Add your savings, salary, wallet, or RuPay/credit card accounts so balances, transfers, and auto-linked alerts stay accurate.",
                            actionLabel = "Add First Bank Account",
                            onAction = {
                                editingAccount = null
                                showAccountDialog = true
                            }
                        )
                    }
                } else {
                    items(state.accounts, key = { it.id }) { acc ->
                        BankAccountCard(
                            account = acc,
                            canPayCard = state.accounts.any { it.id != acc.id && it.accountType != BankAccountType.CREDIT_CARD },
                            onEditBalance = { balanceEditAccount = acc },
                            onPayCardBill = { payCardTarget = acc },
                            onEditDetails = {
                                editingAccount = acc
                                showAccountDialog = true
                            },
                            onSetDefault = { viewModel.setDefaultAccount(acc.id) },
                            onDelete = { viewModel.deleteAccount(acc.id) }
                        )
                    }
                }

                // Loans & EMIs section
                item {
                    SectionHeaderRow(
                        title = "Loans & EMIs",
                        actionLabel = "Add Loan",
                        onAction = {
                            editingLoan = null
                            showLoanDialog = true
                        }
                    )
                }

                if (state.loans.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.RequestQuote,
                            title = "No loans or EMIs tracked",
                            subtitle = "Track Home, Auto, Personal, or Education loans with monthly EMI reminders and net-worth deduction.",
                            actionLabel = "Add Loan / EMI",
                            onAction = {
                                editingLoan = null
                                showLoanDialog = true
                            }
                        )
                    }
                } else {
                    items(state.loans, key = { "loan_${it.id}" }) { loan ->
                        LoanLiabilityCard(
                            loan = loan,
                            onPayEmi = { payEmiTarget = loan },
                            onEdit = {
                                editingLoan = loan
                                showLoanDialog = true
                            },
                            onDelete = { viewModel.deleteLoan(loan.id) }
                        )
                    }
                }

                // Recent Self Transfers
                if (state.recentTransfers.isNotEmpty()) {
                    item {
                        SectionHeaderRow(title = "Recent Self-Transfers & Card Bills")
                    }
                    item {
                        KeyValueRow(
                            label = "Transferred this month (excluded from expenses)",
                            value = IndianCurrencyFormatter.formatPaise(state.totalTransferredThisMonthPaise),
                            valueColor = finColors.transfer
                        )
                    }
                    items(state.recentTransfers, key = { it.id }) { tx ->
                        TransactionRowCard(
                            transaction = tx,
                            category = null,
                            onClick = { onOpenTransaction(tx.id) }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(76.dp)) }
            }
        }
    }

    if (showAccountDialog) {
        AddEditAccountDialog(
            existing = editingAccount,
            isFirstAccount = state.accounts.isEmpty(),
            onDismiss = { showAccountDialog = false },
            onSave = { name, bank, suffix, type, balanceStr, colorHex, isDefault, limitStr, billDay, dueDay ->
                viewModel.saveAccount(
                    existingId = editingAccount?.id,
                    displayName = name,
                    bankName = bank,
                    suffix = suffix,
                    accountType = type,
                    balanceRupeesInput = balanceStr,
                    colorHex = colorHex,
                    isDefault = isDefault,
                    creditLimitRupeesInput = limitStr,
                    billingDayInput = billDay,
                    dueDayInput = dueDay
                )
                showAccountDialog = false
            }
        )
    }

    balanceEditAccount?.let { acc ->
        var balInput by remember(acc.id) {
            mutableStateOf(IndianCurrencyFormatter.paiseToEditableRupees(acc.currentBalancePaise))
        }
        AlertDialog(
            onDismissRequest = { balanceEditAccount = null },
            title = { Text("Update ${acc.displayName} Balance") },
            text = {
                OutlinedTextField(
                    value = balInput,
                    onValueChange = { balInput = it },
                    label = { Text("Current Balance (INR ₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.updateBalance(acc.id, balInput)
                        balanceEditAccount = null
                    }
                ) { Text("Update") }
            },
            dismissButton = {
                TextButton(onClick = { balanceEditAccount = null }) { Text("Cancel") }
            }
        )
    }

    payCardTarget?.let { card ->
        val fundingAccounts = state.accounts.filter { it.id != card.id && it.accountType != BankAccountType.CREDIT_CARD }
        if (fundingAccounts.isNotEmpty()) {
            PayCardBillDialog(
                card = card,
                fundingAccounts = fundingAccounts,
                onDismiss = { payCardTarget = null },
                onConfirm = { fromId, amountStr, notes ->
                    viewModel.payCreditCardBill(fromId, card.id, amountStr, notes)
                    payCardTarget = null
                }
            )
        }
    }

    if (showTransferDialog && state.accounts.size >= 2) {
        SelfTransferDialog(
            accounts = state.accounts,
            onDismiss = { showTransferDialog = false },
            onTransfer = { fromId, toId, amountStr, notes ->
                viewModel.recordTransfer(fromId, toId, amountStr, notes)
                showTransferDialog = false
            }
        )
    }

    if (showLoanDialog) {
        AddEditLoanDialog(
            existing = editingLoan,
            accounts = state.accounts,
            onDismiss = { showLoanDialog = false },
            onSave = { name, lender, type, principal, outstanding, emi, rate, accId, notes ->
                viewModel.saveLoan(
                    existingId = editingLoan?.id,
                    name = name,
                    lenderName = lender,
                    type = type,
                    principalRupees = principal,
                    outstandingRupees = outstanding,
                    emiRupees = emi,
                    interestRateInput = rate,
                    linkedAccountId = accId,
                    notes = notes
                )
                showLoanDialog = false
            }
        )
    }

    payEmiTarget?.let { loan ->
        PayEmiDialog(
            loan = loan,
            accounts = state.accounts,
            onDismiss = { payEmiTarget = null },
            onConfirm = { amountStr, accId, notes ->
                viewModel.payLoanEmi(loan.id, amountStr, accId, notes)
                payEmiTarget = null
            }
        )
    }
}

@Composable
private fun BankAccountCard(
    account: AccountAliasEntity,
    canPayCard: Boolean,
    onEditBalance: () -> Unit,
    onPayCardBill: () -> Unit,
    onEditDetails: () -> Unit,
    onSetDefault: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = Color(account.colorHex)
    val finColors = LocalFinancialColors.current
    val isCreditCard = account.accountType == BankAccountType.CREDIT_CARD
    val usedAmountPaise = if (isCreditCard && account.currentBalancePaise < 0L) -account.currentBalancePaise else 0L
    val utilizationRatio = if (isCreditCard && account.creditLimitPaise > 0L) {
        (usedAmountPaise.toFloat() / account.creditLimitPaise.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isCreditCard) Icons.Filled.CreditCard else Icons.Filled.AccountBalance,
                        contentDescription = account.displayName,
                        tint = accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = account.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (account.isDefault) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "Default",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(account.bankName)
                            account.maskedAccountSuffix?.let { append(" ••••$it") }
                            append(" • ")
                            append(account.accountType.label)
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = IndianCurrencyFormatter.formatPaise(account.currentBalancePaise),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (account.currentBalancePaise < 0L) finColors.expense else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    softWrap = false
                )
            }

            if (isCreditCard && (account.creditLimitPaise > 0L || account.billingDayOfMonth != null || account.dueDayOfMonth != null)) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (account.creditLimitPaise > 0L) {
                        val availPaise = (account.creditLimitPaise - usedAmountPaise).coerceAtLeast(0L)
                        LinearProgressIndicator(
                            progress = { utilizationRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = if (utilizationRatio > 0.7f) finColors.expense else accent
                        )
                        KeyValueRow(
                            label = "Credit Limit ${IndianCurrencyFormatter.formatPaise(account.creditLimitPaise)}",
                            value = "Avail ${IndianCurrencyFormatter.formatPaise(availPaise)}"
                        )
                    }
                    if (account.billingDayOfMonth != null || account.dueDayOfMonth != null) {
                        val billText = account.billingDayOfMonth?.let { "Bill day: $it" }.orEmpty()
                        val dueText = account.dueDayOfMonth?.let { "Due day: $it" }.orEmpty()
                        Text(
                            text = listOf(billText, dueText).filter { it.isNotBlank() }.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = onEditBalance,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Adjust Balance", maxLines = 1)
                }
                if (isCreditCard && canPayCard) {
                    Button(
                        onClick = onPayCardBill,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Pay Bill", maxLines = 1)
                    }
                }
                if (!account.isDefault) {
                    IconButton(onClick = onSetDefault) {
                        Icon(Icons.Filled.Star, contentDescription = "Set as default")
                    }
                }
                IconButton(onClick = onEditDetails) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit account")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete account")
                }
            }
        }
    }
}

@Composable
private fun LoanLiabilityCard(
    loan: LoanLiabilityEntity,
    onPayEmi: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val paidOffRatio = if (loan.principalPaise > 0L) {
        ((loan.principalPaise - loan.outstandingPaise).toFloat() / loan.principalPaise.toFloat()).coerceIn(0f, 1f)
    } else 1f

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
                        text = loan.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${loan.type.label} • ${loan.lenderName}" +
                            if (loan.interestRatePercent > 0f) " • ${loan.interestRatePercent}% p.a." else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = IndianCurrencyFormatter.formatPaise(loan.outstandingPaise),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MonoFontFamily,
                        fontWeight = FontWeight.Bold
                    ),
                    color = if (loan.outstandingPaise > 0L) finColors.expense else finColors.income,
                    softWrap = false
                )
            }

            LinearProgressIndicator(
                progress = { paidOffRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = finColors.income
            )

            KeyValueRow(
                label = "Original Principal",
                value = IndianCurrencyFormatter.formatPaise(loan.principalPaise)
            )
            if (loan.emiPaise > 0L) {
                KeyValueRow(
                    label = "Monthly EMI",
                    value = IndianCurrencyFormatter.formatPaise(loan.emiPaise)
                )
            }
            loan.nextDueDate?.let { due ->
                KeyValueRow(
                    label = "Next EMI Due",
                    value = DateTimeFormatterUtil.formatShortDate(due),
                    useMonoValue = false
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (loan.isActive && loan.outstandingPaise > 0L) {
                    Button(
                        onClick = onPayEmi,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pay EMI", maxLines = 1)
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit loan")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete loan")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddEditAccountDialog(
    existing: AccountAliasEntity?,
    isFirstAccount: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, BankAccountType, String, Long, Boolean, String, String, String) -> Unit
) {
    var displayName by remember { mutableStateOf(existing?.displayName.orEmpty()) }
    var bankName by remember { mutableStateOf(existing?.bankName.orEmpty()) }
    var suffix by remember { mutableStateOf(existing?.maskedAccountSuffix.orEmpty()) }
    var accountType by remember { mutableStateOf(existing?.accountType ?: BankAccountType.SAVINGS) }
    var balanceText by remember {
        mutableStateOf(
            if (existing != null) IndianCurrencyFormatter.paiseToEditableRupees(existing.currentBalancePaise) else ""
        )
    }
    var creditLimitText by remember {
        mutableStateOf(
            if (existing != null && existing.creditLimitPaise > 0L) {
                IndianCurrencyFormatter.paiseToEditableRupees(existing.creditLimitPaise)
            } else ""
        )
    }
    var billingDayText by remember { mutableStateOf(existing?.billingDayOfMonth?.toString().orEmpty()) }
    var dueDayText by remember { mutableStateOf(existing?.dueDayOfMonth?.toString().orEmpty()) }
    var selectedColor by remember { mutableLongStateOf(existing?.colorHex ?: 0xFF18181BL) }
    var isDefault by remember { mutableStateOf(existing?.isDefault ?: isFirstAccount) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val colorChoices = listOf(0xFF18181BL, 0xFF0D9488L, 0xFF2563EBL, 0xFF7C3AEDL, 0xFFEA580CL, 0xFF059669L)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Bank / Card Account" else "Edit Account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it; errorMsg = null },
                    label = { Text("Account Name (e.g. HDFC Salary)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("account_name_input")
                )
                OutlinedTextField(
                    value = bankName,
                    onValueChange = { bankName = it },
                    label = { Text("Bank Name (e.g. HDFC Bank)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = suffix,
                        onValueChange = { suffix = it.filter(Char::isDigit).take(4) },
                        label = { Text("Last 4 Digits") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.42f)
                    )
                    OutlinedTextField(
                        value = balanceText,
                        onValueChange = { balanceText = it },
                        label = { Text(if (accountType == BankAccountType.CREDIT_CARD) "Balance (-ve if due)" else "Balance (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.58f).testTag("account_balance_input")
                    )
                }
                Text("Account Type", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    BankAccountType.entries.forEach { t ->
                        FilterChip(
                            selected = accountType == t,
                            onClick = { accountType = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                if (accountType == BankAccountType.CREDIT_CARD) {
                    OutlinedTextField(
                        value = creditLimitText,
                        onValueChange = { creditLimitText = it },
                        label = { Text("Credit Limit (INR ₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = billingDayText,
                            onValueChange = { billingDayText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Billing Day (1-31)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dueDayText,
                            onValueChange = { dueDayText = it.filter(Char::isDigit).take(2) },
                            label = { Text("Due Day (1-31)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Text("Color Accent", style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    colorChoices.forEach { hex ->
                        FilterChip(
                            selected = selectedColor == hex,
                            onClick = { selectedColor = hex },
                            label = {
                                Box(
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clip(CircleShape)
                                        .background(Color(hex))
                                )
                            }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Primary / Default Account",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(checked = isDefault, onCheckedChange = { isDefault = it })
                }
                errorMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (displayName.isBlank()) {
                        errorMsg = "Enter an account name."
                        return@TextButton
                    }
                    onSave(
                        displayName,
                        bankName,
                        suffix,
                        accountType,
                        balanceText,
                        selectedColor,
                        isDefault,
                        creditLimitText,
                        billingDayText,
                        dueDayText
                    )
                },
                modifier = Modifier.testTag("save_account_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PayCardBillDialog(
    card: AccountAliasEntity,
    fundingAccounts: List<AccountAliasEntity>,
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    val defaultDue = if (card.currentBalancePaise < 0L) -card.currentBalancePaise else 0L
    var fromId by remember { mutableStateOf(fundingAccounts.firstOrNull { it.isDefault }?.id ?: fundingAccounts.first().id) }
    var amountText by remember(card.id) {
        mutableStateOf(if (defaultDue > 0L) IndianCurrencyFormatter.paiseToEditableRupees(defaultDue) else "")
    }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay ${card.displayName} Bill") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Pay From Bank Account", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    fundingAccounts.forEach { acc ->
                        FilterChip(
                            selected = fromId == acc.id,
                            onClick = { fromId = acc.id },
                            label = { Text(acc.displayName) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Bill Payment Amount (INR ₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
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
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(fromId, amountText, notes) }) { Text("Pay Bill") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddEditLoanDialog(
    existing: LoanLiabilityEntity?,
    accounts: List<AccountAliasEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, LoanType, String, String, String, String, String?, String) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var lender by remember { mutableStateOf(existing?.lenderName.orEmpty()) }
    var type by remember { mutableStateOf(existing?.type ?: LoanType.PERSONAL_LOAN) }
    var principal by remember {
        mutableStateOf(existing?.let { IndianCurrencyFormatter.paiseToEditableRupees(it.principalPaise) }.orEmpty())
    }
    var outstanding by remember {
        mutableStateOf(existing?.let { IndianCurrencyFormatter.paiseToEditableRupees(it.outstandingPaise) }.orEmpty())
    }
    var emi by remember {
        mutableStateOf(existing?.takeIf { it.emiPaise > 0L }?.let { IndianCurrencyFormatter.paiseToEditableRupees(it.emiPaise) }.orEmpty())
    }
    var rate by remember {
        mutableStateOf(existing?.takeIf { it.interestRatePercent > 0f }?.let { "%.2f".format(it.interestRatePercent) }.orEmpty())
    }
    var accountId by remember {
        mutableStateOf(existing?.linkedAccountId ?: accounts.firstOrNull { it.isDefault }?.id ?: accounts.firstOrNull()?.id)
    }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Loan / EMI" else "Edit Loan") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Loan Name (e.g. Home Loan)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = lender,
                    onValueChange = { lender = it },
                    label = { Text("Lender / Bank (e.g. SBI)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Loan Type", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LoanType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.label) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = principal,
                        onValueChange = { principal = it },
                        label = { Text("Principal (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = outstanding,
                        onValueChange = { outstanding = it },
                        label = { Text("Outstanding (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = emi,
                        onValueChange = { emi = it },
                        label = { Text("Monthly EMI (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = rate,
                        onValueChange = { rate = it },
                        label = { Text("Interest % p.a.") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (accounts.isNotEmpty()) {
                    Text("EMI Debit Bank Account", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        accounts.forEach { acc ->
                            FilterChip(
                                selected = accountId == acc.id,
                                onClick = { accountId = if (accountId == acc.id) null else acc.id },
                                label = { Text(acc.displayName) }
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
                errorMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = "Enter a loan name."
                        return@TextButton
                    }
                    onSave(name, lender, type, principal, outstanding, emi, rate, accountId, notes)
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PayEmiDialog(
    loan: LoanLiabilityEntity,
    accounts: List<AccountAliasEntity>,
    onDismiss: () -> Unit,
    onConfirm: (String, String?, String) -> Unit
) {
    var amountText by remember(loan.id) {
        mutableStateOf(
            if (loan.emiPaise > 0L) IndianCurrencyFormatter.paiseToEditableRupees(loan.emiPaise) else ""
        )
    }
    var accountId by remember(loan.id) {
        mutableStateOf(loan.linkedAccountId ?: accounts.firstOrNull { it.isDefault }?.id ?: accounts.firstOrNull()?.id)
    }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pay EMI • ${loan.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("EMI Amount (INR ₹)") },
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
                                label = { Text(acc.displayName) }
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
            TextButton(onClick = { onConfirm(amountText, accountId, notes) }) { Text("Record EMI") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelfTransferDialog(
    accounts: List<AccountAliasEntity>,
    onDismiss: () -> Unit,
    onTransfer: (String, String, String, String) -> Unit
) {
    var fromId by remember { mutableStateOf(accounts.first().id) }
    var toId by remember { mutableStateOf(accounts.getOrNull(1)?.id ?: accounts.first().id) }
    var amountText by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val fromAcc = accounts.firstOrNull { it.id == fromId }
    val toAcc = accounts.firstOrNull { it.id == toId }
    val parsedPaise = IndianCurrencyFormatter.parseRupeesInputToPaise(amountText) ?: 0L

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Self-Transfer Between Accounts") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("From Account", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.forEach { acc ->
                        FilterChip(
                            selected = fromId == acc.id,
                            onClick = {
                                fromId = acc.id
                                if (toId == acc.id) {
                                    toId = accounts.firstOrNull { it.id != acc.id }?.id ?: acc.id
                                }
                            },
                            label = { Text(acc.displayName) }
                        )
                    }
                }
                Text("To Account", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    accounts.filter { it.id != fromId }.forEach { acc ->
                        FilterChip(
                            selected = toId == acc.id,
                            onClick = { toId = acc.id },
                            label = { Text(acc.displayName) }
                        )
                    }
                }
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorMsg = null },
                    label = { Text("Transfer Amount (INR ₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("transfer_amount_input")
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (fromAcc != null && toAcc != null && parsedPaise > 0L) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Post-transfer preview", style = MaterialTheme.typography.labelSmall)
                            KeyValueRow(
                                label = fromAcc.displayName,
                                value = "${IndianCurrencyFormatter.formatPaise(fromAcc.currentBalancePaise)} → ${IndianCurrencyFormatter.formatPaise(fromAcc.currentBalancePaise - parsedPaise)}"
                            )
                            KeyValueRow(
                                label = toAcc.displayName,
                                value = "${IndianCurrencyFormatter.formatPaise(toAcc.currentBalancePaise)} → ${IndianCurrencyFormatter.formatPaise(toAcc.currentBalancePaise + parsedPaise)}"
                            )
                        }
                    }
                }
                errorMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (parsedPaise <= 0L) {
                        errorMsg = "Enter a valid amount greater than zero."
                        return@TextButton
                    }
                    if (fromId == toId) {
                        errorMsg = "Choose two different bank accounts."
                        return@TextButton
                    }
                    onTransfer(fromId, toId, amountText, notes)
                },
                modifier = Modifier.testTag("confirm_transfer_button")
            ) { Text("Transfer") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
