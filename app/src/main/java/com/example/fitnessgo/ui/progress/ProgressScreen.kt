package com.example.fitnessgo.ui.progress

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.user.LoggedSetEntity
import com.example.fitnessgo.data.user.SessionWithSets
import com.example.fitnessgo.sync.SyncUiState
import com.example.fitnessgo.ui.common.*
import com.example.fitnessgo.ui.profile.SyncViewModel
import com.example.fitnessgo.ui.theme.Spacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ProgressScreen(
    viewModel: ProgressViewModel = viewModel(factory = ProgressViewModel.Factory),
    syncViewModel: SyncViewModel = viewModel(factory = SyncViewModel.Factory)
) {
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val workoutDates by viewModel.workoutDates.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val sessions by viewModel.daySessions.collectAsStateWithLifecycle()
    val sync by syncViewModel.sync.collectAsStateWithLifecycle()
    val collapse = remember { CalendarCollapseState() }
    val listState = rememberLazyListState()
    val connection = remember(collapse, listState) { collapse.connection(listState) }

    AppScreen(
        title = "Progress",
        actions = {
            TextButton(viewModel::seedDemo) { Text("Demo+") }   // TEMPORARY
            TextButton(viewModel::clearDemo) { Text("Clear") }  // TEMPORARY
        }
    ) { padding ->
        Column(Modifier.padding(padding).nestedScroll(connection)) {
            ProgressSyncRow(sync, syncViewModel::syncNow)
            CalendarPanel(
                selected, workoutDates, collapse, viewModel::select,
                viewModel::shiftMonths, viewModel::shiftWeeks, viewModel::today
            )
            Text(
                "${countLabel(summary.workouts, "workout")} · ${String.format(Locale.getDefault(), "%,.0f", summary.volume)} kg this month",
                style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm)
            )
            HorizontalDivider()
            AppList(
                Modifier.weight(1f).fillMaxWidth(), state = listState,
                contentPadding = PaddingValues(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                item {
                    Text(selected.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())), style = MaterialTheme.typography.titleMedium)
                }
                if (sessions.isEmpty()) {
                    item { EmptyState("Rest day", "No workout logged on this day.", Modifier.fillMaxWidth()) }
                } else {
                    items(sessions, key = { it.session.id }) { SessionCard(it) }
                }
            }
        }
    }
}

@Composable
private fun ProgressSyncRow(sync: SyncUiState, onSyncNow: () -> Unit) {
    val linked = sync as? SyncUiState.Linked ?: return
    val label = when {
        linked.running -> "Cloud sync · Syncing…"
        linked.error != null -> "Cloud sync · Failed"
        linked.pendingCount > 0 -> "Cloud sync · Saved here, waiting to sync"
        else -> "Cloud sync · Up to date"
    }
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (linked.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        if (linked.error != null || linked.pendingCount > 0) {
            TextButton(onClick = onSyncNow, enabled = !linked.running) {
                Text(if (linked.error != null) "Retry" else "Sync now")
            }
        }
    }
}

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun SessionCard(item: SessionWithSets) {
    val session = item.session
    val start = Instant.ofEpochMilli(session.startedAt).atZone(ZoneId.systemDefault()).toLocalTime()
    val minutes = session.endedAt?.let { ((it - session.startedAt) / 60_000).toInt() }
    val meta = listOfNotNull(session.programName.takeIf { it.isNotBlank() }, start.format(timeFormat), minutes?.let { "$it min" })
        .joinToString(" · ")
    AppCard {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(session.workoutName, style = MaterialTheme.typography.titleMedium)
            Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item.sets.groupBy { it.exerciseId }.values.forEach { sets ->
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(sets.first().exerciseName, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(volumeLabel(sets), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                Text(
                    sets.joinToString("  ·  ") { setLabel(it) }, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun setLabel(set: LoggedSetEntity) = when {
    set.isTimed -> "${set.seconds}s"
    set.weightKg == 0.0 -> "${set.reps} reps"
    else -> "${formatWeight(set.weightKg)} × ${set.reps}"
}

private fun volumeLabel(sets: List<LoggedSetEntity>): String {
    if (sets.first().isTimed) return "${sets.sumOf { it.seconds }} s"
    val volume = sets.sumOf { it.weightKg * it.reps }
    return if (volume == 0.0) "${sets.sumOf { it.reps }} reps" else String.format(Locale.getDefault(), "%,.0f kg", volume)
}
