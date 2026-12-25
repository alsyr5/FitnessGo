package com.example.fitnessgo.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fitnessgo.FitnessGoApp
import com.example.fitnessgo.repository.ProfileRepository
import com.example.fitnessgo.sync.SyncException
import com.example.fitnessgo.sync.SyncManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Account-screen state holder. It owns profile input, validation, sync actions and all wording;
 * the Compose layer only renders [uiState] and forwards user events.
 */
class SyncViewModel(
    private val manager: SyncManager,
    private val profiles: ProfileRepository
) : ViewModel() {
    private val actionBusy = MutableStateFlow(false)
    private val actionError = MutableStateFlow<String?>(null)
    private val profileBusy = MutableStateFlow(false)
    private val profileError = MutableStateFlow<String?>(null)
    private val heightInput = MutableStateFlow("")
    private val weightInput = MutableStateFlow("")

    private val accountState = combine(manager.status, actionBusy, actionError) { sync, busy, error ->
        AccountState(sync.toCloudSyncCardUi(busy), error)
    }
    private val profileState = combine(heightInput, weightInput, profileBusy, profileError) { h, w, busy, error ->
        ProfileCardUi(h, w, busy, error)
    }

    val uiState: StateFlow<CloudSyncUiState> =
        combine(accountState, profileState, manager.status) { account, profile, sync ->
            CloudSyncUiState(
                card = account.card,
                progress = sync.toCloudStatusUi(),
                profile = profile,
                actionError = account.error
            )
        }.stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            CloudSyncUiState(
                card = CloudSyncCardUi.Hidden,
                progress = null,
                profile = ProfileCardUi("", "", false, null),
                actionError = null
            )
        )

    init {
        viewModelScope.launch {
            profiles.observeProfile().collect { profile ->
                heightInput.value = profile?.heightCm.toInput()
                weightInput.value = profile?.weightKg.toInput()
            }
        }
    }

    fun onHeightChange(value: String) {
        heightInput.value = value
    }

    fun onWeightChange(value: String) {
        weightInput.value = value
    }

    fun link(uid: String) = runAction { manager.link(uid) }

    fun resetAndLink(uid: String) = runAction { manager.resetAndLink(uid) }

    fun syncNow() = manager.syncNow()

    fun saveProfile() {
        if (profileBusy.value) return
        val height = parseNumber(heightInput.value)
        val weight = parseNumber(weightInput.value)
        if (height == INVALID || weight == INVALID) {
            profileError.value = "Enter height and weight as numbers, or leave a field blank."
            return
        }
        if (height != null && height !in 50.0..300.0) {
            profileError.value = "Height should be between 50 and 300 cm."
            return
        }
        if (weight != null && weight !in 1.0..500.0) {
            profileError.value = "Weight should be between 1 and 500 kg."
            return
        }
        viewModelScope.launch {
            profileBusy.value = true
            profileError.value = null
            try {
                profiles.save(height, weight)
                heightInput.value = height.toInput()
                weightInput.value = weight.toInput()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                profileError.value = "Couldn't save your profile on this device."
            } finally {
                profileBusy.value = false
            }
        }
    }

    private fun runAction(block: suspend () -> Unit) {
        if (actionBusy.value) return
        viewModelScope.launch {
            actionBusy.value = true
            actionError.value = null
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: SyncException) {
                actionError.value = e.message ?: "Couldn't update cloud sync."
            } catch (e: Exception) {
                actionError.value = "Couldn't update cloud sync. Try again."
            } finally {
                actionBusy.value = false
            }
        }
    }

    private fun parseNumber(text: String): Double? {
        val normalized = text.trim().replace(',', '.')
        if (normalized.isEmpty()) return null
        return normalized.toDoubleOrNull()?.takeIf { it.isFinite() } ?: INVALID
    }

    private fun Double?.toInput(): String = when {
        this == null -> ""
        this % 1.0 == 0.0 -> toInt().toString()
        else -> toString()
    }

    private data class AccountState(val card: CloudSyncCardUi, val error: String?)

    companion object {
        private const val INVALID = Double.NEGATIVE_INFINITY

        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FitnessGoApp).container
                SyncViewModel(container.syncManager, container.profileRepository)
            }
        }
    }
}
