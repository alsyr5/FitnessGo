package com.example.fitnessgo.auth

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.ClearCredentialException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

// Boundary for Android Google sign-in. Credential Manager, rather than Firebase, displays Google's
// sign-in prompt and returns the Google ID token that Firebase verifies.
interface GoogleSignInClient {
    suspend fun getIdToken(context: Context, serverClientId: String): String

    suspend fun clearCredentialState(context: Context)
}

class CredentialManagerGoogleSignInClient : GoogleSignInClient {
    override suspend fun getIdToken(context: Context, serverClientId: String): String {
        // Use the explicit "Sign in with Google" button flow rather than the one-tap bottom sheet.
        // GetGoogleIdOption selects only accounts already present on the device and throws
        // NoCredentialException when none exist. GetSignInWithGoogleOption opens Google's sign-in
        // prompt, which also supports adding an account without visiting Android Settings.
        val option = GetSignInWithGoogleOption.Builder(serverClientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()
        val credential = try {
            CredentialManager.create(context).getCredential(context, request).credential
        } catch (e: GetCredentialException) {
            Log.w(TAG, "Google sign-in request failed: type=${e.type}, message=${e.errorMessage}")
            throw e.toAuthFailure()
        }

        if (credential !is CustomCredential ||
            credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            Log.w(TAG, "Google returned an unsupported credential type: ${credential.type}")
            throw AuthFailure(AuthMessages.UNSUPPORTED_CREDENTIAL)
        }
        return try {
            GoogleIdTokenCredential.createFrom(credential.data).idToken
        } catch (e: GoogleIdTokenParsingException) {
            Log.w(TAG, "Unable to parse the Google ID token credential", e)
            throw AuthFailure(AuthMessages.UNREADABLE_CREDENTIAL, e)
        }
    }

    override suspend fun clearCredentialState(context: Context) {
        try {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        } catch (e: ClearCredentialException) {
            Log.w(TAG, "Unable to clear Google credential state", e)
            throw AuthFailure(AuthMessages.CLEAR_GOOGLE_STATE_FAILED, e)
        }
    }

    private fun GetCredentialException.toAuthFailure(): AuthFailure = when (this) {
        is GetCredentialCancellationException ->
            if (isOAuthRegistrationError(errorMessage)) {
                AuthFailure(AuthMessages.OAUTH_NOT_REGISTERED, this)
            } else {
                AuthFailure(AuthMessages.CANCELED, this, isUserCancellation = true)
            }

        is GetCredentialInterruptedException -> AuthFailure(AuthMessages.INTERRUPTED, this)

        is NoCredentialException -> AuthFailure(AuthMessages.NO_CREDENTIAL_RETURNED, this)
        else -> AuthFailure(AuthMessages.GOOGLE_SIGN_IN_FAILED, this)
    }

    private companion object {
        const val TAG = "GoogleSignInClient"
    }
}
