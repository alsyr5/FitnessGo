package com.example.fitnessgo.auth

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// Adapter for Firebase Authentication.
//
// The Google ID token is passed directly to Firebase for credential exchange. The token is never
// logged, persisted by FitnessGO, or exposed to the UI.
class FirebaseAuthService(private val firebaseAuth: FirebaseAuth) : AuthService {

    override fun observeAccount(): Flow<Account?> = callbackFlow {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            trySend(auth.currentUser?.toAccount())
        }
        firebaseAuth.addAuthStateListener(listener)
        trySend(firebaseAuth.currentUser?.toAccount())
        awaitClose { firebaseAuth.removeAuthStateListener(listener) }
    }.distinctUntilChanged()

    override suspend fun signInWithGoogle(idToken: String): Result<Account> {
        if (idToken.isBlank()) return Result.failure(AuthFailure(AuthMessages.INVALID_ID_TOKEN))
        return try {
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            val result = firebaseAuth.signInWithCredential(credential).await()
            val user = result.user ?: return Result.failure(AuthFailure(AuthMessages.NO_FIREBASE_ACCOUNT))
            Result.success(user.toAccount())
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseAuthException) {
            Log.w(TAG, "Firebase credential exchange failed with code: ${e.errorCode}")
            Result.failure(firebaseAuthFailure(e.errorCode, e))
        } catch (e: Exception) {
            Log.w(TAG, "Firebase credential exchange failed", e)
            Result.failure(AuthFailure(AuthMessages.GENERIC, e))
        }
    }

    override fun signOut() {
        firebaseAuth.signOut()
    }

    companion object {
        private const val TAG = "FirebaseAuthService"

        // Returns null when Firebase configuration is unavailable, for example in a clean checkout.
        // Firebase then remains inactive, and all offline features remain available.
        fun create(context: Context): AuthService? {
            if (!GoogleAuthConfig.hasFirebaseOptions(context)) return null
            return runCatching {
                val app = FirebaseApp.getApps(context).firstOrNull() ?: FirebaseApp.initializeApp(context)
                app?.let { FirebaseAuthService(FirebaseAuth.getInstance(it)) }
            }.onFailure { Log.w(TAG, "Firebase Authentication is not available", it) }.getOrNull()
        }
    }
}

internal fun FirebaseUser.toAccount(): Account = Account(
    uid = uid,
    displayName = displayName?.trim()?.takeIf { it.isNotEmpty() },
    email = email?.trim()?.takeIf { it.isNotEmpty() },
    photoUrl = photoUrl?.toString()?.takeIf { it.isNotBlank() }
)

// Awaits a Google Play services task without an additional coroutine adapter dependency.
private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (!continuation.isActive) return@addOnCompleteListener
        val exception = task.exception
        if (exception != null) {
            continuation.resumeWithException(exception)
        } else {
            continuation.resume(task.result)
        }
    }
}
