package com.example.fitnessgo.ui.workouts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.user.*
import com.example.fitnessgo.domain.formatElapsed
import com.example.fitnessgo.ui.common.*
import com.example.fitnessgo.ui.theme.Spacing

@Composable
fun WorkoutEditorScreen(
    onBack: () -> Unit, onAddExercise: () -> Unit, onOpenExercise: (String, Long) -> Unit,
    running: RunningWorkoutViewModel, viewModel: WorkoutEditorViewModel = viewModel(factory = WorkoutEditorViewModel.Factory)
) {
    val workout by viewModel.workout.collectAsStateWithLifecycle()
    val state by running.uiState.collectAsStateWithLifecycle()
    val completionPrompt by running.completionPrompt.collectAsStateWithLifecycle()
    val runningSession = state.active?.takeIf { it.session.workoutId == viewModel.workoutId }
    val isRunning = runningSession != null
    var confirmCancel by remember { mutableStateOf(false) }
    val title = runningSession?.session?.workoutName ?: workout?.workout?.name.orEmpty()
    val exercises = if (runningSession != null) runningSession.exercises.map { it.toEditorItem(running, onOpenExercise) }
    else workout?.exercises.orEmpty().map { it.toEditorItem(viewModel, onOpenExercise) }

    AppScreen(title = title, onBack = onBack,
        actions = { if (!isRunning && workout != null) AppButton("Start", {
            workout?.let { running.startWorkout(viewModel.workoutId, it.workout.programId) }
        }) },
        floatingActionButton = { AppFab(onAddExercise, "Add exercises", label = "Add exercises") }) { padding ->
        key(isRunning) {
            AppList(Modifier.padding(padding).imePadding()) {
                if (runningSession != null) item(key = "session-controls") { SessionControls(state, { confirmCancel = true }, running::complete) }
                if (exercises.isEmpty()) item(key = "empty") {
                    EmptyState("No exercises yet", "Tap \"Add exercises\" to pick from the library.",
                        if (isRunning) Modifier.fillMaxWidth() else Modifier.fillParentMaxHeight())
                } else itemsIndexed(exercises, key = { _, item -> item.id }) { index, item ->
                    ExerciseSetCard(item, index == 0, index == exercises.lastIndex)
                }
            }
        }
    }
    if (confirmCancel) ConfirmDialog("Cancel workout?",
        "Your progress in \"${runningSession?.session?.workoutName.orEmpty()}\" will be lost. This workout will not be saved.",
        "Discard", { confirmCancel = false; running.cancel() }, { confirmCancel = false })
    when (val prompt = completionPrompt) {
        is WorkoutCompletionPrompt.Summary -> WorkoutSummaryDialog(prompt.summary, running::dismissSummary)
        is WorkoutCompletionPrompt.SaveTemplate -> if (prompt.offer.workoutId == viewModel.workoutId) {
            ConfirmDialog("Save exercise changes?",
                "Your workout was saved to history. Update \"${workout?.workout?.name.orEmpty()}\" " +
                    "with the new exercise list and order for future sessions?",
                "Save changes", { running.answerTemplateOffer(true) }, { running.answerTemplateOffer(false) },
                dismissLabel = "No, history only")
        }
        null -> Unit
    }
}

@Composable
private fun SessionControls(state: RunningWorkoutUiState, onCancel: () -> Unit, onComplete: () -> Unit) {
    AppCard(eyebrow = "In progress") {
        Text(formatElapsed(state.elapsedSeconds * 1_000L), style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace))
        if (!state.canComplete) Text("Record at least one set to complete.", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
            AppButton("Cancel", onCancel, primary = false)
            AppButton("Complete", onComplete, enabled = state.canComplete)
        }
    }
}

private fun ActiveExerciseWithSets.toEditorItem(running: RunningWorkoutViewModel, onOpenExercise: (String, Long) -> Unit) =
    ExerciseEditorItem(exercise.id, exercise.exerciseName, exercise.isTimed, sets.map { it.toEditableSet() }, 4,
        { onOpenExercise(exercise.exerciseId, -1L) }, running::setActualWeight, running::setActualValue,
        { running.addSet(exercise.id) }, running::removeSet, { running.moveExercise(exercise.id, -1) },
        { running.moveExercise(exercise.id, 1) }, { running.removeExercise(exercise.id) })

private fun WorkoutExerciseWithSets.toEditorItem(viewModel: WorkoutEditorViewModel, onOpenExercise: (String, Long) -> Unit) =
    ExerciseEditorItem(exercise.id, exercise.exerciseName, exercise.isTimed, sets.map { it.toEditableSet() }, 3,
        { onOpenExercise(exercise.exerciseId, exercise.id) }, { id, kg -> viewModel.setWeight(id, kg ?: 0.0) },
        { id, value -> value?.takeIf { it > 0 }?.let { viewModel.setTarget(id, it) } }, { viewModel.addSet(this) },
        { id -> sets.firstOrNull { it.id == id }?.let(viewModel::removeSet) }, { viewModel.move(exercise, -1) },
        { viewModel.move(exercise, 1) }, { viewModel.removeExercise(exercise) })
