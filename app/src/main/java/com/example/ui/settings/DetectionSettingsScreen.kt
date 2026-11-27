package com.example.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.detection.notifications.NotificationPermissionHelper
import com.example.detection.paymentparsers.SupportedAppsRegistry
import com.example.ui.theme.LocalFinancialColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetectionSettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val finColors = LocalFinancialColors.current

    var postNotifsGranted by remember {
        mutableStateOf(NotificationPermissionHelper.isPostNotificationsGranted(context))
    }
    var listenerEnabled by remember {
        mutableStateOf(NotificationPermissionHelper.isNotificationListenerEnabled(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                listenerEnabled = NotificationPermissionHelper.isNotificationListenerEnabled(context)
                postNotifsGranted = NotificationPermissionHelper.isPostNotificationsGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        postNotifsGranted = granted
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Transaction Detection") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Notification Listener Access Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Notification Listener Access",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = if (listenerEnabled) {
                                    "Status: Enabled. Only selected UPI & messaging apps are inspected locally."
                                } else {
                                    "Status: Disabled. Enable 'UPI Expense Listener' in Android Settings so payment alerts can be parsed on-device."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (listenerEnabled) finColors.income else finColors.expense
                            )
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(NotificationPermissionHelper.notificationListenerSettingsIntent())
                                    }
                                },
                                modifier = Modifier.fillMaxWidth().testTag("open_listener_settings_button")
                            ) {
                                Text("Open Notification Access Settings")
                            }

                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !postNotifsGranted) {
                                OutlinedButton(
                                    onClick = {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("request_post_notifs_button")
                                ) {
                                    Text("Allow Categorisation Notifications")
                                }
                            }
                        }
                    }
                }

                // Supported UPI & Chat Payment Applications
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Supported UPI & Chat Payment Apps", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "Includes WhatsApp Payments (in-chat confirmations only; casual requests like 'send me ₹500' are ignored automatically).",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            SupportedAppsRegistry.supportedUpiApps.forEach { app ->
                                val installed = SupportedAppsRegistry.isPackageInstalled(context, app.packageName)
                                val enabled = app.packageName in settings.selectedPaymentApps
                                val isWhatsApp = app.packageName == SupportedAppsRegistry.PKG_WHATSAPP ||
                                    app.packageName == SupportedAppsRegistry.PKG_WHATSAPP_BUSINESS
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isWhatsApp) "${app.displayName} (In-Chat)" else app.displayName,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = "${app.packageName} • ${if (installed) "Installed" else "Not installed"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = enabled,
                                        onCheckedChange = { viewModel.togglePaymentApp(app.packageName, it) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Secondary Bank SMS Notification Preview Sources
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Bank SMS Notification Previews", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Reads only notification previews from selected messaging apps. OTPs, promos & balance-only alerts are ignored. No READ_SMS permission used.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = settings.smsDetectionEnabled,
                                    onCheckedChange = viewModel::setSmsDetectionEnabled
                                )
                            }

                            if (settings.smsDetectionEnabled) {
                                SupportedAppsRegistry.supportedSmsApps.forEach { smsApp ->
                                    val installed = SupportedAppsRegistry.isPackageInstalled(context, smsApp.packageName)
                                    val enabled = smsApp.packageName in settings.selectedSmsApps
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(smsApp.displayName, style = MaterialTheme.typography.bodyMedium)
                                            Text(
                                                text = "${smsApp.packageName} • ${if (installed) "Installed" else "Not installed"}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = enabled,
                                            onCheckedChange = { viewModel.toggleSmsApp(smsApp.packageName, it) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}
