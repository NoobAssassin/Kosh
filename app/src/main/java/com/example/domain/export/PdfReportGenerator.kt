package com.example.domain.export

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.example.data.entities.AccountAliasEntity
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.CategorySpend
import com.example.domain.models.NeedsWantsFutureSummary
import com.example.domain.models.NetWorthSummary
import java.io.OutputStream

data class MonthlyPdfReportData(
    val year: Int,
    val month: Int,
    val totalIncomePaise: Long,
    val totalExpensePaise: Long,
    val monthlyInvestedPaise: Long,
    val monthlySavedPaise: Long,
    val netWorth: NetWorthSummary,
    val needsWantsFuture: NeedsWantsFutureSummary,
    val topCategories: List<CategorySpend>,
    val accounts: List<AccountAliasEntity>
)

object PdfReportGenerator {

    fun writeMonthlyReport(outputStream: OutputStream, data: MonthlyPdfReportData) {
        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.parseColor("#111315")
            textSize = 22f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val subtitlePaint = Paint().apply {
            color = Color.parseColor("#525860")
            textSize = 11f
            isAntiAlias = true
        }
        val sectionPaint = Paint().apply {
            color = Color.parseColor("#111315")
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            isAntiAlias = true
        }
        val bodyPaint = Paint().apply {
            color = Color.parseColor("#1F2429")
            textSize = 11.5f
            isAntiAlias = true
        }
        val valuePaint = Paint().apply {
            color = Color.parseColor("#111315")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
            isAntiAlias = true
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#E2E4E8")
            strokeWidth = 1f
        }

        val left = 44f
        val right = 551f
        var y = 56f

        canvas.drawText("Kosh • Monthly Financial Statement", left, y, titlePaint)
        y += 20f
        canvas.drawText(
            "Period: ${DateTimeFormatterUtil.formatMonthYear(data.year, data.month)}   •   Generated: ${DateTimeFormatterUtil.formatDate(System.currentTimeMillis())}",
            left,
            y,
            subtitlePaint
        )
        y += 16f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 26f

        // Cashflow summary
        canvas.drawText("Monthly Cashflow Summary", left, y, sectionPaint)
        y += 20f
        val cashRows = listOf(
            "Total Income" to IndianCurrencyFormatter.formatPaise(data.totalIncomePaise),
            "Total Expenses" to IndianCurrencyFormatter.formatPaise(data.totalExpensePaise),
            "Invested (SIP / LIC / MF)" to IndianCurrencyFormatter.formatPaise(data.monthlyInvestedPaise),
            "Saved to Goals" to IndianCurrencyFormatter.formatPaise(data.monthlySavedPaise),
            "Net Retained" to IndianCurrencyFormatter.formatPaise(data.totalIncomePaise - data.totalExpensePaise)
        )
        for ((label, value) in cashRows) {
            canvas.drawText(label, left, y, bodyPaint)
            canvas.drawText(value, right, y, valuePaint)
            y += 18f
        }

        y += 12f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 24f

        // Net Worth
        canvas.drawText("Net Worth Snapshot", left, y, sectionPaint)
        y += 20f
        val nwRows = listOf(
            "Liquid Bank Balances" to IndianCurrencyFormatter.formatPaise(data.netWorth.bankBalancesPaise),
            "Investment Portfolio Value" to IndianCurrencyFormatter.formatPaise(data.netWorth.investmentsValuePaise),
            "Savings Goal Corpus" to IndianCurrencyFormatter.formatPaise(data.netWorth.savingsCorpusPaise),
            "Loans & Credit Liabilities" to "- ${IndianCurrencyFormatter.formatPaise(data.netWorth.liabilitiesPaise)}",
            "Net Worth" to IndianCurrencyFormatter.formatPaise(data.netWorth.netWorthPaise)
        )
        for ((label, value) in nwRows) {
            canvas.drawText(label, left, y, bodyPaint)
            canvas.drawText(value, right, y, valuePaint)
            y += 18f
        }

        y += 12f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 24f

        // 50/30/20 Breakdown
        canvas.drawText("50 / 30 / 20 Allocation", left, y, sectionPaint)
        y += 20f
        val nwf = data.needsWantsFuture
        val nwfRows = listOf(
            "Needs (Target 50%)" to "${IndianCurrencyFormatter.formatPaise(nwf.needsPaise)} (${"%.1f".format(nwf.needsPercent)}%)",
            "Wants (Target 30%)" to "${IndianCurrencyFormatter.formatPaise(nwf.wantsPaise)} (${"%.1f".format(nwf.wantsPercent)}%)",
            "Future / Invest & Save (Target 20%)" to "${IndianCurrencyFormatter.formatPaise(nwf.futurePaise)} (${"%.1f".format(nwf.futurePercent)}%)"
        )
        for ((label, value) in nwfRows) {
            canvas.drawText(label, left, y, bodyPaint)
            canvas.drawText(value, right, y, valuePaint)
            y += 18f
        }

        y += 12f
        canvas.drawLine(left, y, right, y, linePaint)
        y += 24f

        // Top Spending Categories
        canvas.drawText("Top Expense Categories", left, y, sectionPaint)
        y += 20f
        if (data.topCategories.isEmpty()) {
            canvas.drawText("No categorized expenses recorded for this month.", left, y, subtitlePaint)
            y += 18f
        } else {
            for (cat in data.topCategories.take(8)) {
                canvas.drawText(cat.categoryName, left, y, bodyPaint)
                canvas.drawText(
                    "${IndianCurrencyFormatter.formatPaise(cat.amountPaise)} (${cat.percentageOfTotal.toInt()}%)",
                    right,
                    y,
                    valuePaint
                )
                y += 18f
            }
        }

        if (data.accounts.isNotEmpty() && y < 740f) {
            y += 12f
            canvas.drawLine(left, y, right, y, linePaint)
            y += 24f
            canvas.drawText("Linked Accounts", left, y, sectionPaint)
            y += 20f
            for (acc in data.accounts.take(6)) {
                if (y > 800f) break
                val suffix = acc.maskedAccountSuffix?.let { " ••$it" }.orEmpty()
                canvas.drawText("${acc.displayName}$suffix (${acc.accountType.label})", left, y, bodyPaint)
                canvas.drawText(IndianCurrencyFormatter.formatPaise(acc.currentBalancePaise), right, y, valuePaint)
                y += 18f
            }
        }

        document.finishPage(page)
        document.writeTo(outputStream)
        document.close()
    }
}
