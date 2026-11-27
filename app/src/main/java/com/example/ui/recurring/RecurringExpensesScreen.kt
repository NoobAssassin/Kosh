package com.example.ui.recurring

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.database.DefaultCategorySeeder
import com.example.data.entities.RecurringExpenseEntity
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.RecurrenceFrequency
import com.example.ui.components.EmptyStateCard
import com.example.ui.theme.MonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RecurringExpensesScreen(
    viewModel: RecurringViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var showCreateDialog by remember { mutableStateOf(false) }
    var confirmPayItem by remember { mutableStateOf<RecurringExpenseEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Recurring Expenses") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                modifier = Modifier.testTag("add_recurring_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add recurring expense")
            }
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
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        text = "Track rent, EMIs, insurance premiums, subscriptions, and bills. Payments are only recorded when detected or manually confirmed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (state.items.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Autorenew,
                            title = "No recurring commitments",
                            subtitle = "Add rent, EMIs, insurance, or subscriptions to receive upcoming due reminders.",
                            actionLabel = "Add Recurring Expense",
                            onAction = { showCreateDialog = true }
                        )
                    }
                } else {
                    items(state.items, key = { it.id }) { item ->
                        val catName = item.categoryId?.let { state.categoriesById[it]?.name } ?: "Bills & Utilities"
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.title, style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = "$catName • ${item.frequency.name.lowercase().replace('_', ' ')}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = IndianCurrencyFormatter.formatPaise(item.amountPaise),
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = MonoFontFamily,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Next due: ${DateTimeFormatterUtil.formatDate(item.nextDueDate)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(onClick = { confirmPayItem = item }) {
                                        Icon(Icons.Filled.CheckCircle, contentDescription = "Confirm paid")
                                        Text(" Mark Paid", modifier = Modifier.padding(start = 6.dp))
                                    }
                                    Row {
                                        IconButton(onClick = { viewModel.toggleReminder(item) }) {
                                            Icon(
                                                imageVector = if (item.reminderEnabled) Icons.Filled.Notifications else Icons.Filled.NotificationsOff,
                                                contentDescription = "Toggle reminder"
                                            )
                                        }
                                        IconButton(onClick = { viewModel.deleteRecurring(item.id) }) {
                                            Icon(Icons.Filled.Delete, contentDescription = "Delete recurring")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                item { Spacer(modifier = Modifier.height(72.dp)) }
            }
        }
    }

    confirmPayItem?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmPayItem = null },
            title = { Text("Record recurring payment?") },
            text = {
                Text("Confirm that ${item.title} (${IndianCurrencyFormatter.formatPaise(item.amountPaise)}) was paid. This will log a manual expense transaction and advance the next due date.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.confirmPaidAndAdvance(item)
                        confirmPayItem = null
                    }
                ) { Text("Confirm Paid") }
            },
            dismissButton = {
                TextButton(onClick = { confirmPayItem = null }) { Text("Cancel") }
            }
        )
    }

    if (showCreateDialog) {
        var title by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("") }
        var catId by remember { mutableStateOf(DefaultCategorySeeder.CAT_RENT) }
        var freq by remember { mutableStateOf(RecurrenceFrequency.MONTHLY) }
        var customDaysText by remember { mutableStateOf("45") }
        var dueInDaysText by remember { mutableStateOf("5") }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Recurring Commitment") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title (e.g. House Rent, Car EMI)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Amount (INR ₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dueInDaysText,
                        onValueChange = { dueInDaysText = it },
                        label = { Text("First due in (days)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Frequency", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        RecurrenceFrequency.entries.forEach { f ->
                            FilterChip(
                                selected = freq == f,
                                onClick = { freq = f },
                                label = { Text(f.name.lowercase().replace('_', ' ')) }
                            )
                        }
                    }
                    if (freq == RecurrenceFrequency.CUSTOM_DAYS) {
                        OutlinedTextField(
                            value = customDaysText,
                            onValueChange = { customDaysText = it },
                            label = { Text("Repeat every (days)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    Text("Category", style = MaterialTheme.typography.labelMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            DefaultCategorySeeder.CAT_RENT,
                            DefaultCategorySeeder.CAT_EMI_LOANS,
                            DefaultCategorySeeder.CAT_INSURANCE,
                            DefaultCategorySeeder.CAT_SUBSCRIPTIONS,
                            DefaultCategorySeeder.CAT_BILLS_UTILITIES
                        ).forEach { id ->
                            val label = state.categoriesById[id]?.name ?: id
                            FilterChip(
                                selected = catId == id,
                                onClick = { catId = id },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.saveRecurring(
                            existing = null,
                            title = title,
                            amountRupees = amount,
                            categoryId = catId,
                            frequency = freq,
                            customDays = customDaysText.toIntOrNull(),
                            daysUntilFirstDue = dueInDaysText.toIntOrNull() ?: 1,
                            reminderEnabled = true
                        )
                        showCreateDialog = false
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }
}
