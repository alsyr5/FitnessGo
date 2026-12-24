package com.example.fitnessgo.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fitnessgo.FitnessGoApp
import com.example.fitnessgo.data.exercises.ExerciseWithDetails
import com.example.fitnessgo.data.user.WorkoutExerciseWithSets
import com.example.fitnessgo.data.user.WorkoutSetEntity
import com.example.fitnessgo.repository.ExerciseRepository
import com.example.fitnessgo.repository.WorkoutRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class ExerciseDetailViewModel(
    exercises: ExerciseRepository,
    private val workouts: WorkoutRepository,
    exerciseId: String,
    workoutExerciseId: Long
) : ViewModel() {

    private val _details = MutableStateFlow<ExerciseWithDetails?>(null)
    val details: StateFlow<ExerciseWithDetails?> = _details

    val sets: StateFlow<WorkoutExerciseWithSets?> =
        (if (workoutExerciseId >= 0) workouts.observeWorkoutExercise(workoutExerciseId) else flowOf(null))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init { viewModelScope.launch { _details.value = exercises.getDetails(exerciseId) } }

    fun addSet(exercise: WorkoutExerciseWithSets) { viewModelScope.launch { workouts.addSet(exercise) } }
    fun setTarget(setId: Long, value: Int) { viewModelScope.launch { workouts.setTarget(setId, value) } }
    fun setWeight(setId: Long, kg: Double) { viewModelScope.launch { workouts.setWeight(setId, kg) } }
    fun removeSet(set: WorkoutSetEntity) { viewModelScope.launch { workouts.removeSet(set) } }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FitnessGoApp
                val handle = createSavedStateHandle()
                ExerciseDetailViewModel(
                    app.container.exerciseRepository,
                    app.container.workoutRepository,
                    handle.get<String>("exerciseId")!!,
                    handle.get<Long>("workoutExerciseId") ?: -1L
                )
            }
        }
    }
}