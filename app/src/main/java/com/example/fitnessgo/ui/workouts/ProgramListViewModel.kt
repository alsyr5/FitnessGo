package com.example.fitnessgo.ui.workouts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fitnessgo.FitnessGoApp
import com.example.fitnessgo.data.user.ProgramSummary
import com.example.fitnessgo.repository.ProgramRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ProgramListViewModel(private val repository: ProgramRepository) : ViewModel() {

    val programs: StateFlow<List<ProgramSummary>> = repository.observePrograms()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun create(name: String) { viewModelScope.launch { repository.createProgram(name) } }
    fun rename(id: Long, name: String) { viewModelScope.launch { repository.renameProgram(id, name) } }
    fun delete(id: Long) { viewModelScope.launch { repository.deleteProgram(id) } }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FitnessGoApp
                ProgramListViewModel(app.container.programRepository)
            }
        }
    }
}