package com.example.fitnessgo.ui.workouts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.user.WorkoutEntity
import com.example.fitnessgo.ui.common.ConfirmDialog
import com.example.fitnessgo.ui.common.NameDialog
import com.example.fitnessgo.ui.common.RunningWorkoutViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramDetailScreen(
    onBack: () -> Unit,
    onOpenWorkout: (Long) -> Unit,
    running: RunningWorkoutViewModel,
    viewModel: ProgramDetailViewModel = viewModel(factory = ProgramDetailViewModel.Factory)
) {
    val workouts by viewModel.workouts.collectAsStateWithLifecycle()
    val name by viewModel.programName.collectAsStateWithLifecycle()
    val active = running.uiState.collectAsStateWithLifecycle().value.active
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<WorkoutEntity?>(null) }
    var deleting by remember { mutableStateOf<WorkoutEntity?>(null) }
    var pendingWorkout by remember { mutableStateOf<WorkoutEntity?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(name) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) {
                Icon(Icons.Filled.Add, contentDescription = "New workout")
            }
        }
    ) { padding ->
        if (workouts.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No workouts yet. Tap + to add one, for example \"Push Day\".")
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(workouts, key = { it.id }) { workout ->
                    ItemCard(
                        title = workout.name,
                        subtitle = "Tap to edit exercises",
                        onClick = {
                            if (active == null || active.session.workoutId == workout.id) onOpenWorkout(workout.id)
                            else pendingWorkout = workout
                        },
                        onRename = { renaming = workout },
                        onDelete = { deleting = workout },
                        renameEnabled = active?.session?.workoutId != workout.id,
                        deleteEnabled = active?.session?.workoutId != workout.id
                    )
                }
            }
        }
    }

    if (creating) {
        NameDialog("New workout", confirmLabel = "Create",
            onConfirm = { viewModel.addWorkout(it); creating = false },
            onDismiss = { creating = false })
    }
    renaming?.let { w ->
        NameDialog("Rename workout", initial = w.name,
            onConfirm = { viewModel.rename(w, it); renaming = null },
            onDismiss = { renaming = null })
    }
    deleting?.let { w ->
        ConfirmDialog("Delete workout?", "\"${w.name}\" and its exercise list will be removed. Logged history is kept.",
            "Delete",
            onConfirm = { viewModel.delete(w); deleting = null },
            onDismiss = { deleting = null })
    }
    pendingWorkout?.let { w ->
        ConfirmDialog(
            title = "Switch workout?",
            message = "Your progress in \"${active?.session?.workoutName.orEmpty()}\" will be lost. \"${w.name}\" will start with a fresh timer.",
            confirmLabel = "Switch",
            onConfirm = {
                pendingWorkout = null
                running.startWorkout(w.id, w.programId)
                onOpenWorkout(w.id)
            },
            onDismiss = { pendingWorkout = null }
        )
    }
}
