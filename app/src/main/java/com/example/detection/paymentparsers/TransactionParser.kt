package com.example.detection.paymentparsers

import com.example.domain.models.ParsedTransaction

data class NotificationContent(
    val packageName: String,
    val title: String,
    val text: String,
    val bigText: String = "",
    val subText: String = "",
    val messagingLines: List<String> = emptyList(),
    val postTimeMillis: Long = System.currentTimeMillis()
) {
    fun combinedText(): String {
        return listOf(title, text, bigText, subText, messagingLines.joinToString(" "))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .joinToString(" | ")
    }
}

interface TransactionParser {
    val parserId: String
    fun canParse(content: NotificationContent): Boolean
    fun parse(content: NotificationContent): ParsedTransaction?
}
