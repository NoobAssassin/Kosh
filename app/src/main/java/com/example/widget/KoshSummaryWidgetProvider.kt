package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R
import com.example.app.MainActivity
import com.example.app.UpiExpenseApplication
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.formatting.IndianCurrencyFormatter
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDate

class KoshSummaryWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateAllWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private suspend fun updateAllWidgets(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val app = context.applicationContext as? UpiExpenseApplication
        var spendText = "₹0"
        var bankText = "₹0"
        var headroomText = "Tap to open Kosh"

        if (app != null) {
            runCatching {
                val repo = app.container.repository
                val today = LocalDate.now()
                val (start, end) = DateTimeFormatterUtil.monthBoundsMillis(today.year, today.monthValue)
                val txs = repo.getTransactionsInPeriodOnce(start, end)
                    .filter { it.status == TransactionStatus.SUCCESS || it.status == TransactionStatus.REFUNDED || it.status == TransactionStatus.REVERSED }

                val totalExpense = txs.filter {
                    it.transactionDirection == TransactionDirection.DEBIT && it.transactionType == TransactionType.EXPENSE
                }.sumOf { it.amountPaise }
                val refunds = txs.filter {
                    it.transactionType == TransactionType.REFUND || it.transactionType == TransactionType.REVERSAL
                }.sumOf { it.amountPaise }
                val netSpend = (totalExpense - refunds).coerceAtLeast(0L)

                val accounts = repo.getAllAccountAliasesOnce()
                val totalBank = accounts.sumOf { it.currentBalancePaise }

                val overallBudget = repo.getBudgetsForMonthOnce(today.monthValue, today.year)
                    .firstOrNull { it.categoryId == "OVERALL" }
                val settings = app.container.preferencesRepository.currentSettings()
                val totalIncome = txs.filter {
                    it.transactionDirection == TransactionDirection.CREDIT && it.transactionType == TransactionType.INCOME
                }.sumOf { it.amountPaise }
                val effectiveIncome = maxOf(settings.expectedMonthlyIncomePaise, totalIncome)

                spendText = IndianCurrencyFormatter.formatPaise(netSpend)
                bankText = IndianCurrencyFormatter.formatPaise(totalBank)
                headroomText = when {
                    overallBudget != null && overallBudget.monthlyLimitPaise > 0L -> {
                        val left = overallBudget.monthlyLimitPaise - netSpend
                        if (left >= 0L) "${IndianCurrencyFormatter.formatPaise(left)} budget left this month"
                        else "Over budget by ${IndianCurrencyFormatter.formatPaise(-left)}"
                    }
                    effectiveIncome > 0L -> {
                        val left = effectiveIncome - netSpend
                        if (left >= 0L) "${IndianCurrencyFormatter.formatPaise(left)} monthly income headroom"
                        else "Exceeded income by ${IndianCurrencyFormatter.formatPaise(-left)}"
                    }
                    else -> "${DateTimeFormatterUtil.formatMonthYear(today.year, today.monthValue)} • ${accounts.size} accounts"
                }
            }
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openAppPi = PendingIntent.getActivity(
            context,
            401,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val addIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_ADD_TX, true)
        }
        val addPi = PendingIntent.getActivity(
            context,
            402,
            addIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        for (widgetId in appWidgetIds) {
            val views = RemoteViews(context.packageName, R.layout.widget_kosh_summary).apply {
                setTextViewText(R.id.widget_month_spend, spendText)
                setTextViewText(R.id.widget_bank_balance, bankText)
                setTextViewText(R.id.widget_headroom, headroomText)
                setOnClickPendingIntent(R.id.widget_root, openAppPi)
                setOnClickPendingIntent(R.id.widget_add_button, addPi)
            }
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    companion object {
        const val EXTRA_OPEN_ADD_TX = "extra_open_add_tx"

        fun requestUpdate(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, KoshSummaryWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    val intent = Intent(context, KoshSummaryWidgetProvider::class.java).apply {
                        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                    }
                    context.sendBroadcast(intent)
                }
            }
        }
    }
}
