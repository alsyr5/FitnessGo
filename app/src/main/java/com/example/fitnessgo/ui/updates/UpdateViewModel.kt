package com.example.fitnessgo.ui.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fitnessgo.gateway.*
import com.example.fitnessgo.repository.*
import com.example.fitnessgo.ui.common.fitnessGoViewModelFactory
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

private const val REPO_HELP = "Use owner/name, for example yuhonas/free-exercise-db."

data class AvailableUpdate(val repo: String, val commit: RemoteCommit, val classification: ChangeClassification)

data class UpdateUiState(
    val library: LocalLibraryState? = null, val repoDraft: String = "", val repoError: String? = null,
    val loading: Boolean = true, val busy: Boolean = false, val stage: String? = null,
    val available: AvailableUpdate? = null, val notice: String? = null, val error: String? = null,
    val errorDetails: List<String> = emptyList(), val logs: List<String> = emptyList()
)

private fun UpdateUiState.clearMessages() =
    copy(repoError = null, available = null, notice = null, error = null, errorDetails = emptyList())
private fun UpdateUiState.working(stage: String) =
    copy(busy = true, stage = stage, error = null, errorDetails = emptyList(), notice = null)
private fun UpdateUiState.finished() = copy(busy = false, stage = null)

class UpdateViewModel(private val repository: UpdateRepository) : ViewModel() {
    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val recovered = repository.recoverPendingPublication()
                if (recovered is ApplyOutcome.Applied) _state.update {
                    it.copy(notice = "Library v${recovered.manifest.libraryVersion} is active.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(error = "Could not finish a pending library activation: ${e.message}") }
            }
            refreshLocalAndLogs()
        }
    }

    fun onRepoDraftChange(value: String) {
        _state.update { it.copy(repoDraft = value).clearMessages() }
    }

    fun saveSourceRepo() {
        if (_state.value.busy) return
        val normalized = GatewayConfig.normalizeRepo(_state.value.repoDraft)
        if (normalized == null) {
            _state.update { it.copy(repoError = REPO_HELP) }
            return
        }
        viewModelScope.launch {
            try {
                repository.saveSourceRepo(normalized)
                _state.update {
                    it.clearMessages().copy(repoDraft = normalized, notice = "Source repository saved. Check for updates to use it.")
                }
                refreshLocalAndLogs()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(repoError = e.message ?: "Could not save the repository.") }
            }
        }
    }

    fun checkForUpdates() {
        if (_state.value.busy) return
        viewModelScope.launch {
            val current = _state.value
            val normalized = GatewayConfig.normalizeRepo(current.repoDraft)
            if (normalized == null) {
                _state.update { it.copy(repoError = REPO_HELP) }
                return@launch
            }
            val configured = current.library?.configuredRepo
            if (configured != null && normalized != configured) try {
                repository.saveSourceRepo(normalized)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(repoError = e.message ?: "Could not save the repository.") }
                return@launch
            }
            _state.update { it.clearMessages().working("Checking GitHub").copy(repoDraft = normalized) }
            val result = repository.checkForUpdates()
            _state.update { s ->
                when (result) {
                    is CheckOutcome.Available -> s.finished().copy(
                        available = AvailableUpdate(result.repo, result.commit, result.classification),
                        notice = "New exercise data is available. Only the changed exercises will be patched."
                    )
                    is CheckOutcome.UpToDate, is CheckOutcome.NoDataChange ->
                        s.finished().copy(notice = (result as? CheckOutcome.UpToDate)?.message ?: (result as CheckOutcome.NoDataChange).message)
                    is CheckOutcome.Failed -> s.finished().copy(error = result.message)
                }
            }
            refreshLocalAndLogs()
        }
    }

    fun downloadAndApply() {
        if (_state.value.busy || _state.value.available == null) return
        viewModelScope.launch {
            _state.update { it.working("Starting local gateway") }
            val result = repository.applyUpdate { stage -> _state.update { it.copy(stage = stage) } }
            _state.update { s ->
                when (result) {
                    is ApplyOutcome.Applied -> s.clearMessages().finished().copy(
                        notice = if (result.alreadyPublished) "Library v${result.manifest.libraryVersion} is active."
                        else "Update applied. Library v${result.manifest.libraryVersion} is now active."
                    )
                    is ApplyOutcome.NoUpdate -> s.finished().copy(notice = result.message)
                    is ApplyOutcome.Failed -> s.finished().copy(error = result.message, errorDetails = result.validationErrors)
                }
            }
            refreshLocalAndLogs()
        }
    }

    fun refresh() {
        if (!_state.value.busy) viewModelScope.launch { refreshLocalAndLogs() }
    }

    private suspend fun refreshLocalAndLogs() {
        try {
            val local = repository.localState()
            val logs = repository.recentLogs(80)
            _state.update { it.copy(library = local, repoDraft = local.configuredRepo, loading = false, logs = logs) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val logs = runCatching { repository.recentLogs(80) }.getOrDefault(emptyList())
            _state.update {
                it.copy(loading = false, logs = logs,
                    error = it.error ?: "Could not read the local library state: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    companion object {
        val Factory = fitnessGoViewModelFactory { app -> UpdateViewModel(app.container.updateRepository) }
    }
}
