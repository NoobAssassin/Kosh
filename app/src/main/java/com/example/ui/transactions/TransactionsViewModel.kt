package com.example.ui.transactions

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.ai.AiParsedTransactionDraft
import com.example.ai.KoshAiService
import com.example.data.database.DefaultCategorySeeder
import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.CategoryEntity
import com.example.data.entities.DetectionEventEntity
import com.example.data.entities.SplitRecordEntity
import com.example.data.entities.TransactionEntity
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repositories.ExpenseRepository
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.DetectionSource
import com.example.domain.models.SplitDirection
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

enum class DateRangeFilter(val label: String) {
    ALL("All Time"),
    THIS_MONTH("This Month"),
    LAST_30_DAYS("Last 30 Days"),
    LAST_7_DAYS("Last 7 Days")
}

enum class TransactionSort(val label: String) {
    DATE_DESC("Newest First"),
    DATE_ASC("Oldest First"),
    AMOUNT_DESC("Highest Amount"),
    AMOUNT_ASC("Lowest Amount")
}

data class TransactionFilterState(
    val query: String = "",
    val dateRange: DateRangeFilter = DateRangeFilter.ALL,
    val categoryId: String? = null,
    val direction: TransactionDirection? = null,
    val transactionTypeFilter: TransactionType? = null,
    val paymentApp: String? = null,
    val statusFilter: TransactionStatus? = null,
    val tag: String? = null,
    val onlyUnreviewed: Boolean = false,
    val sort: TransactionSort = TransactionSort.DATE_DESC
)

sealed interface AiDraftUiState {
    data object Idle : AiDraftUiState
    data object Loading : AiDraftUiState
    data class Error(val message: String) : AiDraftUiState
}

data class TransactionsUiState(
    val transactions: List<TransactionEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val categoriesById: Map<String, CategoryEntity> = emptyMap(),
    val accounts: List<AccountAliasEntity> = emptyList(),
    val accountsById: Map<String, AccountAliasEntity> = emptyMap(),
    val availablePaymentApps: List<String> = emptyList(),
    val availableTags: List<String> = emptyList(),
    val unreviewedCount: Int = 0,
    val filters: TransactionFilterState = TransactionFilterState()
)

