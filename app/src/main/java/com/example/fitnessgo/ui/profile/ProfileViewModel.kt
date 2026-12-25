package com.example.fitnessgo.ui.profile

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fitnessgo.FitnessGoApp
import com.example.fitnessgo.auth.Account
import com.example.fitnessgo.auth.AuthFailure
import com.example.fitnessgo.auth.AuthMessages
import com.example.fitnessgo.auth.AuthService
import com.example.fitnessgo.auth.GoogleSignInClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AuthSession {
    data object Loading : AuthSession
    data object Unavailable : AuthSession
    data object SignedOut : AuthSession
    data class SignedIn(val account: Account) : AuthSession
}

data class AccountUiState(
    val session: AuthSession,
    val busy: Boolean = false,
    val error: String? = null
)

class ProfileViewModel(
    private val authService: AuthService?,
    private val googleSignIn: GoogleSignInClient,
    private val serverClientId: String?
) : ViewModel() {

    private val configured = authService != null && !serverClientId.isNullOrBlank()
    private val _busy = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)

    private val session: StateFlow<AuthSession> =
        if (configured && authService != null) {
            authService.observeAccount()
                .map<Account?, AuthSession> { account ->
                    if (account == null) AuthSession.SignedOut else AuthSession.SignedIn(account)
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    _error.value = AuthMessages.GENERIC
                    emit(AuthSession.SignedOut)
                }
                .stateIn(viewModelScope, SharingStarted.Eagerly, AuthSession.Loading)
        } else {
            MutableStateFlow(AuthSession.Unavailable)
        }

    val uiState: StateFlow<AccountUiState> =
        combine(session, _busy, _error) { current, busy, error ->
            AccountUiState(current, busy, error)
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            AccountUiState(session.value)
        )

    // Entry point from the UI: requests a Google ID token from Credential Manager and signs in to Firebase.
    fun signIn(context: Context) {
        val clientId = serverClientId?.takeIf { it.isNotBlank() } ?: return
        authenticate { googleSignIn.getIdToken(context, clientId) }
    }

    // Entry point from the UI: signs out of Firebase and clears the saved Google credential state.
    fun signOut(context: Context) {
        clearSession { googleSignIn.clearCredentialState(context) }
    }

    internal fun authenticate(acquireIdToken: suspend () -> String) {
        val service = authService
        if (service == null || !configured || _busy.value) return
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            try {
                val idToken = acquireIdToken()
                service.signInWithGoogle(idToken).getOrThrow()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthFailure) {
                // Dismissing the Google sign-in prompt is a normal user action and is not reported as an error.
                if (!e.isUserCancellation) _error.value = e.message ?: AuthMessages.GENERIC
            } catch (e: Exception) {
                _error.value = AuthMessages.GENERIC
            } finally {
                _busy.value = false
            }
        }
    }

    internal fun clearSession(clearGoogleCredential: suspend () -> Unit) {
        val service = authService
        if (service == null || !configured || _busy.value) return
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            try {
                service.signOut()
                clearGoogleCredential()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AuthFailure) {
                if (!e.isUserCancellation) _error.value = e.message ?: AuthMessages.GENERIC
            } catch (e: Exception) {
                _error.value = AuthMessages.GENERIC
            } finally {
                _busy.value = false
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FitnessGoApp).container
                ProfileViewModel(
                    authService = container.authService,
                    googleSignIn = container.googleSignInClient,
                    serverClientId = container.authServerClientId
                )
            }
        }
    }
}
