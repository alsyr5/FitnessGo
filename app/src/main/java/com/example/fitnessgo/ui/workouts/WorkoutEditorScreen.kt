package com.example.fitnessgo.ui.workouts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.user.ActiveExerciseWithSets
import com.example.fitnessgo.data.user.WorkoutExerciseWithSets
import com.example.fitnessgo.domain.formatElapsed
import com.example.fitnessgo.ui.common.*
import com.example.fitnessgo.ui.theme.Spacing

@Composable
fun WorkoutEditorScreen(
    onBack: () -> Unit, onAddExercise: () -> Unit,
    onOpenExercise: (exerciseId: String, workoutExerciseId: Long) -> Unit,
    running: RunningWorkoutViewModel,
    viewModel: WorkoutEditorViewModel = viewModel(factory = WorkoutEditorViewModel.Factory)
) {
    val workout by viewModel.workout.collectAsStateWithLifecycle()
    val state by running.uiState.collectAsStateWithLifecycle()
    val offer by running.templateOffer.collectAsStateWithLifecycle()
    val runningSession = state.active?.takeIf { it.session.workoutId == viewModel.workoutId }
    val isRunning = runningSession != null
    var confirmCancel by remember { mutableStateOf(false) }
    val title = if (isRunning) runningSession?.session?.workoutName.orEmpty() else workout?.workout?.name.orEmpty()
    val exercises = if (runningSession != null) runningSession.exercises.map { it.toEditorItem(running, onOpenExercise) }
    else workout?.exercises.orEmpty().map { it.toEditorItem(viewModel, onOpenExercise) }

    AppScreen(
        title = title, onBack = onBack,
        actions = {
            if (!isRunning && workout != null) TextButton({
                val current = workout ?: return@TextButton
                running.startWorkout(viewModel.workoutId, current.workout.programId)
            }) { Text("Start") }
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onAddExercise) {
                Icon(Icons.Filled.Add, null)
                Spacer(Modifier.width(Spacing.sm))
                Text("Add exercises")
            }
        }
    ) { padding ->
        key(isRunning) {
            AppList(Modifier.padding(padding).imePadding()) {
                if (runningSession != null) {
                    item(key = "session-controls") { SessionControls(state, { confirmCancel = true }, running::complete) }
                }
                if (exercises.isEmpty()) {
                    item(key = "empty") {
                        EmptyState(
                            "No exercises yet", "Tap \"Add exercises\" to pick from the library.",
                            if (isRunning) Modifier.fillMaxWidth() else Modifier.fillParentMaxHeight()
                        )
                    }
                } else {
                    itemsIndexed(exercises, key = { _, item -> item.id }) { index, item ->
                        ExerciseSetCard(item, index == 0, index == exercises.lastIndex)
                    }
                }
            }
        }
    }

    if (confirmCancel) {
        ConfirmDialog(
            "Cancel workout?",
            "Your progress in \"${runningSession?.session?.workoutName.orEmpty()}\" will be lost. This workout will not be saved.",
            "Discard", onConfirm = { confirmCancel = false; running.cancel() }, onDismiss = { confirmCancel = false }
        )
    }
    offer?.takeIf { it.offer.workoutId == viewModel.workoutId }?.let {
        AlertDialog(
            onDismissRequest = { running.answerTemplateOffer(false) },
            title = { Text("Save exercise changes?") },
            text = {
                Text(
                    "Your workout was saved to history. Update \"${workout?.workout?.name.orEmpty()}\" " +
                        "with the new exercise list and order for future sessions?"
                )
            },
            confirmButton = { TextButton({ running.answerTemplateOffer(true) }) { Text("Save changes") } },
            dismissButton = { TextButton({ running.answerTemplateOffer(false) }) { Text("No, history only") } }
        )
    }
}

@Composable
private fun SessionControls(state: RunningWorkoutUiState, onCancel: () -> Unit, onComplete: () -> Unit) {
    AppCard {
        Text("In progress", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Text(formatElapsed(state.elapsedSeconds * 1_000L), style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FontFamily.Monospace))
        if (!state.canComplete) {
            Text("Record at least one set to complete.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End)) {
            OutlinedButton(onCancel) { Text("Cancel") }
            Button(onComplete, enabled = state.canComplete) { Text("Complete") }
        }
    }
}

private fun ActiveExerciseWithSets.toEditorItem(
    running: RunningWorkoutViewModel, onOpenExercise: (String, Long) -> Unit
) = ExerciseEditorItem(
    exercise.id, exercise.exerciseName, exercise.isTimed, sets.map { it.toEditableSet() }, 4,
    onOpen = { onOpenExercise(exercise.exerciseId, -1L) },
    onWeight = running::setActualWeight, onValue = running::setActualValue,
    onAddSet = { running.addSet(exercise.id) }, onRemoveSet = running::removeSet,
    onMoveUp = { running.moveExercise(exercise.id, -1) }, onMoveDown = { running.moveExercise(exercise.id, 1) },
    onRemove = { running.removeExercise(exercise.id) }
)

private fun WorkoutExerciseWithSets.toEditorItem(
    viewModel: WorkoutEditorViewModel, onOpenExercise: (String, Long) -> Unit
) = ExerciseEditorItem(
    exercise.id, exercise.exerciseName, exercise.isTimed, sets.map { it.toEditableSet() }, 3,
    onOpen = { onOpenExercise(exercise.exerciseId, exercise.id) },
    onWeight = { id, kg -> viewModel.setWeight(id, kg ?: 0.0) },
    onValue = { id, value -> value?.takeIf { it > 0 }?.let { viewModel.setTarget(id, it) } },
    onAddSet = { viewModel.addSet(this) },
    onRemoveSet = { id -> sets.firstOrNull { it.id == id }?.let(viewModel::removeSet) },
    onMoveUp = { viewModel.move(exercise, -1) }, onMoveDown = { viewModel.move(exercise, 1) },
    onRemove = { viewModel.removeExercise(exercise) }
)
