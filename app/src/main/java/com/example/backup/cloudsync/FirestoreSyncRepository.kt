package com.example.backup.cloudsync

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.data.entities.TransactionEntity
import com.example.domain.models.DetectionSource
import com.example.domain.models.TransactionDirection
import com.example.domain.models.TransactionStatus
import com.example.domain.models.TransactionType
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class CloudTransaction(
    @com.google.firebase.firestore.DocumentId val id: String = "",
    val userId: String = "",
    val amountPaise: Long = 0L,
    val merchantName: String = "",
    val transactionType: String = TransactionType.EXPENSE.name,
    val transactionDirection: String = TransactionDirection.DEBIT.name,
    val status: String = TransactionStatus.SUCCESS.name,
    val paymentApp: String = "UPI",
    val categoryId: String? = null,
    val notes: String? = null,
    val timestampMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun safeDirection(): TransactionDirection =
        TransactionDirection.entries.firstOrNull { it.name == transactionDirection }
            ?: TransactionDirection.DEBIT

    fun safeType(): TransactionType =
        TransactionType.entries.firstOrNull { it.name == transactionType }
            ?: TransactionType.EXPENSE

    fun safeStatus(): TransactionStatus =
        TransactionStatus.entries.firstOrNull { it.name == status }
            ?: TransactionStatus.SUCCESS

    fun toLocalEntity(): TransactionEntity {
        val now = System.currentTimeMillis()
        val safeTs = if (timestampMillis > 0L) timestampMillis else now
        return TransactionEntity(
            id = id,
            amountPaise = amountPaise.coerceAtLeast(1L),
            merchantName = merchantName.ifBlank { "UPI Payment" },
            categoryId = categoryId?.takeIf { it.isNotBlank() },
            transactionDirection = safeDirection(),
            transactionType = safeType(),
            status = safeStatus(),
            paymentApp = paymentApp.ifBlank { "UPI" },
            detectionSource = DetectionSource.MANUAL,
            timestamp = safeTs,
            notes = notes?.takeIf { it.isNotBlank() },
            isReviewed = !categoryId.isNullOrBlank(),
            isManuallyEntered = false,
            createdAt = safeTs,
            updatedAt = now
        )
    }
}

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeCloudTransactions(userId: String): Flow<List<CloudTransaction>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch; refusing cross-user listener." }
        val path = "users/$uid/transactions"
        emitAll(
            db.collection("users").document(uid).collection("transactions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CloudTransaction::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncTransactionsToCloud(
        userId: String,
        transactions: List<TransactionEntity>,
        displayName: String?,
        email: String?
    ): Result<Int> {
        var currentPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            require(uid.matches(ID_REGEX) && uid.length <= 128) { "Invalid user ID format" }

            // Upsert user profile preserving createdAt
            val userDocRef = db.collection("users").document(uid)
            currentPath = userDocRef.path
            val userSnap = userDocRef.get().await()
            val safeDisplayName = displayName?.trim()?.take(120)?.takeIf { it.isNotEmpty() }
            val safeEmail = email?.trim()?.take(200)?.takeIf { it.isNotEmpty() }
            if (userSnap.exists()) {
                val updateUserMap = mutableMapOf<String, Any?>(
                    "displayName" to safeDisplayName,
                    "email" to safeEmail,
                    "syncedTransactionCount" to transactions.size.toLong(),
                    "lastSyncedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                userDocRef.update(updateUserMap).await()
            } else {
                val createUserMap = mutableMapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to safeDisplayName,
                    "email" to safeEmail,
                    "syncedTransactionCount" to transactions.size.toLong(),
                    "lastSyncedAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null } as Map<String, Any>
                userDocRef.set(createUserMap).await()
            }

            // Sync structured transactions (zero raw notification/SMS payloads)
            var syncedCount = 0
            for (tx in transactions) {
                if (tx.amountPaise <= 0L) continue
                val txId = tx.id.trim()
                if (!txId.matches(ID_REGEX) || txId.length > 128) continue

                val txRef = userDocRef.collection("transactions").document(txId)
                currentPath = txRef.path

                val safeMerchant = tx.merchantName.trim().take(120).ifBlank { "UPI Payment" }
                val safeApp = tx.paymentApp.trim().take(60).ifBlank { "UPI" }
                val safeCategory = tx.categoryId?.trim()?.take(64)?.takeIf { it.isNotEmpty() }
                val safeNotes = tx.notes?.trim()?.take(500)?.takeIf { it.isNotEmpty() }
                val safeTs = tx.timestamp.coerceAtLeast(1L)

                val existingSnap = txRef.get().await()
                if (existingSnap.exists()) {
                    val updateMap = mutableMapOf<String, Any?>(
                        "amountPaise" to tx.amountPaise,
                        "merchantName" to safeMerchant,
                        "transactionType" to tx.transactionType.name,
                        "transactionDirection" to tx.transactionDirection.name,
                        "status" to tx.status.name,
                        "paymentApp" to safeApp,
                        "categoryId" to safeCategory,
                        "notes" to safeNotes,
                        "timestampMillis" to safeTs,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                    txRef.update(updateMap).await()
                } else {
                    val createMap = mutableMapOf<String, Any?>(
                        "userId" to uid,
                        "amountPaise" to tx.amountPaise,
                        "merchantName" to safeMerchant,
                        "transactionType" to tx.transactionType.name,
                        "transactionDirection" to tx.transactionDirection.name,
                        "status" to tx.status.name,
                        "paymentApp" to safeApp,
                        "categoryId" to safeCategory,
                        "notes" to safeNotes,
                        "timestampMillis" to safeTs,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ).filterValues { it != null } as Map<String, Any>
                    txRef.set(createMap).await()
                }
                syncedCount++
            }
            Result.success(syncedCount)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, currentPath)
            Result.failure(e)
        }
    }

    suspend fun fetchCloudTransactions(userId: String): Result<List<CloudTransaction>> {
        var path = "users/$userId/transactions"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user read." }
            path = "users/$uid/transactions"
            val snapshot = db.collection("users").document(uid).collection("transactions")
                .get()
                .await()
            val items = snapshot.toObjects(
                CloudTransaction::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    companion object {
        private val ID_REGEX = Regex("^[a-zA-Z0-9_\\-]+$")
    }
}
