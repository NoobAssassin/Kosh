package com.example.domain.importers

import com.example.data.entities.AccountAliasEntity
import com.example.data.entities.CategoryEntity
import com.example.data.entities.MerchantEntity
import com.example.data.entities.TransactionEntity
import com.example.domain.categorization.CategorizationEngine
import com.example.domain.models.DetectionSource
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToLong

data class ImportedStatementRow(
    val id: String,
    val timestamp: Long,
    val merchantName: String,
    val amountPaise: Long,
    val direction: TransactionDirection,
    val transactionType: TransactionType,
    val reference: String?,
    val suggestedCategoryId: String?,
    val suggestedCategoryName: String,
    val isDuplicate: Boolean,
    val selected: Boolean = !isDuplicate
)

data class StatementImportPreview(
    val rows: List<ImportedStatementRow>,
    val skippedLines: Int
) {
    val selectedCount: Int get() = rows.count { it.selected }
    val duplicateCount: Int get() = rows.count { it.isDuplicate }
}

class StatementImporter(
    private val categorizationEngine: CategorizationEngine = CategorizationEngine()
) {

    fun parseCsv(
        csvText: String,
        existingTransactions: List<TransactionEntity>,
        categories: List<CategoryEntity>,
        merchants: List<MerchantEntity>
    ): StatementImportPreview {
        val rawLines = csvText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toList()
        if (rawLines.isEmpty()) return StatementImportPreview(emptyList(), 0)

        val delimiter = detectDelimiter(rawLines.take(5))
        var headerIndex = -1
        var colMap = ColumnMap()

        for (i in rawLines.indices.take(15)) {
            val cols = splitCsvLine(rawLines[i], delimiter)
            val detected = detectColumns(cols)
            if (detected.isValidHeader()) {
                headerIndex = i
                colMap = detected
                break
            }
        }

        val dataLines = if (headerIndex >= 0) rawLines.drop(headerIndex + 1) else rawLines
        val rows = mutableListOf<ImportedStatementRow>()
        var skipped = 0

        for (line in dataLines) {
            val cols = splitCsvLine(line, delimiter)
            if (cols.size < 2) {
                skipped++
                continue
            }

            val row = if (colMap.isValidHeader()) {
                parseWithColumnMap(cols, colMap)
            } else {
                parseHeuristicRow(cols)
            }

            if (row == null) {
                skipped++
                continue
            }

            val txType = if (row.direction == TransactionDirection.CREDIT) {
                TransactionType.INCOME
            } else {
                TransactionType.EXPENSE
            }
            val suggestion = categorizationEngine.suggest(
                merchantName = row.merchant,
                direction = row.direction,
                status = TransactionStatus.SUCCESS,
                categories = categories,
                learnedMerchants = merchants
            )
            val isDup = isLikelyDuplicate(
                timestamp = row.timestamp,
                amountPaise = row.amountPaise,
                direction = row.direction,
                reference = row.reference,
                existing = existingTransactions
            )

            rows += ImportedStatementRow(
                id = UUID.randomUUID().toString(),
                timestamp = row.timestamp,
                merchantName = row.merchant,
                amountPaise = row.amountPaise,
                direction = row.direction,
                transactionType = txType,
                reference = row.reference,
                suggestedCategoryId = suggestion.primaryCategory.id,
                suggestedCategoryName = suggestion.primaryCategory.name,
                isDuplicate = isDup
            )
        }

        return StatementImportPreview(rows = rows, skippedLines = skipped)
    }

    fun toEntities(
        selectedRows: List<ImportedStatementRow>,
        account: AccountAliasEntity?
    ): List<TransactionEntity> {
        val now = System.currentTimeMillis()
        return selectedRows.filter { it.selected && it.amountPaise > 0L }.map { row ->
            TransactionEntity(
                id = UUID.randomUUID().toString(),
                amountPaise = row.amountPaise,
                merchantName = row.merchantName,
                categoryId = row.suggestedCategoryId,
                transactionDirection = row.direction,
                transactionType = row.transactionType,
                status = TransactionStatus.SUCCESS,
                paymentApp = "Statement CSV",
                detectionSource = DetectionSource.MANUAL,
                transactionReference = row.reference,
                timestamp = row.timestamp,
                accountAlias = account?.displayName,
                accountId = account?.id,
                notes = "Imported from CSV statement",
                isReviewed = true,
                isManuallyEntered = true,
                createdAt = now,
                updatedAt = now
            )
        }
    }

    private data class ColumnMap(
        val dateIdx: Int = -1,
        val descIdx: Int = -1,
        val amountIdx: Int = -1,
        val debitIdx: Int = -1,
        val creditIdx: Int = -1,
        val typeIdx: Int = -1,
        val refIdx: Int = -1
    ) {
        fun isValidHeader(): Boolean =
            dateIdx >= 0 && (amountIdx >= 0 || debitIdx >= 0 || creditIdx >= 0)
    }

    private data class RawParsedRow(
        val timestamp: Long,
        val merchant: String,
        val amountPaise: Long,
        val direction: TransactionDirection,
        val reference: String?
    )

    private fun detectDelimiter(lines: List<String>): Char {
        val sample = lines.joinToString("\n")
        val comma = sample.count { it == ',' }
        val tab = sample.count { it == '\t' }
        val semi = sample.count { it == ';' }
        return when {
            tab >= comma && tab >= semi && tab > 0 -> '\t'
            semi > comma -> ';'
            else -> ','
        }
    }

    private fun detectColumns(cols: List<String>): ColumnMap {
        var dateIdx = -1
        var descIdx = -1
        var amountIdx = -1
        var debitIdx = -1
        var creditIdx = -1
        var typeIdx = -1
        var refIdx = -1

        cols.forEachIndexed { idx, raw ->
            val h = raw.lowercase().trim()
            when {
                dateIdx < 0 && (h.contains("date") || h.contains("time") || h == "dt") -> dateIdx = idx
                descIdx < 0 && (h.contains("narration") || h.contains("description") || h.contains("merchant") ||
                    h.contains("particular") || h.contains("remark") || h.contains("payee") || h == "title") -> descIdx = idx
                debitIdx < 0 && (h.contains("debit") || h.contains("withdrawal") || h == "dr") -> debitIdx = idx
                creditIdx < 0 && (h.contains("credit") || h.contains("deposit") || h == "cr") -> creditIdx = idx
                amountIdx < 0 && (h.contains("amount") || h.contains("amt") || h.contains("value")) -> amountIdx = idx
                typeIdx < 0 && (h == "type" || h.contains("dr/cr") || h.contains("direction")) -> typeIdx = idx
                refIdx < 0 && (h.contains("ref") || h.contains("utr") || h.contains("chq") || h.contains("id")) -> refIdx = idx
            }
        }
        return ColumnMap(dateIdx, descIdx, amountIdx, debitIdx, creditIdx, typeIdx, refIdx)
    }

    private fun parseWithColumnMap(cols: List<String>, map: ColumnMap): RawParsedRow? {
        val dateStr = cols.getOrNull(map.dateIdx)?.trim().orEmpty()
        val timestamp = parseDateMillis(dateStr) ?: return null

        val debitPaise = cols.getOrNull(map.debitIdx)?.let(::parseAmountPaise) ?: 0L
        val creditPaise = cols.getOrNull(map.creditIdx)?.let(::parseAmountPaise) ?: 0L
        val singlePaise = cols.getOrNull(map.amountIdx)?.let(::parseSignedAmountPaise)

        val (amountPaise, direction) = when {
            debitPaise > 0L -> debitPaise to TransactionDirection.DEBIT
            creditPaise > 0L -> creditPaise to TransactionDirection.CREDIT
            singlePaise != null && singlePaise != 0L -> {
                val typeStr = cols.getOrNull(map.typeIdx)?.lowercase().orEmpty()
                val dir = when {
                    typeStr.contains("cr") || typeStr.contains("credit") || typeStr.contains("income") -> TransactionDirection.CREDIT
                    typeStr.contains("dr") || typeStr.contains("debit") || typeStr.contains("expense") -> TransactionDirection.DEBIT
                    singlePaise < 0L -> TransactionDirection.DEBIT
                    else -> {
                        val descLower = cols.getOrNull(map.descIdx)?.lowercase().orEmpty()
                        if (descLower.contains("received") || descLower.contains("credited") || descLower.contains("salary")) {
                            TransactionDirection.CREDIT
                        } else {
                            TransactionDirection.DEBIT
                        }
                    }
                }
                abs(singlePaise) to dir
            }
            else -> return null
        }

        if (amountPaise <= 0L) return null
        val rawDesc = cols.getOrNull(map.descIdx)?.trim().orEmpty()
        val merchant = cleanDescription(rawDesc)
        val ref = cols.getOrNull(map.refIdx)?.trim()?.takeIf { it.length >= 6 }
            ?: extractUtrFromText(rawDesc)
        return RawParsedRow(timestamp, merchant, amountPaise, direction, ref)
    }

    private fun parseHeuristicRow(cols: List<String>): RawParsedRow? {
        val timestamp = cols.firstNotNullOfOrNull { parseDateMillis(it.trim()) } ?: return null
        val signedAmt = cols.firstNotNullOfOrNull { parseSignedAmountPaise(it) } ?: return null
        val amountPaise = abs(signedAmt)
        if (amountPaise <= 0L) return null

        val direction = if (signedAmt > 0 && cols.any { it.equals("CREDIT", true) || it.equals("CR", true) }) {
            TransactionDirection.CREDIT
        } else if (signedAmt < 0) {
            TransactionDirection.DEBIT
        } else {
            TransactionDirection.DEBIT
        }
        val desc = cols.firstOrNull {
            val t = it.trim()
            t.length >= 3 && parseDateMillis(t) == null && parseSignedAmountPaise(t) == null
        }.orEmpty()
        return RawParsedRow(
            timestamp = timestamp,
            merchant = cleanDescription(desc),
            amountPaise = amountPaise,
            direction = direction,
            reference = extractUtrFromText(desc)
        )
    }

    private fun cleanDescription(raw: String): String {
        val cleaned = raw
            .replace(Regex("^(UPI|IMPS|NEFT|POS|ATM)[-/\\s]+", RegexOption.IGNORE_CASE), "")
            .replace(Regex("/[0-9]{8,}/.*"), "")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '-', '/', '|')
        return cleaned.ifBlank { "Statement Entry" }.take(60)
    }

    private fun extractUtrFromText(text: String): String? {
        return Regex("\\b([0-9]{12})\\b").find(text)?.groupValues?.getOrNull(1)
    }

    private fun parseAmountPaise(raw: String): Long? {
        val signed = parseSignedAmountPaise(raw) ?: return null
        return abs(signed).takeIf { it > 0L }
    }

    private fun parseSignedAmountPaise(raw: String): Long? {
        val cleaned = raw.trim()
            .replace("₹", "")
            .replace("INR", "", ignoreCase = true)
            .replace("Rs.", "", ignoreCase = true)
            .replace("Rs", "", ignoreCase = true)
            .replace(",", "")
            .trim()
        if (cleaned.isBlank() || cleaned == "-" || cleaned == "0" || cleaned == "0.00") return null
        val isParenNeg = cleaned.startsWith("(") && cleaned.endsWith(")")
        val numericStr = cleaned.removePrefix("(").removeSuffix(")").trim()
        val parsed = numericStr.toDoubleOrNull() ?: return null
        val paise = (parsed * 100.0).roundToLong()
        return if (isParenNeg) -abs(paise) else paise
    }

    private fun parseDateMillis(raw: String): Long? {
        if (raw.length < 6 || raw.length > 26) return null
        val token = raw.substringBefore(' ').substringBefore('T').trim()
        val formatters = listOf(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("dd/MM/yy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("dd-MM-yy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("d/M/yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("d-M-yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("dd-MMM-yyyy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("dd MMM yy", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("yyyy/MM/dd", Locale.ENGLISH),
            DateTimeFormatter.ofPattern("MM/dd/yyyy", Locale.ENGLISH)
        )
        for (fmt in formatters) {
            val parsed = runCatching { LocalDate.parse(token, fmt) }.getOrNull()
                ?: runCatching { LocalDate.parse(raw.trim(), fmt) }.getOrNull()
            if (parsed != null) {
                return parsed.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
        }
        return null
    }

    private fun isLikelyDuplicate(
        timestamp: Long,
        amountPaise: Long,
        direction: TransactionDirection,
        reference: String?,
        existing: List<TransactionEntity>
    ): Boolean {
        if (!reference.isNullOrBlank()) {
            if (existing.any { it.transactionReference?.equals(reference, ignoreCase = true) == true }) {
                return true
            }
        }
        val windowMs = 36L * 60 * 60 * 1000L
        return existing.any {
            it.amountPaise == amountPaise &&
                it.transactionDirection == direction &&
                abs(it.timestamp - timestamp) <= windowMs
        }
    }

    private fun splitCsvLine(line: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in line) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch == delimiter && !inQuotes -> {
                    result += current.toString().trim()
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        result += current.toString().trim()
        return result
    }
}
