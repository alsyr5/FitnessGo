package com.example.fitnessgo.ui.detail

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.ui.common.*
import com.example.fitnessgo.ui.theme.Spacing

@Composable
fun ExerciseDetailScreen(
    onBack: () -> Unit,
    viewModel: ExerciseDetailViewModel = viewModel(factory = ExerciseDetailViewModel.Factory)
) {
    val details by viewModel.details.collectAsStateWithLifecycle()
    val workoutExercise by viewModel.sets.collectAsStateWithLifecycle()

    AppScreen(title = details?.exercise?.name.orEmpty(), onBack = onBack) { padding ->
        val detail = details
        if (detail == null) {
            LoadingState(Modifier.fillMaxSize().padding(padding))
        } else {
            Column(
                Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.lg)
            ) {
                val images = detail.images.sortedBy { it.position }.take(2)
                if (images.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        images.forEachIndexed { index, image ->
                            if (index > 0) Text("→", style = MaterialTheme.typography.headlineSmall)
                            Column(
                                Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                ExerciseImage(
                                    image.path, if (index == 0) "Start position" else "End position",
                                    Modifier.fillMaxWidth().aspectRatio(4f / 3f), MaterialTheme.shapes.medium, ContentScale.Fit
                                )
                                Text(
                                    if (index == 0) "Start" else "End", style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                workoutExercise?.let { exercise ->
                    SectionCard(title = "Your sets") {
                        SetTable(
                            exercise.sets.map { it.toEditableSet() }, exercise.exercise.isTimed,
                            onWeight = { id, kg -> viewModel.setWeight(id, kg ?: 0.0) },
                            onValue = { id, value -> value?.takeIf { it > 0 }?.let { viewModel.setTarget(id, it) } },
                            onAddSet = { viewModel.addSet(exercise) },
                            onRemoveSet = { id -> exercise.sets.firstOrNull { it.id == id }?.let(viewModel::removeSet) }
                        )
                    }
                }

                val exercise = detail.exercise
                val facts = listOfNotNull(exercise.level, exercise.equipment, exercise.category, exercise.mechanic, exercise.force)
                val primary = detail.muscles.filter { it.isPrimary }.joinToString { it.muscle }
                val secondary = detail.muscles.filter { !it.isPrimary }.joinToString { it.muscle }
                if (facts.isNotEmpty() || primary.isNotEmpty() || secondary.isNotEmpty()) {
                    SectionCard(title = "Overview") {
                        if (facts.isNotEmpty()) {
                            Text(
                                facts.joinToString(" • "), style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        listOf("Primary muscles" to primary, "Secondary muscles" to secondary)
                            .filter { it.second.isNotEmpty() }.forEach { (label, muscles) ->
                                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                                    Text(label, style = MaterialTheme.typography.titleSmall)
                                    Text(muscles, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                    }
                }

                SectionCard(title = "Instructions") {
                    detail.instructions.sortedBy { it.stepIndex }.forEachIndexed { index, step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                            Text("${index + 1}.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                            Text(step.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
