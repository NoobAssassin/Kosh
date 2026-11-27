package com.example.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.AppSettingsState
import com.example.data.repositories.ExpenseRepository
import com.example.detection.notifications.UpiNotificationListenerService
import com.example.domain.export.CsvExporter
import com.example.domain.models.ThemeMode
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: AppSettingsState = AppSettingsState(),
    val detectedTransactionCount: Int = 0,
    val unresolvedEventCount: Int = 0,
    val isListenerServiceConnected: Boolean = false
)

class SettingsViewModel(
    private val repository: ExpenseRepository,
    private val preferencesRepository: AppPreferencesRepository
) : ViewModel() {

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.settingsFlow,
        repository.observeTransactionCount(),
        repository.observeUnresolvedEventCount(),
        UpiNotificationListenerService.isListenerConnected
    ) { settings, txCount, unresolvedCount, listenerConnected ->
        SettingsUiState(
            settings = settings,
            detectedTransactionCount = txCount,
            unresolvedEventCount = unresolvedCount,
            isListenerServiceConnected = listenerConnected
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = SettingsUiState()
    )

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferencesRepository.setThemeMode(mode) }
    }

    fun setUseDynamicColor(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setUseDynamicColor(enabled) }
    }

    fun setOnboardingCompleted(completed: Boolean) {
        viewModelScope.launch { preferencesRepository.setOnboardingCompleted(completed) }
    }

    fun togglePaymentApp(packageName: String, enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.togglePaymentApp(packageName, enabled) }
    }

    fun toggleSmsApp(packageName: String, enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.toggleSmsApp(packageName, enabled) }
    }

    fun setSmsDetectionEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setSmsDetectionEnabled(enabled) }
    }

    fun setMerchantLearningEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setMerchantLearningEnabled(enabled) }
    }

    fun setCategorizationNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setCategorizationNotificationsEnabled(enabled) }
    }

    fun setBudgetWarningNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBudgetWarningNotificationsEnabled(enabled) }
    }

    fun setRecurringRemindersEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setRecurringReminderNotificationsEnabled(enabled) }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch { preferencesRepository.setBiometricLockEnabled(enabled) }
    }

    suspend fun generateCsvExport(): String {
        val txs = repository.getAllTransactionsOnce()
        val cats = repository.getAllCategoriesOnce().associateBy { it.id }
        return CsvExporter.exportTransactionsToCsv(txs, cats)
    }

    class Factory(
        private val repository: ExpenseRepository,
        private val preferencesRepository: AppPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(repository, preferencesRepository) as T
        }
    }
}
