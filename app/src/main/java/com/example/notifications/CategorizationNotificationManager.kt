package com.example.notifications

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.app.MainActivity
import com.example.data.entities.CategoryEntity
import com.example.data.entities.TransactionEntity
import com.example.domain.formatting.IndianCurrencyFormatter

class CategorizationNotificationManager(private val context: Context) {

    companion object {
        const val EXTRA_TRANSACTION_ID = "extra_transaction_id"
        const val EXTRA_CATEGORY_ID = "extra_category_id"
        const val EXTRA_CATEGORY_NAME = "extra_category_name"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
        const val EXTRA_INVESTMENT_ID = "extra_investment_id"
        const val EXTRA_LOAN_ID = "extra_loan_id"
        const val ACTION_SELECT_CATEGORY = "com.expensemanager.upi.ACTION_SELECT_CATEGORY"
        const val ACTION_PAY_INVESTMENT = "com.expensemanager.upi.ACTION_PAY_INVESTMENT"
        const val ACTION_PAY_LOAN_EMI = "com.expensemanager.upi.ACTION_PAY_LOAN_EMI"
    }

    fun hasPostNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showCategorizationNotification(
        transaction: TransactionEntity,
        suggestedCategories: List<CategoryEntity>,
        isPossibleDuplicate: Boolean = false
    ) {
        if (!hasPostNotificationPermission()) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val notificationId = transaction.id.hashCode() and 0x7FFFFFFF
        val formattedAmount = IndianCurrencyFormatter.formatPaise(transaction.amountPaise)
        val primarySuggestion = suggestedCategories.firstOrNull()

        val title = if (isPossibleDuplicate) {
            "Possible duplicate • $formattedAmount"
        } else {
            "Paid $formattedAmount to ${transaction.merchantName}"
        }

        val summaryLines = buildString {
            append("App: ${transaction.paymentApp}")
            if (primarySuggestion != null) {
                append(" • Suggested: ${primarySuggestion.name}")
            }
            if (isPossibleDuplicate) {
                append("\nTap Edit to review possible duplicate.")
            }
        }

        val openDetailIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TRANSACTION_ID, transaction.id)
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openDetailIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_CATEGORIZATION)
            .setSmallIcon(R.drawable.ic_stat_upi_rupee)
            .setContentTitle(title)
            .setContentText(
                primarySuggestion?.let { "${transaction.paymentApp} • Tap to save as ${it.name}" }
                    ?: "Tap to choose category"
            )
            .setStyle(NotificationCompat.BigTextStyle().bigText(summaryLines))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)

        suggestedCategories.take(2).forEachIndexed { index, category ->
            val actionIntent = Intent(context, CategoryActionReceiver::class.java).apply {
                action = ACTION_SELECT_CATEGORY
                putExtra(EXTRA_TRANSACTION_ID, transaction.id)
                putExtra(EXTRA_CATEGORY_ID, category.id)
                putExtra(EXTRA_CATEGORY_NAME, category.name)
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            }
            val pendingAction = PendingIntent.getBroadcast(
                context,
                notificationId * 10 + index + 1,
                actionIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, category.name, pendingAction)
        }

        builder.addAction(0, "Choose", contentPendingIntent)

        nm.notify(notificationId, builder.build())
    }

    fun showBudgetWarningNotification(
        budgetName: String,
        percentUsed: Int,
        spentPaise: Long,
        limitPaise: Long
    ) {
        if (!hasPostNotificationPermission()) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notificationId = ("budget_$budgetName").hashCode() and 0x7FFFFFFF

        val spentStr = IndianCurrencyFormatter.formatPaise(spentPaise)
        val limitStr = IndianCurrencyFormatter.formatPaise(limitPaise)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_BUDGET_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_upi_rupee)
            .setContentTitle("$budgetName at $percentUsed%")
            .setContentText("Spent $spentStr of $limitStr this month.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        nm.notify(notificationId, notification)
    }

    fun showRecurringReminderNotification(
        recurringId: String,
        title: String,
        amountPaise: Long,
        dueLabel: String
    ) {
        if (!hasPostNotificationPermission()) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notificationId = ("recurring_$recurringId").hashCode() and 0x7FFFFFFF

        val amountStr = IndianCurrencyFormatter.formatPaise(amountPaise)
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_RECURRING_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_upi_rupee)
            .setContentTitle("Upcoming bill: $title ($amountStr)")
            .setContentText("Due $dueLabel. Confirm inside Kosh once paid.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        nm.notify(notificationId, notification)
    }

    fun showInvestmentDueNotification(
        investmentId: String,
        title: String,
        amountPaise: Long,
        dueLabel: String
    ) {
        if (!hasPostNotificationPermission()) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notificationId = ("inv_$investmentId").hashCode() and 0x7FFFFFFF
        val amountStr = IndianCurrencyFormatter.formatPaise(amountPaise)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val payIntent = Intent(context, InvestmentActionReceiver::class.java).apply {
            action = ACTION_PAY_INVESTMENT
            putExtra(EXTRA_INVESTMENT_ID, investmentId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val payPi = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            payIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_RECURRING_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_upi_rupee)
            .setContentTitle("SIP / Investment due: $title")
            .setContentText("$amountStr due $dueLabel • 1-tap to log & debit linked account.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .addAction(0, "Pay $amountStr", payPi)
            .build()

        nm.notify(notificationId, notification)
    }

    fun showLoanEmiDueNotification(
        loanId: String,
        title: String,
        emiPaise: Long,
        dueLabel: String
    ) {
        if (!hasPostNotificationPermission()) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val notificationId = ("loan_$loanId").hashCode() and 0x7FFFFFFF
        val amountStr = IndianCurrencyFormatter.formatPaise(emiPaise)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val payIntent = Intent(context, InvestmentActionReceiver::class.java).apply {
            action = ACTION_PAY_LOAN_EMI
            putExtra(EXTRA_LOAN_ID, loanId)
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
        }
        val payPi = PendingIntent.getBroadcast(
            context,
            notificationId + 1,
            payIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_RECURRING_REMINDERS)
            .setSmallIcon(R.drawable.ic_stat_upi_rupee)
            .setContentTitle("EMI Due: $title")
            .setContentText("$amountStr due $dueLabel • Tap to pay EMI now.")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .addAction(0, "Pay EMI", payPi)
            .build()

        nm.notify(notificationId, notification)
    }

    fun dismissNotification(notificationId: Int) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.cancel(notificationId)
    }
}
