package com.example.fitnessgo.ui.common

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.fitnessgo.data.user.ActiveSessionWithExercises
import com.example.fitnessgo.domain.recordedSetCount
import com.example.fitnessgo.repository.ActiveSessionRepository
import com.example.fitnessgo.repository.NewExercise
import com.example.fitnessgo.repository.TemplateOffer
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class RunningWorkoutUiState(
    val active: ActiveSessionWithExercises? = null,
    val elapsedSeconds: Long = 0L,
    val recordedSetCount: Int = 0
) {
    val canComplete: Boolean get() = recordedSetCount > 0
}

/** One popup at a time: the completed summary first, then any save-template prompt. */
sealed interface WorkoutCompletionPrompt {
    data class Summary(val summary: WorkoutSummaryUi) : WorkoutCompletionPrompt
    data class SaveTemplate(val offer: TemplateOffer) : WorkoutCompletionPrompt
}

/** One activity-scoped state holder shared by the existing Workouts screens. */
@OptIn(ExperimentalCoroutinesApi::class)
class RunningWorkoutViewModel(
    private val sessions: ActiveSessionRepository
) : ViewModel() {

    private fun ticker() = flow {
        while (true) {
            emit(System.currentTimeMillis())
            delay(1_000L)
        }
    }

    val uiState: StateFlow<RunningWorkoutUiState> = sessions.observeActive()
        .flatMapLatest { active ->
            if (active == null) flowOf(RunningWorkoutUiState())
            else ticker().map {
                RunningWorkoutUiState(
                    active = active,
                    elapsedSeconds = ((it - active.session.startedAt) / 1_000L).coerceAtLeast(0L),
                    recordedSetCount = recordedSetCount(active.exercises)
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), RunningWorkoutUiState())

    private val _completionPrompt = MutableStateFlow<WorkoutCompletionPrompt?>(null)
    val completionPrompt: StateFlow<WorkoutCompletionPrompt?> = _completionPrompt
    private var pendingTemplateOffer: TemplateOffer? = null

    fun openProgram(programId: Long) {
        if (uiState.value.active == null) viewModelScope.launch { sessions.setCurrentProgram(programId) }
    }

    fun startWorkout(workoutId: Long, programId: Long) {
        viewModelScope.launch {
            sessions.start(workoutId, programId, System.currentTimeMillis(), LocalDate.now().toString())
        }
    }

    fun discardAndSwitchProgram(programId: Long) {
        viewModelScope.launch {
            sessions.cancel()
            sessions.setCurrentProgram(programId)
        }
    }

    fun cancel() {
        viewModelScope.launch { sessions.cancel() }
    }

    fun complete() {
        if (!uiState.value.canComplete) return
        viewModelScope.launch {
            val outcome = sessions.complete(System.currentTimeMillis()) ?: return@launch
            pendingTemplateOffer = outcome.offer.takeIf { outcome.templateChanged }
            _completionPrompt.value = WorkoutCompletionPrompt.Summary(outcome.session.toWorkoutSummaryUi())
        }
    }

    fun dismissSummary() {
        if (_completionPrompt.value !is WorkoutCompletionPrompt.Summary) return
        _completionPrompt.value = pendingTemplateOffer?.let(WorkoutCompletionPrompt::SaveTemplate)
        pendingTemplateOffer = null
    }

    fun answerTemplateOffer(save: Boolean) {
        val prompt = _completionPrompt.value as? WorkoutCompletionPrompt.SaveTemplate ?: return
        _completionPrompt.value = null
        if (save) viewModelScope.launch { sessions.applyExerciseListToTemplate(prompt.offer) }
    }

    fun setActualValue(setId: Long, value: Int?) { viewModelScope.launch { sessions.setActualValue(setId, value) } }
    fun setActualWeight(setId: Long, kg: Double?) { viewModelScope.launch { sessions.setActualWeight(setId, kg) } }
    fun addSet(activeExerciseId: Long) { viewModelScope.launch { sessions.addSet(activeExerciseId) } }
    fun removeSet(setId: Long) { viewModelScope.launch { sessions.removeSet(setId) } }
    fun moveExercise(activeExerciseId: Long, direction: Int) { viewModelScope.launch { sessions.moveExercise(activeExerciseId, direction) } }
    fun removeExercise(activeExerciseId: Long) { viewModelScope.launch { sessions.removeExercise(activeExerciseId) } }
    fun addExercises(items: List<NewExercise>) { viewModelScope.launch { sessions.addExercises(items) } }

    companion object {
        val Factory = fitnessGoViewModelFactory { app -> RunningWorkoutViewModel(app.container.activeSessionRepository) }
    }
}
