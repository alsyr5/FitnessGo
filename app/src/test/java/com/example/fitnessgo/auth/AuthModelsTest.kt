package com.example.fitnessgo.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthModelsTest {

    @Test
    fun networkFailureExplainsConnectionProblem() {
        val failure = firebaseAuthFailure("ERROR_NETWORK_REQUEST_FAILED")

        assertEquals(AuthMessages.NETWORK, failure.message)
    }

    @Test
    fun disabledProviderTellsTheOwnerToEnableGoogle() {
        val failure = firebaseAuthFailure("ERROR_OPERATION_NOT_ALLOWED")

        assertEquals(AuthMessages.PROVIDER_DISABLED, failure.message)
    }

    @Test
    fun disabledUserIsReportedSeparately() {
        val failure = firebaseAuthFailure("ERROR_USER_DISABLED")

        assertEquals(AuthMessages.USER_DISABLED, failure.message)
    }

    @Test
    fun invalidCredentialAndInvalidProviderResponseShareTheVerificationMessage() {
        assertEquals(
            AuthMessages.INVALID_CREDENTIAL,
            firebaseAuthFailure("ERROR_INVALID_CREDENTIAL").message
        )
        assertEquals(
            AuthMessages.INVALID_CREDENTIAL,
            firebaseAuthFailure("ERROR_INVALID_IDP_RESPONSE").message
        )
    }

    @Test
    fun unknownOrMissingCodeFallsBackToGenericMessage() {
        assertEquals(AuthMessages.GENERIC, firebaseAuthFailure(null).message)
        assertEquals(AuthMessages.GENERIC, firebaseAuthFailure("ERROR_SOMETHING_NEW").message)
    }

    @Test
    fun originalFirebaseCauseIsPreservedForDiagnostics() {
        val cause = IllegalStateException("sdk detail")

        val failure = firebaseAuthFailure("ERROR_NETWORK_REQUEST_FAILED", cause)

        assertSame(cause, failure.cause)
    }

    @Test
    fun accountReauthFailureIsRecognisedAsOAuthRegistrationProblem() {
        assertTrue(isOAuthRegistrationError("[16] Account reauth failed."))
        assertTrue(isOAuthRegistrationError("status=UNREGISTERED_ON_API_CONSOLE"))
        assertTrue(isOAuthRegistrationError("This android application is not registered to use OAuth2.0"))
    }

    @Test
    fun ordinaryCancellationIsNotMistakenForOAuthRegistrationProblem() {
        assertFalse(isOAuthRegistrationError("User canceled the operation"))
        assertFalse(isOAuthRegistrationError(null))
    }
}
