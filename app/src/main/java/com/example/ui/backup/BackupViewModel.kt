package com.example.ui.backup

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.backup.cloudsync.CloudTransaction
import com.example.backup.cloudsync.FirestoreSyncRepository
import com.example.backup.encryption.KeystoreManager
import com.example.backup.googleauthentication.DriveAuthorizationOutcome
import com.example.backup.googleauthentication.GoogleAuthManager
import com.example.backup.googleauthentication.GoogleSignInOutcome
import com.example.backup.googledrive.DriveFileItem
import com.example.backup.googledrive.GoogleDriveClient
import com.example.backup.restore.RestoreManager
import com.example.backup.restore.RestoreMode
import com.example.backup.restore.RestorePreview
import com.example.backup.workers.DriveBackupWorker
import com.example.data.entities.BackupMetadataEntity
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.preferences.AppSettingsState
import com.example.data.repositories.ExpenseRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class PendingDriveAction {
    NONE,
    UPLOAD_BACKUP,
    LIST_BACKUPS,
    DOWNLOAD_BACKUP
}

sealed interface CloudSyncState {
    data object Unauthenticated : CloudSyncState
    data object Loading : CloudSyncState
    data class Ready(val cloudTransactions: List<CloudTransaction>) : CloudSyncState
    data class Error(val message: String) : CloudSyncState
}

data class BackupUiState(
    val settings: AppSettingsState = AppSettingsState(),
    val backupHistory: List<BackupMetadataEntity> = emptyList(),
    val driveFiles: List<DriveFileItem> = emptyList(),
    val restorePreview: RestorePreview? = null,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val pendingConsentIntentSender: IntentSender? = null,
    val pendingAction: PendingDriveAction = PendingDriveAction.NONE,
    val hasScheduledKeystoreSecret: Boolean = false,
    val firebaseUid: String? = null,
    val firebaseEmail: String? = null,
    val cloudSyncState: CloudSyncState = CloudSyncState.Unauthenticated
)

