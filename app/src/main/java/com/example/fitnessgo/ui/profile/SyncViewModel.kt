package com.example.fitnessgo.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fitnessgo.FitnessGoApp
import com.example.fitnessgo.data.user.UserProfileEntity
import com.example.fitnessgo.repository.ProfileRepository
import com.example.fitnessgo.sync.SyncException
import com.example.fitnessgo.sync.SyncManager
import com.example.fitnessgo.sync.SyncUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class SyncViewModel(
    private val manager: SyncManager,
    private val profiles: ProfileRepository
) : ViewModel() {
    val sync: StateFlow<SyncUiState> = manager.status
    val profile: StateFlow<UserProfileEntity?> = profiles.observeProfile()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val actionBusy = MutableStateFlow(false)
    val actionError = MutableStateFlow<String?>(null)
    val profileBusy = MutableStateFlow(false)
    val profileError = MutableStateFlow<String?>(null)

    fun link(uid: String) = runAction { manager.link(uid) }

    fun resetAndLink(uid: String) = runAction { manager.resetAndLink(uid) }

    fun syncNow() = manager.syncNow()

    fun saveProfile(heightText: String, weightText: String) {
        if (profileBusy.value) return
        val height = parseNumber(heightText)
        val weight = parseNumber(weightText)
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
