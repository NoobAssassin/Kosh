package com.example.detection.paymentparsers

import com.example.domain.models.DetectionSource
import com.example.domain.models.ParsedTransaction

class GooglePayParser : TransactionParser {
    override val parserId: String = "gpay_parser"
    override fun canParse(content: NotificationContent): Boolean =
        content.packageName == SupportedAppsRegistry.PKG_GOOGLE_PAY
    override fun parse(content: NotificationContent): ParsedTransaction? =
        BaseUpiParser.parseUpiText(content, "Google Pay", DetectionSource.UPI_NOTIFICATION)
}

class PhonePeParser : TransactionParser {
    override val parserId: String = "phonepe_parser"
    override fun canParse(content: NotificationContent): Boolean =
        content.packageName == SupportedAppsRegistry.PKG_PHONEPE
    override fun parse(content: NotificationContent): ParsedTransaction? =
        BaseUpiParser.parseUpiText(content, "PhonePe", DetectionSource.UPI_NOTIFICATION)
}

class PaytmParser : TransactionParser {
    override val parserId: String = "paytm_parser"
    override fun canParse(content: NotificationContent): Boolean =
        content.packageName == SupportedAppsRegistry.PKG_PAYTM
    override fun parse(content: NotificationContent): ParsedTransaction? =
        BaseUpiParser.parseUpiText(content, "Paytm", DetectionSource.UPI_NOTIFICATION)
}

class BhimParser : TransactionParser {
    override val parserId: String = "bhim_parser"
    override fun canParse(content: NotificationContent): Boolean =
        content.packageName == SupportedAppsRegistry.PKG_BHIM
    override fun parse(content: NotificationContent): ParsedTransaction? =
        BaseUpiParser.parseUpiText(content, "BHIM", DetectionSource.UPI_NOTIFICATION)
}

class CredParser : TransactionParser {
    override val parserId: String = "cred_parser"
    override fun canParse(content: NotificationContent): Boolean =
        content.packageName == SupportedAppsRegistry.PKG_CRED
    override fun parse(content: NotificationContent): ParsedTransaction? =
        BaseUpiParser.parseUpiText(content, "CRED", DetectionSource.UPI_NOTIFICATION)
}

class AmazonPayParser : TransactionParser {
    override val parserId: String = "amazon_pay_parser"
    private val nonPaymentShoppingSignals = listOf(
        "delivered", "out for delivery", "shipped", "arriving", "dispatch",
        "wishlist", "price drop", "deal of the day", "cart"
    )
    override fun canParse(content: NotificationContent): Boolean =
        content.packageName == SupportedAppsRegistry.PKG_AMAZON_PAY
    override fun parse(content: NotificationContent): ParsedTransaction? {
        val lower = content.combinedText().lowercase()
        val hasPaymentContext = lower.contains("amazon pay") || lower.contains("upi") ||
            lower.contains("paid") || lower.contains("sent") || lower.contains("received") ||
            lower.contains("cashback")
        if (!hasPaymentContext) return null
        if (nonPaymentShoppingSignals.any { lower.contains(it) } && !lower.contains("upi")) {
            return null
        }
        return BaseUpiParser.parseUpiText(content, "Amazon Pay", DetectionSource.UPI_NOTIFICATION)
    }
}

class SliceParser : TransactionParser {
    override val parserId: String = "slice_parser"
    override fun canParse(content: NotificationContent): Boolean =
        content.packageName == SupportedAppsRegistry.PKG_SLICE
    override fun parse(content: NotificationContent): ParsedTransaction? =
        BaseUpiParser.parseUpiText(content, "Slice", DetectionSource.UPI_NOTIFICATION)
}

class JupiterParser : TransactionParser {
    override val parserId: String = "jupiter_parser"
    override fun canParse(content: NotificationContent): Boolean =
        content.packageName == SupportedAppsRegistry.PKG_JUPITER
    override fun parse(content: NotificationContent): ParsedTransaction? =
        BaseUpiParser.parseUpiText(content, "Jupiter", DetectionSource.UPI_NOTIFICATION)
}

