package com.example.backup.googleauthentication

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.example.data.preferences.AppPreferencesRepository
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

sealed class GoogleSignInOutcome {
    data class Success(val email: String, val displayName: String?, val uid: String?) : GoogleSignInOutcome()
    data class ConfigRequired(val instructions: String) : GoogleSignInOutcome()
    data object Cancelled : GoogleSignInOutcome()
    data class Error(val message: String) : GoogleSignInOutcome()
}

sealed class DriveAuthorizationOutcome {
    data class Authorized(val accessToken: String) : DriveAuthorizationOutcome()
    data class NeedsUserConsent(val intentSender: IntentSender) : DriveAuthorizationOutcome()
    data class Error(val message: String) : DriveAuthorizationOutcome()
}

class GoogleAuthManager(
    private val context: Context,
    private val preferencesRepository: AppPreferencesRepository
) {
    companion object {
        private const val TAG = "Auth"
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    }

    private val credentialManager by lazy { CredentialManager.create(context) }

    private fun ensureFirebaseInitialized() {
        if (FirebaseApp.getApps(context).isEmpty()) {
            runCatching { FirebaseApp.initializeApp(context) }
        }
    }

    fun authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
        ensureFirebaseInitialized()
        val auth = runCatching { Firebase.auth }.getOrNull()
        if (auth == null) {
            trySend(null)
            close()
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    fun currentFirebaseUser(): FirebaseUser? {
        ensureFirebaseInitialized()
        return runCatching { Firebase.auth.currentUser }.getOrNull()
    }

    fun resolveDefaultWebClientId(): String {
        return runCatching { context.getString(R.string.default_web_client_id) }
            .getOrNull()
            .orEmpty()
            .trim()
    }

    fun attemptAutoSignIn(
        activityContext: Context,
        scope: CoroutineScope,
        onAuthSuccess: (FirebaseUser?) -> Unit,
        onUnauthenticated: () -> Unit
    ) {
        val auth = runCatching { Firebase.auth }.getOrNull()
        if (auth?.currentUser != null) {
            onAuthSuccess(auth.currentUser)
            return
        }
        scope.launch {
            val settings = preferencesRepository.currentSettings()
            val clientId = settings.googleOAuthWebClientId.trim().ifBlank { resolveDefaultWebClientId() }
            if (clientId.isBlank()) {
                onUnauthenticated()
                return@launch
            }
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(clientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            try {
                val cred = credentialManager.getCredential(activityContext, request).credential
                if (cred is CustomCredential &&
                    cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
                ) {
                    val googleCred = GoogleIdTokenCredential.createFrom(cred.data)
                    val firebaseUser = Firebase.auth
                        .signInWithCredential(GoogleAuthProvider.getCredential(googleCred.idToken, null))
                        .await()
                        .user
                    preferencesRepository.setConnectedGoogleEmail(firebaseUser?.email ?: googleCred.id)
                    onAuthSuccess(firebaseUser)
                } else {
                    onUnauthenticated()
                }
            } catch (_: NoCredentialException) {
                onUnauthenticated()
            } catch (_: Exception) {
                onUnauthenticated()
            }
        }
    }

    suspend fun signInSingleAccount(activity: Activity): GoogleSignInOutcome {
        val settings = preferencesRepository.currentSettings()
        val webClientId = settings.googleOAuthWebClientId.trim().ifBlank { resolveDefaultWebClientId() }
        if (webClientId.isBlank()) {
            return GoogleSignInOutcome.ConfigRequired(
                "Google Sign-In configuration missing: default_web_client_id not found."
            )
        }

        // Enforce single connected Google account if both local state and Firebase Auth are already signed in
        val existingUser = currentFirebaseUser()
        val existingEmail = settings.connectedGoogleEmail
        if (existingUser != null && !existingEmail.isNullOrBlank()) {
            return GoogleSignInOutcome.Success(existingEmail, existingUser.displayName, existingUser.uid)
        }

        return try {
            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = webClientId)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            val result = credentialManager.getCredential(
                request = request,
                context = activity
            )
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleCred = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseUser = Firebase.auth
                    .signInWithCredential(GoogleAuthProvider.getCredential(googleCred.idToken, null))
                    .await()
                    .user
                val email = firebaseUser?.email ?: googleCred.id
                preferencesRepository.setConnectedGoogleEmail(email)
                GoogleSignInOutcome.Success(
                    email = email,
                    displayName = firebaseUser?.displayName ?: googleCred.displayName,
                    uid = firebaseUser?.uid
                )
            } else {
                GoogleSignInOutcome.Error("Unexpected credential type returned.")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            GoogleSignInOutcome.Cancelled
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google credential available on device: ${e.message}", e)
            GoogleSignInOutcome.Error("No Google account found on this device. Please add a Google account in Android Settings and try again.")
        } catch (e: GetCredentialException) {
            Log.e(TAG, "Google Sign-In failed", e)
            GoogleSignInOutcome.Error(e.errorMessage?.toString() ?: e.message ?: "Google Sign-In failed")
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In failed", e)
            GoogleSignInOutcome.Error(e.message ?: "Google Sign-In failed")
        }
    }

    suspend fun authorizeDriveFileScope(): DriveAuthorizationOutcome =
        suspendCancellableCoroutine { cont ->
            val request = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(Scope(DRIVE_FILE_SCOPE)))
                .build()

            Identity.getAuthorizationClient(context)
                .authorize(request)
                .addOnSuccessListener { result ->
                    if (!cont.isActive) return@addOnSuccessListener
                    if (result.hasResolution()) {
                        val pendingIntent = result.pendingIntent
                        if (pendingIntent != null) {
                            cont.resume(DriveAuthorizationOutcome.NeedsUserConsent(pendingIntent.intentSender))
                        } else {
                            cont.resume(DriveAuthorizationOutcome.Error("Google Drive consent dialog unavailable."))
                        }
                    } else {
                        val token = result.accessToken
                        if (!token.isNullOrBlank()) {
                            cont.resume(DriveAuthorizationOutcome.Authorized(token))
                        } else {
                            cont.resume(DriveAuthorizationOutcome.Error("Empty Drive access token returned."))
                        }
                    }
                }
                .addOnFailureListener { e ->
                    if (!cont.isActive) return@addOnFailureListener
                    cont.resume(
                        DriveAuthorizationOutcome.Error(
                            e.message ?: "Google Drive authorization failed. Verify OAuth client and SHA-1 fingerprint."
                        )
                    )
                }
        }

    fun extractTokenFromActivityResult(data: Intent?): DriveAuthorizationOutcome {
        return try {
            val result = Identity.getAuthorizationClient(context)
                .getAuthorizationResultFromIntent(data)
            val token = result.accessToken
            if (!token.isNullOrBlank()) {
                DriveAuthorizationOutcome.Authorized(token)
            } else {
                DriveAuthorizationOutcome.Error("Drive access permission was not granted.")
            }
        } catch (e: Exception) {
            DriveAuthorizationOutcome.Error(e.message ?: "Drive authorization cancelled or failed.")
        }
    }

    suspend fun signOutAndResetAccount() {
        withContext(NonCancellable) {
            try {
                credentialManager.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                preferencesRepository.setConnectedGoogleEmail(null)
                preferencesRepository.setAutoBackupEnabled(false)
            }
        }
    }
}
