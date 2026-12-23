package com.example.fitnessgo.ui.workouts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fitnessgo.FitnessGoApp
import com.example.fitnessgo.data.user.WorkoutEntity
import com.example.fitnessgo.repository.ProgramRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class ProgramDetailViewModel(
    private val repository: ProgramRepository,
    private val programId: Long
) : ViewModel() {

    val workouts: StateFlow<List<WorkoutEntity>> = repository.observeWorkouts(programId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _programName = MutableStateFlow("")
    val programName: StateFlow<String> = _programName

    init {
        viewModelScope.launch { _programName.value = repository.getProgram(programId)?.name.orEmpty() }
    }

    fun addWorkout(name: String) { viewModelScope.launch { repository.addWorkout(programId, name) } }
    fun rename(workout: WorkoutEntity, name: String) { viewModelScope.launch { repository.renameWorkout(workout, name) } }
    fun delete(workout: WorkoutEntity) { viewModelScope.launch { repository.deleteWorkout(workout) } }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FitnessGoApp
                val programId = createSavedStateHandle().get<Long>("programId")!!
                ProgramDetailViewModel(app.container.programRepository, programId)
            }
        }
    }
}