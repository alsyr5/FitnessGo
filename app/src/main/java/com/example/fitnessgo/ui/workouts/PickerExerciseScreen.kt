package com.example.fitnessgo.ui.workouts

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.ui.list.ExerciseListScreen
import com.example.fitnessgo.ui.list.ExerciseSelection

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickExerciseScreen(
    onDone: () -> Unit,
    onOpenDetails: (String) -> Unit,
    viewModel: PickExerciseViewModel = viewModel(factory = PickExerciseViewModel.Factory)
) {
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val existing by viewModel.existing.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Add exercises") },
                navigationIcon = {
                    IconButton(onClick = onDone) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                }
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Button(
                    onClick = { viewModel.confirm(onDone) },
                    enabled = selected.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                ) {
                    Text(
                        when (selected.size) {
                            0 -> "Select exercises"
                            1 -> "Add 1 exercise"
                            else -> "Add ${selected.size} exercises"
                        }
                    )
                }
            }
        }
    ) { padding ->
        ExerciseListScreen(
            modifier = Modifier.padding(padding),
            selection = ExerciseSelection(
                selectedIds = selected.keys,
                lockedIds = existing,
                onToggle = viewModel::toggle
            ),
            onOpenDetails = onOpenDetails
        )
    }
}