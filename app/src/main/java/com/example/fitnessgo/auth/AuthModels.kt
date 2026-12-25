package com.example.fitnessgo.auth

// Minimal, non-sensitive Firebase account information required by the UI.
data class Account(
    val uid: String,
    val displayName: String?,
    val email: String?,
    val photoUrl: String?
)

// A sign-in failure with a message suitable for display on the Account screen.
class AuthFailure(
    message: String,
    cause: Throwable? = null,
    val isUserCancellation: Boolean = false
) : Exception(message, cause)

internal object AuthMessages {
    const val GENERIC = "Google sign-in could not be completed. Check the internet connection and try again."
    const val CANCELED = "The sign-in request was canceled."
    const val INTERRUPTED = "Google sign-in was interrupted. Please try again."
    const val NO_CREDENTIAL_RETURNED = "Google did not return an account for sign-in. Please try again."
    const val OAUTH_NOT_REGISTERED =
        "Google rejected the signing certificate for this build. Register the SHA-1 fingerprint for " +
            "com.example.fitnessgo in Firebase, then try again."
    const val GOOGLE_SIGN_IN_FAILED = "Google could not complete sign-in. Please try again."
    const val UNSUPPORTED_CREDENTIAL = "Google returned an unsupported sign-in credential. Please try again."
    const val UNREADABLE_CREDENTIAL = "Google returned an invalid sign-in response. Please try again."
    const val INVALID_ID_TOKEN = "Google did not return a valid sign-in token. Please try again."
    const val NO_FIREBASE_ACCOUNT = "Firebase did not return a signed-in account. Please try again."
    const val NETWORK = "Could not reach Firebase. Check the internet connection and try again."
    const val PROVIDER_DISABLED = "Google sign-in is not enabled for this Firebase project."
    const val USER_DISABLED = "This account has been disabled in Firebase."
    const val INVALID_CREDENTIAL = "Firebase could not verify the Google sign-in. Please try again."
    const val CLEAR_GOOGLE_STATE_FAILED =
        "You are signed out of Firebase, but Google could not clear its saved account state. Please try again."
}

// Google Play services may report an OAuth configuration error as user cancellation, for example,
// "[16] Account reauth failed." Such messages are classified as registration errors so they are not
// silently discarded as cancellations.
internal fun isOAuthRegistrationError(message: CharSequence?): Boolean {
    val text = message?.toString().orEmpty()
    return text.contains("reauth failed", ignoreCase = true) ||
        text.contains("UNREGISTERED_ON_API_CONSOLE", ignoreCase = true) ||
        text.contains("not registered to use OAuth", ignoreCase = true)
}

// Maps Firebase error codes to stable, user-facing messages. Kept pure for unit testing.
internal fun firebaseAuthFailure(errorCode: String?, cause: Throwable? = null): AuthFailure {
    val message = when (errorCode) {
        "ERROR_NETWORK_REQUEST_FAILED" -> AuthMessages.NETWORK
        "ERROR_OPERATION_NOT_ALLOWED" -> AuthMessages.PROVIDER_DISABLED
        "ERROR_USER_DISABLED" -> AuthMessages.USER_DISABLED
        "ERROR_INVALID_CREDENTIAL", "ERROR_INVALID_IDP_RESPONSE" -> AuthMessages.INVALID_CREDENTIAL
        else -> AuthMessages.GENERIC
    }
    return AuthFailure(message, cause)
}
