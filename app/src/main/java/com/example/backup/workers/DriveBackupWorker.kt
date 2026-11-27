package com.example.backup.workers

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.app.UpiExpenseApplication
import com.example.backup.encryption.KeystoreManager
import com.example.backup.googleauthentication.DriveAuthorizationOutcome
import java.util.concurrent.TimeUnit

class DriveBackupWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? UpiExpenseApplication ?: return Result.failure()
        val container = app.container
        val settings = container.preferencesRepository.currentSettings()

        if (!settings.autoBackupEnabled || settings.connectedGoogleEmail.isNullOrBlank()) {
            return Result.success()
        }

        // Retrieve Keystore-sealed backup key if user opted in for scheduled automatic backups
        val sealedKey = getSealedScheduledBackupKey(applicationContext) ?: return Result.success()
        val rawKeyBytes = container.keystoreManager.unsealBytes(sealedKey) ?: return Result.failure()
        val derivedPassphrase = rawKeyBytes.toString(Charsets.UTF_8).toCharArray()

        return try {
            when (val auth = container.googleAuthManager.authorizeDriveFileScope()) {
                is DriveAuthorizationOutcome.Authorized -> {
                    container.restoreManager.uploadEncryptedBackupToDrive(
                        accessToken = auth.accessToken,
                        passphrase = derivedPassphrase
                    )
                    Result.success()
                }
                is DriveAuthorizationOutcome.NeedsUserConsent -> {
                    // Requires interactive user consent; do not loop indefinitely
                    Result.failure()
                }
                is DriveAuthorizationOutcome.Error -> {
                    if (runAttemptCount < 3) Result.retry() else Result.failure()
                }
            }
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        } finally {
            derivedPassphrase.fill('\u0000')
            rawKeyBytes.fill(0)
        }
    }

    companion object {
        private const val WORK_NAME = "upi_daily_drive_backup"
        private const val PREFS_NAME = "upi_backup_sealed_prefs"
        private const val KEY_SEALED_SECRET = "sealed_scheduled_key"

        private fun prefs(context: Context): SharedPreferences =
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

        fun saveKeystoreSealedBackupSecret(
            context: Context,
            keystoreManager: KeystoreManager,
            passphrase: CharArray
        ) {
            val bytes = String(passphrase).toByteArray(Charsets.UTF_8)
            val sealed = keystoreManager.sealBytes(bytes)
            bytes.fill(0)
            prefs(context).edit { putString(KEY_SEALED_SECRET, sealed) }
        }

        fun clearKeystoreSealedBackupSecret(context: Context) {
            prefs(context).edit { remove(KEY_SEALED_SECRET) }
        }

        fun getSealedScheduledBackupKey(context: Context): String? =
            prefs(context).getString(KEY_SEALED_SECRET, null)

        fun scheduleDailyBackup(context: Context, wifiOnly: Boolean) {
            val networkType = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(networkType)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<DriveBackupWorker>(24, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancelDailyBackup(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }

        fun enqueueImmediateRetry(context: Context, wifiOnly: Boolean) {
            val networkType = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(networkType)
                .build()
            val req = OneTimeWorkRequestBuilder<DriveBackupWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueue(req)
        }
    }
}
