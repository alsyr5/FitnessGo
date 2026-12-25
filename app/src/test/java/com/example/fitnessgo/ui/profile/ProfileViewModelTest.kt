package com.example.fitnessgo.ui.profile

import android.content.Context
import com.example.fitnessgo.auth.Account
import com.example.fitnessgo.auth.AuthFailure
import com.example.fitnessgo.auth.AuthMessages
import com.example.fitnessgo.auth.AuthService
import com.example.fitnessgo.auth.GoogleSignInClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val account = Account(
        uid = "firebase-uid-123",
        displayName = "Fit User",
        email = "fit@example.com",
        photoUrl = null
    )
    private val unusedGoogle = object : GoogleSignInClient {
        override suspend fun getIdToken(context: Context, serverClientId: String) =
            error("Google sign-in prompt is not used in these tests")

        override suspend fun clearCredentialState(context: Context) =
            error("Google credential clearing is not used in these tests")
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun unavailableWithoutAuthServiceOrServerClientId() = runTest(dispatcher) {
        val withoutService = ProfileViewModel(null, unusedGoogle, "web-client-id")
        val withoutClientId = ProfileViewModel(FakeAuthService(account), unusedGoogle, null)
        advanceUntilIdle()

        assertEquals(AuthSession.Unavailable, withoutService.uiState.value.session)
        assertEquals(AuthSession.Unavailable, withoutClientId.uiState.value.session)
    }

    @Test
    fun observesPersistedFirebaseAccountAndSignedOutState() = runTest(dispatcher) {
        val auth = FakeAuthService(account)
        val viewModel = ProfileViewModel(auth, unusedGoogle, "web-client-id")
        advanceUntilIdle()

        assertEquals(AuthSession.SignedIn(account), viewModel.uiState.value.session)

        auth.current.value = null
        advanceUntilIdle()

        assertEquals(AuthSession.SignedOut, viewModel.uiState.value.session)
    }

    @Test
    fun signInHandsGoogleTokenToFirebaseAndShowsReturnedAccount() = runTest(dispatcher) {
        val auth = FakeAuthService()
        val viewModel = ProfileViewModel(auth, unusedGoogle, "web-client-id")
        advanceUntilIdle()
        val state = viewModel.uiState.value
        assertFalse(state.busy)
        assertEquals(AuthSession.SignedOut, state.session)

        viewModel.authenticate { "google-id-token" }
        advanceUntilIdle()

        assertEquals(listOf("google-id-token"), auth.receivedTokens)
        assertEquals(AuthSession.SignedIn(account), viewModel.uiState.value.session)
        assertFalse(viewModel.uiState.value.busy)
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun firebaseSignInFailureIsShownAndLeavesUserSignedOut() = runTest(dispatcher) {
        val message = "Firebase authentication failed."
        val auth = FakeAuthService().apply {
            nextSignIn = Result.failure(AuthFailure(message))
        }
        val viewModel = ProfileViewModel(auth, unusedGoogle, "web-client-id")
        advanceUntilIdle()

        viewModel.authenticate { "google-id-token" }
        advanceUntilIdle()

        assertEquals(AuthSession.SignedOut, viewModel.uiState.value.session)
        assertEquals(message, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun closingGoogleSignInLeavesNoErrorAndDoesNotCallFirebase() = runTest(dispatcher) {
        val auth = FakeAuthService()
        val viewModel = ProfileViewModel(auth, unusedGoogle, "web-client-id")
        advanceUntilIdle()

        viewModel.authenticate {
            throw AuthFailure(AuthMessages.CANCELED, isUserCancellation = true)
        }
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
        assertEquals(AuthSession.SignedOut, viewModel.uiState.value.session)
        assertTrue(auth.receivedTokens.isEmpty())
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun interruptedGoogleSignInIsShownWithoutCallingFirebase() = runTest(dispatcher) {
        val auth = FakeAuthService()
        val viewModel = ProfileViewModel(auth, unusedGoogle, "web-client-id")
        advanceUntilIdle()

        viewModel.authenticate { throw AuthFailure(AuthMessages.INTERRUPTED) }
        advanceUntilIdle()

        assertEquals(AuthMessages.INTERRUPTED, viewModel.uiState.value.error)
        assertEquals(AuthSession.SignedOut, viewModel.uiState.value.session)
        assertTrue(auth.receivedTokens.isEmpty())
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun unexpectedFailureUsesGenericMessageAndReleasesBusy() = runTest(dispatcher) {
        val viewModel = ProfileViewModel(FakeAuthService(), unusedGoogle, "web-client-id")
        advanceUntilIdle()

        viewModel.authenticate { throw IllegalStateException("unexpected failure") }
        advanceUntilIdle()

        assertEquals(AuthMessages.GENERIC, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun coroutineCancellationDoesNotBecomeAnError() = runTest(dispatcher) {
        val viewModel = ProfileViewModel(FakeAuthService(), unusedGoogle, "web-client-id")
        advanceUntilIdle()

        viewModel.authenticate { throw CancellationException("screen closed") }
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun signOutCallsFirebaseThenClearsGoogleCredentialState() = runTest(dispatcher) {
        val calls = mutableListOf<String>()
        val auth = FakeAuthService(account).apply {
            onSignOut = { calls += "firebase" }
        }
        val viewModel = ProfileViewModel(auth, unusedGoogle, "web-client-id")
        advanceUntilIdle()

        viewModel.clearSession { calls += "google" }
        advanceUntilIdle()

        assertEquals(listOf("firebase", "google"), calls)
        assertEquals(AuthSession.SignedOut, viewModel.uiState.value.session)
        assertNull(viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun clearingGoogleStateFailureIsShownAfterFirebaseSignOut() = runTest(dispatcher) {
        val message = "Google credential state could not be cleared."
        val auth = FakeAuthService(account)
        val viewModel = ProfileViewModel(auth, unusedGoogle, "web-client-id")
        advanceUntilIdle()

        viewModel.clearSession { throw AuthFailure(message) }
        advanceUntilIdle()

        assertEquals(1, auth.signOutCalls)
        assertEquals(AuthSession.SignedOut, viewModel.uiState.value.session)
        assertEquals(message, viewModel.uiState.value.error)
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun unavailableConfigurationIgnoresAuthenticateAndSignOut() = runTest(dispatcher) {
        val auth = FakeAuthService(account)
        val viewModel = ProfileViewModel(auth, unusedGoogle, null)
        advanceUntilIdle()
        var tokenRequested = false
        var googleCleared = false

        viewModel.authenticate {
            tokenRequested = true
            "token"
        }
        viewModel.clearSession { googleCleared = true }
        advanceUntilIdle()

        assertFalse(tokenRequested)
        assertFalse(googleCleared)
        assertEquals(0, auth.signOutCalls)
        assertEquals(AuthSession.Unavailable, viewModel.uiState.value.session)
    }

    private inner class FakeAuthService(initial: Account? = null) : AuthService {
        val current = MutableStateFlow(initial)
        val receivedTokens = mutableListOf<String>()
        var nextSignIn: Result<Account> = Result.success(account)
        var signOutCalls = 0
        var onSignOut: () -> Unit = {}

        override fun observeAccount(): Flow<Account?> = current

        override suspend fun signInWithGoogle(idToken: String): Result<Account> {
            receivedTokens += idToken
            return nextSignIn.onSuccess { current.value = it }
        }

        override fun signOut() {
            signOutCalls++
            onSignOut()
            current.value = null
        }
    }
}
