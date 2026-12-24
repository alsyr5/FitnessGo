package com.example.fitnessgo.ui.list

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.exercises.ExerciseListItem
import com.example.fitnessgo.ui.common.*
import com.example.fitnessgo.ui.theme.Sizes
import com.example.fitnessgo.ui.theme.Spacing

data class ExerciseSelection(
    val selectedIds: Set<String>, val lockedIds: Set<String>, val onToggle: (ExerciseListItem) -> Unit
)

@Composable
fun ExerciseListScreen(
    modifier: Modifier = Modifier, selection: ExerciseSelection? = null, onOpenDetails: (String) -> Unit = {},
    viewModel: ExerciseListViewModel = viewModel(factory = ExerciseListViewModel.Factory)
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Column(modifier.fillMaxSize().padding(horizontal = Spacing.lg)) {
        OutlinedTextField(
            state.filters.query, viewModel::onQueryChange, Modifier.fillMaxWidth(),
            label = { Text("Search exercises") }, singleLine = true
        )
        Spacer(Modifier.height(Spacing.sm))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            FilterDropdown("Level", state.options.levels, state.filters.level, viewModel::onLevelChange)
            FilterDropdown("Equipment", state.options.equipment, state.filters.equipment, viewModel::onEquipmentChange)
            FilterDropdown("Muscle", state.options.muscles, state.filters.muscle, viewModel::onMuscleChange)
        }
        Row(
            Modifier.fillMaxWidth().padding(vertical = Spacing.xs),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically
        ) {
            Text(countLabel(state.items.size, "exercise"), style = MaterialTheme.typography.labelLarge)
            TextButton(viewModel::clearFilters) { Text("Clear") }
        }
        if (state.items.isEmpty()) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                EmptyState("No matching exercises", "Try a different search or clear the filters.")
            }
        } else {
            AppList(
                Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = Spacing.lg),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                items(state.items, key = { it.id }) { item ->
                    ExerciseRow(item, selection) { onOpenDetails(item.id) }
                }
            }
        }
    }
}

@Composable
private fun FilterDropdown(label: String, options: List<String>, selected: String?, onSelected: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({ expanded = true }) { Text(selected ?: label, maxLines = 1) }
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem({ Text("All") }, { onSelected(null); expanded = false })
            options.forEach { option -> DropdownMenuItem({ Text(option) }, { onSelected(option); expanded = false }) }
        }
    }
}

@Composable
private fun ExerciseRow(item: ExerciseListItem, selection: ExerciseSelection?, onOpenDetails: () -> Unit) {
    val locked = selection != null && item.id in selection.lockedIds
    val selected = selection != null && item.id in selection.selectedIds
    val container = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow
    AppCard(
        Modifier.alpha(if (locked) 0.5f else 1f),
        onClick = { if (selection != null) selection.onToggle(item) else onOpenDetails() },
        enabled = !locked, verticalArrangement = Arrangement.Top, contentPadding = PaddingValues(Spacing.xs),
        colors = CardDefaults.cardColors(
            containerColor = container, disabledContainerColor = container,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant
        )
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ExerciseImage(item.thumbPath, item.name, Modifier.size(Sizes.exerciseThumbnail))
            Spacer(Modifier.width(Spacing.md))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (locked) "Already in this workout" else listOfNotNull(item.level, item.equipment).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.72f)
                )
            }
            if (selection != null) {
                IconButton(onOpenDetails) { Icon(Icons.Filled.Info, contentDescription = "Details") }
                Checkbox(selected || locked, null)
            }
        }
    }
}
