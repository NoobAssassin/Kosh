package com.example.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.example.R

object NotificationChannels {
    const val CHANNEL_CATEGORIZATION = "upi_categorization"
    const val CHANNEL_BUDGET_ALERTS = "budget_alerts"
    const val CHANNEL_RECURRING_REMINDERS = "recurring_reminders"
    const val CHANNEL_BACKUP_STATUS = "backup_status"

    fun createAll(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val channels = listOf(
            NotificationChannel(
                CHANNEL_CATEGORIZATION,
                context.getString(R.string.channel_categorization_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_categorization_desc)
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_BUDGET_ALERTS,
                context.getString(R.string.channel_budget_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.channel_budget_desc)
            },
            NotificationChannel(
                CHANNEL_RECURRING_REMINDERS,
                context.getString(R.string.channel_recurring_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.channel_recurring_desc)
            },
            NotificationChannel(
                CHANNEL_BACKUP_STATUS,
                context.getString(R.string.channel_backup_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.channel_backup_desc)
            }
        )

        nm.createNotificationChannels(channels)
    }
}
