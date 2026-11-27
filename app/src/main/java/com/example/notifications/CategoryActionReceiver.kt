package com.example.notifications

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.example.R
import com.example.app.UpiExpenseApplication
import com.example.domain.formatting.IndianCurrencyFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CategoryActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != CategorizationNotificationManager.ACTION_SELECT_CATEGORY) return

        val transactionId = intent.getStringExtra(CategorizationNotificationManager.EXTRA_TRANSACTION_ID) ?: return
        val categoryId = intent.getStringExtra(CategorizationNotificationManager.EXTRA_CATEGORY_ID) ?: return
        val categoryName = intent.getStringExtra(CategorizationNotificationManager.EXTRA_CATEGORY_NAME) ?: "Category"
        val notificationId = intent.getIntExtra(CategorizationNotificationManager.EXTRA_NOTIFICATION_ID, 0)

        val pendingResult = goAsync()
        val app = context.applicationContext as? UpiExpenseApplication
        if (app == null) {
            pendingResult.finish()
            return
        }

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val container = app.container
                val settings = container.preferencesRepository.currentSettings()
                val tx = container.repository.getTransactionById(transactionId)
                if (tx != null) {
                    container.repository.categorizeTransaction(
                        transactionId = transactionId,
                        categoryId = categoryId,
                        learnMerchantRule = settings.merchantLearningEnabled
                    )
                    val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    if (nm != null && notificationId != 0) {
                        val amountStr = IndianCurrencyFormatter.formatPaise(tx.amountPaise)
                        val confirmation = NotificationCompat.Builder(context, NotificationChannels.CHANNEL_CATEGORIZATION)
                            .setSmallIcon(R.drawable.ic_stat_upi_rupee)
                            .setContentTitle("Saved: $amountStr • $categoryName")
                            .setContentText("${tx.merchantName} categorised")
                            .setAutoCancel(true)
                            .setTimeoutAfter(3500L)
                            .build()
                        nm.notify(notificationId, confirmation)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
