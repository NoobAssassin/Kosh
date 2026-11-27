package com.example.ui.savings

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import com.example.data.entities.SavingsGoalEntity
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.GoalProgressRingChart
import com.example.ui.components.HorizontalBarEntry
import com.example.ui.components.HorizontalBreakdownBarChart
import com.example.ui.components.KeyValueRow
import com.example.ui.components.SectionHeaderRow
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.MonoFontFamily

@Composable
fun SavingsScreen(
    viewModel: SavingsViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val finColors = LocalFinancialColors.current

    var showCreateDialog by remember { mutableStateOf(false) }
    var editingGoal by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var contributeTarget by remember { mutableStateOf<Pair<SavingsGoalEntity, Boolean>?>(null) }

    Scaffold(
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = {
                    editingGoal = null
                    showCreateDialog = true
                },
                icon = { Icon(Icons.Filled.Add, contentDescription = "Add savings goal") },
                text = { Text("New Goal") },
                modifier = Modifier.testTag("add_savings_fab")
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
                    .testTag("savings_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Column {
                        Text(
                            text = "Savings Goals",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Emergency fund, travel, home down-payment & monthly savings rate",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Savings Hero Card
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("savings_summary_card"),
                        shape = RoundedCornerShape(22.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        colors = listOf(
                                            finColors.savingsContainer,
                                            MaterialTheme.colorScheme.tertiaryContainer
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
                                        text = "Total Saved Across Goals",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                                    ) {
                                        Text(
                                            text = "${state.goals.size} goals",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = IndianCurrencyFormatter.formatPaise(state.totalSavedPaise),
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
                                                text = "Saved This Month",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = IndianCurrencyFormatter.formatPaise(state.savedThisMonthPaise),
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = finColors.savings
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
                                                text = "Savings Rate",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = if (state.monthlyIncomePaise > 0L) "${"%.1f".format(state.savingsRatePercent)}% of income" else "Add income",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    fontFamily = MonoFontFamily,
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Goal Ring & Distribution Charts
                if (state.goals.isNotEmpty() && state.totalTargetPaise > 0L) {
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
                                Text("Goal Completion Overview", style = MaterialTheme.typography.titleMedium)
                                GoalProgressRingChart(
                                    savedPaise = state.totalSavedPaise,
                                    targetPaise = state.totalTargetPaise
                                )
                            }
                        }
                    }

                    if (state.goals.any { it.savedPaise > 0L }) {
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
                                    Text("Savings by Goal", style = MaterialTheme.typography.titleMedium)
                                    HorizontalBreakdownBarChart(
                                        entries = state.goals
                                            .filter { it.savedPaise > 0L }
                                            .sortedByDescending { it.savedPaise }
                                            .map { goal ->
                                                HorizontalBarEntry(
                                                    label = goal.name,
                                                    subtitle = goal.categoryLabel,
                                                    valuePaise = goal.savedPaise,
                                                    color = Color(goal.colorHex)
                                                )
                                            }
                                    )
                                }
                            }
                        }
                    }
                }

                item {
                    SectionHeaderRow(title = "Your Goals")
                }

                if (state.goals.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Savings,
                            title = "No savings goals yet",
                            subtitle = "Create dedicated pots for an Emergency Fund, Travel, Home Down Payment, or Gadgets and deposit directly from your bank accounts.",
                            actionLabel = "Create First Goal",
                            onAction = {
                                editingGoal = null
                                showCreateDialog = true
                            }
                        )
                    }
                } else {
                    items(state.goals, key = { it.id }) { goal ->
                        SavingsGoalCard(
                            goal = goal,
                            onDeposit = { contributeTarget = goal to true },
                            onWithdraw = { contributeTarget = goal to false },
                            onEdit = {
                                editingGoal = goal
                                showCreateDialog = true
                            },
                            onDelete = { viewModel.deleteGoal(goal.id) }
                        )
                    }
                }

                item { Spacer(modifier = Modifier.height(78.dp)) }
            }
        }
    }

    if (showCreateDialog) {
        AddEditGoalDialog(
            existing = editingGoal,
            accounts = state.accounts,
            onDismiss = { showCreateDialog = false },
            onSave = { name, label, target, saved, monthly, accountId, colorHex, notes ->
                viewModel.saveGoal(
                    existingId = editingGoal?.id,
                    name = name,
                    categoryLabel = label,
                    targetRupees = target,
                    savedRupees = saved,
                    monthlyTargetRupees = monthly,
                    linkedAccountId = accountId,
                    colorHex = colorHex,
                    notes = notes
                )
                showCreateDialog = false
            }
        )
    }

    contributeTarget?.let { (goal, isDeposit) ->
        ContributeGoalDialog(
            goal = goal,
            isDeposit = isDeposit,
            accounts = state.accounts,
            onDismiss = { contributeTarget = null },
            onConfirm = { amountStr, accountId, notes ->
                viewModel.contribute(goal.id, amountStr, isDeposit, accountId, notes)
                contributeTarget = null
            }
        )
    }
}

