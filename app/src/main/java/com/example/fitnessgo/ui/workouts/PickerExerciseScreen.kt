package com.example.fitnessgo.ui.workouts

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.ui.common.AppButton
import com.example.fitnessgo.ui.common.AppScreen
import com.example.fitnessgo.ui.common.countLabel
import com.example.fitnessgo.ui.list.ExerciseListScreen
import com.example.fitnessgo.ui.list.ExerciseSelection
import com.example.fitnessgo.ui.theme.Spacing

@Composable
fun PickExerciseScreen(
    onDone: () -> Unit,
    onOpenDetails: (String) -> Unit,
    viewModel: PickExerciseViewModel = viewModel(factory = PickExerciseViewModel.Factory)
) {
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val existing by viewModel.existing.collectAsStateWithLifecycle()
    val label = if (selected.isEmpty()) "Select exercises" else "Add ${countLabel(selected.size, "exercise")}"

    AppScreen(
        title = "Add exercises",
        onBack = onDone,
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                AppButton(
                    label, { viewModel.confirm(onDone) }, Modifier.fillMaxWidth().padding(Spacing.lg),
                    enabled = selected.isNotEmpty()
                )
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
