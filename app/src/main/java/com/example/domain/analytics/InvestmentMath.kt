package com.example.domain.analytics

import com.example.data.entities.InvestmentEntity
import com.example.domain.models.InvestmentType
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.pow

@Serializable
data class TargetAllocationMap(
    val targets: Map<String, Float> = defaultTargetPercentages().mapKeys { it.key.name }
) {
    companion object {
        fun defaultTargetPercentages(): Map<InvestmentType, Float> = mapOf(
            InvestmentType.SIP to 40f,
            InvestmentType.MUTUAL_FUND to 15f,
            InvestmentType.STOCKS to 15f,
            InvestmentType.PPF to 10f,
            InvestmentType.FD to 10f,
            InvestmentType.GOLD to 5f,
            InvestmentType.LIC to 5f
        )
    }
}

data class AssetAllocationSlice(
    val type: InvestmentType,
    val actualPercent: Float,
    val targetPercent: Float,
    val actualValuePaise: Long
) {
    val deltaPercent: Float get() = actualPercent - targetPercent
}

object InvestmentMath {

    private val json = Json { ignoreUnknownKeys = true }

    /**
     * Computes annualized return (CAGR approximation) from createdAt to nowMillis.
     * Returns null if holding period is < 15 days or investedPaise <= 0.
     */
    fun calculateCagrPercent(
        investment: InvestmentEntity,
        nowMillis: Long = System.currentTimeMillis()
    ): Double? {
        if (investment.investedPaise <= 0L || investment.currentValuePaise <= 0L) return null
        val elapsedDays = ((nowMillis - investment.createdAt).coerceAtLeast(0L)) / (24.0 * 60.0 * 60.0 * 1000.0)
        if (elapsedDays < 15.0) return null
        val years = (elapsedDays / 365.25).coerceAtLeast(0.05)
        val ratio = investment.currentValuePaise.toDouble() / investment.investedPaise.toDouble()
        val cagr = (ratio.pow(1.0 / years) - 1.0) * 100.0
        return cagr.coerceIn(-99.9, 999.0)
    }

    fun portfolioWeightedCagrPercent(
        investments: List<InvestmentEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): Double? {
        var weightedSum = 0.0
        var totalWeight = 0.0
        for (inv in investments) {
            val cagr = calculateCagrPercent(inv, nowMillis) ?: continue
            val w = inv.investedPaise.toDouble()
            weightedSum += cagr * w
            totalWeight += w
        }
        return if (totalWeight > 0.0) weightedSum / totalWeight else null
    }

    fun decodeTargets(rawJson: String): Map<InvestmentType, Float> {
        if (rawJson.isBlank()) return TargetAllocationMap.defaultTargetPercentages()
        return runCatching {
            val parsed = json.decodeFromString<TargetAllocationMap>(rawJson)
            InvestmentType.entries.associateWith { type ->
                parsed.targets[type.name] ?: 0f
            }
        }.getOrDefault(TargetAllocationMap.defaultTargetPercentages())
    }

    fun encodeTargets(targets: Map<InvestmentType, Float>): String {
        return json.encodeToString(TargetAllocationMap(targets.mapKeys { it.key.name }))
    }

    fun buildAssetAllocationComparison(
        investments: List<InvestmentEntity>,
        targets: Map<InvestmentType, Float>
    ): List<AssetAllocationSlice> {
        val totalValue = investments.sumOf { it.currentValuePaise.coerceAtLeast(0L) }
        return InvestmentType.entries.mapNotNull { type ->
            val value = investments.filter { it.type == type }.sumOf { it.currentValuePaise.coerceAtLeast(0L) }
            val actualPct = if (totalValue > 0L) (value * 100f) / totalValue.toFloat() else 0f
            val targetPct = targets[type] ?: 0f
            if (value > 0L || targetPct > 0f) {
                AssetAllocationSlice(
                    type = type,
                    actualPercent = actualPct,
                    targetPercent = targetPct,
                    actualValuePaise = value
                )
            } else null
        }
    }
}
