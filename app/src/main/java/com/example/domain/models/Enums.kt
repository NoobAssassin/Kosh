package com.example.domain.models

import kotlinx.serialization.Serializable

@Serializable
enum class TransactionDirection {
    DEBIT,
    CREDIT
}

@Serializable
enum class TransactionType {
    EXPENSE,
    INCOME,
    TRANSFER,
    REFUND,
    REVERSAL,
    INVESTMENT,
    SAVINGS
}

@Serializable
enum class BankAccountType(val label: String) {
    SAVINGS("Savings"),
    CURRENT("Current"),
    SALARY("Salary"),
    WALLET("UPI Wallet"),
    CREDIT_CARD("RuPay Credit")
}

@Serializable
enum class InvestmentType(val label: String) {
    LIC("LIC"),
    SIP("SIP"),
    MUTUAL_FUND("Mutual Fund"),
    PPF("PPF"),
    NPS("NPS"),
    FD("Fixed Deposit"),
    STOCKS("Stocks"),
    GOLD("Gold / SGB"),
    OTHER("Other")
}

@Serializable
enum class InvestmentFrequency(val label: String) {
    MONTHLY("Monthly"),
    QUARTERLY("Quarterly"),
    HALF_YEARLY("Half-Yearly"),
    YEARLY("Yearly"),
    ONE_TIME("One-Time")
}

@Serializable
enum class TransactionStatus {
    SUCCESS,
    PENDING,
    FAILED,
    REFUNDED,
    REVERSED,
    UNKNOWN
}

@Serializable
enum class CategoryType {
    EXPENSE,
    INCOME
}

@Serializable
enum class DetectionSource {
    UPI_NOTIFICATION,
    SMS_NOTIFICATION,
    MANUAL
}

@Serializable
enum class MatchRule {
    EXACT,
    CONTAINS,
    PREFIX
}

@Serializable
enum class RecurrenceFrequency {
    WEEKLY,
    MONTHLY,
    YEARLY,
    CUSTOM_DAYS
}

@Serializable
enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

@Serializable
enum class BackupStatus {
    SUCCESS,
    FAILED,
    PENDING,
    RESTORED
}

@Serializable
enum class DeduplicationConfidence {
    EXACT,
    HIGH,
    MEDIUM,
    LOW,
    NONE
}

@Serializable
enum class BudgetBucket(val label: String, val idealPercent: Float) {
    NEEDS("Needs", 50f),
    WANTS("Wants", 30f),
    SAVINGS_INVESTING("Future", 20f)
}

@Serializable
enum class SplitDirection(val label: String) {
    LENT("Owed to You"),
    BORROWED("You Owe")
}

@Serializable
enum class LoanType(val label: String) {
    HOME_LOAN("Home Loan"),
    CAR_LOAN("Car / Auto Loan"),
    PERSONAL_LOAN("Personal Loan"),
    EDUCATION_LOAN("Education Loan"),
    CREDIT_CARD_EMI("Card EMI"),
    BNPL("BNPL"),
    OTHER("Other Loan")
}
