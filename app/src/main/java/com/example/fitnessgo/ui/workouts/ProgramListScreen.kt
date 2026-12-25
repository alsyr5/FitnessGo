package com.example.fitnessgo.ui.workouts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.user.ProgramSummary
import com.example.fitnessgo.domain.formatElapsed
import com.example.fitnessgo.ui.common.*
import com.example.fitnessgo.ui.theme.Spacing

@Composable
fun ProgramListScreen(
    onOpenProgram: (Long) -> Unit, onBrowseExercises: () -> Unit,
    running: RunningWorkoutViewModel, onOpenRunningWorkout: (Long) -> Unit,
    viewModel: ProgramListViewModel = viewModel(factory = ProgramListViewModel.Factory)
) {
    val programs by viewModel.programs.collectAsStateWithLifecycle()
    val runningState by running.uiState.collectAsStateWithLifecycle()
    val active = runningState.active
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ProgramSummary?>(null) }
    var deleting by remember { mutableStateOf<ProgramSummary?>(null) }
    var pendingProgram by remember { mutableStateOf<ProgramSummary?>(null) }

    AppScreen(
        title = "Programs",
        actions = { TextButton(onBrowseExercises) { Text("Exercises") } },
        floatingActionButton = { AddFab("New program") { creating = true } }
    ) { padding ->
        AppList(Modifier.padding(padding)) {
            active?.let { session ->
                item(key = "running") {
                    AppCard(onClick = {
                        if (session.session.workoutId != 0L) onOpenRunningWorkout(session.session.workoutId)
                    }) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                                Text("Running", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                                Text(session.session.workoutName, style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                formatElapsed(runningState.elapsedSeconds * 1_000L),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = FontFamily.Monospace)
                            )
                        }
                    }
                }
            }
            if (programs.isEmpty() && active == null) {
                item(key = "empty") {
                    EmptyState(
                        "No programs yet",
                        "Tap + to create one, for example \"Push Pull Legs\".",
                        Modifier.fillMaxWidth()
                    )
                }
            }
            items(programs, key = { it.id }) { program ->
                ManageCard(
                    program.name, countLabel(program.workoutCount, "workout"),
                    onClick = {
                        if (active != null && active.session.programId != program.id) pendingProgram = program
                        else { running.openProgram(program.id); onOpenProgram(program.id) }
                    },
                    actions = listOf(
                        MenuAction("Rename", { renaming = program }),
                        MenuAction("Delete", { deleting = program })
                    )
                )
            }
        }
    }

    if (creating) {
        NameDialog("New program", confirmLabel = "Create", onConfirm = { viewModel.create(it); creating = false }, onDismiss = { creating = false })
    }
    renaming?.let { program ->
        NameDialog("Rename program", program.name, onConfirm = { viewModel.rename(program.id, it); renaming = null }, onDismiss = { renaming = null })
    }
    deleting?.let { program ->
        ConfirmDialog(
            "Delete program?", "\"${program.name}\" and all its workouts will be removed. Logged history is kept.",
            "Delete", onConfirm = { viewModel.delete(program.id); deleting = null }, onDismiss = { deleting = null }
        )
    }
    pendingProgram?.let { program ->
        ConfirmDialog(
            "Switch program?",
            "Your progress in \"${active?.session?.workoutName.orEmpty()}\" will be lost. \"${program.name}\" " +
                "will become the current program, with no workout running.",
            "Switch",
            onConfirm = { pendingProgram = null; running.discardAndSwitchProgram(program.id); onOpenProgram(program.id) },
            onDismiss = { pendingProgram = null }
        )
    }
}
