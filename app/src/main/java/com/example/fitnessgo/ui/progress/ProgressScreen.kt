package com.example.fitnessgo.ui.progress

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.ui.common.*
import com.example.fitnessgo.ui.profile.CloudStatusRow
import com.example.fitnessgo.ui.profile.SyncViewModel
import com.example.fitnessgo.ui.theme.Spacing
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
    val syncUi by syncViewModel.uiState.collectAsStateWithLifecycle()
    val collapse = remember { CalendarCollapseState() }
    val listState = rememberLazyListState()
    val connection = remember(collapse, listState) { collapse.connection(listState) }

    AppScreen(
        title = "Progress",
        actions = {
            AppButton("Demo+", viewModel::seedDemo, primary = false)   // TEMPORARY
            AppButton("Clear", viewModel::clearDemo, primary = false)  // TEMPORARY
        }
    ) { padding ->
        Column(Modifier.padding(padding).nestedScroll(connection)) {
            CloudStatusRow(syncUi.progress, syncViewModel::syncNow)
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
                    items(sessions, key = { it.session.id }) { WorkoutSummaryCard(it.toWorkoutSummaryUi()) }
                }
            }
        }
    }
}
