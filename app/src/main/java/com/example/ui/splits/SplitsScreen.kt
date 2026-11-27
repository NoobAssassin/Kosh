package com.example.ui.splits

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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Group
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.SplitRecordEntity
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.SplitDirection
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KeyValueRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SplitsScreen(
    viewModel: SplitsViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val finColors = LocalFinancialColors.current

    var showAddDialog by remember { mutableStateOf(false) }
    var settleTarget by remember { mutableStateOf<SplitRecordEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Splits & IOUs") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Filled.Add, contentDescription = "Add split") },
                text = { Text("Add Split / IOU") },
                modifier = Modifier.testTag("add_split_fab")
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
                    .widthIn(max = 760.dp)
                    .testTag("splits_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Friend & Group Ledger",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    color = finColors.incomeContainer
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = "Owed to You",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = finColors.income
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = IndianCurrencyFormatter.formatPaise(state.summary.owedToYouPaise),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = finColors.income
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    color = finColors.expenseContainer
                                ) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Text(
                                            text = "You Owe",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = finColors.expense
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = IndianCurrencyFormatter.formatPaise(state.summary.youOwePaise),
                                            style = MaterialTheme.typography.titleMedium.copy(
                                                fontFamily = MonoFontFamily,
                                                fontWeight = FontWeight.Bold
                                            ),
                                            color = finColors.expense
                                        )
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !state.showSettled,
                                    onClick = { viewModel.setShowSettled(false) },
                                    label = { Text("Open (${state.summary.openCount})") }
                                )
                                FilterChip(
                                    selected = state.showSettled,
                                    onClick = { viewModel.setShowSettled(true) },
                                    label = { Text("All (${state.splits.size})") }
                                )
                            }
                        }
                    }
                }

                item {
                    SectionHeaderRow(title = if (state.showSettled) "All Records" else "Pending Settlements")
                }

                if (state.visibleSplits.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Group,
                            title = if (state.showSettled) "No splits or IOUs yet" else "All settled up!",
                            subtitle = "Track shared bills, lent cash, or amounts you owe friends. Settlements automatically adjust your linked bank account balance.",
                            actionLabel = "Record Split / IOU",
                            onAction = { showAddDialog = true }
                        )
                    }
                } else {
                    items(state.visibleSplits, key = { it.id }) { split ->
                        SplitCard(
                            split = split,
                            onSettle = { settleTarget = split },
                            onDelete = { viewModel.deleteSplit(split.id) }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(78.dp)) }
            }
        }
    }

    if (showAddDialog) {
        AddSplitDialog(
            accounts = state.accounts,
            onDismiss = { showAddDialog = false },
            onSave = { person, dir, amt, accId, notes ->
                viewModel.addSplit(person, dir, amt, accId, notes)
                showAddDialog = false
            }
        )
    }

    settleTarget?.let { target ->
        SettleSplitDialog(
            split = target,
            accounts = state.accounts,
            onDismiss = { settleTarget = null },
            onSettle = { amt, accId, notes ->
                viewModel.settleSplit(target.id, amt, accId, notes)
                settleTarget = null
            }
        )
    }
}

@Composable
private fun SplitCard(
    split: SplitRecordEntity,
    onSettle: () -> Unit,
    onDelete: () -> Unit
) {
    val finColors = LocalFinancialColors.current
    val remaining = (split.totalAmountPaise - split.settledAmountPaise).coerceAtLeast(0L)
    val ratio = if (split.totalAmountPaise > 0L) {
        split.settledAmountPaise.toFloat() / split.totalAmountPaise.toFloat()
    } else 1f
    val accent = if (split.direction == SplitDirection.LENT) finColors.income else finColors.expense

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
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
                        text = split.personName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = split.notes ?: split.direction.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (split.isSettled) "Settled" else split.direction.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = accent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            LinearProgressIndicator(
                progress = { ratio.coerceIn(0f, 1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp)),
                color = accent
            )

            KeyValueRow(
                label = "Total",
                value = IndianCurrencyFormatter.formatPaise(split.totalAmountPaise)
            )
            KeyValueRow(
                label = if (split.isSettled) "Settled" else "Remaining",
                value = IndianCurrencyFormatter.formatPaise(if (split.isSettled) split.settledAmountPaise else remaining),
                valueColor = accent
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!split.isSettled) {
                    Button(
                        onClick = onSettle,
                        modifier = Modifier.weight(1f).testTag("settle_split_${split.id}")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Settle Up", maxLines = 1)
                    }
                } else {
                    Spacer(modifier = Modifier.weight(1f))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete split")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddSplitDialog(
    accounts: List<AccountAliasEntity>,
    onDismiss: () -> Unit,
    onSave: (String, SplitDirection, String, String?, String) -> Unit
) {
    var personName by remember { mutableStateOf("") }
    var direction by remember { mutableStateOf(SplitDirection.LENT) }
    var amountText by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf(accounts.firstOrNull { it.isDefault }?.id ?: accounts.firstOrNull()?.id) }
    var notes by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Split / IOU") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SplitDirection.entries.forEach { dir ->
                        FilterChip(
                            selected = direction == dir,
                            onClick = { direction = dir },
                            label = { Text(dir.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = personName,
                    onValueChange = { personName = it; errorMsg = null },
                    label = { Text("Person / Friend Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("split_person_input")
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorMsg = null },
                    label = { Text("Amount (INR ₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("split_amount_input")
                )
                if (accounts.isNotEmpty()) {
                    Text("Default Account for Settlement", style = MaterialTheme.typography.labelMedium)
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
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Note (e.g. Goa trip dinner)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                errorMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val amt = IndianCurrencyFormatter.parseRupeesInputToPaise(amountText)
                    if (personName.isBlank() || amt == null || amt <= 0L) {
                        errorMsg = "Enter person name and valid amount."
                        return@TextButton
                    }
                    onSave(personName, direction, amountText, selectedAccountId, notes)
                },
                modifier = Modifier.testTag("save_split_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettleSplitDialog(
    split: SplitRecordEntity,
    accounts: List<AccountAliasEntity>,
    onDismiss: () -> Unit,
    onSettle: (String, String?, String) -> Unit
) {
    val remaining = (split.totalAmountPaise - split.settledAmountPaise).coerceAtLeast(0L)
    var amountText by remember(split.id) {
        mutableStateOf(IndianCurrencyFormatter.paiseToEditableRupees(remaining))
    }
    var accountId by remember(split.id) {
        mutableStateOf(split.accountId ?: accounts.firstOrNull { it.isDefault }?.id ?: accounts.firstOrNull()?.id)
    }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Settle with ${split.personName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Settlement Amount (INR ₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (accounts.isNotEmpty()) {
                    Text(
                        text = if (split.direction == SplitDirection.LENT) "Credit to Bank Account" else "Debit from Bank Account",
                        style = MaterialTheme.typography.labelMedium
                    )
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
            TextButton(onClick = { onSettle(amountText, accountId, notes) }) {
                Text("Record Settlement")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
