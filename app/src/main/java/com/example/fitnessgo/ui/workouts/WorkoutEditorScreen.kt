package com.example.fitnessgo.ui.workouts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.user.WorkoutExerciseWithSets
import com.example.fitnessgo.domain.formatElapsed
import com.example.fitnessgo.ui.common.ConfirmDialog
import com.example.fitnessgo.ui.common.RunningWorkoutUiState
import com.example.fitnessgo.ui.common.RunningWorkoutViewModel
import com.example.fitnessgo.ui.common.SessionExerciseCard
import com.example.fitnessgo.ui.common.SetTable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutEditorScreen(
    onBack: () -> Unit,
    onAddExercise: () -> Unit,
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isRunning) runningSession?.session?.workoutName.orEmpty() else workout?.workout?.name.orEmpty()) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    if (!isRunning && workout != null) {
                        TextButton(onClick = {
                            val w = workout ?: return@TextButton
                            running.startWorkout(viewModel.workoutId, w.workout.programId)
                        }) { Text("Start") }
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAddExercise) { Text("Add exercises") }
        }
    ) { padding ->
        if (runningSession != null) {
            val exercises = runningSession.exercises
            if (exercises.isEmpty()) {
                Column(Modifier.fillMaxSize().padding(padding).padding(16.dp)) {
                    SessionControls(state, onCancel = { confirmCancel = true }, onComplete = running::complete)
                    Text("No exercises yet. Tap \"Add exercises\" to pick from the library.", Modifier.padding(top = 32.dp))
                }
            } else {
                LazyColumn(
                    modifier = Modifier.padding(padding).imePadding(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item(key = "session-controls") {
                        SessionControls(state, onCancel = { confirmCancel = true }, onComplete = running::complete)
                    }
                    items(exercises, key = { it.exercise.id }) { e ->
                        val index = exercises.indexOf(e)
                        SessionExerciseCard(
                            exercise = e,
                            isFirst = index == 0,
                            isLast = index == exercises.lastIndex,
                            onOpen = { onOpenExercise(e.exercise.exerciseId, -1L) },
                            onValue = running::setActualValue,
                            onWeight = running::setActualWeight,
                            onAddSet = { running.addSet(e.exercise.id) },
                            onRemoveSet = running::removeSet,
                            onMoveUp = { running.moveExercise(e.exercise.id, -1) },
                            onMoveDown = { running.moveExercise(e.exercise.id, 1) },
                            onRemove = { running.removeExercise(e.exercise.id) }
                        )
                    }
                }
            }
        } else {
            val exercises = workout?.exercises.orEmpty()
            if (exercises.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                    Text("No exercises yet. Tap \"Add exercises\" to pick from the library.")
                }
            } else {
                LazyColumn(
                    modifier = Modifier.padding(padding).imePadding(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(exercises, key = { it.exercise.id }) { e ->
                        ExerciseCard(
                            e = e,
                            isFirst = e.exercise.id == exercises.first().exercise.id,
                            isLast = e.exercise.id == exercises.last().exercise.id,
                            onOpen = { onOpenExercise(e.exercise.exerciseId, e.exercise.id) },
                            onTarget = viewModel::setTarget,
                            onWeight = viewModel::setWeight,
                            onAddSet = { viewModel.addSet(e) },
                            onRemoveSet = viewModel::removeSet,
                            onMoveUp = { viewModel.move(e.exercise, -1) },
                            onMoveDown = { viewModel.move(e.exercise, 1) },
                            onRemove = { viewModel.removeExercise(e.exercise) }
                        )
                    }
                }
            }
        }
    }

    if (confirmCancel) {
        ConfirmDialog(
            title = "Cancel workout?",
            message = "Your progress in \"${runningSession?.session?.workoutName.orEmpty()}\" will be lost. This workout will not be saved.",
            confirmLabel = "Discard",
            onConfirm = { confirmCancel = false; running.cancel() },
            onDismiss = { confirmCancel = false }
        )
    }
    offer?.takeIf { it.offer.workoutId == viewModel.workoutId }?.let {
        AlertDialog(
            onDismissRequest = { running.answerTemplateOffer(false) },
            title = { Text("Save exercise changes?") },
            text = { Text("Your workout was saved to history. Update \"${workout?.workout?.name.orEmpty()}\" with the new exercise list and order for future sessions?") },
            confirmButton = { TextButton(onClick = { running.answerTemplateOffer(true) }) { Text("Save changes") } },
            dismissButton = { TextButton(onClick = { running.answerTemplateOffer(false) }) { Text("No, history only") } }
        )
    }
}

@Composable
private fun SessionControls(state: RunningWorkoutUiState, onCancel: () -> Unit, onComplete: () -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatElapsed(state.elapsedSeconds * 1_000L), style = MaterialTheme.typography.headlineSmall.copy(fontFamily = FontFamily.Monospace))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onCancel) { Text("Cancel") }
                Button(onClick = onComplete, enabled = state.canComplete) { Text("Complete") }
            }
        }
        if (!state.canComplete) {
            Text("Record at least one set to complete.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
        }
    }
}

@Composable
private fun ExerciseCard(
    e: WorkoutExerciseWithSets,
    isFirst: Boolean,
    isLast: Boolean,
    onOpen: () -> Unit,
    onTarget: (Long, Int) -> Unit,
    onWeight: (Long, Double) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (com.example.fitnessgo.data.user.WorkoutSetEntity) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(bottom = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(start = 16.dp, end = 4.dp)
            ) {
                Text(
                    e.exercise.exerciseName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(vertical = 12.dp)
                )
                Text("›", style = MaterialTheme.typography.headlineSmall)
                Box {
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Move up") }, enabled = !isFirst,
                            onClick = { menu = false; onMoveUp() })
                        DropdownMenuItem(text = { Text("Move down") }, enabled = !isLast,
                            onClick = { menu = false; onMoveDown() })
                        DropdownMenuItem(text = { Text("Remove exercise") },
                            onClick = { menu = false; onRemove() })
                    }
                }
            }
            SetTable(
                sets = e.sets,
                isTimed = e.exercise.isTimed,
                onTarget = onTarget,
                onWeight = onWeight,
                onAddSet = onAddSet,
                onRemoveSet = onRemoveSet,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }
    }
}
