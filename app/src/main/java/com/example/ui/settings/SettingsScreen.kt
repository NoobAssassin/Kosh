package com.example.ui.settings

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.detection.notifications.NotificationPermissionHelper
import com.example.detection.paymentparsers.SupportedAppsRegistry
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.models.ThemeMode
import com.example.ui.components.BiometricLockHelper
import com.example.ui.components.KeyValueRow
import com.example.ui.theme.LocalFinancialColors
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onOpenDetectionSettings: () -> Unit,
    onOpenMerchants: () -> Unit,
    onOpenBackupRestore: () -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenOnboarding: () -> Unit,
    onOpenAccounts: () -> Unit = {},
    onOpenBudgets: () -> Unit = {},
    onOpenSplits: () -> Unit = {},
    onOpenStatementImport: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val settings = state.settings
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val activity = context as? FragmentActivity
    val scope = rememberCoroutineScope()
    val finColors = LocalFinancialColors.current

    var listenerEnabled by remember {
        mutableStateOf(NotificationPermissionHelper.isNotificationListenerEnabled(context))
    }
    var postNotifsGranted by remember {
        mutableStateOf(NotificationPermissionHelper.isPostNotificationsGranted(context))
    }
    var batteryUnrestricted by remember {
        mutableStateOf(NotificationPermissionHelper.isIgnoringBatteryOptimizations(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                listenerEnabled = NotificationPermissionHelper.isNotificationListenerEnabled(context)
                postNotifsGranted = NotificationPermissionHelper.isPostNotificationsGranted(context)
                batteryUnrestricted = NotificationPermissionHelper.isIgnoringBatteryOptimizations(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val csv = viewModel.generateCsvExport()
                    context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray(Charsets.UTF_8)) }
                }.onSuccess {
                    Toast.makeText(context, "CSV exported successfully", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "CSV export failed", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .testTag("settings_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineMedium
                    )
                }

                // Appearance & Currency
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
                            Text("Appearance & Currency", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ThemeMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = settings.themeMode == mode,
                                        onClick = { viewModel.setThemeMode(mode) },
                                        label = { Text(mode.name.lowercase().replaceFirstChar(Char::uppercase)) },
                                        modifier = Modifier.testTag("theme_${mode.name.lowercase()}")
                                    )
                                }
                            }
                            ToggleRow(
                                icon = Icons.Filled.Palette,
                                title = "Material You Dynamic Color",
                                subtitle = "Match accent palette to your Android wallpaper (Android 12+)",
                                checked = settings.useDynamicColor,
                                onCheckedChange = viewModel::setUseDynamicColor
                            )
                            Text(
                                text = "Primary Currency: Indian Rupee (INR ₹) • Locale: English (India)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // Core Feature Navigation
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column {
                            SettingsNavRow(
                                icon = Icons.Filled.AccountBalance,
                                title = "Bank Accounts & Self-Transfers",
                                subtitle = "Manage bank balances and account-to-account transfers",
                                onClick = onOpenAccounts,
                                modifier = Modifier.testTag("settings_accounts_row")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsNavRow(
                                icon = Icons.Filled.PieChart,
                                title = "Ideal Caps & Monthly Budgets",
                                subtitle = "Set % of income spending caps and category budgets",
                                onClick = onOpenBudgets,
                                modifier = Modifier.testTag("settings_budgets_row")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsNavRow(
                                icon = Icons.Filled.Group,
                                title = "Splits & IOUs",
                                subtitle = "Track shared bills, money lent, and money owed",
                                onClick = onOpenSplits,
                                modifier = Modifier.testTag("settings_splits_row")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsNavRow(
                                icon = Icons.Filled.FileUpload,
                                title = "Import CSV Bank Statement",
                                subtitle = "Batch import bank or UPI CSV statements with duplicate detection",
                                onClick = onOpenStatementImport,
                                modifier = Modifier.testTag("settings_import_row")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsNavRow(
                                icon = Icons.Filled.NotificationsActive,
                                title = "Notification Detection & UPI Apps",
                                subtitle = if (listenerEnabled) "Notification Access active" else "Action needed: Grant Notification Access",
                                onClick = onOpenDetectionSettings,
                                modifier = Modifier.testTag("settings_detection_row")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsNavRow(
                                icon = Icons.Filled.Store,
                                title = "Learned Merchant Rules",
                                subtitle = "Edit or remove automatic category mappings",
                                onClick = onOpenMerchants,
                                modifier = Modifier.testTag("settings_merchants_row")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsNavRow(
                                icon = Icons.Filled.CloudUpload,
                                title = "Google Drive Backup & Restore",
                                subtitle = settings.connectedGoogleEmail ?: "AES-256-GCM encrypted backup (Not connected)",
                                onClick = onOpenBackupRestore,
                                modifier = Modifier.testTag("settings_backup_row")
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsNavRow(
                                icon = Icons.Filled.Download,
                                title = "Export CSV Ledger",
                                subtitle = "Save all transactions as an offline CSV file",
                                onClick = { csvLauncher.launch("kosh_expenses_${System.currentTimeMillis()}.csv") }
                            )
                        }
                    }
                }

                // Learning, Notifications & Security Toggles
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Intelligence, Alerts & Security", style = MaterialTheme.typography.titleSmall)
                            ToggleRow(
                                icon = Icons.Filled.Psychology,
                                title = "Learn Merchant Categories",
                                subtitle = "Remember category corrections for future payments",
                                checked = settings.merchantLearningEnabled,
                                onCheckedChange = viewModel::setMerchantLearningEnabled
                            )
                            ToggleRow(
                                icon = Icons.Filled.NotificationsActive,
                                title = "Categorisation Notifications",
                                subtitle = "Show quick category actions after UPI payments",
                                checked = settings.categorizationNotificationsEnabled,
                                onCheckedChange = viewModel::setCategorizationNotificationsEnabled
                            )
                            ToggleRow(
                                icon = Icons.Filled.NotificationsActive,
                                title = "Budget & Recurring Alerts",
                                subtitle = "Notify on spending limits and upcoming due bills",
                                checked = settings.budgetWarningNotificationsEnabled,
                                onCheckedChange = {
                                    viewModel.setBudgetWarningNotificationsEnabled(it)
                                    viewModel.setRecurringRemindersEnabled(it)
                                }
                            )
                            ToggleRow(
                                icon = Icons.Filled.Fingerprint,
                                title = "Biometric App Lock",
                                subtitle = "Require fingerprint, face, or device PIN on launch",
                                checked = settings.biometricLockEnabled,
                                onCheckedChange = { wantEnable ->
                                    if (!wantEnable) {
                                        viewModel.setBiometricLockEnabled(false)
                                    } else if (activity != null && BiometricLockHelper.isBiometricOrDeviceCredentialAvailable(context)) {
                                        BiometricLockHelper.authenticate(
                                            activity = activity,
                                            title = "Enable Biometric App Lock",
                                            subtitle = "Verify your identity to protect your ledger",
                                            onSuccess = { viewModel.setBiometricLockEnabled(true) },
                                            onError = { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                            }
                                        )
                                    } else {
                                        Toast.makeText(
                                            context,
                                            "Set up screen lock or fingerprint in Android Settings first.",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                }
                            )
                        }
                    }
                }

                // Diagnostics & OnePlus OxygenOS Guidance
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("diagnostics_card"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("System Diagnostics", style = MaterialTheme.typography.titleSmall)
                            KeyValueRow(
                                label = "Notification Listener Access",
                                value = if (listenerEnabled) "Granted" else "Not granted",
                                valueColor = if (listenerEnabled) finColors.income else finColors.expense,
                                useMonoValue = false
                            )
                            KeyValueRow(
                                label = "Listener Service Binding",
                                value = if (state.isListenerServiceConnected) "Connected" else if (listenerEnabled) "Pending OS bind" else "Inactive",
                                valueColor = if (state.isListenerServiceConnected) finColors.income else finColors.expense,
                                useMonoValue = false
                            )
                            KeyValueRow(
                                label = "Notification Permission (Android 13+)",
                                value = if (postNotifsGranted) "Granted" else "Denied (saved in-app only)",
                                valueColor = if (postNotifsGranted) finColors.income else finColors.expense,
                                useMonoValue = false
                            )
                            KeyValueRow(
                                label = "Selected UPI & Pay Apps",
                                value = settings.selectedPaymentApps
                                    .map { SupportedAppsRegistry.displayNameForPackage(it) }
                                    .joinToString(", ")
                                    .ifBlank { "None" },
                                useMonoValue = false
                            )
                            KeyValueRow(
                                label = "Last Successful Detection",
                                value = settings.lastSuccessfulDetectionTimestamp?.let { DateTimeFormatterUtil.formatDateTime(it) } ?: "None yet"
                            )
                            KeyValueRow(
                                label = "Last Encrypted Backup",
                                value = settings.lastBackupTimestamp?.let { DateTimeFormatterUtil.formatDateTime(it) } ?: "Never"
                            )
                            KeyValueRow(
                                label = "Stored Transactions",
                                value = state.detectedTransactionCount.toString()
                            )
                            KeyValueRow(
                                label = "Unresolved Events",
                                value = state.unresolvedEventCount.toString()
                            )

                            if (!batteryUnrestricted) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "OxygenOS / OnePlus Tip: If payment notifications stop arriving in the background, allow background activity for Kosh under App Info > Battery usage.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = finColors.pending
                                )
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(NotificationPermissionHelper.batteryOptimizationSettingsIntent())
                                        }
                                    }
                                ) {
                                    Text("Open Battery Settings")
                                }
                            }
                        }
                    }
                }

                // Privacy & About
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column {
                            SettingsNavRow(
                                icon = Icons.Filled.PrivacyTip,
                                title = "Privacy Policy & Data Safeguards",
                                subtitle = "Offline Room storage, zero raw SMS upload, zero ads",
                                onClick = onOpenPrivacyPolicy
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            SettingsNavRow(
                                icon = Icons.Filled.Info,
                                title = "Setup & Permission Guide",
                                subtitle = "Kosh v2.0 • Revisit onboarding",
                                onClick = onOpenOnboarding
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}

@Composable
private fun ToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
