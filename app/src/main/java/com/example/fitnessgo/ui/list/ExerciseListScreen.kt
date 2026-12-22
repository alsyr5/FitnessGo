package com.example.fitnessgo.ui.list

import android.R.attr.onClick
import android.R.attr.text
import android.R.attr.top
import android.util.Log
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.example.fitnessgo.data.ExerciseListItem

@Composable
fun ExerciseListScreen(
    modifier: Modifier = Modifier,
    viewModel: ExerciseListViewModel = viewModel(factory = ExerciseListViewModel.Factory)
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(modifier = modifier.padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = state.filters.query,
            onValueChange = viewModel::onQueryChange,
            label = { Text("Search exercises") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterDropdown("Level", state.options.levels, state.filters.level, viewModel::onLevelChange)
            FilterDropdown("Equipment", state.options.equipment, state.filters.equipment, viewModel::onEquipmentChange)
            FilterDropdown("Muscle", state.options.muscles, state.filters.muscle, viewModel::onMuscleChange)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("${state.items.size} exercises", style = MaterialTheme.typography.labelLarge)
            TextButton(onClick = viewModel::clearFilters) { Text("Clear") }
        }
        if (state.items.isEmpty()) {
            Text("No exercise match your filters.", modifier = Modifier.padding(top = 24.dp))
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(state.items, key = {it.id }) { ExerciseRow(it) }
            }
        }
    }
}

@Composable
private fun FilterDropdown(
    label: String,
    options: List<String>,
    selected: String?,
    onSelected: (String?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text(selected ?: label, maxLines = 1)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("All") }, onClick = { onSelected(null); expanded = false })
            options.forEach { option ->
                DropdownMenuItem(text = { Text(option) }, onClick = { onSelected(option); expanded = false })
            }
        }
    }
}

@Composable
private fun ExerciseRow(item: ExerciseListItem) {
    val placeholder = ColorPainter(MaterialTheme.colorScheme.surfaceVariant)
    Row(verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = "file:///android_asset/exercise_images/${item.thumbPath}",
            contentDescription = item.name,
            placeholder = placeholder,
            error = placeholder,
            contentScale = ContentScale.Crop,
            onError = { Log.e("FitnessGO", "Image failed: ${item.thumbPath} -> ${it.result.throwable}") },
            modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp))
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(item.name, style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(item.level, item.equipment).joinToString(" • "),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}