class FiMoneyParser : TransactionParser {
    override val parserId: String = "fi_money_parser"
    override fun canParse(content: NotificationContent): Boolean =
        content.packageName == SupportedAppsRegistry.PKG_FI_MONEY
    override fun parse(content: NotificationContent): ParsedTransaction? =
        BaseUpiParser.parseUpiText(content, "Fi Money", DetectionSource.UPI_NOTIFICATION)
}

class NaviParser : TransactionParser {
    override val parserId: String = "navi_parser"
    override fun canParse(content: NotificationContent): Boolean =
        content.packageName == SupportedAppsRegistry.PKG_NAVI
    override fun parse(content: NotificationContent): ParsedTransaction? =
        BaseUpiParser.parseUpiText(content, "Navi UPI", DetectionSource.UPI_NOTIFICATION)
}

class SuperMoneyParser : TransactionParser {
    override val parserId: String = "super_money_parser"
    override fun canParse(content: NotificationContent): Boolean =
        content.packageName == SupportedAppsRegistry.PKG_SUPER_MONEY
    override fun parse(content: NotificationContent): ParsedTransaction? =
        BaseUpiParser.parseUpiText(content, "Super.money", DetectionSource.UPI_NOTIFICATION)
}

class WhatsAppPayParser : TransactionParser {
    override val parserId: String = "whatsapp_pay_parser"

    private val chatRequestPhrases = listOf(
        "send me", "please send", "pls send", "plz send", "please pay", "pls pay",
        "can you send", "can you pay", "could you send", "pay me", "transfer me",
        "owe me", "you owe", "need ₹", "need rs", "send ₹", "send rs", "give me ₹", "give me rs"
    )

    private val confirmedPaymentSignals = listOf(
        "you paid", "paid you", "payment to", "payment from", "payment of",
        "payment successful", "payment completed", "payment failed", "payment pending",
        "sent you", "received from", "paid ₹", "paid rs", "paid inr",
        "sent ₹", "sent rs", "sent inr", "received ₹", "received rs", "received inr",
        "upi ref", "utr", "refunded", "reversed", "completed"
    )

    override fun canParse(content: NotificationContent): Boolean =
        content.packageName == SupportedAppsRegistry.PKG_WHATSAPP ||
            content.packageName == SupportedAppsRegistry.PKG_WHATSAPP_BUSINESS

    override fun parse(content: NotificationContent): ParsedTransaction? {
        val combined = content.combinedText()
        if (combined.isBlank() || BaseUpiParser.isObviouslyNoise(combined)) return null

        val lower = combined.lowercase()
        if (combined.contains('?')) return null
        if (chatRequestPhrases.any { lower.contains(it) }) return null
        if (confirmedPaymentSignals.none { lower.contains(it) }) return null

        val normalizedLines = content.messagingLines.map { line ->
            val idx = line.indexOf(':')
            if (idx in 1..40) line.substring(idx + 1).trim() else line
        }
        val normalizedContent = content.copy(messagingLines = normalizedLines)

        val appLabel = if (content.packageName == SupportedAppsRegistry.PKG_WHATSAPP_BUSINESS) {
            "WhatsApp Business"
        } else {
            "WhatsApp Pay"
        }

        val parsed = BaseUpiParser.parseUpiText(
            content = normalizedContent,
            paymentAppName = appLabel,
            source = DetectionSource.UPI_NOTIFICATION
        ) ?: return null

        if (parsed.merchantName == "UPI Merchant") {
            val contactTitle = content.title
                .substringBefore(" (")
                .substringAfterLast(": ")
                .trim()
            val cleanedContact = BaseUpiParser.cleanMerchantName(contactTitle)
                ?.takeIf {
                    val l = it.lowercase()
                    !l.contains("whatsapp") && !l.contains("messages") && AmountParser.extractAmountPaise(it) == null
                }
            if (cleanedContact != null) {
                return parsed.copy(merchantName = cleanedContact, needsReview = parsed.transactionReference == null)
            }
        }
        return parsed
    }
}
