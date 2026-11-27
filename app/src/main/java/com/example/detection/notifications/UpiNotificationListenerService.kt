package com.example.detection.notifications

import android.content.ComponentName
import android.content.Intent
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.example.app.UpiExpenseApplication
import com.example.detection.paymentparsers.AmazonPayParser
import com.example.detection.paymentparsers.BhimParser
import com.example.detection.paymentparsers.CredParser
import com.example.detection.paymentparsers.FiMoneyParser
import com.example.detection.paymentparsers.GooglePayParser
import com.example.detection.paymentparsers.JupiterParser
import com.example.detection.paymentparsers.NaviParser
import com.example.detection.paymentparsers.PaytmParser
import com.example.detection.paymentparsers.PhonePeParser
import com.example.detection.paymentparsers.SliceParser
import com.example.detection.paymentparsers.SuperMoneyParser
import com.example.detection.paymentparsers.TransactionParser
import com.example.detection.paymentparsers.WhatsAppPayParser
import com.example.detection.smsnotificationparsers.BankSmsNotificationParser
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class UpiNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val upiParsers: List<TransactionParser> = listOf(
        GooglePayParser(),
        PhonePeParser(),
        PaytmParser(),
        BhimParser(),
        CredParser(),
        AmazonPayParser(),
        SliceParser(),
        JupiterParser(),
        FiMoneyParser(),
        NaviParser(),
        SuperMoneyParser(),
        WhatsAppPayParser()
    )

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isListenerConnected.value = true
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isListenerConnected.value = false
        runCatching {
            requestRebind(ComponentName(this, UpiNotificationListenerService::class.java))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val pkg = sbn.packageName ?: return
        if (pkg == packageName) return

        val app = applicationContext as? UpiExpenseApplication ?: return
        val content = NotificationTextExtractor.extract(sbn) ?: return

        serviceScope.launch {
            val container = app.container
            val settings = container.preferencesRepository.currentSettings()

            val isSelectedUpi = pkg in settings.selectedPaymentApps
            val isSelectedSms = settings.smsDetectionEnabled && pkg in settings.selectedSmsApps

            if (!isSelectedUpi && !isSelectedSms) return@launch

            val parsed = when {
                isSelectedUpi -> {
                    upiParsers.firstOrNull { it.canParse(content) }?.parse(content)
                }
                isSelectedSms -> {
                    BankSmsNotificationParser(settings.selectedSmsApps).parse(content)
                }
                else -> null
            } ?: return@launch

            container.transactionProcessor.process(parsed)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        _isListenerConnected.value = false
        serviceScope.cancel()
    }

    companion object {
        private val _isListenerConnected = MutableStateFlow(false)
        val isListenerConnected: StateFlow<Boolean> = _isListenerConnected.asStateFlow()
    }
}
