package com.example.domain.formatting

import kotlin.math.abs

object IndianCurrencyFormatter {

    /**
     * Formats integer paise into Indian Rupee format with Indian comma grouping (e.g., ₹1,24,500 or ₹450.50).
     * Uses pure Long arithmetic to avoid floating-point rounding drift.
     */
    fun formatPaise(paise: Long, showPlusSign: Boolean = false, trimZeroDecimals: Boolean = true): String {
        val isNegative = paise < 0L
        val absPaise = abs(paise)
        val rupees = absPaise / 100L
        val remPaise = (absPaise % 100L).toInt()

        val formattedRupees = formatIndianGrouping(rupees)
        val prefix = when {
            isNegative -> "-₹"
            showPlusSign && paise > 0L -> "+₹"
            else -> "₹"
        }

        return if (remPaise == 0 && trimZeroDecimals) {
            "$prefix$formattedRupees"
        } else {
            val dec = remPaise.toString().padStart(2, '0')
            "$prefix$formattedRupees.$dec"
        }
    }

    fun formatIndianGrouping(number: Long): String {
        val digits = abs(number).toString()
        if (digits.length <= 3) return digits

        val lastThree = digits.substring(digits.length - 3)
        val rest = digits.substring(0, digits.length - 3)
        val groupedRest = StringBuilder()
        var count = 0
        for (i in rest.length - 1 downTo 0) {
            groupedRest.append(rest[i])
            count++
            if (count % 2 == 0 && i != 0) {
                groupedRest.append(',')
            }
        }
        return "${groupedRest.reverse()},$lastThree"
    }

    fun parseRupeesInputToPaise(input: String): Long? {
        val cleaned = input.trim()
            .replace("₹", "")
            .replace(",", "")
            .replace(" ", "")
        if (cleaned.isEmpty()) return null
        val dotIndex = cleaned.indexOf('.')
        if (dotIndex == -1) {
            val rupees = cleaned.toLongOrNull() ?: return null
            if (rupees < 0L || rupees > 10_000_000_000L) return null
            return rupees * 100L
        }
        val intPartStr = cleaned.substring(0, dotIndex).ifEmpty { "0" }
        val fracPartStr = cleaned.substring(dotIndex + 1)
        if (fracPartStr.length > 2 || !fracPartStr.all { it.isDigit() }) return null
        val rupees = intPartStr.toLongOrNull() ?: return null
        if (rupees < 0L || rupees > 10_000_000_000L) return null
        val paddedFrac = fracPartStr.padEnd(2, '0')
        val paisePart = paddedFrac.toLongOrNull() ?: return null
        return rupees * 100L + paisePart
    }

    fun paiseToEditableRupees(paise: Long): String {
        val absPaise = abs(paise)
        val rupees = absPaise / 100L
        val rem = (absPaise % 100L).toInt()
        return if (rem == 0) rupees.toString() else "$rupees.${rem.toString().padStart(2, '0')}"
    }
}
