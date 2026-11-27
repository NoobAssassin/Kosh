package com.example.detection.paymentparsers

object AmountParser {

    // Matches ₹450, ₹ 1,24,500.50, Rs. 450, Rs 1,200.00, INR 999.75
    private val currencyRegex = Regex(
        pattern = "(?:₹|rs\\.?|inr)\\s*([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)",
        option = RegexOption.IGNORE_CASE
    )

    // Matches trailing currency like "450.00 INR" or "1,250 Rs"
    private val trailingCurrencyRegex = Regex(
        pattern = "\\b([0-9]{1,3}(?:,[0-9]{2,3})*(?:\\.[0-9]{1,2})?|[0-9]+(?:\\.[0-9]{1,2})?)\\s*(?:rs\\.?|inr)\\b",
        option = RegexOption.IGNORE_CASE
    )

    fun extractAmountPaise(text: String): Long? {
        if (text.isBlank()) return null

        val match = currencyRegex.find(text) ?: trailingCurrencyRegex.find(text) ?: return null
        val rawNumber = match.groupValues[1].replace(",", "").trim()
        return parseDecimalStringToPaise(rawNumber)
    }

    fun parseDecimalStringToPaise(rawNumber: String): Long? {
        if (rawNumber.isBlank()) return null
        val dotIndex = rawNumber.indexOf('.')
        val paise = if (dotIndex == -1) {
            val rupees = rawNumber.toLongOrNull() ?: return null
            if (rupees <= 0L || rupees > 100_000_000L) return null
            rupees * 100L
        } else {
            val rupeesStr = rawNumber.substring(0, dotIndex)
            val fracStr = rawNumber.substring(dotIndex + 1)
            if (fracStr.length > 2 || !fracStr.all { it.isDigit() }) return null
            val rupees = if (rupeesStr.isEmpty()) 0L else (rupeesStr.toLongOrNull() ?: return null)
            val paisePart = fracStr.padEnd(2, '0').toLongOrNull() ?: return null
            val total = rupees * 100L + paisePart
            if (total <= 0L || rupees > 100_000_000L) return null
            total
        }
        return paise
    }
}
