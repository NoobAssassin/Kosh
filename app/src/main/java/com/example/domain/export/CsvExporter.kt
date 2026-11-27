package com.example.domain.export

import com.example.data.entities.CategoryEntity
import com.example.data.entities.TransactionEntity
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.formatting.IndianCurrencyFormatter

object CsvExporter {

    fun exportTransactionsToCsv(
        transactions: List<TransactionEntity>,
        categoriesById: Map<String, CategoryEntity>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("Transaction ID,Date,Time,Merchant,Category,Direction,Type,Status,Amount (INR),Payment App,Detection Source,Reference,Account Alias,Notes,Reviewed")

        for (tx in transactions) {
            val categoryName = tx.categoryId?.let { categoriesById[it]?.name } ?: "Uncategorised"
            val amountStr = IndianCurrencyFormatter.paiseToEditableRupees(tx.amountPaise)
            val row = listOf(
                tx.id,
                DateTimeFormatterUtil.formatDate(tx.timestamp),
                DateTimeFormatterUtil.formatTime(tx.timestamp),
                tx.merchantAlias ?: tx.merchantName,
                categoryName,
                tx.transactionDirection.name,
                tx.transactionType.name,
                tx.status.name,
                amountStr,
                tx.paymentApp,
                tx.detectionSource.name,
                tx.transactionReference.orEmpty(),
                tx.accountAlias.orEmpty(),
                tx.notes.orEmpty(),
                tx.isReviewed.toString()
            ).joinToString(",") { escapeCsvCell(it) }
            sb.appendLine(row)
        }
        return sb.toString()
    }

    /**
     * Escapes quotes/commas/newlines and neutralizes spreadsheet formula injection (=, +, -, @, \t, \r).
     */
    fun escapeCsvCell(raw: String): String {
        val sanitized = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        val needsQuotes = sanitized.contains(',') ||
            sanitized.contains('"') ||
            sanitized.contains('\n') ||
            sanitized.contains('\r')
        return if (needsQuotes) {
            "\"${sanitized.replace("\"", "\"\"")}\""
        } else {
            sanitized
        }
    }
}
