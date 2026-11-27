package com.example.ui.transactions

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.entities.AccountAliasEntity
import com.example.data.repositories.ExpenseRepository
import com.example.domain.importers.ImportedStatementRow
import com.example.domain.importers.StatementImporter
import com.example.widget.KoshSummaryWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class StatementImportUiState(
    val accounts: List<AccountAliasEntity> = emptyList(),
    val selectedAccountId: String? = null,
    val rows: List<ImportedStatementRow> = emptyList(),
    val skippedLines: Int = 0,
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val importedCount: Int? = null
) {
    val selectedCount: Int get() = rows.count { it.selected }
    val duplicateCount: Int get() = rows.count { it.isDuplicate }
}

class StatementImportViewModel(
    private val repository: ExpenseRepository,
    private val statementImporter: StatementImporter
) : ViewModel() {

    private val internalState = MutableStateFlow(StatementImportUiState())

    val uiState: StateFlow<StatementImportUiState> = combine(
        repository.observeAccountAliases(),
        internalState
    ) { accounts, state ->
        val defaultAccId = state.selectedAccountId
            ?: accounts.firstOrNull { it.isDefault }?.id
            ?: accounts.firstOrNull()?.id
        state.copy(
            accounts = accounts,
            selectedAccountId = defaultAccId
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StatementImportUiState()
    )

    fun selectAccount(accountId: String?) {
        internalState.value = internalState.value.copy(selectedAccountId = accountId)
    }

    fun loadCsvFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            internalState.value = internalState.value.copy(
                isLoading = true,
                errorMessage = null,
                statusMessage = null,
                importedCount = null
            )
            try {
                val csvText = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                }
                if (csvText.isNullOrBlank()) {
                    internalState.value = internalState.value.copy(
                        isLoading = false,
                        errorMessage = "Selected file is empty or unreadable."
                    )
                    return@launch
                }
                val preview = withContext(Dispatchers.Default) {
                    val existing = repository.getAllTransactionsOnce()
                    val categories = repository.getAllCategoriesOnce()
                    val merchants = repository.getAllMerchantsOnce()
                    statementImporter.parseCsv(csvText, existing, categories, merchants)
                }
                internalState.value = internalState.value.copy(
                    isLoading = false,
                    rows = preview.rows,
                    skippedLines = preview.skippedLines,
                    statusMessage = if (preview.rows.isEmpty()) {
                        "No valid bank rows recognized in this CSV."
                    } else {
                        "Parsed ${preview.rows.size} rows (${preview.duplicateCount} likely duplicates deselected)."
                    }
                )
            } catch (e: Exception) {
                internalState.value = internalState.value.copy(
                    isLoading = false,
                    errorMessage = e.message ?: "Failed to read CSV file."
                )
            }
        }
    }

    fun toggleRowSelection(rowId: String) {
        val updated = internalState.value.rows.map { row ->
            if (row.id == rowId) row.copy(selected = !row.selected) else row
        }
        internalState.value = internalState.value.copy(rows = updated)
    }

    fun importSelected(context: Context) {
        val current = uiState.value
        val toImport = current.rows.filter { it.selected }
        if (toImport.isEmpty()) return

        val account = current.accounts.firstOrNull { it.id == current.selectedAccountId }
        viewModelScope.launch {
            internalState.value = internalState.value.copy(isLoading = true, errorMessage = null)
            val entities = statementImporter.toEntities(toImport, account)
            entities.forEach { tx ->
                repository.saveTransactionAdjustingBalance(tx)
            }
            KoshSummaryWidgetProvider.requestUpdate(context)
            internalState.value = internalState.value.copy(
                isLoading = false,
                rows = emptyList(),
                importedCount = entities.size,
                statusMessage = "Imported ${entities.size} transactions successfully."
            )
        }
    }

    class Factory(
        private val repository: ExpenseRepository,
        private val statementImporter: StatementImporter
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return StatementImportViewModel(repository, statementImporter) as T
        }
    }
}
