package com.example.detection.smsnotificationparsers

import com.example.detection.paymentparsers.AmountParser
import com.example.detection.paymentparsers.BaseUpiParser
import com.example.detection.paymentparsers.NotificationContent
import com.example.detection.paymentparsers.TransactionParser
import com.example.domain.models.DetectionSource
import com.example.domain.models.ParsedTransaction
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType

class BankSmsNotificationParser(
    private val allowedSmsPackages: Set<String>
) : TransactionParser {

    override val parserId: String = "bank_sms_notification_parser"

    private val promoOrOtpRegex = Regex(
        pattern = "\\b(otp|one[\\s-]?time[\\s-]?password|verification\\s+code|do\\s+not\\s+share|cvv|mpin|pin\\s+is|pre-?approved|loan\\s+offer|credit\\s+card\\s+offer|apply\\s+now|click\\s+here|unsubscribe|congratulations|win\\s+rs|cashback\\s+worth)\\b",
        option = RegexOption.IGNORE_CASE
    )

    private val balanceOnlyRegex = Regex(
        pattern = "\\b(avail(?:able)?\\s+bal(?:ance)?|clear\\s+bal(?:ance)?|a/c\\s+bal(?:ance)?\\s+is)\\b",
        option = RegexOption.IGNORE_CASE
    )

    private val transactionVerbRegex = Regex(
        pattern = "\\b(debited|credited|paid|sent|received|reversed|refunded|spent|withdrawn|deposited|payment\\s+failed|payment\\s+pending|declined)\\b",
        option = RegexOption.IGNORE_CASE
    )

    private val upiIndicatorRegex = Regex(
        pattern = "\\b(upi|vpa|imps|utr|rrn|gpay|phonepe|paytm|bhim|@[a-z0-9]+)\\b",
        option = RegexOption.IGNORE_CASE
    )

    private val bankNameRegex = Regex(
        pattern = "(?<![A-Z])(HDFC|SBI|ICICI|AXIS|KOTAK|INDUSIND|YES\\s*BANK|PNB|BOB|CANARA|IDFC|FEDERAL|UNION\\s*BANK)(?:BK|B|BANK|INB|UPI|YONO)?(?![A-Z])",
        option = RegexOption.IGNORE_CASE
    )

    private val smsMerchantRegex = Regex(
        pattern = "(?:to\\s+vpa\\s+|to\\s+|at\\s+|info[:\\s]+upi/[a-z0-9]+/|upi[-/])([A-Za-z0-9 .&'@_-]{2,45}?)(?:\\s+(?:on|via|ref|utr|bal|avl|not\\s+you|if\\s+not|\\(|$))",
        option = RegexOption.IGNORE_CASE
    )

    override fun canParse(content: NotificationContent): Boolean =
        content.packageName in allowedSmsPackages

    override fun parse(content: NotificationContent): ParsedTransaction? {
        val combined = content.combinedText()
        if (combined.isBlank()) return null

        // Strictly ignore OTPs, promotional messages, spam, and general balance-only alerts
        if (promoOrOtpRegex.containsMatchIn(combined)) return null
        if (!transactionVerbRegex.containsMatchIn(combined)) return null

        // Balance alert without a transaction verb is already filtered above,
        // also ignore if it only mentions balance without debit/credit/upi context
        val hasUpiContext = upiIndicatorRegex.containsMatchIn(combined)
        val hasBankContext = bankNameRegex.containsMatchIn(combined) ||
            BaseUpiParser.extractAccountMask(combined) != null
        if (!hasUpiContext && !hasBankContext) return null

        if (balanceOnlyRegex.containsMatchIn(combined) &&
            !combined.contains("debited", ignoreCase = true) &&
            !combined.contains("credited", ignoreCase = true) &&
            !combined.contains("paid", ignoreCase = true) &&
            !combined.contains("received", ignoreCase = true)
        ) {
            return null
        }

        val amountPaise = AmountParser.extractAmountPaise(combined) ?: return null
        val lower = combined.lowercase()
        val status = BaseUpiParser.determineStatus(lower)
        val (direction, confidence) = BaseUpiParser.determineDirection(lower, status)
        val finalDirection = direction ?: return null

        val txType = when (status) {
            TransactionStatus.REFUNDED -> TransactionType.REFUND
            TransactionStatus.REVERSED -> TransactionType.REVERSAL
            else -> if (finalDirection == TransactionDirection.CREDIT) {
                TransactionType.INCOME
            } else {
                TransactionType.EXPENSE
            }
        }

        val reference = BaseUpiParser.extractReference(combined)
        val maskedSuffix = BaseUpiParser.extractAccountMask(combined)
        val bankName = bankNameRegex.find(combined)?.groupValues?.getOrNull(1)?.uppercase()
        val accountAlias = listOfNotNull(bankName, maskedSuffix?.let { "XX$it" })
            .joinToString(" ")
            .ifBlank { null }

        val merchantRaw = smsMerchantRegex.find(combined)?.groupValues?.getOrNull(1)
        val merchant = BaseUpiParser.cleanMerchantName(merchantRaw)
            ?: BaseUpiParser.extractMerchant(content, finalDirection)
            ?: bankName?.let { "$it UPI" }
            ?: "Bank UPI Transfer"

        val inferredApp = when {
            lower.contains("gpay") || lower.contains("google pay") -> "Google Pay"
            lower.contains("phonepe") -> "PhonePe"
            lower.contains("paytm") -> "Paytm"
            lower.contains("bhim") -> "BHIM"
            lower.contains("cred") -> "CRED"
            lower.contains("amazon pay") -> "Amazon Pay"
            lower.contains("slice") -> "Slice"
            lower.contains("jupiter") -> "Jupiter"
            lower.contains("fi money") -> "Fi Money"
            lower.contains("navi") -> "Navi UPI"
            lower.contains("super.money") -> "Super.money"
            else -> "Bank SMS"
        }

        val fingerprint = BaseUpiParser.computeFingerprint(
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
            paymentApp = inferredApp,
            detectionSource = DetectionSource.SMS_NOTIFICATION,
            sourcePackage = content.packageName,
            accountAlias = accountAlias,
            bankName = bankName,
            maskedAccountSuffix = maskedSuffix,
            confidence = confidence,
            needsReview = status == TransactionStatus.UNKNOWN || merchant == "Bank UPI Transfer",
            eventFingerprint = fingerprint
        )
    }
}
