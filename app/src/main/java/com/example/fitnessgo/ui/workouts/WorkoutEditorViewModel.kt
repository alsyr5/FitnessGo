package com.example.fitnessgo.ui.workouts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fitnessgo.FitnessGoApp
import com.example.fitnessgo.data.user.*
import com.example.fitnessgo.repository.WorkoutRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class WorkoutEditorViewModel(
    private val repository: WorkoutRepository,
    val workoutId: Long
) : ViewModel() {

    val workout: StateFlow<WorkoutWithExercises?> = repository.observeWorkout(workoutId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun addSet(exercise: WorkoutExerciseWithSets) { viewModelScope.launch { repository.addSet(exercise) } }
    fun setTarget(setId: Long, value: Int) { viewModelScope.launch { repository.setTarget(setId, value) } }
    fun setWeight(setId: Long, kg: Double) { viewModelScope.launch { repository.setWeight(setId, kg) } }
    fun removeSet(set: WorkoutSetEntity) { viewModelScope.launch { repository.removeSet(set) } }
    fun removeExercise(item: WorkoutExerciseEntity) { viewModelScope.launch { repository.removeExercise(item) } }

    fun move(item: WorkoutExerciseEntity, direction: Int) {
        val list = workout.value?.exercises?.map { it.exercise } ?: return
        val index = list.indexOfFirst { it.id == item.id }
        val other = list.getOrNull(index + direction) ?: return
        viewModelScope.launch { repository.swap(list[index], other) }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FitnessGoApp
                val id = createSavedStateHandle().get<Long>("workoutId")!!
                WorkoutEditorViewModel(app.container.workoutRepository, id)
            }
        }
    }
}
