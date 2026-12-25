package com.example.fitnessgo.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fitnessgo.repository.ProfileRepository
import com.example.fitnessgo.sync.SyncException
import com.example.fitnessgo.sync.SyncManager
import com.example.fitnessgo.ui.common.fitnessGoViewModelFactory
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

/** Account-screen state holder: profile input, validation, sync actions, and wording. */
class SyncViewModel(private val manager: SyncManager, private val profiles: ProfileRepository) : ViewModel() {
    private val actionBusy = MutableStateFlow(false)
    private val actionError = MutableStateFlow<String?>(null)
    private val profileBusy = MutableStateFlow(false)
    private val profileError = MutableStateFlow<String?>(null)
    private val heightInput = MutableStateFlow("")
    private val weightInput = MutableStateFlow("")

    private val accountState = combine(manager.status, actionBusy, actionError) { sync, busy, error ->
        sync.toCloudSyncCardUi(busy) to error
    }
    private val profileState = combine(heightInput, weightInput, profileBusy, profileError) { h, w, busy, error ->
        ProfileCardUi(h, w, busy, error)
    }

    val uiState: StateFlow<CloudSyncUiState> = combine(accountState, profileState, manager.status) { account, profile, sync ->
        CloudSyncUiState(account.first, sync.toCloudStatusUi(), profile, account.second)
    }.stateIn(viewModelScope, SharingStarted.Eagerly,
        CloudSyncUiState(CloudSyncCardUi.Hidden, null, ProfileCardUi("", "", false, null), null))

    init {
        viewModelScope.launch {
            profiles.observeProfile().collect { profile ->
                heightInput.value = profile?.heightCm.toInput()
                weightInput.value = profile?.weightKg.toInput()
            }
        }
    }

    fun onHeightChange(value: String) { heightInput.value = value }
    fun onWeightChange(value: String) { weightInput.value = value }
    fun link(uid: String) = runAction { manager.link(uid) }
    fun resetAndLink(uid: String) = runAction { manager.resetAndLink(uid) }
    fun syncNow() = manager.syncNow()

    fun saveProfile() {
        if (profileBusy.value) return
        val height = parseNumber(heightInput.value)
        val weight = parseNumber(weightInput.value)
        val error = when {
            height == INVALID || weight == INVALID -> "Enter height and weight as numbers, or leave a field blank."
            height != null && height !in 50.0..300.0 -> "Height should be between 50 and 300 cm."
            weight != null && weight !in 1.0..500.0 -> "Weight should be between 1 and 500 kg."
            else -> null
        }
        if (error != null) { profileError.value = error; return }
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

    private fun parseNumber(text: String): Double? =
        text.trim().replace(',', '.').takeIf { it.isNotEmpty() }?.let { it.toDoubleOrNull()?.takeIf(Double::isFinite) ?: INVALID }

    private fun Double?.toInput(): String = when {
        this == null -> ""
        this % 1.0 == 0.0 -> toInt().toString()
        else -> toString()
    }

    companion object {
        private const val INVALID = Double.NEGATIVE_INFINITY
        val Factory = fitnessGoViewModelFactory { app ->
            SyncViewModel(app.container.syncManager, app.container.profileRepository)
        }
    }
}
