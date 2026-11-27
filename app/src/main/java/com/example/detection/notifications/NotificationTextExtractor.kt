package com.example.detection.notifications

import android.app.Notification
import android.os.Bundle
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import com.example.detection.paymentparsers.NotificationContent

object NotificationTextExtractor {

    fun extract(sbn: StatusBarNotification): NotificationContent? {
        val notification = sbn.notification ?: return null
        if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null
        if ((notification.flags and Notification.FLAG_ONGOING_EVENT) != 0) return null

        val extras: Bundle = notification.extras ?: Bundle.EMPTY
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()

        val messagingLines = extractMessagingLines(notification)

        if (title.isBlank() && text.isBlank() && bigText.isBlank() && messagingLines.isEmpty()) {
            return null
        }

        return NotificationContent(
            packageName = sbn.packageName.orEmpty(),
            title = title,
            text = text,
            bigText = bigText,
            subText = subText,
            messagingLines = messagingLines,
            postTimeMillis = sbn.postTime.takeIf { it > 0L } ?: System.currentTimeMillis()
        )
    }

    private fun extractMessagingLines(notification: Notification): List<String> {
        return try {
            val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
            style?.messages
                ?.mapNotNull { msg ->
                    val sender = msg.person?.name?.toString()?.trim()
                    val body = msg.text?.toString()?.trim()
                    when {
                        !sender.isNullOrBlank() && !body.isNullOrBlank() -> "$sender: $body"
                        !body.isNullOrBlank() -> body
                        else -> null
                    }
                }
                .orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
    }
}
