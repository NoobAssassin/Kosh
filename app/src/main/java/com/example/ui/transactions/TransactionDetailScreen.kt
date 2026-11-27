package com.example.ui.transactions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.CategoryType
import com.example.domain.models.SplitDirection
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionType
import com.example.ui.components.KeyValueRow
import com.example.ui.components.StatusPill
import com.example.ui.components.TransactionTypePill
import com.example.ui.theme.LocalFinancialColors
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionDetailScreen(
    transactionId: String,
    viewModel: TransactionsViewModel,
    onBack: () -> Unit,
    onEdit: (String) -> Unit
) {
    val tx by viewModel.observeTransaction(transactionId).collectAsStateWithLifecycle(initialValue = null)
    val events by viewModel.observeDetectionEvents(transactionId).collectAsStateWithLifecycle(initialValue = emptyList())
    val listState by viewModel.uiState.collectAsStateWithLifecycle()
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSplitDialog by remember { mutableStateOf(false) }
    val finColors = LocalFinancialColors.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Transaction Details") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("detail_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    tx?.let { current ->
                        IconButton(
                            onClick = { showSplitDialog = true },
                            modifier = Modifier.testTag("split_transaction_button")
                        ) {
                            Icon(Icons.Filled.Group, contentDescription = "Split expense")
                        }
                        IconButton(
                            onClick = { onEdit(current.id) },
                            modifier = Modifier.testTag("edit_transaction_button")
                        ) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit transaction")
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.testTag("delete_transaction_button")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete transaction")
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        val currentTx = tx
        if (currentTx == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Text("Transaction not found")
            }
            return@Scaffold
        }

        val isCredit = currentTx.transactionDirection == TransactionDirection.CREDIT
        val isTransfer = currentTx.transactionType == TransactionType.TRANSFER
        val isInvestment = currentTx.transactionType == TransactionType.INVESTMENT
        val isSavings = currentTx.transactionType == TransactionType.SAVINGS
        val category = currentTx.categoryId?.let { listState.categoriesById[it] }
        val fromAccount = currentTx.accountId?.let { listState.accountsById[it] }
        val toAccount = currentTx.toAccountId?.let { listState.accountsById[it] }
        val tags = currentTx.tagsCsv?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()

        val heroColor = when {
            isTransfer -> finColors.transfer
            isInvestment -> finColors.investment
            isSavings -> finColors.savings
            isCredit -> finColors.income
            else -> finColors.expense
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Hero Amount Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = currentTx.merchantAlias ?: currentTx.merchantName,
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            StatusPill(status = currentTx.status)
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (isTransfer) {
                                IndianCurrencyFormatter.formatPaise(currentTx.amountPaise)
                            } else {
                                IndianCurrencyFormatter.formatPaise(
                                    paise = if (isCredit) currentTx.amountPaise else -currentTx.amountPaise,
                                    showPlusSign = true
                                )
                            },
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = heroColor
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TransactionTypePill(type = currentTx.transactionType)
                            Text(
                                text = "${DateTimeFormatterUtil.formatDateTime(currentTx.timestamp)} • ${currentTx.paymentApp}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (tags.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                tags.forEach { tag ->
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest
                                    ) {
                                        Text(
                                            text = "#$tag",
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Receipt Photo Card
                currentTx.receiptUri?.takeIf { it.isNotBlank() }?.let { uriStr ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Attached Receipt", style = MaterialTheme.typography.titleSmall)
                            AsyncImage(
                                model = uriStr,
                                contentDescription = "Receipt photo",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                        }
                    }
                }

                // Possible duplicate warning banner
                currentTx.possibleDuplicateOfId?.let { candidateId ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("possible_duplicate_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = finColors.pendingContainer)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = "Duplicate warning",
                                    tint = finColors.pending
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Possible Duplicate Payment",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Another transaction with the same amount was detected nearby without a matching UTR. Keep both if these were two separate payments, or merge them.",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedButton(
                                    onClick = { viewModel.keepBothPossibleDuplicate(currentTx.id) },
                                    modifier = Modifier.testTag("keep_both_button")
                                ) {
                                    Text("Keep Both")
                                }
                                Button(
                                    onClick = {
                                        viewModel.mergeDuplicate(currentTx.id, candidateId, onBack)
                                    },
                                    modifier = Modifier.testTag("merge_duplicate_button")
                                ) {
                                    Text("Merge")
                                }
                            }
                        }
                    }
                }

                // Category Selector (excluded notice for Self Transfers)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        if (isTransfer) {
                            Text(
                                text = "Self-Transfer (Excluded from Expenses & Budgets)",
                                style = MaterialTheme.typography.titleSmall,
                                color = finColors.transfer
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Moving money between your own accounts updates bank balances only and never inflates monthly spending.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            Text(
                                text = "Category (${category?.name ?: "Uncategorised"})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            val targetType = if (isCredit) CategoryType.INCOME else CategoryType.EXPENSE
                            val matchingCategories = listState.categories.filter { it.type == targetType }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                matchingCategories.forEach { cat ->
                                    FilterChip(
                                        selected = currentTx.categoryId == cat.id,
                                        onClick = { viewModel.updateTransactionCategory(currentTx.id, cat.id) },
                                        label = { Text(cat.name) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Metadata Details Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Ledger Details", style = MaterialTheme.typography.titleSmall)
                        KeyValueRow(
                            label = "Type",
                            value = "${currentTx.transactionDirection.name} • ${currentTx.transactionType.name}",
                            useMonoValue = false
                        )
                        KeyValueRow(
                            label = "Detection Source",
                            value = currentTx.detectionSource.name.replace('_', ' '),
                            useMonoValue = false
                        )
                        KeyValueRow(
                            label = "Payment App",
                            value = currentTx.paymentApp,
                            useMonoValue = false
                        )
                        if (fromAccount != null) {
                            KeyValueRow(
                                label = if (isTransfer) "From Account" else "Linked Account",
                                value = fromAccount.displayName,
                                useMonoValue = false
                            )
                        }
                        if (toAccount != null) {
                            KeyValueRow(
                                label = "To Account",
                                value = toAccount.displayName,
                                useMonoValue = false
                            )
                        }
                        KeyValueRow(
                            label = "Reference / UTR",
                            value = currentTx.transactionReference ?: "Not available"
                        )
                        KeyValueRow(
                            label = "Account Alias",
                            value = currentTx.accountAlias ?: "Not available",
                            useMonoValue = false
                        )
                        KeyValueRow(
                            label = "Notes",
                            value = currentTx.notes ?: "None",
                            useMonoValue = false
                        )
                        KeyValueRow(
                            label = "Reviewed",
                            value = if (currentTx.isReviewed) "Yes" else "Pending review",
                            useMonoValue = false
                        )
                        currentTx.linkedOriginalTransactionId?.let { origId ->
                            KeyValueRow(
                                label = "Linked Original Tx",
                                value = origId.take(12) + "..."
                            )
                        }
                        KeyValueRow(
                            label = "Created",
                            value = DateTimeFormatterUtil.formatDateTime(currentTx.createdAt)
                        )
                        KeyValueRow(
                            label = "Updated",
                            value = DateTimeFormatterUtil.formatDateTime(currentTx.updatedAt)
                        )
                        if (events.isNotEmpty()) {
                            KeyValueRow(
                                label = "Detection Events",
                                value = events.joinToString(", ") { "${it.source.name} (${(it.matchingConfidence * 100).toInt()}%)" },
                                useMonoValue = false
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete transaction?") },
            text = { Text("This permanently removes the transaction and reverts any linked bank balance adjustment.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        viewModel.deleteTransaction(transactionId, onBack)
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    val currentTx = tx
    if (showSplitDialog && currentTx != null) {
        var personName by remember { mutableStateOf("") }
        var shareText by remember(currentTx.id) {
            mutableStateOf(IndianCurrencyFormatter.paiseToEditableRupees(currentTx.amountPaise / 2L))
        }
        AlertDialog(
            onDismissRequest = { showSplitDialog = false },
            title = { Text("Split ${currentTx.merchantName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = personName,
                        onValueChange = { personName = it },
                        label = { Text("Friend / Person Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = shareText,
                        onValueChange = { shareText = it },
                        label = { Text("Their Share Owed to You (INR ₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.createSplitFromTransaction(
                            transactionId = currentTx.id,
                            personName = personName,
                            direction = SplitDirection.LENT,
                            amountRupees = shareText,
                            accountId = currentTx.accountId,
                            notes = "Split from ${currentTx.merchantName}"
                        )
                        showSplitDialog = false
                    }
                ) { Text("Record Split") }
            },
            dismissButton = {
                TextButton(onClick = { showSplitDialog = false }) { Text("Cancel") }
            }
        )
    }
}
