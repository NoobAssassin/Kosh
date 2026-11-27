package com.example.ui.accounts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.InvestmentEntity
import com.example.data.entities.LoanLiabilityEntity
import com.example.data.entities.SavingsGoalEntity
import com.example.data.entities.SplitRecordEntity
import com.example.data.entities.TransactionEntity
import com.example.data.repositories.ExpenseRepository
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.BankAccountType
import com.example.domain.models.LoanType
import com.example.domain.models.NetWorthSummary
import com.example.domain.models.SplitDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class AccountsUiState(
    val accounts: List<AccountAliasEntity> = emptyList(),
    val loans: List<LoanLiabilityEntity> = emptyList(),
    val totalLiquidBalancePaise: Long = 0L,
    val totalPositiveBalancePaise: Long = 0L,
    val netWorth: NetWorthSummary = NetWorthSummary(),
    val recentTransfers: List<TransactionEntity> = emptyList(),
    val totalTransferredThisMonthPaise: Long = 0L
)

class AccountsViewModel(
    private val repository: ExpenseRepository
) : ViewModel() {

    val uiState: StateFlow<AccountsUiState> = combine(
        repository.observeAccountAliases(),
        repository.observeAllTransactions(),
        repository.observeLoans(),
        repository.observeInvestments(),
        repository.observeSavingsGoals(),
        repository.observeSplits()
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val accounts = values[0] as List<AccountAliasEntity>
        @Suppress("UNCHECKED_CAST")
        val allTxs = values[1] as List<TransactionEntity>
        @Suppress("UNCHECKED_CAST")
        val loans = values[2] as List<LoanLiabilityEntity>
        @Suppress("UNCHECKED_CAST")
        val investments = values[3] as List<InvestmentEntity>
        @Suppress("UNCHECKED_CAST")
        val savingsGoals = values[4] as List<SavingsGoalEntity>
        @Suppress("UNCHECKED_CAST")
        val splits = values[5] as List<SplitRecordEntity>

        val transfers = allTxs.filter {
            it.transactionType == TransactionType.TRANSFER && it.status == TransactionStatus.SUCCESS
        }
        val nonCardAccounts = accounts.filter { it.accountType != BankAccountType.CREDIT_CARD }
        val cardAccounts = accounts.filter { it.accountType == BankAccountType.CREDIT_CARD }

        val totalLiquid = nonCardAccounts.sumOf { it.currentBalancePaise } +
            cardAccounts.filter { it.currentBalancePaise > 0L }.sumOf { it.currentBalancePaise }
        val totalPositive = accounts.filter { it.currentBalancePaise > 0L }.sumOf { it.currentBalancePaise }

        val cardDebtPaise = cardAccounts.filter { it.currentBalancePaise < 0L }.sumOf { -it.currentBalancePaise }
        val loanDebtPaise = loans.filter { it.isActive }.sumOf { it.outstandingPaise.coerceAtLeast(0L) }
        val borrowedSplitPaise = splits.filter { !it.isSettled && it.direction == SplitDirection.BORROWED }
            .sumOf { (it.totalAmountPaise - it.settledAmountPaise).coerceAtLeast(0L) }
        val lentSplitPaise = splits.filter { !it.isSettled && it.direction == SplitDirection.LENT }
            .sumOf { (it.totalAmountPaise - it.settledAmountPaise).coerceAtLeast(0L) }

        val netWorth = NetWorthSummary(
            bankBalancesPaise = totalLiquid,
            investmentsValuePaise = investments.sumOf { it.currentValuePaise.coerceAtLeast(0L) },
            savingsCorpusPaise = savingsGoals.sumOf { it.savedPaise.coerceAtLeast(0L) },
            receivablesPaise = lentSplitPaise,
            liabilitiesPaise = loanDebtPaise + cardDebtPaise + borrowedSplitPaise
        )

        val calNow = java.time.LocalDate.now()
        val monthStart = calNow.withDayOfMonth(1)
            .atStartOfDay(java.time.ZoneId.systemDefault())
            .toInstant().toEpochMilli()
        val monthlyTransferred = transfers
            .filter { it.timestamp >= monthStart }
            .sumOf { it.amountPaise }

        AccountsUiState(
            accounts = accounts,
            loans = loans,
            totalLiquidBalancePaise = totalLiquid,
            totalPositiveBalancePaise = totalPositive,
            netWorth = netWorth,
            recentTransfers = transfers.take(15),
            totalTransferredThisMonthPaise = monthlyTransferred
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = AccountsUiState()
    )

    fun saveAccount(
        existingId: String?,
        displayName: String,
        bankName: String,
        suffix: String,
        accountType: BankAccountType,
        balanceRupeesInput: String,
        colorHex: Long,
        isDefault: Boolean,
        creditLimitRupeesInput: String = "",
        billingDayInput: String = "",
        dueDayInput: String = ""
    ) {
        val cleanName = displayName.trim()
        if (cleanName.isBlank()) return
        val balancePaise = if (balanceRupeesInput.isBlank()) {
            0L
        } else {
            IndianCurrencyFormatter.parseRupeesInputToPaise(balanceRupeesInput) ?: 0L
        }
        val creditLimitPaise = if (accountType == BankAccountType.CREDIT_CARD && creditLimitRupeesInput.isNotBlank()) {
            (IndianCurrencyFormatter.parseRupeesInputToPaise(creditLimitRupeesInput) ?: 0L).coerceAtLeast(0L)
        } else 0L
        val billingDay = billingDayInput.toIntOrNull()?.takeIf { it in 1..31 }
        val dueDay = dueDayInput.toIntOrNull()?.takeIf { it in 1..31 }

        val cleanSuffix = suffix.filter { it.isDigit() }.takeLast(4).ifBlank { null }
        val cleanBank = bankName.trim().ifBlank { cleanName.substringBefore(" ").ifBlank { "Bank" } }

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = existingId?.let { repository.getAccountAliasById(it) }
            val id = existing?.id ?: UUID.randomUUID().toString()
            val entity = AccountAliasEntity(
                id = id,
                displayName = cleanName,
                bankName = cleanBank,
                maskedAccountSuffix = cleanSuffix,
                accountType = accountType,
                currentBalancePaise = balancePaise,
                creditLimitPaise = creditLimitPaise,
                billingDayOfMonth = if (accountType == BankAccountType.CREDIT_CARD) billingDay else null,
                dueDayOfMonth = if (accountType == BankAccountType.CREDIT_CARD) dueDay else null,
                isDefault = isDefault,
                colorHex = colorHex,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            repository.upsertAccountAlias(entity)
            if (isDefault) {
                repository.setDefaultAccount(id)
            }
        }
    }

    fun updateBalance(accountId: String, newBalanceRupees: String) {
        val paise = IndianCurrencyFormatter.parseRupeesInputToPaise(newBalanceRupees) ?: return
        viewModelScope.launch {
            repository.setAccountBalance(accountId, paise)
        }
    }

    fun setDefaultAccount(accountId: String) {
        viewModelScope.launch {
            repository.setDefaultAccount(accountId)
        }
    }

    fun deleteAccount(accountId: String) {
        viewModelScope.launch {
            repository.deleteAccountAlias(accountId)
        }
    }

    fun recordTransfer(
        fromAccountId: String,
        toAccountId: String,
        amountRupeesInput: String,
        notes: String
    ) {
        val paise = IndianCurrencyFormatter.parseRupeesInputToPaise(amountRupeesInput) ?: return
        if (paise <= 0L || fromAccountId == toAccountId) return
        viewModelScope.launch {
            repository.recordSelfTransfer(
                fromAccountId = fromAccountId,
                toAccountId = toAccountId,
                amountPaise = paise,
                notes = notes
            )
        }
    }

    fun payCreditCardBill(
        fromAccountId: String,
        cardAccountId: String,
        amountRupeesInput: String,
        notes: String
    ) {
        val paise = IndianCurrencyFormatter.parseRupeesInputToPaise(amountRupeesInput) ?: return
        if (paise <= 0L || fromAccountId == cardAccountId) return
        viewModelScope.launch {
            repository.payCreditCardBill(
                fromAccountId = fromAccountId,
                cardAccountId = cardAccountId,
                amountPaise = paise,
                notes = notes
            )
        }
    }

    fun saveLoan(
        existingId: String?,
        name: String,
        lenderName: String,
        type: LoanType,
        principalRupees: String,
        outstandingRupees: String,
        emiRupees: String,
        interestRateInput: String,
        linkedAccountId: String?,
        notes: String
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        val principal = (IndianCurrencyFormatter.parseRupeesInputToPaise(principalRupees) ?: 0L).coerceAtLeast(0L)
        val outstanding = (IndianCurrencyFormatter.parseRupeesInputToPaise(outstandingRupees) ?: principal).coerceAtLeast(0L)
        val emi = (IndianCurrencyFormatter.parseRupeesInputToPaise(emiRupees) ?: 0L).coerceAtLeast(0L)
        val rate = interestRateInput.trim().toFloatOrNull()?.coerceIn(0f, 99f) ?: 0f

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = existingId?.let { repository.getLoanById(it) }
            val nextDue = if (emi > 0L) {
                existing?.nextDueDate ?: (now + 30L * 24 * 60 * 60 * 1000L)
            } else {
                existing?.nextDueDate
            }
            val entity = LoanLiabilityEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                name = cleanName,
                lenderName = lenderName.trim().ifBlank { "Bank" },
                type = type,
                principalPaise = principal.coerceAtLeast(outstanding),
                outstandingPaise = outstanding,
                emiPaise = emi,
                interestRatePercent = rate,
                nextDueDate = nextDue,
                linkedAccountId = linkedAccountId,
                notes = notes.trim().ifBlank { null },
                isActive = outstanding > 0L,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            repository.upsertLoan(entity)
        }
    }

    fun payLoanEmi(
        loanId: String,
        amountRupees: String,
        accountId: String?,
        notes: String
    ) {
        val paise = IndianCurrencyFormatter.parseRupeesInputToPaise(amountRupees) ?: return
        if (paise <= 0L) return
        viewModelScope.launch {
            repository.recordLoanEmiPayment(
                loanId = loanId,
                amountPaise = paise,
                accountId = accountId,
                notes = notes
            )
        }
    }

    fun deleteLoan(loanId: String) {
        viewModelScope.launch {
            repository.deleteLoan(loanId)
        }
    }

    class Factory(private val repository: ExpenseRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AccountsViewModel(repository) as T
        }
    }
}
