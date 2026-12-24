package com.example.fitnessgo.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import com.example.fitnessgo.ui.common.SetTable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseDetailScreen(
    onBack: () -> Unit,
    viewModel: ExerciseDetailViewModel = viewModel(factory = ExerciseDetailViewModel.Factory)
) {
    val details by viewModel.details.collectAsStateWithLifecycle()
    val workoutExercise by viewModel.sets.collectAsStateWithLifecycle()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(details?.exercise?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                }
            )
        }
    ) { padding ->
        val d = details
        if (d == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            Column(
                Modifier.padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                val images = d.images.sortedBy { it.position }.take(2)
                if (images.isNotEmpty()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        images.forEachIndexed { index, image ->
                            if (index > 0) Text("→", style = MaterialTheme.typography.headlineSmall)
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                AsyncImage(
                                    model = "file:///android_asset/exercise_images/${image.path}",
                                    contentDescription = if (index == 0) "Start position" else "End position",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(4f / 3f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                )
                                Text(if (index == 0) "Start" else "End", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }

                workoutExercise?.let { we ->
                    HorizontalDivider()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Your sets", style = MaterialTheme.typography.titleMedium)
                        SetTable(
                            sets = we.sets,
                            isTimed = we.exercise.isTimed,
                            onTarget = viewModel::setTarget,
                            onWeight = viewModel::setWeight,
                            onAddSet = { viewModel.addSet(we) },
                            onRemoveSet = viewModel::removeSet
                        )
                    }
                }

                val e = d.exercise
                Text(
                    listOfNotNull(e.level, e.equipment, e.category, e.mechanic, e.force).joinToString(" • "),
                    style = MaterialTheme.typography.bodyMedium
                )

                val primary = d.muscles.filter { it.isPrimary }.joinToString { it.muscle }
                val secondary = d.muscles.filter { !it.isPrimary }.joinToString { it.muscle }
                if (primary.isNotEmpty()) {
                    Column {
                        Text("Primary muscles", style = MaterialTheme.typography.titleSmall)
                        Text(primary)
                    }
                }
                if (secondary.isNotEmpty()) {
                    Column {
                        Text("Secondary muscles", style = MaterialTheme.typography.titleSmall)
                        Text(secondary)
                    }
                }

                Text("Instructions", style = MaterialTheme.typography.titleMedium)
                d.instructions.sortedBy { it.stepIndex }.forEachIndexed { i, step ->
                    Text("${i + 1}. ${step.text}", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}