@OptIn(ExperimentalCoroutinesApi::class)
class BackupViewModel(
    private val appContext: Context,
    private val repository: ExpenseRepository,
    private val preferencesRepository: AppPreferencesRepository,
    private val authManager: GoogleAuthManager,
    private val driveClient: GoogleDriveClient,
    private val restoreManager: RestoreManager,
    private val keystoreManager: KeystoreManager,
    private val firestoreSyncRepository: FirestoreSyncRepository
) : ViewModel() {

    private val localState = MutableStateFlow(BackupUiState())
    private var cachedPassphrase: CharArray? = null
    private var pendingDriveFile: DriveFileItem? = null

    private val authFlow = authManager.authStateFlow()

    private val cloudSyncFlow: StateFlow<CloudSyncState> = authFlow
        .flatMapLatest { user ->
            val uid = user?.uid
            if (uid.isNullOrBlank()) {
                flowOf(CloudSyncState.Unauthenticated)
            } else {
                firestoreSyncRepository.observeCloudTransactions(uid)
                    .map<List<CloudTransaction>, CloudSyncState> { CloudSyncState.Ready(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w("BackupVM", "Error observing cloud transactions", rootError)
                        emit(CloudSyncState.Error(rootError.message ?: "Failed to observe Firebase Cloud Sync"))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = CloudSyncState.Unauthenticated
        )

    val uiState: StateFlow<BackupUiState> = combine(
        preferencesRepository.settingsFlow,
        repository.observeBackupMetadata(),
        localState,
        authFlow,
        cloudSyncFlow
    ) { settings, history, local, firebaseUser, cloudSync ->
        local.copy(
            settings = settings,
            backupHistory = history,
            hasScheduledKeystoreSecret = DriveBackupWorker.getSealedScheduledBackupKey(appContext) != null,
            firebaseUid = firebaseUser?.uid,
            firebaseEmail = firebaseUser?.email,
            cloudSyncState = cloudSync
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = BackupUiState()
    )

    fun attemptAutoSignInIfNeeded(activityContext: Context) {
        authManager.attemptAutoSignIn(
            activityContext = activityContext,
            scope = viewModelScope,
            onAuthSuccess = { },
            onUnauthenticated = { }
        )
    }

    fun saveOAuthWebClientId(clientId: String) {
        viewModelScope.launch {
            preferencesRepository.setGoogleOAuthWebClientId(clientId)
            localState.value = localState.value.copy(
                statusMessage = "OAuth Web Client ID saved locally.",
                errorMessage = null
            )
        }
    }

    fun connectGoogleAccount(activity: Activity) {
        viewModelScope.launch {
            localState.value = localState.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
            when (val res = authManager.signInSingleAccount(activity)) {
                is GoogleSignInOutcome.Success -> {
                    localState.value = localState.value.copy(
                        isBusy = false,
                        statusMessage = "Connected Google & Firebase account: ${res.email}"
                    )
                }
                is GoogleSignInOutcome.ConfigRequired -> {
                    localState.value = localState.value.copy(
                        isBusy = false,
                        errorMessage = res.instructions
                    )
                }
                is GoogleSignInOutcome.Cancelled -> {
                    localState.value = localState.value.copy(
                        isBusy = false,
                        statusMessage = "Google Sign-In cancelled."
                    )
                }
                is GoogleSignInOutcome.Error -> {
                    localState.value = localState.value.copy(
                        isBusy = false,
                        errorMessage = res.message
                    )
                }
            }
        }
    }

    fun disconnectGoogleAccount() {
        viewModelScope.launch {
            authManager.signOutAndResetAccount()
            DriveBackupWorker.cancelDailyBackup(appContext)
            DriveBackupWorker.clearKeystoreSealedBackupSecret(appContext)
            localState.value = localState.value.copy(
                driveFiles = emptyList(),
                restorePreview = null,
                statusMessage = "Google & Firebase account disconnected and automatic backup disabled.",
                errorMessage = null
            )
        }
    }

    fun syncToFirebaseCloud() {
        val user = authManager.currentFirebaseUser()
        if (user == null) {
            localState.value = localState.value.copy(
                errorMessage = "Please sign in with Google before syncing to Firebase Cloud."
            )
            return
        }
        viewModelScope.launch {
            localState.value = localState.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
            val allTransactions = repository.getAllTransactionsOnce()
            val result = firestoreSyncRepository.syncTransactionsToCloud(
                userId = user.uid,
                transactions = allTransactions,
                displayName = user.displayName,
                email = user.email
            )
            result.onSuccess { count ->
                localState.value = localState.value.copy(
                    isBusy = false,
                    statusMessage = "Synced $count structured transactions to Firebase Cloud."
                )
            }.onFailure { err ->
                localState.value = localState.value.copy(
                    isBusy = false,
                    errorMessage = err.message ?: "Firebase Cloud sync failed."
                )
            }
        }
    }

    fun importFromFirebaseCloud() {
        val user = authManager.currentFirebaseUser()
        if (user == null) {
            localState.value = localState.value.copy(
                errorMessage = "Please sign in with Google before importing from Firebase Cloud."
            )
            return
        }
        viewModelScope.launch {
            localState.value = localState.value.copy(isBusy = true, errorMessage = null, statusMessage = null)
            val result = firestoreSyncRepository.fetchCloudTransactions(user.uid)
            result.onSuccess { cloudItems ->
                var imported = 0
                for (item in cloudItems) {
                    if (item.id.isBlank() || item.amountPaise <= 0L) continue
                    val existing = repository.getTransactionById(item.id)
                    if (existing == null) {
                        repository.upsertTransaction(item.toLocalEntity())
                        imported++
                    }
                }
                localState.value = localState.value.copy(
                    isBusy = false,
                    statusMessage = if (imported == 0) {
                        "Local ledger is already up to date with Firebase Cloud (${cloudItems.size} cloud records)."
                    } else {
                        "Imported $imported transaction(s) from Firebase Cloud."
                    }
                )
            }.onFailure { err ->
                localState.value = localState.value.copy(
                    isBusy = false,
                    errorMessage = err.message ?: "Failed to import from Firebase Cloud."
                )
            }
        }
    }

    fun toggleWifiOnly(wifiOnly: Boolean) {
        viewModelScope.launch {
            preferencesRepository.setWifiOnlyBackup(wifiOnly)
            if (uiState.value.settings.autoBackupEnabled) {
                DriveBackupWorker.scheduleDailyBackup(appContext, wifiOnly)
            }
        }
    }

    fun enableAutoBackupWithPassphrase(passphrase: String) {
        if (passphrase.length < 6) {
            localState.value = localState.value.copy(errorMessage = "Passphrase must be at least 6 characters.")
            return
        }
        viewModelScope.launch {
            val chars = passphrase.toCharArray()
            DriveBackupWorker.saveKeystoreSealedBackupSecret(appContext, keystoreManager, chars)
            chars.fill('\u0000')
            preferencesRepository.setAutoBackupEnabled(true)
            val wifiOnly = uiState.value.settings.wifiOnlyBackup
            DriveBackupWorker.scheduleDailyBackup(appContext, wifiOnly)
            localState.value = localState.value.copy(
                statusMessage = "Automatic daily encrypted backup enabled (key sealed in Android Keystore).",
                errorMessage = null
            )
        }
    }

    fun disableAutoBackup() {
        viewModelScope.launch {
            preferencesRepository.setAutoBackupEnabled(false)
            DriveBackupWorker.cancelDailyBackup(appContext)
            DriveBackupWorker.clearKeystoreSealedBackupSecret(appContext)
            localState.value = localState.value.copy(
                statusMessage = "Automatic daily backup disabled."
            )
        }
    }

    fun retryFailedBackup() {
        DriveBackupWorker.enqueueImmediateRetry(appContext, uiState.value.settings.wifiOnlyBackup)
        localState.value = localState.value.copy(
            statusMessage = "Backup retry queued in WorkManager.",
            errorMessage = null
        )
    }

    fun startManualDriveBackup(passphrase: String) {
        if (passphrase.length < 6) {
            localState.value = localState.value.copy(errorMessage = "Enter a passphrase of at least 6 characters.")
            return
        }
        cachedPassphrase?.fill('\u0000')
        cachedPassphrase = passphrase.toCharArray()
        authorizeAndRun(PendingDriveAction.UPLOAD_BACKUP)
    }

    fun fetchDriveBackupsList() {
        authorizeAndRun(PendingDriveAction.LIST_BACKUPS)
    }

    fun downloadAndPreviewDriveBackup(file: DriveFileItem, passphrase: String) {
        if (passphrase.isBlank()) {
            localState.value = localState.value.copy(errorMessage = "Enter the backup decryption passphrase.")
            return
        }
        cachedPassphrase?.fill('\u0000')
        cachedPassphrase = passphrase.toCharArray()
        pendingDriveFile = file
        authorizeAndRun(PendingDriveAction.DOWNLOAD_BACKUP)
    }

    private fun authorizeAndRun(action: PendingDriveAction) {
        viewModelScope.launch {
            localState.value = localState.value.copy(
                isBusy = true,
                errorMessage = null,
                statusMessage = null,
                pendingAction = action
            )
            when (val auth = authManager.authorizeDriveFileScope()) {
                is DriveAuthorizationOutcome.Authorized -> {
                    executeAuthorizedAction(action, auth.accessToken)
                }
                is DriveAuthorizationOutcome.NeedsUserConsent -> {
                    localState.value = localState.value.copy(
                        isBusy = false,
                        pendingConsentIntentSender = auth.intentSender
                    )
                }
                is DriveAuthorizationOutcome.Error -> {
                    localState.value = localState.value.copy(
                        isBusy = false,
                        pendingAction = PendingDriveAction.NONE,
                        errorMessage = auth.message
                    )
                }
            }
        }
    }

    fun onDriveConsentResult(data: Intent?) {
        localState.value = localState.value.copy(pendingConsentIntentSender = null)
        val action = localState.value.pendingAction
        viewModelScope.launch {
            when (val res = authManager.extractTokenFromActivityResult(data)) {
                is DriveAuthorizationOutcome.Authorized -> {
                    executeAuthorizedAction(action, res.accessToken)
                }
                is DriveAuthorizationOutcome.Error -> {
                    localState.value = localState.value.copy(
                        isBusy = false,
                        pendingAction = PendingDriveAction.NONE,
                        errorMessage = res.message
                    )
                }
                else -> Unit
            }
        }
    }

    private suspend fun executeAuthorizedAction(action: PendingDriveAction, accessToken: String) {
        try {
            when (action) {
                PendingDriveAction.UPLOAD_BACKUP -> {
                    val pass = cachedPassphrase ?: throw IllegalStateException("Passphrase missing")
                    val meta = restoreManager.uploadEncryptedBackupToDrive(accessToken, pass)
                    pass.fill('\u0000')
                    cachedPassphrase = null
                    localState.value = localState.value.copy(
                        isBusy = false,
                        pendingAction = PendingDriveAction.NONE,
                        statusMessage = "Encrypted backup uploaded (${meta.transactionCount} transactions)."
                    )
                }
                PendingDriveAction.LIST_BACKUPS -> {
                    val files = driveClient.listBackups(accessToken)
                    localState.value = localState.value.copy(
                        isBusy = false,
                        pendingAction = PendingDriveAction.NONE,
                        driveFiles = files,
                        statusMessage = if (files.isEmpty()) "No backups found in '${GoogleDriveClient.BACKUP_FOLDER_NAME}'." else "Found ${files.size} backup(s)."
                    )
                }
                PendingDriveAction.DOWNLOAD_BACKUP -> {
                    val file = pendingDriveFile ?: throw IllegalStateException("No backup selected")
                    val pass = cachedPassphrase ?: throw IllegalStateException("Passphrase missing")
                    val preview = restoreManager.downloadAndVerifyDriveBackup(accessToken, file, pass)
                    pass.fill('\u0000')
                    cachedPassphrase = null
                    localState.value = localState.value.copy(
                        isBusy = false,
                        pendingAction = PendingDriveAction.NONE,
                        restorePreview = preview,
                        statusMessage = "Backup verified and decrypted. Review details before restoring."
                    )
                }
                PendingDriveAction.NONE -> {
                    localState.value = localState.value.copy(isBusy = false)
                }
            }
        } catch (e: Exception) {
            cachedPassphrase?.fill('\u0000')
            cachedPassphrase = null
            localState.value = localState.value.copy(
                isBusy = false,
                pendingAction = PendingDriveAction.NONE,
                errorMessage = e.message ?: "Google Drive operation failed."
            )
        }
    }

    suspend fun createLocalEncryptedBackupBytes(passphrase: String): ByteArray {
        val chars = passphrase.toCharArray()
        return try {
            restoreManager.buildCurrentBackupEnvelope(chars).second
        } finally {
            chars.fill('\u0000')
        }
    }

    fun previewLocalBackupBytes(bytes: ByteArray, fileName: String, passphrase: String) {
        viewModelScope.launch {
            localState.value = localState.value.copy(isBusy = true, errorMessage = null)
            val chars = passphrase.toCharArray()
            try {
                val preview = restoreManager.verifyAndPreviewBytes(bytes, fileName, chars)
                localState.value = localState.value.copy(
                    isBusy = false,
                    restorePreview = preview,
                    statusMessage = "Local backup integrity verified."
                )
            } catch (e: Exception) {
                localState.value = localState.value.copy(
                    isBusy = false,
                    errorMessage = e.message ?: "Decryption failed."
                )
            } finally {
                chars.fill('\u0000')
            }
        }
    }

    fun confirmRestore(mode: RestoreMode) {
        val preview = uiState.value.restorePreview ?: return
        viewModelScope.launch {
            localState.value = localState.value.copy(isBusy = true, errorMessage = null)
            try {
                val count = restoreManager.applyRestore(preview, mode)
                localState.value = localState.value.copy(
                    isBusy = false,
                    restorePreview = null,
                    statusMessage = "Restore complete ($count transactions applied). Safety snapshot saved locally."
                )
            } catch (e: Exception) {
                localState.value = localState.value.copy(
                    isBusy = false,
                    errorMessage = e.message ?: "Restore failed."
                )
            }
        }
    }

    fun dismissRestorePreview() {
        localState.value = localState.value.copy(restorePreview = null)
    }

    fun clearMessages() {
        localState.value = localState.value.copy(statusMessage = null, errorMessage = null)
    }

    class Factory(
        private val appContext: Context,
        private val repository: ExpenseRepository,
        private val preferencesRepository: AppPreferencesRepository,
        private val authManager: GoogleAuthManager,
        private val driveClient: GoogleDriveClient,
        private val restoreManager: RestoreManager,
        private val keystoreManager: KeystoreManager,
        private val firestoreSyncRepository: FirestoreSyncRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return BackupViewModel(
                appContext,
                repository,
                preferencesRepository,
                authManager,
                driveClient,
                restoreManager,
                keystoreManager,
                firestoreSyncRepository
            ) as T
        }
    }
}
