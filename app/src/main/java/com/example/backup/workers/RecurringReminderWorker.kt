package com.example.backup.workers

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.app.UpiExpenseApplication
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.models.InvestmentFrequency
import java.util.concurrent.TimeUnit

class RecurringReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? UpiExpenseApplication ?: return Result.failure()
        val container = app.container
        val settings = container.preferencesRepository.currentSettings()
        if (!settings.recurringReminderNotificationsEnabled) return Result.success()

        val now = System.currentTimeMillis()
        val windowStart = now - 24L * 60 * 60 * 1000L
        val twoDaysAhead = now + 2L * 24 * 60 * 60 * 1000L

        // 1. Recurring bills & subscriptions
        val items = container.repository.getActiveRecurringOnce()
        for (item in items) {
            if (!item.reminderEnabled) continue
            if (item.nextDueDate in windowStart..twoDaysAhead) {
                val dueLabel = DateTimeFormatterUtil.formatDate(item.nextDueDate)
                container.notificationManager.showRecurringReminderNotification(
                    recurringId = item.id,
                    title = item.title,
                    amountPaise = item.amountPaise,
                    dueLabel = dueLabel
                )
            }
        }

        // 2. Recurring SIP / LIC / PPF installments
        val investments = container.repository.getAllInvestmentsOnce()
        for (inv in investments) {
            val due = inv.nextDueDate ?: continue
            if (!inv.isActive || inv.frequency == InvestmentFrequency.ONE_TIME) continue
            if (inv.installmentPaise > 0L && due in windowStart..twoDaysAhead) {
                val dueLabel = DateTimeFormatterUtil.formatDate(due)
                container.notificationManager.showInvestmentDueNotification(
                    investmentId = inv.id,
                    title = inv.name,
                    amountPaise = inv.installmentPaise,
                    dueLabel = dueLabel
                )
            }
        }

        // 3. Active Loan EMIs
        val loans = container.repository.getAllLoansOnce()
        for (loan in loans) {
            val due = loan.nextDueDate ?: continue
            if (!loan.isActive || loan.emiPaise <= 0L) continue
            if (due in windowStart..twoDaysAhead) {
                val dueLabel = DateTimeFormatterUtil.formatDate(due)
                container.notificationManager.showLoanEmiDueNotification(
                    loanId = loan.id,
                    title = loan.name,
                    emiPaise = loan.emiPaise,
                    dueLabel = dueLabel
                )
            }
        }

        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "upi_recurring_expense_reminders"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<RecurringReminderWorker>(12, TimeUnit.HOURS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
