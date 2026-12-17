package com.example.data

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.BuildConfig
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun resolveWebClientId(context: Context): String {
    val fromRes = try {
        context.getString(R.string.default_web_client_id).trim()
    } catch (_: Exception) {
        ""
    }
    return fromRes.ifEmpty { BuildConfig.GOOGLE_WEB_CLIENT_ID.trim() }
}

sealed interface GoogleSignInOutcome {
    data class Success(val idToken: String) : GoogleSignInOutcome
    data object Cancelled : GoogleSignInOutcome
    data class Error(val message: String) : GoogleSignInOutcome
}

object GoogleAuthHelper {
    private const val TAG = "GoogleAuthHelper"

    fun authStateFlow(auth: FirebaseAuth?): Flow<FirebaseUser?> = callbackFlow {
        if (auth == null) {
            trySend(null)
            awaitClose { }
            return@callbackFlow
        }
        val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
            trySend(firebaseAuth.currentUser)
        }
        auth.addAuthStateListener(listener)
        awaitClose { auth.removeAuthStateListener(listener) }
    }

    suspend fun attemptAutoSignIn(context: Context): Boolean {
        val auth = FirebaseRuntime.authOrNull(context) ?: return false
        if (auth.currentUser != null) return true
        val activity = context.findActivity() ?: return false
        val clientId = resolveWebClientId(context)
        if (clientId.isEmpty()) return false

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val credentialManager = CredentialManager.create(context)
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
                true
            } else {
                false
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    suspend fun requestInteractiveGoogleIdToken(context: Context): GoogleSignInOutcome {
        val activity = context.findActivity()
            ?: return GoogleSignInOutcome.Error("Unable to launch Google Sign-In without an Activity.")
        val clientId = resolveWebClientId(context)
        if (clientId.isEmpty()) {
            return GoogleSignInOutcome.Error(
                "Google Sign-In is not configured yet (missing default_web_client_id / GOOGLE_WEB_CLIENT_ID)."
            )
        }

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        return try {
            val credentialManager = CredentialManager.create(context)
            val cred = credentialManager.getCredential(activity, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                GoogleSignInOutcome.Success(idToken)
            } else {
                GoogleSignInOutcome.Error("Unexpected credential type received.")
            }
        } catch (e: GetCredentialCancellationException) {
            CrashReporter.recordNonFatal(
                context = context,
                tag = TAG,
                errorCode = "AUTH_SIGN_IN_CANCELLED",
                operation = "auth",
                rawPathOrHint = "auth",
                throwable = e
            )
            GoogleSignInOutcome.Cancelled
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CrashReporter.recordNonFatal(
                context = context,
                tag = TAG,
                errorCode = "AUTH_SIGN_IN_FAILED",
                operation = "auth",
                rawPathOrHint = "auth",
                throwable = e
            )
            GoogleSignInOutcome.Error(LogScrubber.scrub(e.localizedMessage).ifBlank { "Google Sign-In failed" })
        }
    }

    suspend fun signInToFirebaseWithIdToken(context: Context, idToken: String): Result<Unit> {
        val auth = FirebaseRuntime.authOrNull(context)
            ?: return Result.failure(IllegalStateException("Firebase is not configured in this build."))
        return try {
            auth.signInWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CrashReporter.recordNonFatal(
                context = context,
                tag = TAG,
                errorCode = "AUTH_CREDENTIAL_FAILED",
                operation = "auth",
                rawPathOrHint = "auth",
                throwable = e
            )
            Result.failure(e)
        }
    }

    suspend fun signOutSafely(context: Context) {
        withContext(NonCancellable) {
            try {
                CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                CrashReporter.recordNonFatal(
                    context = context,
                    tag = TAG,
                    errorCode = "AUTH_CLEAR_STATE_FAILED",
                    operation = "auth",
                    rawPathOrHint = "auth",
                    throwable = e
                )
            } finally {
                FirebaseRuntime.authOrNull(context)?.signOut()
            }
        }
    }
}
