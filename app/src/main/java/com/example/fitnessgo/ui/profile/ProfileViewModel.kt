package com.example.fitnessgo.ui.profile

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fitnessgo.auth.*
import com.example.fitnessgo.ui.common.fitnessGoViewModelFactory
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

sealed interface AuthSession {
    data object Loading : AuthSession
    data object Unavailable : AuthSession
    data object SignedOut : AuthSession
    data class SignedIn(val account: Account) : AuthSession
}

data class AccountUiState(val session: AuthSession, val busy: Boolean = false, val error: String? = null)

class ProfileViewModel(
    private val authService: AuthService?, private val googleSignIn: GoogleSignInClient, private val serverClientId: String?
) : ViewModel() {
    private val configured = authService != null && !serverClientId.isNullOrBlank()
    private val _busy = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)

    private val session: StateFlow<AuthSession> = if (configured && authService != null) authService.observeAccount()
        .map<Account?, AuthSession> { if (it == null) AuthSession.SignedOut else AuthSession.SignedIn(it) }
        .catch { error ->
            if (error is CancellationException) throw error
            _error.value = AuthMessages.GENERIC
            emit(AuthSession.SignedOut)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, AuthSession.Loading)
    else MutableStateFlow(AuthSession.Unavailable)

    val uiState: StateFlow<AccountUiState> = combine(session, _busy, _error) { current, busy, error ->
        AccountUiState(current, busy, error)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AccountUiState(session.value))

    fun signIn(context: Context) {
        val clientId = serverClientId?.takeIf { it.isNotBlank() } ?: return
        authenticate { googleSignIn.getIdToken(context, clientId) }
    }

    fun signOut(context: Context) = clearSession { googleSignIn.clearCredentialState(context) }

    internal fun authenticate(acquireIdToken: suspend () -> String) = runAuthAction { service ->
        service.signInWithGoogle(acquireIdToken()).getOrThrow()
    }

    internal fun clearSession(clearGoogleCredential: suspend () -> Unit) = runAuthAction { service ->
        service.signOut(); clearGoogleCredential()
    }

    private fun runAuthAction(block: suspend (AuthService) -> Unit) {
        val service = authService
        if (service == null || !configured || _busy.value) return
        viewModelScope.launch {
            _busy.value = true
            _error.value = null
            try {
                block(service)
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
        val Factory = fitnessGoViewModelFactory { app -> ProfileViewModel(
            app.container.authService, app.container.googleSignInClient, app.container.authServerClientId
        ) }
    }
}
