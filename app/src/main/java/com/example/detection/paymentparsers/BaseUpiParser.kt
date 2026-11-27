package com.example.detection.paymentparsers

import com.example.domain.models.DetectionSource
import com.example.domain.models.ParsedTransaction
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import java.security.MessageDigest

object BaseUpiParser {

    private val noiseKeywords = listOf(
        "otp", "one time password", "verification code", "do not share",
        "cashback offer", "scratch card", "win up to", "invite friends",
        "refer and earn", "pre-approved", "loan offer", "credit score",
        "update your app", "kyc pending", "kyc expiring", "promo",
        "flat 50%", "flat 20%", "limited time offer", "apply now",
        "reward unlocked", "jackpot", "spin & win", "spin and win",
        "coins expired", "burn cred coins", "mint rate"
    )

    private val failedKeywords = listOf(
        "payment failed", "failed", "declined", "unsuccessful",
        "could not be completed", "transaction failed", "timed out"
    )

    private val pendingKeywords = listOf(
        "payment pending", "pending", "processing", "awaiting confirmation",
        "in progress", "initiated"
    )

    private val refundKeywords = listOf(
        "refunded", "refund", "cashback credited"
    )

    private val reversalKeywords = listOf(
        "reversed", "reversal", "chargeback"
    )

    private val debitKeywords = listOf(
        "paid", "sent", "debited", "payment successful", "paid to",
        "sent to", "spent", "transferred to", "money sent", "you paid",
        "bill payment", "card bill paid"
    )

    private val creditKeywords = listOf(
        "received", "credited", "money received", "paid you",
        "sent you", "deposited", "received from"
    )

    private val referenceRegex = Regex(
        pattern = "(?:utr|rrn|upi\\s*ref(?:erence)?(?:\\s*no\\.?)?|ref(?:erence)?(?:\\s*no\\.?)?|txn\\s*id|transaction\\s*id)\\s*[:#-]?\\s*([A-Za-z0-9]{8,24})",
        option = RegexOption.IGNORE_CASE
    )

    private val numericUtrRegex = Regex("\\b([0-9]{12})\\b")

    private val toMerchantRegex = Regex(
        pattern = "(?:paid\\s+to|sent\\s+to|to|at)\\s+([A-Za-z0-9 .&'_-]{2,45}?)(?:\\s+(?:via|using|on|from|ref|utr|upi|successful|is|\\.|\\|)|$)",
        option = RegexOption.IGNORE_CASE
    )

    private val fromMerchantRegex = Regex(
        pattern = "(?:received\\s+from|from)\\s+([A-Za-z0-9 .&'_-]{2,45}?)(?:\\s+(?:via|using|on|in|ref|utr|upi|\\.|\\|)|$)",
        option = RegexOption.IGNORE_CASE
    )

    private val paidYouRegex = Regex(
        pattern = "^([A-Za-z0-9 .&'_-]{2,45}?)\\s+(?:paid\\s+you|sent\\s+you)",
        option = RegexOption.IGNORE_CASE
    )

    private val youPaidPrefixRegex = Regex(
        pattern = "(?:you\\s+paid|paid)\\s+(?:₹|rs\\.?|inr)\\s*[0-9,.]+\\s+(?:to\\s+)?([A-Za-z0-9 .&'_-]{2,45}?)(?:\\s+(?:via|using|on|ref|utr|\\.|\\|)|$)",
        option = RegexOption.IGNORE_CASE
    )

    private val accountMaskRegex = Regex(
        pattern = "(?:a/c|acct|account|card)\\s*(?:no\\.?\\s*)?(?:xx+|\\*+|ending\\s+)?([0-9]{3,4})",
        option = RegexOption.IGNORE_CASE
    )

    private val bankNameRegex = Regex(
        pattern = "(?<![A-Z])(HDFC|SBI|ICICI|AXIS|KOTAK|INDUSIND|YES\\s*BANK|PNB|BOB|CANARA|IDFC|FEDERAL|UNION\\s*BANK|AU\\s*BANK|RBL)(?:BK|B|BANK|INB|UPI|YONO)?(?![A-Z])",
        option = RegexOption.IGNORE_CASE
    )

    fun isObviouslyNoise(fullText: String): Boolean {
        val lower = fullText.lowercase()
        return noiseKeywords.any { lower.contains(it) }
    }

