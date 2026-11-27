package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.app.UpiExpenseApplication
import com.example.widget.KoshSummaryWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class InvestmentActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(CategorizationNotificationManager.EXTRA_NOTIFICATION_ID, -1)
        if (notificationId != -1) {
            CategorizationNotificationManager(context).dismissNotification(notificationId)
        }

        val app = context.applicationContext as? UpiExpenseApplication ?: return
        val pendingResult = goAsync()

        when (intent.action) {
            CategorizationNotificationManager.ACTION_PAY_INVESTMENT -> {
                val invId = intent.getStringExtra(CategorizationNotificationManager.EXTRA_INVESTMENT_ID)
                if (invId.isNullOrBlank()) {
                    pendingResult.finish()
                    return
                }
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = app.container.repository
                        val inv = repo.getInvestmentById(invId)
                        if (inv != null && inv.installmentPaise > 0L) {
                            val accountId = inv.accountId ?: repo.getAllAccountAliasesOnce().firstOrNull { it.isDefault }?.id
                            repo.recordInvestmentInstallment(
                                investmentId = inv.id,
                                amountPaise = inv.installmentPaise,
                                currentValueIncreasePaise = inv.installmentPaise,
                                accountId = accountId,
                                notes = "Paid via 1-tap notification reminder"
                            )
                            KoshSummaryWidgetProvider.requestUpdate(context)
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            CategorizationNotificationManager.ACTION_PAY_LOAN_EMI -> {
                val loanId = intent.getStringExtra(CategorizationNotificationManager.EXTRA_LOAN_ID)
                if (loanId.isNullOrBlank()) {
                    pendingResult.finish()
                    return
                }
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = app.container.repository
                        val loan = repo.getLoanById(loanId)
                        if (loan != null && loan.emiPaise > 0L) {
                            val accountId = loan.linkedAccountId ?: repo.getAllAccountAliasesOnce().firstOrNull { it.isDefault }?.id
                            repo.recordLoanEmiPayment(
                                loanId = loan.id,
                                amountPaise = loan.emiPaise,
                                accountId = accountId,
                                notes = "Paid EMI via 1-tap notification reminder"
                            )
                            KoshSummaryWidgetProvider.requestUpdate(context)
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            else -> pendingResult.finish()
        }
    }
}
