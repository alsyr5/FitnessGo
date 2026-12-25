package com.example.fitnessgo.ui.workouts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.user.WorkoutEntity
import com.example.fitnessgo.ui.common.*

@Composable
fun ProgramDetailScreen(
    onBack: () -> Unit, onOpenWorkout: (Long) -> Unit, running: RunningWorkoutViewModel,
    viewModel: ProgramDetailViewModel = viewModel(factory = ProgramDetailViewModel.Factory)
) {
    val workouts by viewModel.workouts.collectAsStateWithLifecycle()
    val name by viewModel.programName.collectAsStateWithLifecycle()
    val active = running.uiState.collectAsStateWithLifecycle().value.active
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<WorkoutEntity?>(null) }
    var deleting by remember { mutableStateOf<WorkoutEntity?>(null) }
    var pendingWorkout by remember { mutableStateOf<WorkoutEntity?>(null) }

    AppScreen(title = name, onBack = onBack, floatingActionButton = { AppFab({ creating = true }, "New workout") }) { padding ->
        if (workouts.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                EmptyState("No workouts yet", "Tap + to add one, for example \"Push Day\".")
            }
        } else {
            AppList(Modifier.padding(padding)) {
                items(workouts, key = { it.id }) { workout ->
                    val isActive = active?.session?.workoutId == workout.id
                    AppCard(
                        title = workout.name, subtitle = "Tap to edit exercises",
                        onClick = { if (active == null || isActive) onOpenWorkout(workout.id) else pendingWorkout = workout },
                        trailing = {
                            MoreMenu(
                                listOf(
                                    MenuAction("Rename", { renaming = workout }, !isActive),
                                    MenuAction("Delete", { deleting = workout }, !isActive)
                                )
                            )
                        }
                    )
                }
            }
        }
    }

    if (creating) {
        NameDialog("New workout", confirmLabel = "Create", onConfirm = { viewModel.addWorkout(it); creating = false }, onDismiss = { creating = false })
    }
    renaming?.let { workout ->
        NameDialog("Rename workout", workout.name, onConfirm = { viewModel.rename(workout, it); renaming = null }, onDismiss = { renaming = null })
    }
    deleting?.let { workout ->
        ConfirmDialog(
            "Delete workout?", "\"${workout.name}\" and its exercise list will be removed. Logged history is kept.",
            "Delete", onConfirm = { viewModel.delete(workout); deleting = null }, onDismiss = { deleting = null }
        )
    }
    pendingWorkout?.let { workout ->
        ConfirmDialog(
            "Switch workout?",
            "Your progress in \"${active?.session?.workoutName.orEmpty()}\" will be lost. " +
                "\"${workout.name}\" will start with a fresh timer.",
            "Switch",
            onConfirm = { pendingWorkout = null; running.startWorkout(workout.id, workout.programId); onOpenWorkout(workout.id) },
            onDismiss = { pendingWorkout = null }
        )
    }
}