class TransactionsViewModel(
    private val repository: ExpenseRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val aiService: KoshAiService? = null
) : ViewModel() {

    private val filterState = MutableStateFlow(TransactionFilterState())
    private val _aiDraftState = MutableStateFlow<AiDraftUiState>(AiDraftUiState.Idle)
    val aiDraftState: StateFlow<AiDraftUiState> = _aiDraftState.asStateFlow()

    val uiState: StateFlow<TransactionsUiState> = combine(
        repository.observeAllTransactions(),
        repository.observeActiveCategories(),
        repository.observeAccountAliases(),
        filterState
    ) { allTxs, categories, accounts, filters ->
        val now = System.currentTimeMillis()
        val (ymYear, ymMonth) = DateTimeFormatterUtil.currentYearMonth()
        val (monthStart, monthEnd) = DateTimeFormatterUtil.monthBoundsMillis(ymYear, ymMonth)

        val filtered = allTxs.filter { tx ->
            val matchesQuery = filters.query.isBlank() || listOfNotNull(
                tx.merchantName,
                tx.merchantAlias,
                tx.transactionReference,
                tx.notes,
                tx.accountAlias,
                tx.tagsCsv
            ).any { it.contains(filters.query.trim(), ignoreCase = true) }

            val matchesDate = when (filters.dateRange) {
                DateRangeFilter.ALL -> true
                DateRangeFilter.THIS_MONTH -> tx.timestamp in monthStart..monthEnd
                DateRangeFilter.LAST_30_DAYS -> tx.timestamp >= (now - 30L * 24 * 60 * 60 * 1000L)
                DateRangeFilter.LAST_7_DAYS -> tx.timestamp >= (now - 7L * 24 * 60 * 60 * 1000L)
            }

            val txTags = tx.tagsCsv
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                .orEmpty()

            val matchesCat = filters.categoryId == null || tx.categoryId == filters.categoryId
            val matchesDir = filters.direction == null || tx.transactionDirection == filters.direction
            val matchesType = filters.transactionTypeFilter == null || tx.transactionType == filters.transactionTypeFilter
            val matchesApp = filters.paymentApp == null || tx.paymentApp.equals(filters.paymentApp, ignoreCase = true)
            val matchesStatus = filters.statusFilter == null || tx.status == filters.statusFilter
            val matchesTag = filters.tag == null || txTags.any { it.equals(filters.tag, ignoreCase = true) }
            val matchesReview = !filters.onlyUnreviewed || !tx.isReviewed

            matchesQuery && matchesDate && matchesCat && matchesDir && matchesType &&
                matchesApp && matchesStatus && matchesTag && matchesReview
        }.let { list ->
            when (filters.sort) {
                TransactionSort.DATE_DESC -> list.sortedByDescending { it.timestamp }
                TransactionSort.DATE_ASC -> list.sortedBy { it.timestamp }
                TransactionSort.AMOUNT_DESC -> list.sortedByDescending { it.amountPaise }
                TransactionSort.AMOUNT_ASC -> list.sortedBy { it.amountPaise }
            }
        }

        val apps = allTxs.map { it.paymentApp }.distinct().sorted()
        val tags = allTxs.flatMap { tx ->
            tx.tagsCsv?.split(",")?.map { it.trim() }?.filter { it.isNotBlank() }.orEmpty()
        }.distinct().sorted()

        TransactionsUiState(
            transactions = filtered,
            categories = categories,
            categoriesById = categories.associateBy { it.id },
            accounts = accounts,
            accountsById = accounts.associateBy { it.id },
            availablePaymentApps = apps,
            availableTags = tags,
            unreviewedCount = allTxs.count { !it.isReviewed },
            filters = filters
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = TransactionsUiState()
    )

    fun updateQuery(q: String) = filterState.update { it.copy(query = q) }
    fun setDateRange(range: DateRangeFilter) = filterState.update { it.copy(dateRange = range) }
    fun setCategoryFilter(catId: String?) = filterState.update { it.copy(categoryId = catId) }
    fun setDirectionFilter(dir: TransactionDirection?) = filterState.update { it.copy(direction = dir) }
    fun setTransactionTypeFilter(type: TransactionType?) = filterState.update { it.copy(transactionTypeFilter = type) }
    fun setPaymentAppFilter(app: String?) = filterState.update { it.copy(paymentApp = app) }
    fun setStatusFilter(status: TransactionStatus?) = filterState.update { it.copy(statusFilter = status) }
    fun setTagFilter(tag: String?) = filterState.update { it.copy(tag = tag) }
    fun toggleUnreviewedOnly() = filterState.update { it.copy(onlyUnreviewed = !it.onlyUnreviewed) }
    fun setSort(sort: TransactionSort) = filterState.update { it.copy(sort = sort) }
    fun resetFilters() { filterState.value = TransactionFilterState() }
    fun clearAiError() { _aiDraftState.value = AiDraftUiState.Idle }

    fun observeTransaction(id: String) = repository.observeTransactionById(id)
    fun observeDetectionEvents(id: String) = repository.observeDetectionEventsForTransaction(id)

    suspend fun getTransactionOnce(id: String): TransactionEntity? = repository.getTransactionById(id)

    fun parseNaturalLanguage(text: String, onParsed: (AiParsedTransactionDraft) -> Unit) {
        val service = aiService
        if (service == null || text.isBlank()) return
        viewModelScope.launch {
            _aiDraftState.value = AiDraftUiState.Loading
            val catNames = uiState.value.categories.map { it.name }
            service.parseNaturalLanguageEntry(text.trim(), catNames)
                .onSuccess { draft ->
                    _aiDraftState.value = AiDraftUiState.Idle
                    onParsed(draft)
                }
                .onFailure { err ->
                    _aiDraftState.value = AiDraftUiState.Error(err.message ?: "Could not parse text.")
                }
        }
    }

    fun scanReceiptUri(context: Context, uri: Uri, onParsed: (AiParsedTransactionDraft) -> Unit) {
        val service = aiService ?: return
        viewModelScope.launch {
            _aiDraftState.value = AiDraftUiState.Loading
            val bitmap = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }
                }.getOrNull()
            }
            if (bitmap == null) {
                _aiDraftState.value = AiDraftUiState.Error("Unable to decode image.")
                return@launch
            }
            val catNames = uiState.value.categories.map { it.name }
            service.parseReceiptOrScreenshot(bitmap, catNames)
                .onSuccess { draft ->
                    _aiDraftState.value = AiDraftUiState.Idle
                    onParsed(draft)
                }
                .onFailure { err ->
                    _aiDraftState.value = AiDraftUiState.Error(err.message ?: "Could not scan receipt.")
                }
        }
    }

    suspend fun copyReceiptToInternalStorage(context: Context, sourceUri: Uri): String? {
        return withContext(Dispatchers.IO) {
            runCatching {
                val dir = File(context.filesDir, "receipts").apply { mkdirs() }
                val dest = File(dir, "receipt_${UUID.randomUUID()}.jpg")
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    dest.outputStream().use { output -> input.copyTo(output) }
                }
                if (dest.exists() && dest.length() > 0L) Uri.fromFile(dest).toString() else null
            }.getOrNull()
        }
    }

    fun quickConfirmReviewed(transactionId: String) {
        viewModelScope.launch {
            val tx = repository.getTransactionById(transactionId) ?: return@launch
            val catId = tx.categoryId ?: DefaultCategorySeeder.CAT_OTHER
            val settings = preferencesRepository.currentSettings()
            repository.categorizeTransaction(
                transactionId = tx.id,
                categoryId = catId,
                learnMerchantRule = settings.merchantLearningEnabled
            )
        }
    }

    fun createSplitFromTransaction(
        transactionId: String?,
        personName: String,
        direction: SplitDirection,
        amountRupees: String,
        accountId: String?,
        notes: String
    ) {
        val paise = IndianCurrencyFormatter.parseRupeesInputToPaise(amountRupees) ?: return
        if (personName.isBlank() || paise <= 0L) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            repository.upsertSplit(
                SplitRecordEntity(
                    id = UUID.randomUUID().toString(),
                    transactionId = transactionId,
                    personName = personName.trim(),
                    direction = direction,
                    totalAmountPaise = paise,
                    settledAmountPaise = 0L,
                    accountId = accountId,
                    notes = notes.trim().ifBlank { null },
                    isSettled = false,
                    createdAt = now,
                    updatedAt = now
                )
            )
        }
    }

    fun saveManualOrEditedTransaction(
        existingId: String?,
        amountRupeesInput: String,
        merchantName: String,
        categoryId: String,
        direction: TransactionDirection,
        transactionType: TransactionType,
        status: TransactionStatus,
        paymentApp: String,
        reference: String,
        accountAlias: String,
        notes: String,
        timestampMillis: Long,
        accountId: String? = null,
        toAccountId: String? = null,
        tagsCsv: String = "",
        receiptUri: String? = null,
        splitPersonName: String = "",
        splitAmountRupees: String = "",
        onComplete: () -> Unit
    ) {
        val paise = IndianCurrencyFormatter.parseRupeesInputToPaise(amountRupeesInput) ?: return
        if (paise <= 0L) return

        val cleanedTagsCsv = tagsCsv
            .split(",")
            .map { it.trim().removePrefix("#") }
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(",")
            .ifBlank { null }

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = existingId?.let { repository.getTransactionById(it) }
            val settings = preferencesRepository.currentSettings()

            if (existing == null &&
                transactionType == TransactionType.TRANSFER &&
                !accountId.isNullOrBlank() &&
                !toAccountId.isNullOrBlank() &&
                accountId != toAccountId
            ) {
                repository.recordSelfTransfer(
                    fromAccountId = accountId,
                    toAccountId = toAccountId,
                    amountPaise = paise,
                    notes = notes,
                    timestampMillis = timestampMillis
                )
                onComplete()
                return@launch
            }

            if (merchantName.isBlank() && transactionType != TransactionType.TRANSFER) return@launch

            val fromAccount = accountId?.let { repository.getAccountAliasById(it) }
            val toAccount = toAccountId?.let { repository.getAccountAliasById(it) }
            val resolvedMerchant = if (transactionType == TransactionType.TRANSFER && merchantName.isBlank()) {
                if (fromAccount != null && toAccount != null) {
                    "${fromAccount.displayName} → ${toAccount.displayName}"
                } else {
                    "Self Transfer"
                }
            } else {
                merchantName.trim()
            }
            val resolvedAlias = accountAlias.trim().ifBlank {
                if (transactionType == TransactionType.TRANSFER && fromAccount != null && toAccount != null) {
                    "${fromAccount.displayName} → ${toAccount.displayName}"
                } else {
                    fromAccount?.displayName
                }
            }

            val entity = if (existing != null) {
                existing.copy(
                    amountPaise = paise,
                    merchantName = resolvedMerchant,
                    categoryId = categoryId,
                    transactionDirection = direction,
                    transactionType = transactionType,
                    status = status,
                    paymentApp = paymentApp.ifBlank { "Manual" },
                    transactionReference = reference.trim().ifBlank { null },
                    accountAlias = resolvedAlias,
                    accountId = accountId ?: existing.accountId,
                    toAccountId = if (transactionType == TransactionType.TRANSFER) toAccountId else null,
                    notes = notes.trim().ifBlank { null },
                    tagsCsv = cleanedTagsCsv,
                    receiptUri = receiptUri ?: existing.receiptUri,
                    timestamp = timestampMillis,
                    isReviewed = true,
                    updatedAt = now
                )
            } else {
                val txId = UUID.randomUUID().toString()
                TransactionEntity(
                    id = txId,
                    amountPaise = paise,
                    merchantName = resolvedMerchant,
                    merchantAlias = null,
                    categoryId = categoryId.ifBlank { DefaultCategorySeeder.CAT_OTHER },
                    transactionDirection = direction,
                    transactionType = transactionType,
                    status = status,
                    paymentApp = paymentApp.ifBlank { "Manual" },
                    detectionSource = DetectionSource.MANUAL,
                    transactionReference = reference.trim().ifBlank { null },
                    timestamp = timestampMillis,
                    accountAlias = resolvedAlias,
                    accountId = accountId,
                    toAccountId = if (transactionType == TransactionType.TRANSFER) toAccountId else null,
                    notes = notes.trim().ifBlank { null },
                    tagsCsv = cleanedTagsCsv,
                    receiptUri = receiptUri,
                    isReviewed = true,
                    isManuallyEntered = true,
                    createdAt = now,
                    updatedAt = now
                )
            }

            if (existing == null) {
                repository.saveTransactionWithEvent(
                    transaction = entity,
                    event = DetectionEventEntity(
                        id = UUID.randomUUID().toString(),
                        transactionId = entity.id,
                        source = DetectionSource.MANUAL,
                        sourcePackage = "com.expensemanager.upi",
                        eventFingerprint = "manual_${entity.id}",
                        eventTimestamp = timestampMillis,
                        matchingConfidence = 1.0f,
                        isResolved = true
                    )
                )
            } else {
                repository.saveTransactionAdjustingBalance(entity)
            }

            val splitPaise = IndianCurrencyFormatter.parseRupeesInputToPaise(splitAmountRupees)
            if (splitPersonName.isNotBlank() && splitPaise != null && splitPaise > 0L) {
                repository.upsertSplit(
                    SplitRecordEntity(
                        id = UUID.randomUUID().toString(),
                        transactionId = entity.id,
                        personName = splitPersonName.trim(),
                        direction = SplitDirection.LENT,
                        totalAmountPaise = splitPaise,
                        settledAmountPaise = 0L,
                        accountId = entity.accountId,
                        notes = "Split from ${entity.merchantName}",
                        isSettled = false,
                        createdAt = now,
                        updatedAt = now
                    )
                )
            }

            if (settings.merchantLearningEnabled &&
                categoryId.isNotBlank() &&
                transactionType == TransactionType.EXPENSE
            ) {
                repository.learnMerchantCategory(resolvedMerchant, categoryId)
            }
            onComplete()
        }
    }

    fun updateTransactionCategory(transactionId: String, categoryId: String) {
        viewModelScope.launch {
            val settings = preferencesRepository.currentSettings()
            repository.categorizeTransaction(
                transactionId = transactionId,
                categoryId = categoryId,
                learnMerchantRule = settings.merchantLearningEnabled
            )
        }
    }

    fun deleteTransaction(id: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteTransaction(id)
            onDeleted()
        }
    }

    fun keepBothPossibleDuplicate(transactionId: String) {
        viewModelScope.launch {
            repository.resolvePossibleDuplicateKeepBoth(transactionId)
        }
    }

    fun mergeDuplicate(duplicateId: String, targetId: String, onMerged: () -> Unit) {
        viewModelScope.launch {
            repository.mergeDuplicateIntoTarget(duplicateId, targetId)
            onMerged()
        }
    }

    class Factory(
        private val repository: ExpenseRepository,
        private val preferencesRepository: AppPreferencesRepository,
        private val aiService: KoshAiService? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return TransactionsViewModel(repository, preferencesRepository, aiService) as T
        }
    }
}
