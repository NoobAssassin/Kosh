package com.example.app

import android.content.Context
import com.example.R
import com.example.ai.KoshAiService
import com.example.backup.cloudsync.FirestoreSyncRepository
import com.example.backup.encryption.KeystoreManager
import com.example.backup.googleauthentication.GoogleAuthManager
import com.example.backup.googledrive.GoogleDriveClient
import com.example.backup.restore.RestoreManager
import com.example.data.database.AppDatabase
import com.example.data.preferences.AppPreferencesRepository
import com.example.data.repositories.ExpenseRepository
import com.example.domain.categorization.CategorizationEngine
import com.example.domain.deduplication.DeduplicationEngine
import com.example.domain.importers.StatementImporter
import com.example.domain.transactionprocessing.TransactionProcessor
import com.example.notifications.CategorizationNotificationManager
import com.example.widget.KoshSummaryWidgetProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.build(appContext) }
    val repository: ExpenseRepository by lazy { ExpenseRepository(database) }
    val preferencesRepository: AppPreferencesRepository by lazy { AppPreferencesRepository(appContext) }

    val categorizationEngine: CategorizationEngine by lazy { CategorizationEngine() }
    val deduplicationEngine: DeduplicationEngine by lazy { DeduplicationEngine(repository) }
    val notificationManager: CategorizationNotificationManager by lazy {
        CategorizationNotificationManager(appContext)
    }

    val koshAiService: KoshAiService by lazy { KoshAiService() }
    val statementImporter: StatementImporter by lazy { StatementImporter(categorizationEngine) }

    val transactionProcessor: TransactionProcessor by lazy {
        TransactionProcessor(
            repository = repository,
            preferencesRepository = preferencesRepository,
            deduplicationEngine = deduplicationEngine,
            categorizationEngine = categorizationEngine,
            notificationManager = notificationManager,
            onLedgerChanged = { KoshSummaryWidgetProvider.requestUpdate(appContext) }
        )
    }

    val keystoreManager: KeystoreManager by lazy { KeystoreManager() }
    val googleDriveClient: GoogleDriveClient by lazy { GoogleDriveClient() }
    val googleAuthManager: GoogleAuthManager by lazy {
        GoogleAuthManager(appContext, preferencesRepository)
    }
    val firestore: FirebaseFirestore by lazy {
        if (FirebaseApp.getApps(appContext).isEmpty()) {
            FirebaseApp.initializeApp(appContext)
        }
        FirebaseFirestore.getInstance(appContext.getString(R.string.firestore_database_id))
    }
    val firestoreSyncRepository: FirestoreSyncRepository by lazy {
        FirestoreSyncRepository(firestore)
    }
    val restoreManager: RestoreManager by lazy {
        RestoreManager(appContext, repository, preferencesRepository, googleDriveClient)
    }
}
