package com.example.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Privacy Policy & Security") },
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PolicySection(
                    "1. Local-First Data Ownership",
                    "All parsed transactions, categories, budgets, recurring commitments, and merchant preferences are stored locally in an Android-sandboxed SQLite/Room database on your device."
                )
                PolicySection(
                    "2. Notification Listener & Zero Raw Storage",
                    "When you grant Notification Access, the app inspects notifications only from UPI and messaging apps you explicitly select. OTPs, promotional messages, and personal chats are discarded immediately in memory. Raw notification bodies and full SMS contents are never persisted or uploaded."
                )
                PolicySection(
                    "3. Zero Sensitive Credentials",
                    "Kosh never requests, reads, or stores UPI PINs, banking passwords, OTPs, full bank account numbers, or payment initiation credentials. No Accessibility Services or screen scraping are used."
                )
                PolicySection(
                    "4. No Ads or Financial Tracking SDKs",
                    "The application contains zero advertising SDKs, zero third-party analytics SDKs, and makes zero network requests except when you explicitly authorize encrypted backups to your own Google Drive."
                )
                PolicySection(
                    "5. End-to-End Encrypted Google Drive Backups",
                    "Google Drive integration uses only the narrow 'drive.file' scope inside a visible 'UPI Expense Manager Backups' folder. Backup files are compressed and encrypted on-device with PBKDF2-HMAC-SHA256 and AES-256-GCM using your passphrase before upload."
                )
            }
        }
    }
}

@Composable
private fun PolicySection(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
