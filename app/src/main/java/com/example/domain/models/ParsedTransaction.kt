package com.example.domain.models

data class ParsedTransaction(
    val amountPaise: Long,
    val merchantName: String,
    val transactionReference: String? = null,
    val utr: String? = null,
    val timestamp: Long,
    val direction: TransactionDirection,
    val transactionType: TransactionType,
    val status: TransactionStatus,
    val paymentApp: String,
    val detectionSource: DetectionSource,
    val sourcePackage: String,
    val accountAlias: String? = null,
    val bankName: String? = null,
    val maskedAccountSuffix: String? = null,
    val confidence: Float = 1.0f,
    val needsReview: Boolean = false,
    val eventFingerprint: String = ""
)

sealed class DeduplicationResult {
    data object Unique : DeduplicationResult()

    data class ExactDuplicate(
        val existingTransactionId: String,
        val confidence: DeduplicationConfidence,
        val reason: String
    ) : DeduplicationResult()

    data class UncertainDuplicate(
        val candidateTransactionId: String,
        val confidence: DeduplicationConfidence,
        val reason: String
    ) : DeduplicationResult()
}
