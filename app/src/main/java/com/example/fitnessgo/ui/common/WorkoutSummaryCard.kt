package com.example.fitnessgo.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.fitnessgo.ui.theme.Spacing

/** The single workout summary presentation, reused in history and after Complete. */
@Composable
fun WorkoutSummaryCard(summary: WorkoutSummaryUi, modifier: Modifier = Modifier) {
    AppCard(modifier = modifier, title = summary.title, subtitle = summary.subtitle) {
        summary.exercises.forEach { exercise ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(exercise.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(exercise.volume, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    exercise.sets, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun WorkoutSummaryDialog(summary: WorkoutSummaryUi, onDismiss: () -> Unit) {
    AppDialog(
        title = "Workout complete",
        onDismiss = onDismiss,
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) { WorkoutSummaryCard(summary) }
        },
        confirmLabel = "Done",
        onConfirm = onDismiss,
        dismissLabel = null
    )
}
