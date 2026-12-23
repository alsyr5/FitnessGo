package com.example.fitnessgo.ui.workouts

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.user.ProgramSummary
import com.example.fitnessgo.ui.common.ConfirmDialog
import com.example.fitnessgo.ui.common.NameDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProgramListScreen(
    onOpenProgram: (Long) -> Unit,
    onBrowseExercises: () -> Unit,
    viewModel: ProgramListViewModel = viewModel(factory = ProgramListViewModel.Factory)
) {
    val programs by viewModel.programs.collectAsStateWithLifecycle()
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<ProgramSummary?>(null) }
    var deleting by remember { mutableStateOf<ProgramSummary?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Programs") },
                actions = { TextButton(onClick = onBrowseExercises) { Text("Exercises") } }
            )
        },
        floatingActionButton = {
            FloatingActionButton(onClick = { creating = true }) {
                Icon(Icons.Filled.Add, contentDescription = "New program")
            }
        }
    ) { padding ->
        if (programs.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                Text("No programs yet. Tap + to create one, for example \"Push Pull Legs\".")
            }
        } else {
            LazyColumn(
                modifier = Modifier.padding(padding),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(programs, key = { it.id }) { program ->
                    ItemCard(
                        title = program.name,
                        subtitle = "${program.workoutCount} workouts",
                        onClick = { onOpenProgram(program.id) },
                        onRename = { renaming = program },
                        onDelete = { deleting = program }
                    )
                }
            }
        }
    }

    if (creating) {
        NameDialog("New program", confirmLabel = "Create",
            onConfirm = { viewModel.create(it); creating = false },
            onDismiss = { creating = false })
    }
    renaming?.let { p ->
        NameDialog("Rename program", initial = p.name,
            onConfirm = { viewModel.rename(p.id, it); renaming = null },
            onDismiss = { renaming = null })
    }
    deleting?.let { p ->
        ConfirmDialog("Delete program?", "\"${p.name}\" and all its workouts will be removed. Logged history is kept.",
            "Delete",
            onConfirm = { viewModel.delete(p.id); deleting = null },
            onDismiss = { deleting = null })
    }
}

@Composable
internal fun ItemCard(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {
    var menu by remember { mutableStateOf(false) }
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "More") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("Rename") }, onClick = { menu = false; onRename() })
                    DropdownMenuItem(text = { Text("Delete") }, onClick = { menu = false; onDelete() })
                }
            }
        }
    }
}