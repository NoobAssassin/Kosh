package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class AiParsedTransactionDraft(
    val amountRupees: Double,
    val merchantName: String,
    val categoryHint: String,
    val transactionType: String,
    val paymentApp: String,
    val notes: String,
    val tags: List<String>
)

class KoshAiService {

    companion object {
        private const val TAG = "KoshAiService"
        private const val MODEL_NAME = "gemini-3.8-flash"
        private const val TIMEOUT_MS = 60_000L
    }

    private val transactionDraftSchema = Schema.obj(
        properties = mapOf(
            "amountRupees" to Schema.double(description = "Transaction amount in INR (positive number)"),
            "merchantName" to Schema.string(description = "Clean merchant, person, or payee name"),
            "categoryHint" to Schema.string(description = "Best matching category such as Food & Dining, Groceries, Transport & Fuel, Shopping, Bills & Utilities, Entertainment, Health & Pharmacy, Rent & Housing, Salary, Investment, Other"),
            "transactionType" to Schema.enumeration(
                values = listOf("EXPENSE", "INCOME", "TRANSFER", "INVESTMENT", "SAVINGS"),
                description = "Nature of financial entry"
            ),
            "paymentApp" to Schema.string(description = "App or mode like Google Pay, PhonePe, Paytm, CRED, WhatsApp Pay, Cash, Card, UPI"),
            "notes" to Schema.string(description = "Concise optional description or line items"),
            "tags" to Schema.array(
                items = Schema.string(),
                description = "Optional short hashtag labels without #, e.g. Trip, Reimbursable, Tax80C"
            )
        ),
        optionalProperties = listOf("notes", "tags")
    )

    private val structuredModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_NAME,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = transactionDraftSchema
            }
        )
    }

    private val streamingModel by lazy {
        Firebase.ai.generativeModel(modelName = MODEL_NAME)
    }

    suspend fun parseNaturalLanguageEntry(
        userText: String,
        availableCategoryNames: List<String>
    ): Result<AiParsedTransactionDraft> {
        return try {
            val prompt = buildString {
                appendLine("Extract a single Indian personal finance transaction from this user input.")
                appendLine("Input: \"$userText\"")
                if (availableCategoryNames.isNotEmpty()) {
                    appendLine("Preferred categories: ${availableCategoryNames.joinToString(", ")}")
                }
                appendLine("Use INR amount. Infer sensible defaults if paymentApp is omitted (UPI).")
            }
            val response = withTimeout(TIMEOUT_MS) {
                structuredModel.generateContent(prompt)
            }
            val rawJson = response.text ?: return Result.failure(IllegalStateException("Gemini returned an empty response."))
            Result.success(parseDraftJson(rawJson))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Natural-language parsing timed out", e)
            Result.failure(IllegalStateException("Request timed out after 60s. Check your connection and retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Natural-language parsing failed", e)
            Result.failure(e)
        }
    }

    suspend fun parseReceiptOrScreenshot(
        bitmap: Bitmap,
        availableCategoryNames: List<String>
    ): Result<AiParsedTransactionDraft> {
        return try {
            val scaledBitmap = scaleBitmapForPayload(bitmap)
            val promptText = buildString {
                appendLine("Read this UPI payment screenshot, bank alert, or receipt photo and extract the transaction details.")
                if (availableCategoryNames.isNotEmpty()) {
                    appendLine("Choose categoryHint from: ${availableCategoryNames.joinToString(", ")}")
                }
            }
            val response = withTimeout(TIMEOUT_MS) {
                structuredModel.generateContent(
                    content {
                        image(scaledBitmap)
                        text(promptText)
                    }
                )
            }
            val rawJson = response.text ?: return Result.failure(IllegalStateException("Gemini returned an empty response."))
            Result.success(parseDraftJson(rawJson))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Receipt scan timed out", e)
            Result.failure(IllegalStateException("Receipt scan timed out after 60s. Please retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Receipt scan failed", e)
            Result.failure(e)
        }
    }

    fun streamFinancialInsights(
        question: String,
        financialContextSummary: String
    ): Flow<String> = flow {
        val prompt = buildString {
            appendLine("You are Kosh Financial Analyst, a concise and practical Indian personal-finance coach.")
            appendLine("Use INR (₹) formatting, avoid markdown tables, and give concrete actionable numbers based ONLY on the user's ledger summary below.")
            appendLine()
            appendLine("User Ledger Summary:")
            appendLine(financialContextSummary)
            appendLine()
            appendLine("Question: $question")
        }
        val accumulated = StringBuilder()
        withTimeout(TIMEOUT_MS) {
            streamingModel.generateContentStream(prompt).collect { chunk ->
                val chunkText = chunk.text.orEmpty()
                if (chunkText.isNotEmpty()) {
                    accumulated.append(chunkText)
                    emit(accumulated.toString())
                }
            }
        }
        if (accumulated.isBlank()) {
            throw IllegalStateException("AI returned an empty response.")
        }
    }

    private fun parseDraftJson(jsonText: String): AiParsedTransactionDraft {
        val json = JSONObject(jsonText)
        val tagsArr = json.optJSONArray("tags")
        val tags = if (tagsArr != null) {
            (0 until tagsArr.length()).mapNotNull { idx ->
                tagsArr.optString(idx).trim().removePrefix("#").takeIf { it.isNotBlank() }
            }
        } else {
            emptyList()
        }
        return AiParsedTransactionDraft(
            amountRupees = json.optDouble("amountRupees", 0.0).coerceAtLeast(0.0),
            merchantName = json.optString("merchantName", "Payment").ifBlank { "Payment" },
            categoryHint = json.optString("categoryHint", "Other"),
            transactionType = json.optString("transactionType", "EXPENSE"),
            paymentApp = json.optString("paymentApp", "UPI").ifBlank { "UPI" },
            notes = json.optString("notes", ""),
            tags = tags
        )
    }

    private fun scaleBitmapForPayload(bitmap: Bitmap): Bitmap {
        val maxDim = 1440
        val width = bitmap.width
        val height = bitmap.height
        if (width <= maxDim && height <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / width, maxDim.toFloat() / height)
        val targetW = (width * ratio).toInt().coerceAtLeast(1)
        val targetH = (height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
