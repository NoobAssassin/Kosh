package com.example.ui.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.TransactionRowCard
import com.example.ui.theme.LocalFinancialColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionsScreen(
    viewModel: TransactionsViewModel,
    onAddTransaction: () -> Unit,
    onOpenTransaction: (String) -> Unit,
    onOpenStatementImport: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val filters = state.filters
    var showSortMenu by remember { mutableStateOf(false) }
    var showAdvancedFilters by remember { mutableStateOf(false) }
    val finColors = LocalFinancialColors.current

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = onAddTransaction,
                modifier = Modifier.testTag("transactions_add_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add manual transaction")
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 820.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Transactions",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            Text(
                                text = if (state.unreviewedCount > 0) {
                                    "${state.transactions.size} entries • ${state.unreviewedCount} unreviewed (swipe right to confirm)"
                                } else {
                                    "${state.transactions.size} entries shown"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row {
                            IconButton(
                                onClick = onOpenStatementImport,
                                modifier = Modifier.testTag("import_csv_button")
                            ) {
                                Icon(Icons.Filled.FileUpload, contentDescription = "Import CSV statement")
                            }
                            IconButton(
                                onClick = { showAdvancedFilters = !showAdvancedFilters },
                                modifier = Modifier.testTag("toggle_filters_button")
                            ) {
                                Icon(Icons.Filled.FilterList, contentDescription = "Toggle filters")
                            }
                            Box {
                                IconButton(
                                    onClick = { showSortMenu = true },
                                    modifier = Modifier.testTag("sort_transactions_button")
                                ) {
                                    Icon(Icons.Filled.SwapVert, contentDescription = "Sort transactions")
                                }
                                DropdownMenu(
                                    expanded = showSortMenu,
                                    onDismissRequest = { showSortMenu = false }
                                ) {
                                    TransactionSort.entries.forEach { sortOption ->
                                        DropdownMenuItem(
                                            text = { Text(sortOption.label) },
                                            onClick = {
                                                viewModel.setSort(sortOption)
                                                showSortMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = filters.query,
                        onValueChange = viewModel::updateQuery,
                        placeholder = { Text("Search merchant, #tag, UTR, account, notes...") },
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "Search") },
                        trailingIcon = {
                            if (filters.query.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateQuery("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("transaction_search_input")
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    // Primary quick filter chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.unreviewedCount > 0 || filters.onlyUnreviewed) {
                            item {
                                FilterChip(
                                    selected = filters.onlyUnreviewed,
                                    onClick = viewModel::toggleUnreviewedOnly,
                                    label = { Text("Quick Review (${state.unreviewedCount})") }
                                )
                            }
                        }
                        item {
                            FilterChip(
                                selected = filters.direction == TransactionDirection.DEBIT,
                                onClick = {
                                    viewModel.setDirectionFilter(
                                        if (filters.direction == TransactionDirection.DEBIT) null
                                        else TransactionDirection.DEBIT
                                    )
                                },
                                label = { Text("Debits") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = filters.direction == TransactionDirection.CREDIT,
                                onClick = {
                                    viewModel.setDirectionFilter(
                                        if (filters.direction == TransactionDirection.CREDIT) null
                                        else TransactionDirection.CREDIT
                                    )
                                },
                                label = { Text("Credits") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = filters.transactionTypeFilter == TransactionType.TRANSFER,
                                onClick = {
                                    viewModel.setTransactionTypeFilter(
                                        if (filters.transactionTypeFilter == TransactionType.TRANSFER) null
                                        else TransactionType.TRANSFER
                                    )
                                },
                                label = { Text("Transfers") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = filters.transactionTypeFilter == TransactionType.INVESTMENT,
                                onClick = {
                                    viewModel.setTransactionTypeFilter(
                                        if (filters.transactionTypeFilter == TransactionType.INVESTMENT) null
                                        else TransactionType.INVESTMENT
                                    )
                                },
                                label = { Text("Investments") }
                            )
                        }
                        item {
                            FilterChip(
                                selected = filters.transactionTypeFilter == TransactionType.SAVINGS,
                                onClick = {
                                    viewModel.setTransactionTypeFilter(
                                        if (filters.transactionTypeFilter == TransactionType.SAVINGS) null
                                        else TransactionType.SAVINGS
                                    )
                                },
                                label = { Text("Savings") }
                            )
                        }
                        items(DateRangeFilter.entries) { range ->
                            FilterChip(
                                selected = filters.dateRange == range,
                                onClick = { viewModel.setDateRange(range) },
                                label = { Text(range.label) }
                            )
                        }
                    }

                    if (state.availableTags.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.availableTags) { tag ->
                                FilterChip(
                                    selected = filters.tag == tag,
                                    onClick = {
                                        viewModel.setTagFilter(if (filters.tag == tag) null else tag)
                                    },
                                    label = { Text("#$tag") }
                                )
                            }
                        }
                    }

                    if (showAdvancedFilters) {
                        Spacer(modifier = Modifier.height(6.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(TransactionStatus.entries) { st ->
                                FilterChip(
                                    selected = filters.statusFilter == st,
                                    onClick = {
                                        viewModel.setStatusFilter(
                                            if (filters.statusFilter == st) null else st
                                        )
                                    },
                                    label = { Text(st.name.lowercase().replaceFirstChar(Char::uppercase)) }
                                )
                            }
                        }
                        if (state.availablePaymentApps.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(state.availablePaymentApps) { app ->
                                    FilterChip(
                                        selected = filters.paymentApp == app,
                                        onClick = {
                                            viewModel.setPaymentAppFilter(
                                                if (filters.paymentApp == app) null else app
                                            )
                                        },
                                        label = { Text(app) }
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(state.categories, key = { it.id }) { cat ->
                                FilterChip(
                                    selected = filters.categoryId == cat.id,
                                    onClick = {
                                        viewModel.setCategoryFilter(
                                            if (filters.categoryId == cat.id) null else cat.id
                                        )
                                    },
                                    label = { Text(cat.name) }
                                )
                            }
                        }
                        TextButton(onClick = viewModel::resetFilters) {
                            Text("Reset All Filters")
                        }
                    }
                }

                if (state.transactions.isEmpty()) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.AutoMirrored.Filled.ReceiptLong,
                            title = "No matching transactions",
                            subtitle = if (filters == TransactionFilterState()) {
                                "Detected UPI or FinTech payments, CSV imports, and manual entries will appear here."
                            } else {
                                "Try clearing or adjusting your active search and filters."
                            },
                            actionLabel = if (filters == TransactionFilterState()) "Add Transaction" else "Clear Filters",
                            onAction = {
                                if (filters == TransactionFilterState()) onAddTransaction()
                                else viewModel.resetFilters()
                            }
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 92.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(state.transactions, key = { it.id }) { tx ->
                            val dismissState = rememberSwipeToDismissBoxState(
                                confirmValueChange = { value ->
                                    if (value == SwipeToDismissBoxValue.StartToEnd && !tx.isReviewed) {
                                        viewModel.quickConfirmReviewed(tx.id)
                                    }
                                    false
                                }
                            )
                            SwipeToDismissBox(
                                state = dismissState,
                                enableDismissFromStartToEnd = !tx.isReviewed,
                                enableDismissFromEndToStart = false,
                                backgroundContent = {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(finColors.incomeContainer)
                                            .padding(horizontal = 20.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                imageVector = Icons.Filled.Check,
                                                contentDescription = "Mark reviewed",
                                                tint = finColors.income
                                            )
                                            Spacer(modifier = Modifier.widthIn(min = 8.dp))
                                            Text(
                                                text = "Confirm Reviewed",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = finColors.income
                                            )
                                        }
                                    }
                                }
                            ) {
                                TransactionRowCard(
                                    transaction = tx,
                                    category = tx.categoryId?.let { state.categoriesById[it] },
                                    onClick = { onOpenTransaction(tx.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
