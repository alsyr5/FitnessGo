package com.example.fitnessgo.sync

import android.content.Context
import com.example.fitnessgo.auth.Account
import com.example.fitnessgo.auth.AuthService
import com.example.fitnessgo.data.user.UserDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

sealed interface SyncUiState {
    data object Unavailable : SyncUiState
    data object SignedOut : SyncUiState
    data class NotLinked(val accountUid: String) : SyncUiState
    data class OtherAccount(val accountUid: String, val ownerUid: String) : SyncUiState
    data class Linked(
        val accountUid: String,
        val running: Boolean,
        val pendingCount: Int,
        val lastSyncedAt: Long?,
        val error: String?
    ) : SyncUiState
}

enum class SyncRunResult { SUCCESS, RETRY, FAILURE, SKIPPED }

/**
 * Owns account linking, the live remote-change listener, status, and the single sync engine.
 * Only [AuthService]'s Firebase uid can start a sync; no uid typed into or stored by the UI is
 * trusted.
 */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SyncManager(
    private val context: Context,
    private val database: UserDatabase,
    private val authService: AuthService?,
    private val gateway: SyncRemoteGateway?
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _running = MutableStateFlow(false)
    private val _error = MutableStateFlow<String?>(null)
    private val configured = authService != null && gateway != null
    private val engine = if (gateway != null) SyncEngine(RoomSyncStore(database), gateway) else null
    private var listenerUid: String? = null
    private var listener: Closeable? = null
    private val requestedWhileRunning = AtomicBoolean(false)

    val status: StateFlow<SyncUiState> = if (!configured) {
        MutableStateFlow(SyncUiState.Unavailable)
    } else {
        combine(
            authService!!.observeAccount(),
            database.syncDao().observeState(),
            database.syncDao().observePendingCount(),
            _running,
            _error
        ) { account, state, pending, running, error ->
            stateFor(account, state, pending, running, error)
        }.stateIn(scope, SharingStarted.Eagerly, SyncUiState.SignedOut)
    }

    init {
        if (configured) {
            scope.launch {
                status.collect { ui ->
                    if (ui is SyncUiState.Linked) {
                        if (listenerUid != ui.accountUid) {
                            restartListener(ui.accountUid)
                            requestSync()
                        }
                    } else {
                        stopListener()
                        SyncScheduler.cancel(context)
                    }
                }
            }
            scope.launch {
                database.syncDao().observePendingCount()
                    .debounce(500)
                    .collectLatest { pending ->
                        if (pending > 0 && status.value is SyncUiState.Linked && !_running.value) {
                            requestSync()
                        }
                    }
            }
        }
    }

    suspend fun link(uid: String) {
        if (!configured) throw SyncException.Failed("Cloud sync is not configured.")
        val account = authService!!.observeAccount().first()
        if (account?.uid != uid) throw SyncException.Failed("Sign in again before linking this device.")
        _error.value = null
        RoomSyncStore(database).link(uid)
    }

    suspend fun resetAndLink(uid: String) {
        if (!configured) throw SyncException.Failed("Cloud sync is not configured.")
        val account = authService!!.observeAccount().first()
        if (account?.uid != uid) throw SyncException.Failed("Sign in again before switching accounts.")
        _error.value = null
        listener?.close()
        listener = null
        listenerUid = null
        RoomSyncStore(database).resetAndLink(uid)
        requestSync()
    }

    fun requestSync() {
        if (!configured) return
        if (_running.value) {
            requestedWhileRunning.set(true)
            return
        }
        SyncScheduler.enqueue(context)
    }

    fun syncNow() {
        if (!configured || _running.value) return
        _error.value = null
        SyncScheduler.enqueue(context)
    }

    suspend fun shouldRetryWork(): Boolean =
        configured && status.value is SyncUiState.Linked &&
            (requestedWhileRunning.getAndSet(false) || database.syncDao().pendingCount() > 0)

    suspend fun runSync(): SyncRunResult {
        val service = authService ?: return SyncRunResult.SKIPPED
        val activeEngine = engine ?: return SyncRunResult.SKIPPED
        val account = service.observeAccount().first() ?: return SyncRunResult.SKIPPED
        val owner = database.syncDao().getState()?.ownerUid
        if (owner != account.uid) return SyncRunResult.SKIPPED
        _running.value = true
        return try {
            val result = activeEngine.sync(account.uid)
            if (!result.ownerMatches) {
                SyncRunResult.SKIPPED
            } else {
                _error.value = null
                if (result.remaining > 0) SyncRunResult.RETRY else SyncRunResult.SUCCESS
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SyncException) {
            _error.value = e.message ?: FirestoreSyncGateway.SYNC_FAILED
            when (e) {
                is SyncException.Failed -> SyncRunResult.RETRY
                is SyncException.MalformedDocument, is SyncException.UnsupportedVersion -> SyncRunResult.FAILURE
            }
        } catch (e: Exception) {
            _error.value = FirestoreSyncGateway.SYNC_FAILED
            SyncRunResult.RETRY
        } finally {
            _running.value = false
        }
    }

    private fun restartListener(uid: String) {
        listener?.close()
        listenerUid = uid
        listener = runCatching { gateway?.observeChanges(uid) { requestSync() } }.getOrNull()
    }

    private fun stopListener() {
        listener?.close()
        listener = null
        listenerUid = null
    }

    private fun stateFor(
        account: Account?,
        state: SyncStateEntity?,
        pending: Int,
        running: Boolean,
        error: String?
    ): SyncUiState {
        if (account == null) return SyncUiState.SignedOut
        val owner = state?.ownerUid
        return when {
            owner == null -> SyncUiState.NotLinked(account.uid)
            owner != account.uid -> SyncUiState.OtherAccount(account.uid, owner)
            else -> SyncUiState.Linked(account.uid, running, pending, state.lastSyncedAt, error)
        }
    }
}