@Composable
private fun SavingsGoalCard(
    goal: SavingsGoalEntity,
    onDeposit: () -> Unit,
    onWithdraw: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val accent = Color(goal.colorHex)
    val ratio = if (goal.targetPaise > 0L) (goal.savedPaise.toFloat() / goal.targetPaise.toFloat()).coerceIn(0f, 1f) else 0f
    val pct = if (goal.targetPaise > 0L) ((goal.savedPaise * 100L) / goal.targetPaise).toInt() else 0
    val remaining = (goal.targetPaise - goal.savedPaise).coerceAtLeast(0L)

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
                            color = accent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = goal.categoryLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                        if (goal.isCompleted) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Goal completed",
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = goal.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = IndianCurrencyFormatter.formatPaise(goal.savedPaise),
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = MonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = accent,
                        softWrap = false,
                        textAlign = TextAlign.End
                    )
                    Text(
                        text = "of ${IndianCurrencyFormatter.formatPaise(goal.targetPaise)} ($pct%)",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        softWrap = false
                    )
                }
            }

            LinearProgressIndicator(
                progress = { ratio },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(9.dp)
                    .clip(RoundedCornerShape(5.dp)),
                color = accent
            )

            KeyValueRow(
                label = "Remaining to Goal",
                value = IndianCurrencyFormatter.formatPaise(remaining)
            )
            if (goal.monthlyTargetPaise > 0L) {
                KeyValueRow(
                    label = "Monthly Target",
                    value = IndianCurrencyFormatter.formatPaise(goal.monthlyTargetPaise)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onDeposit,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Deposit", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onWithdraw,
                    enabled = goal.savedPaise > 0L,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Withdraw", maxLines = 1)
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit goal")
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete goal")
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddEditGoalDialog(
    existing: SavingsGoalEntity?,
    accounts: List<AccountAliasEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String?, Long, String) -> Unit
) {
    var name by remember { mutableStateOf(existing?.name.orEmpty()) }
    var categoryLabel by remember { mutableStateOf(existing?.categoryLabel ?: "Emergency") }
    var target by remember {
        mutableStateOf(existing?.let { IndianCurrencyFormatter.paiseToEditableRupees(it.targetPaise) }.orEmpty())
    }
    var saved by remember {
        mutableStateOf(existing?.let { IndianCurrencyFormatter.paiseToEditableRupees(it.savedPaise) }.orEmpty())
    }
    var monthly by remember {
        mutableStateOf(
            existing?.takeIf { it.monthlyTargetPaise > 0L }
                ?.let { IndianCurrencyFormatter.paiseToEditableRupees(it.monthlyTargetPaise) }
                .orEmpty()
        )
    }
    var accountId by remember {
        mutableStateOf(existing?.linkedAccountId ?: accounts.firstOrNull { it.isDefault }?.id ?: accounts.firstOrNull()?.id)
    }
    var colorHex by remember { mutableLongStateOf(existing?.colorHex ?: 0xFF0D9488L) }
    var notes by remember { mutableStateOf(existing?.notes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val presets = listOf("Emergency", "Travel", "Home", "Vehicle", "Wedding", "Education", "Gadget")
    val colors = listOf(0xFF0D9488L, 0xFF059669L, 0xFF2563EBL, 0xFF7C3AEDL, 0xFFEA580CL)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "New Savings Goal" else "Edit Savings Goal") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Goal Name (e.g. Emergency Fund)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("savings_name_input")
                )
                Text("Tag", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    presets.forEach { tag ->
                        FilterChip(
                            selected = categoryLabel == tag,
                            onClick = { categoryLabel = tag },
                            label = { Text(tag) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it; errorMsg = null },
                        label = { Text("Target (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("savings_target_input")
                    )
                    OutlinedTextField(
                        value = saved,
                        onValueChange = { saved = it },
                        label = { Text("Already Saved (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = monthly,
                    onValueChange = { monthly = it },
                    label = { Text("Monthly Target (₹, optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (accounts.isNotEmpty()) {
                    Text("Default Linked Bank Account", style = MaterialTheme.typography.labelMedium)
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colors.forEach { hex ->
                        FilterChip(
                            selected = colorHex == hex,
                            onClick = { colorHex = hex },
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
                    val t = IndianCurrencyFormatter.parseRupeesInputToPaise(target)
                    if (name.isBlank() || t == null || t <= 0L) {
                        errorMsg = "Enter a valid goal name and target greater than 0."
                        return@TextButton
                    }
                    onSave(name, categoryLabel, target, saved, monthly, accountId, colorHex, notes)
                },
                modifier = Modifier.testTag("save_savings_button")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContributeGoalDialog(
    goal: SavingsGoalEntity,
    isDeposit: Boolean,
    accounts: List<AccountAliasEntity>,
    onDismiss: () -> Unit,
    onConfirm: (String, String?, String) -> Unit
) {
    var amountText by remember(goal.id) {
        mutableStateOf(
            if (isDeposit && goal.monthlyTargetPaise > 0L) {
                IndianCurrencyFormatter.paiseToEditableRupees(goal.monthlyTargetPaise)
            } else {
                ""
            }
        )
    }
    var accountId by remember(goal.id) {
        mutableStateOf(goal.linkedAccountId ?: accounts.firstOrNull { it.isDefault }?.id ?: accounts.firstOrNull()?.id)
    }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isDeposit) "Deposit to ${goal.name}" else "Withdraw from ${goal.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (INR ₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (accounts.isNotEmpty()) {
                    Text(
                        text = if (isDeposit) "Debit Bank Account" else "Credit Bank Account",
                        style = MaterialTheme.typography.labelMedium
                    )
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
            TextButton(onClick = { onConfirm(amountText, accountId, notes) }) {
                Text(if (isDeposit) "Deposit" else "Withdraw")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
