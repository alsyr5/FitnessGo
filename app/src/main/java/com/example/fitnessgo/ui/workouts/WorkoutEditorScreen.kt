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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.user.WorkoutExerciseWithSets
import com.example.fitnessgo.ui.common.SetTable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutEditorScreen(
    onBack: () -> Unit,
    onAddExercise: () -> Unit,
    onOpenExercise: (exerciseId: String, workoutExerciseId: Long) -> Unit,
    viewModel: WorkoutEditorViewModel = viewModel(factory = WorkoutEditorViewModel.Factory)
) {
    val workout by viewModel.workout.collectAsStateWithLifecycle()
    val exercises = workout?.exercises.orEmpty()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(workout?.workout?.name.orEmpty()) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(onClick = onAddExercise) { Text("Add exercises") }
        }
    ) { padding ->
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