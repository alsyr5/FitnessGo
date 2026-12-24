package com.example.fitnessgo.ui.workouts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fitnessgo.FitnessGoApp
import com.example.fitnessgo.data.exercises.ExerciseListItem
import com.example.fitnessgo.repository.NewExercise
import com.example.fitnessgo.repository.ActiveSessionRepository
import com.example.fitnessgo.repository.WorkoutRepository
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

class PickExerciseViewModel(
    private val repository: WorkoutRepository,
    private val active: ActiveSessionRepository,
    private val workoutId: Long,
    private val sessionMode: Boolean
) : ViewModel() {

    val existing: StateFlow<Set<String>> = (if (sessionMode) {
        active.observeActive().map { it?.exercises?.map { e -> e.exercise.exerciseId }?.toSet().orEmpty() }
    } else {
        repository.observeExerciseIds(workoutId)
    })
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    private val _selected = MutableStateFlow<Map<String, ExerciseListItem>>(emptyMap())
    val selected: StateFlow<Map<String, ExerciseListItem>> = _selected

    fun toggle(item: ExerciseListItem) = _selected.update {
        if (item.id in it) it - item.id else it + (item.id to item)
    }

    fun confirm(onDone: () -> Unit) {
        viewModelScope.launch {
            val items = _selected.value.values.map { NewExercise(it.id, it.name, it.force == "static") }
            if (sessionMode) active.addExercises(items) else repository.addExercises(workoutId, items)
            onDone()
        }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FitnessGoApp
                val saved = createSavedStateHandle()
                val id = saved.get<Long>("workoutId")!!
                val session = saved.get<Boolean>("session") ?: false
                PickExerciseViewModel(app.container.workoutRepository, app.container.activeSessionRepository, id, session)
            }
        }
    }
}
