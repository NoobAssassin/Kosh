package com.example.domain.deduplication

import com.example.data.entities.TransactionEntity
import com.example.data.repositories.ExpenseRepository
import com.example.domain.models.DeduplicationConfidence
import com.example.domain.models.DeduplicationResult
import com.example.domain.models.ParsedTransaction
import kotlin.math.abs

class DeduplicationEngine(private val repository: ExpenseRepository) {

    companion object {
        // 3 minutes window for cross-source matching when reference is missing
        const val SIMILAR_WINDOW_MILLIS = 3 * 60 * 1000L
        // 90 seconds very tight window when both merchant and amount match strongly
        const val TIGHT_WINDOW_MILLIS = 90 * 1000L
    }

    suspend fun evaluate(parsed: ParsedTransaction): DeduplicationResult {
        // 1. Exact fingerprint check (same notification delivered multiple times)
        if (parsed.eventFingerprint.isNotBlank()) {
            val existingEvent = repository.findDetectionEventByFingerprint(parsed.eventFingerprint)
            if (existingEvent?.transactionId != null) {
                return DeduplicationResult.ExactDuplicate(
                    existingTransactionId = existingEvent.transactionId,
                    confidence = DeduplicationConfidence.EXACT,
                    reason = "Identical notification fingerprint"
                )
            }
        }

        // 2. Exact UTR / RRN / UPI reference match
        val ref = parsed.transactionReference?.trim()?.takeIf { it.isNotBlank() }
        if (ref != null) {
            val byRef = repository.findByReference(ref)
            if (byRef != null) {
                return if (byRef.amountPaise == parsed.amountPaise &&
                    byRef.transactionDirection == parsed.direction
                ) {
                    DeduplicationResult.ExactDuplicate(
                        existingTransactionId = byRef.id,
                        confidence = DeduplicationConfidence.EXACT,
                        reason = "Exact UTR/Reference match ($ref)"
                    )
                } else {
                    // Compatible ref? Check status/direction mismatch carefully -> flag uncertain rather than silently drop
                    DeduplicationResult.UncertainDuplicate(
                        candidateTransactionId = byRef.id,
                        confidence = DeduplicationConfidence.MEDIUM,
                        reason = "Matching reference $ref with differing details"
                    )
                }
            }
        }

        // 3. Check recent candidates with identical amount and direction
        val candidates = repository.findSimilarCandidates(
            amountPaise = parsed.amountPaise,
            direction = parsed.direction.name,
            minTs = parsed.timestamp - SIMILAR_WINDOW_MILLIS,
            maxTs = parsed.timestamp + SIMILAR_WINDOW_MILLIS
        )

        if (candidates.isEmpty()) {
            return DeduplicationResult.Unique
        }

        val normalizedParsedMerchant = ExpenseRepository.normalizeMerchantName(parsed.merchantName)

        for (candidate in candidates) {
            val timeDiff = abs(candidate.timestamp - parsed.timestamp)
            val candidateRef = candidate.transactionReference?.trim()?.takeIf { it.isNotBlank() }

            // If BOTH have distinct, non-empty transaction references, they are definitely TWO separate payments!
            if (ref != null && candidateRef != null && !ref.equals(candidateRef, ignoreCase = true)) {
                continue
            }

            val normalizedCandidateMerchant = ExpenseRepository.normalizeMerchantName(candidate.merchantName)
            val merchantSimilarity = computeMerchantSimilarity(normalizedParsedMerchant, normalizedCandidateMerchant)

            val isCrossSource = candidate.detectionSource != parsed.detectionSource

            // High confidence merge ONLY when one lacks a reference (e.g. UPI notif vs Bank SMS),
            // merchant strongly matches (>= 0.8), and timestamp is within 90s.
            if (isCrossSource && (ref == null || candidateRef == null) &&
                merchantSimilarity >= 0.8f && timeDiff <= TIGHT_WINDOW_MILLIS
            ) {
                return DeduplicationResult.ExactDuplicate(
                    existingTransactionId = candidate.id,
                    confidence = DeduplicationConfidence.HIGH,
                    reason = "Cross-source match for ${candidate.merchantName} within ${timeDiff / 1000}s"
                )
            }

            // Do NOT silently merge two transactions just because they share amount and timestamp!
            // If merchant is similar OR one is generic/cross-source within window, warn the user instead.
            val hasGenericMerchant = isGenericMerchant(normalizedParsedMerchant) || isGenericMerchant(normalizedCandidateMerchant)
            if (merchantSimilarity >= 0.6f || (isCrossSource && hasGenericMerchant && timeDiff <= TIGHT_WINDOW_MILLIS)) {
                return DeduplicationResult.UncertainDuplicate(
                    candidateTransactionId = candidate.id,
                    confidence = DeduplicationConfidence.MEDIUM,
                    reason = "Same amount (${parsed.amountPaise / 100}) within ${timeDiff / 1000}s"
                )
            }
        }

        return DeduplicationResult.Unique
    }

    private fun isGenericMerchant(normalized: String): Boolean {
        return normalized.isBlank() ||
            normalized == "upi merchant" ||
            normalized == "bank upi transfer" ||
            normalized.endsWith(" upi")
    }

    fun computeMerchantSimilarity(a: String, b: String): Float {
        if (a.isBlank() || b.isBlank()) return 0f
        if (a == b) return 1.0f
        if (a.contains(b) || b.contains(a)) return 0.85f
        val tokensA = a.split(" ").filter { it.length >= 2 }.toSet()
        val tokensB = b.split(" ").filter { it.length >= 2 }.toSet()
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0f
        val intersection = tokensA.intersect(tokensB).size
        val union = tokensA.union(tokensB).size
        return intersection.toFloat() / union.toFloat()
    }
}
