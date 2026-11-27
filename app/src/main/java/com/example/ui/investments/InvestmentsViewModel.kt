package com.example.ui.investments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.InvestmentEntity
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repositories.ExpenseRepository
import com.example.domain.analytics.AssetAllocationSlice
import com.example.domain.analytics.InvestmentMath
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.InvestmentBreakdownItem
import com.example.domain.models.InvestmentFrequency
import com.example.domain.models.InvestmentType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.UUID

data class InvestmentsUiState(
    val investments: List<InvestmentEntity> = emptyList(),
    val filteredInvestments: List<InvestmentEntity> = emptyList(),
    val selectedTypeFilter: InvestmentType? = null,
    val totalInvestedPaise: Long = 0L,
    val totalCurrentValuePaise: Long = 0L,
    val netGainPaise: Long = 0L,
    val returnPercent: Float = 0f,
    val portfolioCagrPercent: Double? = null,
    val monthlyCommitmentPaise: Long = 0L,
    val breakdownByType: List<InvestmentBreakdownItem> = emptyList(),
    val allocationComparison: List<AssetAllocationSlice> = emptyList(),
    val targetAllocations: Map<InvestmentType, Float> = emptyMap(),
    val accounts: List<AccountAliasEntity> = emptyList()
)

class InvestmentsViewModel(
    private val repository: ExpenseRepository,
    private val preferencesRepository: AppPreferencesRepository
) : ViewModel() {

    private val typeFilter = MutableStateFlow<InvestmentType?>(null)

    private val typeColors = mapOf(
        InvestmentType.LIC to 0xFF0D9488L,
        InvestmentType.SIP to 0xFF4F46E5L,
        InvestmentType.MUTUAL_FUND to 0xFF7C3AEDL,
        InvestmentType.PPF to 0xFF059669L,
        InvestmentType.NPS to 0xFF0284C7L,
        InvestmentType.FD to 0xFFD97706L,
        InvestmentType.STOCKS to 0xFF2563EBL,
        InvestmentType.GOLD to 0xFFCA8A04L,
        InvestmentType.OTHER to 0xFF64748BL
    )

    val uiState: StateFlow<InvestmentsUiState> = combine(
        repository.observeInvestments(),
        repository.observeAccountAliases(),
        preferencesRepository.settingsFlow,
        typeFilter
    ) { allInvestments, accounts, settings, filter ->
        val filtered = if (filter == null) allInvestments else allInvestments.filter { it.type == filter }
        val totalInvested = allInvestments.sumOf { it.investedPaise }
        val totalCurrent = allInvestments.sumOf { it.currentValuePaise }
        val netGain = totalCurrent - totalInvested
        val returnPct = if (totalInvested > 0L) (netGain * 100f / totalInvested.toFloat()) else 0f
        val portfolioCagr = InvestmentMath.portfolioWeightedCagrPercent(allInvestments)
        val targets = InvestmentMath.decodeTargets(settings.investmentTargetsJson)
        val comparison = InvestmentMath.buildAssetAllocationComparison(allInvestments, targets)

        val monthlyCommitment = allInvestments.filter { it.isActive && it.installmentPaise > 0L }.sumOf { inv ->
            when (inv.frequency) {
                InvestmentFrequency.MONTHLY -> inv.installmentPaise
                InvestmentFrequency.QUARTERLY -> inv.installmentPaise / 3L
                InvestmentFrequency.HALF_YEARLY -> inv.installmentPaise / 6L
                InvestmentFrequency.YEARLY -> inv.installmentPaise / 12L
                InvestmentFrequency.ONE_TIME -> 0L
            }
        }

        val breakdown = allInvestments
            .groupBy { it.type }
            .map { (type, list) ->
                InvestmentBreakdownItem(
                    type = type,
                    label = type.label,
                    colorHex = typeColors[type] ?: 0xFF64748BL,
                    investedPaise = list.sumOf { it.investedPaise },
                    currentValuePaise = list.sumOf { it.currentValuePaise },
                    count = list.size
                )
            }
            .sortedByDescending { it.currentValuePaise }

        InvestmentsUiState(
            investments = allInvestments,
            filteredInvestments = filtered,
            selectedTypeFilter = filter,
            totalInvestedPaise = totalInvested,
            totalCurrentValuePaise = totalCurrent,
            netGainPaise = netGain,
            returnPercent = returnPct,
            portfolioCagrPercent = portfolioCagr,
            monthlyCommitmentPaise = monthlyCommitment,
            breakdownByType = breakdown,
            allocationComparison = comparison,
            targetAllocations = targets,
            accounts = accounts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = InvestmentsUiState()
    )

    fun setTypeFilter(type: InvestmentType?) {
        typeFilter.value = type
    }

    fun saveTargetAllocations(targets: Map<InvestmentType, Float>) {
        viewModelScope.launch {
            val encoded = InvestmentMath.encodeTargets(targets)
            preferencesRepository.setInvestmentTargetsJson(encoded)
        }
    }

    fun saveInvestment(
        existingId: String?,
        name: String,
        type: InvestmentType,
        investedRupees: String,
        currentValueRupees: String,
        installmentRupees: String,
        frequency: InvestmentFrequency,
        accountId: String?,
        folioOrPolicyNumber: String,
        notes: String
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) return
        val invested = IndianCurrencyFormatter.parseRupeesInputToPaise(investedRupees) ?: 0L
        val current = if (currentValueRupees.isBlank()) invested else {
            IndianCurrencyFormatter.parseRupeesInputToPaise(currentValueRupees) ?: invested
        }
        val installment = IndianCurrencyFormatter.parseRupeesInputToPaise(installmentRupees) ?: 0L

        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val existing = existingId?.let { repository.getInvestmentById(it) }
            val defaultDue = if (installment > 0L && frequency != InvestmentFrequency.ONE_TIME) {
                existing?.nextDueDate ?: (now + 30L * 24 * 60 * 60 * 1000L)
            } else {
                existing?.nextDueDate
            }

            val entity = InvestmentEntity(
                id = existing?.id ?: UUID.randomUUID().toString(),
                name = cleanName,
                type = type,
                investedPaise = invested.coerceAtLeast(0L),
                currentValuePaise = current.coerceAtLeast(0L),
                installmentPaise = installment.coerceAtLeast(0L),
                frequency = frequency,
                nextDueDate = defaultDue,
                accountId = accountId,
                folioOrPolicyNumber = folioOrPolicyNumber.trim().ifBlank { null },
                notes = notes.trim().ifBlank { null },
                isActive = existing?.isActive ?: true,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            repository.upsertInvestment(entity)
        }
    }

    fun payInstallment(
        investmentId: String,
        amountRupees: String,
        accountId: String?,
        notes: String
    ) {
        val amountPaise = IndianCurrencyFormatter.parseRupeesInputToPaise(amountRupees) ?: return
        if (amountPaise <= 0L) return
        viewModelScope.launch {
            repository.recordInvestmentInstallment(
                investmentId = investmentId,
                amountPaise = amountPaise,
                currentValueIncreasePaise = amountPaise,
                accountId = accountId,
                notes = notes
            )
        }
    }

    fun updateCurrentValue(investmentId: String, newValueRupees: String) {
        val newValuePaise = IndianCurrencyFormatter.parseRupeesInputToPaise(newValueRupees) ?: return
        if (newValuePaise < 0L) return
        viewModelScope.launch {
            val existing = repository.getInvestmentById(investmentId) ?: return@launch
            repository.upsertInvestment(
                existing.copy(
                    currentValuePaise = newValuePaise,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }
    }

    fun deleteInvestment(id: String) {
        viewModelScope.launch {
            repository.deleteInvestment(id)
        }
    }

    class Factory(
        private val repository: ExpenseRepository,
        private val preferencesRepository: AppPreferencesRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return InvestmentsViewModel(repository, preferencesRepository) as T
        }
    }
}