    fun parseUpiText(
        content: NotificationContent,
        paymentAppName: String,
        source: DetectionSource
    ): ParsedTransaction? {
        val combined = content.combinedText()
        if (combined.isBlank() || isObviouslyNoise(combined)) return null

        val amountPaise = AmountParser.extractAmountPaise(combined) ?: return null
        val lower = combined.lowercase()

        val status = determineStatus(lower)
        val (direction, confidence) = determineDirection(lower, status)

        if (direction == null && status == TransactionStatus.UNKNOWN) {
            return null
        }

        val finalDirection = direction ?: TransactionDirection.DEBIT
        val needsReview = direction == null || status == TransactionStatus.UNKNOWN

        val txType = when (status) {
            TransactionStatus.REFUNDED -> TransactionType.REFUND
            TransactionStatus.REVERSED -> TransactionType.REVERSAL
            else -> if (finalDirection == TransactionDirection.CREDIT) {
                TransactionType.INCOME
            } else {
                TransactionType.EXPENSE
            }
        }

        val reference = extractReference(combined)
        val merchant = extractMerchant(content, finalDirection) ?: "UPI Merchant"
        val maskedAccount = extractAccountMask(combined)
        val bankName = extractBankName(combined)
        val aliasLabel = listOfNotNull(bankName, maskedAccount?.let { "XX$it" })
            .joinToString(" ")
            .ifBlank { null }
        val fingerprint = computeFingerprint(
            packageName = content.packageName,
            amountPaise = amountPaise,
            direction = finalDirection,
            status = status,
            reference = reference,
            merchant = merchant,
            timestamp = content.postTimeMillis
        )

        return ParsedTransaction(
            amountPaise = amountPaise,
            merchantName = merchant,
            transactionReference = reference,
            utr = reference?.takeIf { it.length == 12 && it.all(Char::isDigit) },
            timestamp = content.postTimeMillis,
            direction = finalDirection,
            transactionType = txType,
            status = status,
            paymentApp = paymentAppName,
            detectionSource = source,
            sourcePackage = content.packageName,
            accountAlias = aliasLabel,
            bankName = bankName,
            maskedAccountSuffix = maskedAccount,
            confidence = if (needsReview) 0.55f else confidence,
            needsReview = needsReview || merchant == "UPI Merchant",
            eventFingerprint = fingerprint
        )
    }

    fun extractBankName(text: String): String? {
        return bankNameRegex.find(text)?.groupValues?.getOrNull(1)?.trim()?.uppercase()
    }

    fun determineStatus(lower: String): TransactionStatus {
        return when {
            reversalKeywords.any { lower.contains(it) } -> TransactionStatus.REVERSED
            refundKeywords.any { lower.contains(it) } -> TransactionStatus.REFUNDED
            failedKeywords.any { lower.contains(it) } -> TransactionStatus.FAILED
            pendingKeywords.any { lower.contains(it) } -> TransactionStatus.PENDING
            debitKeywords.any { lower.contains(it) } || creditKeywords.any { lower.contains(it) } ||
                lower.contains("successful") || lower.contains("completed") -> TransactionStatus.SUCCESS
            else -> TransactionStatus.UNKNOWN
        }
    }

    fun determineDirection(lower: String, status: TransactionStatus): Pair<TransactionDirection?, Float> {
        if (status == TransactionStatus.REFUNDED || status == TransactionStatus.REVERSED) {
            return TransactionDirection.CREDIT to 0.95f
        }
        val hasCredit = creditKeywords.any { lower.contains(it) }
        val hasDebit = debitKeywords.any { lower.contains(it) }
        return when {
            hasCredit && !hasDebit -> TransactionDirection.CREDIT to 0.95f
            hasDebit && !hasCredit -> TransactionDirection.DEBIT to 0.95f
            lower.contains("paid you") || lower.contains("sent you") || lower.contains("credited") ->
                TransactionDirection.CREDIT to 0.90f
            lower.contains("you paid") || lower.contains("debited") ->
                TransactionDirection.DEBIT to 0.90f
            else -> null to 0.45f
        }
    }

    fun extractReference(text: String): String? {
        val explicit = referenceRegex.find(text)?.groupValues?.getOrNull(1)?.trim()
        if (!explicit.isNullOrBlank()) return explicit
        return numericUtrRegex.find(text)?.groupValues?.getOrNull(1)?.trim()
    }

    fun extractAccountMask(text: String): String? {
        return accountMaskRegex.find(text)?.groupValues?.getOrNull(1)?.trim()
    }

    fun extractMerchant(content: NotificationContent, direction: TransactionDirection): String? {
        val primaryText = listOf(content.bigText, content.text, content.title)
            .firstOrNull { it.isNotBlank() } ?: return null
        val combined = content.combinedText()

        val candidate = if (direction == TransactionDirection.CREDIT) {
            paidYouRegex.find(primaryText)?.groupValues?.getOrNull(1)
                ?: fromMerchantRegex.find(combined)?.groupValues?.getOrNull(1)
        } else {
            youPaidPrefixRegex.find(combined)?.groupValues?.getOrNull(1)
                ?: toMerchantRegex.find(combined)?.groupValues?.getOrNull(1)
        }

        val cleaned = cleanMerchantName(candidate)
        if (!cleaned.isNullOrBlank()) return cleaned

        val title = content.title.trim()
        val lowerTitle = title.lowercase()
        val genericHeaders = listOf(
            "google pay", "gpay", "phonepe", "paytm", "bhim", "payment",
            "transaction", "money", "alert", "upi", "bank",
            "cred", "amazon pay", "slice", "jupiter", "fi money", "navi", "super.money"
        )
        if (title.length in 2..40 && genericHeaders.none { lowerTitle.contains(it) } &&
            AmountParser.extractAmountPaise(title) == null
        ) {
            return cleanMerchantName(title)
        }
        return null
    }

    fun cleanMerchantName(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.', ',', '-', ':', '|')
        if (cleaned.length < 2) return null
        val lower = cleaned.lowercase()
        if (lower in setOf("you", "your", "account", "bank", "upi", "payment", "inr", "rs")) {
            return null
        }
        return cleaned
    }

    fun computeFingerprint(
        packageName: String,
        amountPaise: Long,
        direction: TransactionDirection,
        status: TransactionStatus,
        reference: String?,
        merchant: String,
        timestamp: Long
    ): String {
        val bucket = timestamp / 60_000L
        val raw = "$packageName|$amountPaise|${direction.name}|${status.name}|${reference.orEmpty()}|${merchant.lowercase()}|$bucket"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(32)
    }
}
