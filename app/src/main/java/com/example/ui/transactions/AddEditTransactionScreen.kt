package com.example.ui.transactions

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.ai.AiParsedTransactionDraft
import com.example.data.database.DefaultCategorySeeder
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.CategoryType
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import kotlinx.coroutines.launch
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddEditTransactionScreen(
    transactionId: String?,
    viewModel: TransactionsViewModel,
    onBack: () -> Unit,
    initialSharedText: String? = null,
    initialSharedImageUri: Uri? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val aiState by viewModel.aiDraftState.collectAsStateWithLifecycle()

    var amountText by remember { mutableStateOf("") }
    var merchantName by remember { mutableStateOf("") }
    var direction by remember { mutableStateOf(TransactionDirection.DEBIT) }
    var txType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var status by remember { mutableStateOf(TransactionStatus.SUCCESS) }
    var selectedCategoryId by remember { mutableStateOf(DefaultCategorySeeder.CAT_FOOD) }
    var paymentApp by remember { mutableStateOf("Google Pay") }
    var reference by remember { mutableStateOf("") }
    var accountAlias by remember { mutableStateOf("") }
    var selectedAccountId by remember { mutableStateOf<String?>(null) }
    var selectedToAccountId by remember { mutableStateOf<String?>(null) }
    var notes by remember { mutableStateOf("") }
    var tagsCsv by remember { mutableStateOf("") }
    var receiptUri by remember { mutableStateOf<String?>(null) }
    var aiQuickInput by remember { mutableStateOf(initialSharedText.orEmpty()) }
    var includeSplit by remember { mutableStateOf(false) }
    var splitPersonName by remember { mutableStateOf("") }
    var splitAmountText by remember { mutableStateOf("") }

    var timestamp by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var loaded by remember { mutableStateOf(transactionId == null) }
    var errorText by remember { mutableStateOf<String?>(null) }

    fun applyAiDraft(draft: AiParsedTransactionDraft) {
        if (draft.amountRupees > 0.0) {
            val paise = (draft.amountRupees * 100.0).roundToLong()
            amountText = IndianCurrencyFormatter.paiseToEditableRupees(paise)
        }
        if (draft.merchantName.isNotBlank()) {
            merchantName = draft.merchantName
        }
        val parsedType = runCatching { TransactionType.valueOf(draft.transactionType.uppercase()) }
            .getOrDefault(TransactionType.EXPENSE)
        txType = parsedType
        direction = when (parsedType) {
            TransactionType.INCOME, TransactionType.REFUND, TransactionType.REVERSAL -> TransactionDirection.CREDIT
            else -> TransactionDirection.DEBIT
        }
        val matchedCat = uiState.categories.firstOrNull {
            it.name.equals(draft.categoryHint, ignoreCase = true) ||
                it.name.contains(draft.categoryHint, ignoreCase = true)
        }
        if (matchedCat != null) {
            selectedCategoryId = matchedCat.id
        }
        if (draft.paymentApp.isNotBlank()) {
            paymentApp = draft.paymentApp
        }
        if (draft.notes.isNotBlank()) {
            notes = draft.notes
        }
        if (draft.tags.isNotEmpty()) {
            tagsCsv = draft.tags.joinToString(", ")
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val savedUri = viewModel.copyReceiptToInternalStorage(context, uri)
                if (savedUri != null) {
                    receiptUri = savedUri
                }
                viewModel.scanReceiptUri(context, uri) { draft ->
                    applyAiDraft(draft)
                }
            }
        }
    }

    LaunchedEffect(initialSharedText, initialSharedImageUri) {
        if (transactionId == null) {
            if (!initialSharedText.isNullOrBlank()) {
                aiQuickInput = initialSharedText
                viewModel.parseNaturalLanguage(initialSharedText) { draft ->
                    applyAiDraft(draft)
                }
            }
            if (initialSharedImageUri != null) {
                val saved = viewModel.copyReceiptToInternalStorage(context, initialSharedImageUri)
                if (saved != null) receiptUri = saved
                viewModel.scanReceiptUri(context, initialSharedImageUri) { draft ->
                    applyAiDraft(draft)
                }
            }
        }
    }

    LaunchedEffect(transactionId) {
        if (transactionId != null && !loaded) {
            val existing = viewModel.getTransactionOnce(transactionId)
            if (existing != null) {
                amountText = IndianCurrencyFormatter.paiseToEditableRupees(existing.amountPaise)
                merchantName = existing.merchantName
                direction = existing.transactionDirection
                txType = existing.transactionType
                status = existing.status
                selectedCategoryId = existing.categoryId ?: DefaultCategorySeeder.CAT_OTHER
                paymentApp = existing.paymentApp
                reference = existing.transactionReference.orEmpty()
                accountAlias = existing.accountAlias.orEmpty()
                selectedAccountId = existing.accountId
                selectedToAccountId = existing.toAccountId
                notes = existing.notes.orEmpty()
                tagsCsv = existing.tagsCsv.orEmpty()
                receiptUri = existing.receiptUri
                timestamp = existing.timestamp
            }
            loaded = true
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (transactionId == null) "Add Transaction" else "Edit Transaction") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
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
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Smart AI Quick-Fill & Photo Receipt Scanner
                if (transactionId == null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Smart Auto-Fill (Text or Receipt Photo)",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            OutlinedTextField(
                                value = aiQuickInput,
                                onValueChange = {
                                    aiQuickInput = it
                                    viewModel.clearAiError()
                                },
                                placeholder = { Text("e.g. Paid 480 on Swiggy via GPay #TeamLunch") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().testTag("ai_quick_fill_input")
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        viewModel.parseNaturalLanguage(aiQuickInput) { draft ->
                                            applyAiDraft(draft)
                                        }
                                    },
                                    enabled = aiQuickInput.isNotBlank() && aiState !is AiDraftUiState.Loading,
                                    modifier = Modifier.weight(1f).testTag("ai_auto_fill_button")
                                ) {
                                    Text("Auto-Fill Text", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        photoPickerLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    enabled = aiState !is AiDraftUiState.Loading,
                                    modifier = Modifier.weight(1f).testTag("scan_receipt_button")
                                ) {
                                    Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Receipt / Photo", maxLines = 1)
                                }
                            }
                            if (aiState is AiDraftUiState.Loading) {
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            }
                            (aiState as? AiDraftUiState.Error)?.let { err ->
                                Text(err.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Filled.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(if (receiptUri == null) "Attach Receipt Photo" else "Replace Receipt Photo")
                    }
                }

                receiptUri?.let { uriStr ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AsyncImage(
                                model = uriStr,
                                contentDescription = "Attached receipt photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(10.dp))
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Receipt attached",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { receiptUri = null }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove receipt")
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; errorText = null },
                    label = { Text("Amount (INR ₹)") },
                    placeholder = { Text("e.g. 450 or 1250.50") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("amount_input")
                )

                Text("Type", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TransactionType.entries.forEach { t ->
                        FilterChip(
                            selected = txType == t,
                            onClick = {
                                txType = t
                                when (t) {
                                    TransactionType.INCOME, TransactionType.REFUND, TransactionType.REVERSAL -> {
                                        direction = TransactionDirection.CREDIT
                                        if (selectedCategoryId == DefaultCategorySeeder.CAT_FOOD) {
                                            selectedCategoryId = DefaultCategorySeeder.CAT_INC_OTHER
                                        }
                                    }
                                    TransactionType.TRANSFER -> {
                                        direction = TransactionDirection.DEBIT
                                        selectedCategoryId = DefaultCategorySeeder.CAT_PERSONAL_TRANSFER
                                        if (paymentApp == "Google Pay") paymentApp = "Self Transfer"
                                    }
                                    else -> {
                                        direction = TransactionDirection.DEBIT
                                    }
                                }
                            },
                            label = { Text(t.name.lowercase().replaceFirstChar(Char::uppercase)) }
                        )
                    }
                }

                if (txType != TransactionType.TRANSFER) {
                    OutlinedTextField(
                        value = merchantName,
                        onValueChange = { merchantName = it; errorText = null },
                        label = { Text("Merchant / Recipient") },
                        placeholder = { Text("e.g. ABC Grocery or Zomato") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("merchant_input")
                    )

                    Text("Direction", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = direction == TransactionDirection.DEBIT,
                            onClick = {
                                if (direction != TransactionDirection.DEBIT) {
                                    direction = TransactionDirection.DEBIT
                                    if (txType == TransactionType.INCOME) txType = TransactionType.EXPENSE
                                    selectedCategoryId = DefaultCategorySeeder.CAT_FOOD
                                }
                            },
                            label = { Text("Debit / Outflow") }
                        )
                        FilterChip(
                            selected = direction == TransactionDirection.CREDIT,
                            onClick = {
                                if (direction != TransactionDirection.CREDIT) {
                                    direction = TransactionDirection.CREDIT
                                    if (txType == TransactionType.EXPENSE) txType = TransactionType.INCOME
                                    selectedCategoryId = DefaultCategorySeeder.CAT_INC_OTHER
                                }
                            },
                            label = { Text("Credit / Inflow") }
                        )
                    }
                }

                if (uiState.accounts.isNotEmpty()) {
                    Text(
                        text = if (txType == TransactionType.TRANSFER) "From Bank Account" else "Bank Account (Auto-adjusts Balance)",
                        style = MaterialTheme.typography.labelLarge
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (txType != TransactionType.TRANSFER) {
                            FilterChip(
                                selected = selectedAccountId == null,
                                onClick = { selectedAccountId = null },
                                label = { Text("Unlinked") }
                            )
                        }
                        uiState.accounts.forEach { acc ->
                            FilterChip(
                                selected = selectedAccountId == acc.id,
                                onClick = {
                                    selectedAccountId = acc.id
                                    if (accountAlias.isBlank() || uiState.accounts.any { it.displayName == accountAlias }) {
                                        accountAlias = acc.displayName
                                    }
                                },
                                label = { Text(acc.displayName) }
                            )
                        }
                    }
                }

                if (txType == TransactionType.TRANSFER && uiState.accounts.size >= 2) {
                    Text("To Bank Account", style = MaterialTheme.typography.labelLarge)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        uiState.accounts.forEach { acc ->
                            FilterChip(
                                selected = selectedToAccountId == acc.id,
                                onClick = { selectedToAccountId = acc.id },
                                enabled = acc.id != selectedAccountId,
                                label = { Text(acc.displayName) }
                            )
                        }
                    }
                }

                Text("Status", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        TransactionStatus.SUCCESS,
                        TransactionStatus.PENDING,
                        TransactionStatus.FAILED,
                        TransactionStatus.REFUNDED
                    ).forEach { st ->
                        FilterChip(
                            selected = status == st,
                            onClick = { status = st },
                            label = { Text(st.name.lowercase().replaceFirstChar(Char::uppercase)) }
                        )
                    }
                }

                if (txType != TransactionType.TRANSFER) {
                    Text("Category", style = MaterialTheme.typography.labelLarge)
                    val relevantCategories = uiState.categories.filter {
                        it.type == if (direction == TransactionDirection.CREDIT) CategoryType.INCOME else CategoryType.EXPENSE
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        relevantCategories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategoryId == cat.id,
                                onClick = { selectedCategoryId = cat.id },
                                label = { Text(cat.name) },
                                modifier = Modifier.testTag("category_chip_${cat.id}")
                            )
                        }
                    }
                }

                Text("Payment App", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        "Google Pay",
                        "PhonePe",
                        "Paytm",
                        "BHIM",
                        "CRED",
                        "Amazon Pay",
                        "Slice",
                        "Jupiter",
                        "Fi Money",
                        "Navi UPI",
                        "Super.money",
                        "WhatsApp Pay",
                        "Self Transfer",
                        "Manual"
                    ).forEach { appName ->
                        FilterChip(
                            selected = paymentApp == appName,
                            onClick = { paymentApp = appName },
                            label = { Text(appName) }
                        )
                    }
                }

                OutlinedTextField(
                    value = tagsCsv,
                    onValueChange = { tagsCsv = it },
                    label = { Text("Tags (comma separated, e.g. Trip, Reimbursable, Tax80C)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("tags_input")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Trip", "Reimbursable", "Tax80C", "Family", "Work").forEach { preset ->
                        val activeTags = tagsCsv.split(",").map { it.trim().removePrefix("#") }
                        val selected = activeTags.any { it.equals(preset, ignoreCase = true) }
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = activeTags.filter { it.isNotBlank() }.toMutableList()
                                if (selected) {
                                    next.removeAll { it.equals(preset, ignoreCase = true) }
                                } else {
                                    next.add(preset)
                                }
                                tagsCsv = next.joinToString(", ")
                            },
                            label = { Text("#$preset") }
                        )
                    }
                }

                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("UTR / UPI Reference (Optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = accountAlias,
                    onValueChange = { accountAlias = it },
                    label = { Text("Account Alias (Optional, e.g. HDFC XX1234)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (txType == TransactionType.EXPENSE && transactionId == null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Split this expense with someone (IOU)",
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(checked = includeSplit, onCheckedChange = { includeSplit = it })
                    }
                    if (includeSplit) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = splitPersonName,
                                onValueChange = { splitPersonName = it },
                                label = { Text("Friend Name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = splitAmountText,
                                onValueChange = { splitAmountText = it },
                                label = { Text("Their Share (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                errorText?.let { err ->
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Button(
                    onClick = {
                        val paise = IndianCurrencyFormatter.parseRupeesInputToPaise(amountText)
                        if (paise == null || paise <= 0L) {
                            errorText = "Enter a valid INR amount greater than zero."
                            return@Button
                        }
                        if (txType == TransactionType.TRANSFER) {
                            if (uiState.accounts.size >= 2 && (selectedAccountId == null || selectedToAccountId == null || selectedAccountId == selectedToAccountId)) {
                                errorText = "Select distinct From and To bank accounts for a self-transfer."
                                return@Button
                            }
                        } else if (merchantName.isBlank()) {
                            errorText = "Enter a merchant or recipient name."
                            return@Button
                        }
                        viewModel.saveManualOrEditedTransaction(
                            existingId = transactionId,
                            amountRupeesInput = amountText,
                            merchantName = merchantName,
                            categoryId = selectedCategoryId,
                            direction = direction,
                            transactionType = txType,
                            status = status,
                            paymentApp = paymentApp,
                            reference = reference,
                            accountAlias = accountAlias,
                            notes = notes,
                            timestampMillis = timestamp,
                            accountId = selectedAccountId,
                            toAccountId = selectedToAccountId,
                            tagsCsv = tagsCsv,
                            receiptUri = receiptUri,
                            splitPersonName = if (includeSplit) splitPersonName else "",
                            splitAmountRupees = if (includeSplit) splitAmountText else "",
                            onComplete = onBack
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_transaction_button")
                ) {
                    Text(if (transactionId == null) "Save Transaction" else "Update Transaction")
                }

                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
