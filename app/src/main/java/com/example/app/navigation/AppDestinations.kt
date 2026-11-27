package com.example.app.navigation

import kotlinx.serialization.Serializable

sealed interface AppRoute {
    @Serializable data object Home : AppRoute
    @Serializable data object Transactions : AppRoute
    @Serializable data object Investments : AppRoute
    @Serializable data object Savings : AppRoute
    @Serializable data object Insights : AppRoute
    @Serializable data object Settings : AppRoute
    @Serializable data object Accounts : AppRoute

    @Serializable data class TransactionDetail(val transactionId: String) : AppRoute
    @Serializable data class AddEditTransaction(val transactionId: String? = null) : AppRoute
    @Serializable data object Categories : AppRoute
    @Serializable data object Merchants : AppRoute
    @Serializable data object Budgets : AppRoute
    @Serializable data object RecurringExpenses : AppRoute
    @Serializable data object BackupRestore : AppRoute
    @Serializable data object DetectionSettings : AppRoute
    @Serializable data object Onboarding : AppRoute
    @Serializable data object PrivacyPolicy : AppRoute
    @Serializable data object Splits : AppRoute
    @Serializable data object StatementImport : AppRoute
}
