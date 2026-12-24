package com.example.fitnessgo.ui.progress

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.user.LoggedSetEntity
import com.example.fitnessgo.data.user.SessionWithSets
import com.example.fitnessgo.ui.common.formatWeight
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgressScreen(viewModel: ProgressViewModel = viewModel(factory = ProgressViewModel.Factory)) {
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val workoutDates by viewModel.workoutDates.collectAsStateWithLifecycle()
    val summary by viewModel.summary.collectAsStateWithLifecycle()
    val sessions by viewModel.daySessions.collectAsStateWithLifecycle()

    val collapse = remember { CalendarCollapseState() }
    val listState = rememberLazyListState()
    val connection = remember(collapse, listState) { collapse.connection(listState) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Progress") },
                actions = {
                    TextButton(onClick = viewModel::seedDemo) { Text("Demo+") }   // TEMPORARY
                    TextButton(onClick = viewModel::clearDemo) { Text("Clear") }  // TEMPORARY
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).nestedScroll(connection)) {
            CalendarPanel(
                selected = selected,
                workoutDates = workoutDates,
                collapse = collapse,
                onSelect = viewModel::select,
                onShiftMonth = viewModel::shiftMonths,
                onShiftWeek = viewModel::shiftWeeks,
                onToday = viewModel::today
            )
            Text(
                "${summary.workouts} workouts · ${String.format(Locale.getDefault(), "%,.0f", summary.volume)} kg this month",
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
            HorizontalDivider()
            LazyColumn(
                state = listState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        selected.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault())),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
                if (sessions.isEmpty()) {
                    item { Text("No workout on this day.", style = MaterialTheme.typography.bodyMedium) }
                } else {
                    items(sessions, key = { it.session.id }) { SessionCard(it) }
                }
            }
        }
    }
}

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun SessionCard(item: SessionWithSets) {
    val s = item.session
    val start = Instant.ofEpochMilli(s.startedAt).atZone(ZoneId.systemDefault()).toLocalTime()
    val minutes = s.endedAt?.let { ((it - s.startedAt) / 60_000).toInt() }
    val meta = listOfNotNull(
        s.programName.takeIf { it.isNotBlank() },
        start.format(timeFormat),
        minutes?.let { "$it min" }
    ).joinToString(" · ")

    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column {
                Text(s.workoutName, style = MaterialTheme.typography.titleMedium)
                Text(meta, style = MaterialTheme.typography.bodySmall)
            }
            item.sets.groupBy { it.exerciseId }.values.forEach { sets ->
                Column {
                    Row {
                        Text(sets.first().exerciseName, style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f))
                        Text(volumeLabel(sets), style = MaterialTheme.typography.labelLarge)
                    }
                    Text(sets.joinToString("  ·  ") { setLabel(it) }, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

private fun setLabel(s: LoggedSetEntity) = when {
    s.isTimed -> "${s.seconds}s"
    s.weightKg == 0.0 -> "${s.reps} reps"
    else -> "${formatWeight(s.weightKg)} × ${s.reps}"
}

private fun volumeLabel(sets: List<LoggedSetEntity>): String {
    if (sets.first().isTimed) return "${sets.sumOf { it.seconds }} s"
    val volume = sets.sumOf { it.weightKg * it.reps }
    return if (volume == 0.0) "${sets.sumOf { it.reps }} reps"
    else String.format(Locale.getDefault(), "%,.0f kg", volume)
}