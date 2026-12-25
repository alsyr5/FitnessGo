package com.example.fitnessgo.sync

import android.content.Context
import com.example.fitnessgo.auth.Account
import com.example.fitnessgo.auth.AuthService
import com.example.fitnessgo.data.user.UserDatabase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.Closeable
import java.util.concurrent.atomic.AtomicBoolean

sealed interface SyncUiState {
    data object Unavailable : SyncUiState
    data object SignedOut : SyncUiState
    data class NotLinked(val accountUid: String) : SyncUiState
    data class OtherAccount(val accountUid: String, val ownerUid: String) : SyncUiState
    data class Linked(
        val accountUid: String, val running: Boolean, val pendingCount: Int, val lastSyncedAt: Long?, val error: String?
    ) : SyncUiState
}

enum class SyncRunResult { SUCCESS, RETRY, FAILURE, SKIPPED }

/** Owns account linking, the remote listener, status, and the single sync engine. */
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
    private val syncMutex = Mutex()

    val status: StateFlow<SyncUiState> = if (!configured) MutableStateFlow(SyncUiState.Unavailable) else combine(
        authService!!.observeAccount(), database.syncDao().observeState(),
        database.syncDao().observePendingCount(), _running, _error
    ) { account, state, pending, running, error -> stateFor(account, state, pending, running, error) }
        .stateIn(scope, SharingStarted.Eagerly, SyncUiState.SignedOut)

    init {
        if (configured) {
            scope.launch {
                var resolvedOnce = false
                status.collect { ui ->
                    val linked = ui as? SyncUiState.Linked
                    if (linked == null) {
                        stopListener()
                        // SignedOut is also the pre-load value of stateIn. Only a real transition
                        // away from a linked account should cancel queued/running sync work.
                        if (resolvedOnce) SyncScheduler.cancel(context)
                    } else if (listenerUid != linked.accountUid) {
                        restartListener(linked.accountUid)
                        if (StartupSyncPolicy.isDue(linked.pendingCount, linked.lastSyncedAt, System.currentTimeMillis())) {
                            // Plain enqueue (not requestSync) because this run may already be the
                            // startup worker; requesting a follow-up would cause a retry loop.
                            SyncScheduler.enqueueStartup(context)
                        }
                    }
                    resolvedOnce = true
                }
            }
            scope.launch {
                database.syncDao().observePendingCount().debounce(500).collectLatest { pending ->
                    if (pending > 0 && status.value is SyncUiState.Linked) {
                        if (_running.value) requestedWhileRunning.set(true) else requestSync()
                    }
                }
            }
        }
    }

    private suspend fun verifiedUid(uid: String, error: String) {
        if (!configured) throw SyncException.Failed("Cloud sync is not configured.")
        if (authService!!.observeAccount().first()?.uid != uid) throw SyncException.Failed(error)
        _error.value = null
    }

    suspend fun link(uid: String) {
        verifiedUid(uid, "Sign in again before linking this device.")
        RoomSyncStore(database).link(uid)
    }

    suspend fun resetAndLink(uid: String) {
        verifiedUid(uid, "Sign in again before switching accounts.")
        stopListener()
        RoomSyncStore(database).resetAndLink(uid)
        requestSync()
    }

    fun requestSync() {
        if (!configured) return
        if (_running.value) requestedWhileRunning.set(true) else SyncScheduler.enqueue(context)
    }

    fun syncNow() {
        if (!configured || _running.value) return
        _error.value = null
        SyncScheduler.enqueue(context)
    }

    suspend fun shouldRetryWork(): Boolean =
        configured && status.value is SyncUiState.Linked &&
            (requestedWhileRunning.getAndSet(false) || database.syncDao().pendingCount() > 0)

    /** WorkManager cold-start entry point: skip redundant full pulls when nothing is pending. */
    suspend fun runStartupSync(): SyncRunResult {
        val service = authService ?: return SyncRunResult.SKIPPED
        val account = service.observeAccount().first() ?: return SyncRunResult.SKIPPED
        val dao = database.syncDao()
        val state = dao.getState() ?: return SyncRunResult.SKIPPED
        if (state.ownerUid != account.uid) return SyncRunResult.SKIPPED
        if (!StartupSyncPolicy.isDue(dao.pendingCount(), state.lastSyncedAt, System.currentTimeMillis())) {
            return SyncRunResult.SKIPPED
        }
        return runSync()
    }

    suspend fun runSync(): SyncRunResult = syncMutex.withLock {
        val service = authService ?: return@withLock SyncRunResult.SKIPPED
        val activeEngine = engine ?: return@withLock SyncRunResult.SKIPPED
        val account = service.observeAccount().first() ?: return@withLock SyncRunResult.SKIPPED
        if (database.syncDao().getState()?.ownerUid != account.uid) return@withLock SyncRunResult.SKIPPED
        _running.value = true
        return@withLock try {
            val result = activeEngine.sync(account.uid)
            if (!result.ownerMatches) SyncRunResult.SKIPPED else {
                _error.value = null
                if (result.remaining > 0) SyncRunResult.RETRY else SyncRunResult.SUCCESS
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SyncException) {
            _error.value = e.message ?: FirestoreSyncGateway.SYNC_FAILED
            if (e is SyncException.Failed) SyncRunResult.RETRY else SyncRunResult.FAILURE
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
        account: Account?, state: SyncStateEntity?, pending: Int, running: Boolean, error: String?
    ): SyncUiState {
        val owner = state?.ownerUid
        return when {
            account == null -> SyncUiState.SignedOut
            owner == null -> SyncUiState.NotLinked(account.uid)
            owner != account.uid -> SyncUiState.OtherAccount(account.uid, owner)
            else -> SyncUiState.Linked(account.uid, running, pending, state.lastSyncedAt, error)
        }
    }
}
