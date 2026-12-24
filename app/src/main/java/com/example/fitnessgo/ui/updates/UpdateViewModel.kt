package com.example.fitnessgo.ui.updates

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fitnessgo.FitnessGoApp
import com.example.fitnessgo.gateway.ChangeClassification
import com.example.fitnessgo.gateway.GatewayConfig
import com.example.fitnessgo.gateway.RemoteCommit
import com.example.fitnessgo.repository.ApplyOutcome
import com.example.fitnessgo.repository.CheckOutcome
import com.example.fitnessgo.repository.LocalLibraryState
import com.example.fitnessgo.repository.UpdateRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AvailableUpdate(
    val repo: String,
    val commit: RemoteCommit,
    val classification: ChangeClassification
)

data class UpdateUiState(
    val library: LocalLibraryState? = null,
    val repoDraft: String = "",
    val repoError: String? = null,
    val loading: Boolean = true,
    val busy: Boolean = false,
    val stage: String? = null,
    val available: AvailableUpdate? = null,
    val notice: String? = null,
    val error: String? = null,
    val errorDetails: List<String> = emptyList(),
    val logs: List<String> = emptyList()
)

class UpdateViewModel(private val repository: UpdateRepository) : ViewModel() {
    private val _state = MutableStateFlow(UpdateUiState())
    val state: StateFlow<UpdateUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val recovered = repository.recoverPendingPublication()
                if (recovered is ApplyOutcome.Applied) {
                    _state.update {
                        it.copy(notice = "Library v${recovered.manifest.libraryVersion} is active.")
                    }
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
        _state.update {
            it.copy(
                repoDraft = value,
                repoError = null,
                available = null,
                notice = null,
                error = null,
                errorDetails = emptyList()
            )
        }
    }

    fun saveSourceRepo() {
        if (_state.value.busy) return
        val draft = _state.value.repoDraft
        val normalized = GatewayConfig.normalizeRepo(draft)
        if (normalized == null) {
            _state.update {
                it.copy(repoError = "Use owner/name, for example yuhonas/free-exercise-db.")
            }
            return
        }
        viewModelScope.launch {
            try {
                repository.saveSourceRepo(normalized)
                _state.update {
                    it.copy(
                        repoDraft = normalized,
                        repoError = null,
                        available = null,
                        notice = "Source repository saved. Check for updates to use it.",
                        error = null,
                        errorDetails = emptyList()
                    )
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
                _state.update {
                    it.copy(repoError = "Use owner/name, for example yuhonas/free-exercise-db.")
                }
                return@launch
            }
            val configured = current.library?.configuredRepo
            if (configured != null && normalized != configured) {
                try {
                    repository.saveSourceRepo(normalized)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    _state.update { it.copy(repoError = e.message ?: "Could not save the repository.") }
                    return@launch
                }
            }
            _state.update {
                it.copy(
                    busy = true,
                    stage = "Checking GitHub",
                    repoDraft = normalized,
                    repoError = null,
                    available = null,
                    notice = null,
                    error = null,
                    errorDetails = emptyList()
                )
            }
            val result = repository.checkForUpdates()
            _state.update { current ->
                when (result) {
                    is CheckOutcome.Available -> current.copy(
                        busy = false,
                        stage = null,
                        available = AvailableUpdate(result.repo, result.commit, result.classification),
                        notice = "New exercise data is available. Only the changed exercises will be patched."
                    )
                    is CheckOutcome.UpToDate -> current.copy(
                        busy = false,
                        stage = null,
                        notice = result.message
                    )
                    is CheckOutcome.NoDataChange -> current.copy(
                        busy = false,
                        stage = null,
                        notice = result.message
                    )
                    is CheckOutcome.Failed -> current.copy(
                        busy = false,
                        stage = null,
                        error = result.message
                    )
                }
            }
            refreshLocalAndLogs()
        }
    }

    fun downloadAndApply() {
        if (_state.value.busy || _state.value.available == null) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    busy = true,
                    stage = "Starting local gateway",
                    error = null,
                    errorDetails = emptyList(),
                    notice = null
                )
            }
            val result = repository.applyUpdate { stage ->
                _state.update { it.copy(stage = stage) }
            }
            _state.update { current ->
                when (result) {
                    is ApplyOutcome.Applied -> current.copy(
                        busy = false,
                        stage = null,
                        available = null,
                        notice = if (result.alreadyPublished) {
                            "Library v${result.manifest.libraryVersion} is active."
                        } else {
                            "Update applied. Library v${result.manifest.libraryVersion} is now active."
                        },
                        error = null,
                        errorDetails = emptyList()
                    )
                    is ApplyOutcome.NoUpdate -> current.copy(
                        busy = false,
                        stage = null,
                        notice = result.message
                    )
                    is ApplyOutcome.Failed -> current.copy(
                        busy = false,
                        stage = null,
                        error = result.message,
                        errorDetails = result.validationErrors
                    )
                }
            }
            refreshLocalAndLogs()
        }
    }

    fun refresh() {
        if (_state.value.busy) return
        viewModelScope.launch {
            refreshLocalAndLogs()
        }
    }

    private suspend fun refreshLocalAndLogs() {
        try {
            val local = repository.localState()
            val logs = repository.recentLogs(80)
            _state.update {
                it.copy(
                    library = local,
                    repoDraft = local.configuredRepo,
                    loading = false,
                    logs = logs
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val logs = runCatching { repository.recentLogs(80) }.getOrDefault(emptyList())
            _state.update {
                it.copy(
                    loading = false,
                    logs = logs,
                    error = it.error ?: "Could not read the local library state: ${e.message ?: e.javaClass.simpleName}"
                )
            }
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FitnessGoApp
                UpdateViewModel(app.container.updateRepository)
            }
        }
    }
}
