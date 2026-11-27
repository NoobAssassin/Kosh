package com.example.ui.backup

import android.app.Activity
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.backup.googledrive.DriveFileItem
import com.example.backup.googledrive.GoogleDriveClient
import com.example.backup.restore.RestoreMode
import com.example.domain.formatting.DateTimeFormatterUtil
import com.example.domain.models.BackupStatus
import com.example.ui.theme.LocalFinancialColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupRestoreScreen(
    viewModel: BackupViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    val finColors = LocalFinancialColors.current

    var showSetupGuide by remember { mutableStateOf(false) }
    var clientIdInput by remember(state.settings.googleOAuthWebClientId) {
        mutableStateOf(state.settings.googleOAuthWebClientId)
    }

    var showPassphraseBackupDialog by remember { mutableStateOf(false) }
    var showAutoBackupPassphraseDialog by remember { mutableStateOf(false) }
    var showLocalBackupDialog by remember { mutableStateOf(false) }
    var selectedDriveFileForRestore by remember { mutableStateOf<DriveFileItem?>(null) }
    var pendingLocalRestoreBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingLocalRestoreName by remember { mutableStateOf("backup.upibak") }

    val consentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.onDriveConsentResult(result.data)
    }

    LaunchedEffect(Unit) {
        if (state.settings.connectedGoogleEmail != null && state.firebaseUid == null) {
            viewModel.attemptAutoSignInIfNeeded(context)
        }
    }

    LaunchedEffect(state.pendingConsentIntentSender) {
        val sender = state.pendingConsentIntentSender ?: return@LaunchedEffect
        consentLauncher.launch(IntentSenderRequest.Builder(sender).build())
    }

    var localExportPassphrase by remember { mutableStateOf("") }
    val exportLocalEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null && localExportPassphrase.length >= 6) {
            val pass = localExportPassphrase
            localExportPassphrase = ""
            scope.launch {
                runCatching {
                    val bytes = viewModel.createLocalEncryptedBackupBytes(pass)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                }.onSuccess {
                    Toast.makeText(context, "Encrypted backup saved locally", Toast.LENGTH_SHORT).show()
                }.onFailure {
                    Toast.makeText(context, "Local backup export failed", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val importLocalEncryptedLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()?.let { bytes ->
                pendingLocalRestoreBytes = bytes
                pendingLocalRestoreName = uri.lastPathSegment ?: "local_backup.upibak"
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Backup & Restore") },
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
                    .widthIn(max = 680.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (state.isBusy) {
                    item {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }

                state.statusMessage?.let { msg ->
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = finColors.incomeContainer),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                state.errorMessage?.let { err ->
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = finColors.expenseContainer),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = err,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                }

                // Connected Google Account Card
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val connectedEmail = state.firebaseEmail ?: state.settings.connectedGoogleEmail
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.CloudDone, contentDescription = "Google Account", tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text("Google & Firebase Account (Single Account)", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = connectedEmail ?: "Not signed in",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                text = "Drive Scope: drive.file only • Folder: ${GoogleDriveClient.BACKUP_FOLDER_NAME}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (connectedEmail == null || state.firebaseUid == null) {
                                Button(
                                    onClick = { activity?.let { viewModel.connectGoogleAccount(it) } },
                                    modifier = Modifier.fillMaxWidth().testTag("connect_google_button")
                                ) {
                                    Text("Sign in with Google")
                                }
                            }
                            if (connectedEmail != null) {
                                OutlinedButton(
                                    onClick = viewModel::disconnectGoogleAccount,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("Sign Out & Reset Account")
                                }
                            }
                        }
                    }
                }

                // Firebase Cloud Sync Card (auth-gated & keyed by uid)
                item {
                    val uid = state.firebaseUid
                    androidx.compose.runtime.key(uid) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text("Firebase Firestore Cloud Sync", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "Syncs only structured ledger amounts, merchants, categories, and notes under your private UID. Raw notification or SMS text is never uploaded.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                when (val syncState = state.cloudSyncState) {
                                    CloudSyncState.Unauthenticated -> {
                                        Text(
                                            text = "Sign in with Google above to enable Firebase Cloud Sync.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    CloudSyncState.Loading -> {
                                        Text(
                                            text = "Connecting to Firebase Cloud...",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    is CloudSyncState.Ready -> {
                                        Text(
                                            text = "${syncState.cloudTransactions.size} structured transaction(s) stored in your Firebase account.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = finColors.income
                                        )
                                    }
                                    is CloudSyncState.Error -> {
                                        Text(
                                            text = syncState.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = finColors.expense
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = viewModel::syncToFirebaseCloud,
                                        enabled = uid != null && !state.isBusy,
                                        modifier = Modifier.weight(1f).testTag("firebase_sync_upload_button")
                                    ) {
                                        Text("Sync to Cloud")
                                    }
                                    OutlinedButton(
                                        onClick = viewModel::importFromFirebaseCloud,
                                        enabled = uid != null && !state.isBusy,
                                        modifier = Modifier.weight(1f).testTag("firebase_sync_import_button")
                                    ) {
                                        Text("Import Cloud")
                                    }
                                }
                            }
                        }
                    }
                }

                // OAuth Configuration & Setup Guide
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Google Cloud OAuth Setup", style = MaterialTheme.typography.titleSmall)
                                IconButton(onClick = { showSetupGuide = !showSetupGuide }) {
                                    Icon(
                                        imageVector = if (showSetupGuide) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                        contentDescription = "Toggle setup instructions"
                                    )
                                }
                            }
                            OutlinedTextField(
                                value = clientIdInput,
                                onValueChange = { clientIdInput = it },
                                label = { Text("OAuth 2.0 Web Client ID") },
                                placeholder = { Text("Auto-configured from google-services.json") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = { viewModel.saveOAuthWebClientId(clientIdInput) }) {
                                Text("Save Custom Client ID")
                            }
                            if (showSetupGuide) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Firebase project, Android OAuth client (com.expensemanager.upi), Web Client ID, and Google Drive API (drive.file) are pre-configured in google-services.json. You can also override the Web Client ID above if deploying with a custom keystore.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Encrypted Backup Actions
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Filled.Lock, contentDescription = "AES-256-GCM", tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("AES-256-GCM Encrypted Backup", style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                text = "Backups are compressed and encrypted with PBKDF2-HMAC-SHA256 + AES-256-GCM before leaving your phone. Your passphrase is never stored in plaintext. If lost, encrypted backups cannot be recovered.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = { showPassphraseBackupDialog = true },
                                enabled = state.settings.connectedGoogleEmail != null && !state.isBusy,
                                modifier = Modifier.fillMaxWidth().testTag("manual_drive_backup_button")
                            ) {
                                Icon(Icons.Filled.CloudUpload, contentDescription = "Backup now")
                                Text(" Backup Now to Google Drive", modifier = Modifier.padding(start = 6.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { showLocalBackupDialog = true },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Download, contentDescription = "Export local")
                                    Text(" Export File", modifier = Modifier.padding(start = 4.dp))
                                }
                                OutlinedButton(
                                    onClick = { importLocalEncryptedLauncher.launch(arrayOf("*/*")) },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Filled.Restore, contentDescription = "Import local")
                                    Text(" Restore File", modifier = Modifier.padding(start = 4.dp))
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Automatic Daily Backup", style = MaterialTheme.typography.bodyMedium)
                                    Text("Uses Android Keystore-sealed key via WorkManager", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Switch(
                                    checked = state.settings.autoBackupEnabled,
                                    enabled = state.settings.connectedGoogleEmail != null,
                                    onCheckedChange = { enabled ->
                                        if (enabled) showAutoBackupPassphraseDialog = true
                                        else viewModel.disableAutoBackup()
                                    }
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Backup over Wi-Fi only", style = MaterialTheme.typography.bodyMedium)
                                Switch(
                                    checked = state.settings.wifiOnlyBackup,
                                    onCheckedChange = viewModel::toggleWifiOnly
                                )
                            }
                        }
                    }
                }

                // Restore from Google Drive
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
                                Text("Restore from Google Drive", style = MaterialTheme.typography.titleSmall)
                                OutlinedButton(
                                    onClick = viewModel::fetchDriveBackupsList,
                                    enabled = state.settings.connectedGoogleEmail != null && !state.isBusy
                                ) {
                                    Icon(Icons.Filled.Refresh, contentDescription = "List Drive backups")
                                    Text(" Refresh", modifier = Modifier.padding(start = 4.dp))
                                }
                            }
                            if (state.driveFiles.isEmpty()) {
                                Text(
                                    text = "Tap Refresh after connecting Google Drive to list backups inside '${GoogleDriveClient.BACKUP_FOLDER_NAME}'.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                state.driveFiles.forEach { file ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(file.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                            Text(file.createdTime.orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        TextButton(onClick = { selectedDriveFileForRestore = file }) {
                                            Text("Restore")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Backup History
                if (state.backupHistory.isNotEmpty()) {
                    item {
                        Text("Backup History", style = MaterialTheme.typography.titleMedium)
                    }
                    items(state.backupHistory, key = { it.backupId }) { meta ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${meta.backupStatus.name} • ${meta.transactionCount} transactions",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = DateTimeFormatterUtil.formatDateTime(meta.createdAt),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (meta.backupStatus == BackupStatus.FAILED) {
                                    TextButton(onClick = viewModel::retryFailedBackup) {
                                        Text("Retry")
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

    if (showPassphraseBackupDialog) {
        PassphraseDialog(
            title = "Encrypt & Upload Backup",
            description = "Enter an encryption passphrase (min 6 chars). Remember it carefully—backups cannot be decrypted without it.",
            confirmLabel = "Encrypt & Upload",
            onDismiss = { showPassphraseBackupDialog = false },
            onConfirm = { pass ->
                showPassphraseBackupDialog = false
                viewModel.startManualDriveBackup(pass)
            }
        )
    }

    if (showAutoBackupPassphraseDialog) {
        PassphraseDialog(
            title = "Enable Automatic Daily Backup",
            description = "Enter your backup passphrase. Its derived key will be sealed inside Android Keystore for scheduled WorkManager backups.",
            confirmLabel = "Enable",
            onDismiss = { showAutoBackupPassphraseDialog = false },
            onConfirm = { pass ->
                showAutoBackupPassphraseDialog = false
                viewModel.enableAutoBackupWithPassphrase(pass)
            }
        )
    }

    if (showLocalBackupDialog) {
        PassphraseDialog(
            title = "Export Encrypted Backup File",
            description = "Enter a passphrase to encrypt the local .upibak file.",
            confirmLabel = "Choose Save Location",
            onDismiss = { showLocalBackupDialog = false },
            onConfirm = { pass ->
                showLocalBackupDialog = false
                localExportPassphrase = pass
                exportLocalEncryptedLauncher.launch("upi_expense_backup_${System.currentTimeMillis()}.upibak")
            }
        )
    }

    selectedDriveFileForRestore?.let { file ->
        PassphraseDialog(
            title = "Decrypt '${file.name}'",
            description = "Enter the passphrase used when this backup was created.",
            confirmLabel = "Verify & Preview",
            onDismiss = { selectedDriveFileForRestore = null },
            onConfirm = { pass ->
                selectedDriveFileForRestore = null
                viewModel.downloadAndPreviewDriveBackup(file, pass)
            }
        )
    }

    pendingLocalRestoreBytes?.let { bytes ->
        PassphraseDialog(
            title = "Decrypt Local Backup",
            description = "Enter the passphrase for $pendingLocalRestoreName.",
            confirmLabel = "Verify & Preview",
            onDismiss = { pendingLocalRestoreBytes = null },
            onConfirm = { pass ->
                val data = bytes
                val name = pendingLocalRestoreName
                pendingLocalRestoreBytes = null
                viewModel.previewLocalBackupBytes(data, name, pass)
            }
        )
    }

    // Restore Preview Confirmation Dialog (Merge vs Replace)
    state.restorePreview?.let { preview ->
        AlertDialog(
            onDismissRequest = viewModel::dismissRestorePreview,
            title = { Text("Restore Preview") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Source: ${preview.sourceLabel}")
                    Text("Backup Date: ${DateTimeFormatterUtil.formatDateTime(preview.backupCreatedAt)}")
                    Text("Transactions: ${preview.transactionCount}")
                    Text("Categories: ${preview.categoryCount} • Rules: ${preview.merchantRuleCount}")
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "A local safety snapshot will be created automatically before restoring. Choose Merge (recommended, preserves newer local transactions) or Replace.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { viewModel.confirmRestore(RestoreMode.REPLACE) }) {
                        Text("Replace All", color = MaterialTheme.colorScheme.error)
                    }
                    Button(onClick = { viewModel.confirmRestore(RestoreMode.MERGE) }) {
                        Text("Merge")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissRestorePreview) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PassphraseDialog(
    title: String,
    description: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var passphrase by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(description, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(passphrase) },
                enabled = passphrase.length >= 6
            ) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
