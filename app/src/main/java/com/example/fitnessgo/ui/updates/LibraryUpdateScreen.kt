package com.example.fitnessgo.ui.updates

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.exercises.EXERCISE_SCHEMA_VERSION
import com.example.fitnessgo.gateway.GatewayConfig
import com.example.fitnessgo.gateway.LibraryChanges
import com.example.fitnessgo.repository.LocalLibraryState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun LibraryUpdateScreen(
    viewModel: UpdateViewModel = viewModel(factory = UpdateViewModel.Factory)
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            "Library updates",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "The local gateway on this device checks GitHub for exercise changes and patches only the " +
                "exercises that changed. No server is involved.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        state.error?.let { ErrorCard(it, state.errorDetails) }

        if (state.loading && state.library == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Reading the installed library…", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            state.library?.let { CurrentLibraryCard(it) }
        }

        state.available?.let { AvailableUpdateCard(it) }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = viewModel::checkForUpdates,
                enabled = !state.busy && !state.loading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (state.busy) "Working…" else "Check for updates")
            }
            FilledTonalButton(
                onClick = viewModel::downloadAndApply,
                enabled = !state.busy && state.available != null,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Download & apply update")
            }
        }

        if (state.busy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    state.stage ?: "Working…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        } else {
            state.notice?.let { NoticeCard(it) }
        }

        val installedLibrary = state.library
        installedLibrary?.activeManifest?.changes?.takeIf { it.hasChanges }?.let { changes ->
            WhatChangedCard("What's new in ${installedLibrary.displayName}", changes)
        }

        SourceRepoCard(state, viewModel)
        ActivityLogCard(state.logs, viewModel::refresh, enabled = !state.busy)
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun CurrentLibraryCard(library: LocalLibraryState) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "INSTALLED ON THIS DEVICE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 0.8.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Text(
                    library.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    "${library.exerciseCount} exercises",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            library.sourceCommit?.let { commit ->
                val repo = library.sourceRepo?.let { " · $it" } ?: ""
                InfoRow("Source commit", GatewayConfig.shortSha(commit) + repo)
            }
            library.publishedAt?.let { InfoRow("Installed update", formatTime(it)) }
            InfoRow("Database schema", "v$EXERCISE_SCHEMA_VERSION")
            library.lastCheckedAt?.let { InfoRow("Last checked", formatTime(it)) }
            library.activeManifest?.let { InfoRow("SHA-256", it.checksum.take(16) + "…") }
            if (library.activeManifest == null) {
                Text(
                    "Offline fallback bundled with the app, built from the upstream dataset at the commit above.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun AvailableUpdateCard(update: AvailableUpdate) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                "UPDATE AVAILABLE",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                letterSpacing = 0.8.sp
            )
            Text(
                update.commit.message.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() }
                    ?: "New exercise data",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            val date = update.commit.committedAt?.let { formatTime(it) } ?: "date unknown"
            Text(
                "${update.repo} · ${GatewayConfig.shortSha(update.commit.sha)} · $date",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                "Changed since the installed library's source commit: ${update.classification.describe()}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            ChangedFileList(update.classification.exerciseFiles.map { it.filename }, max = 6)
            Text(
                "Only these changed exercise files are downloaded and patched. All other exercises stay untouched.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun WhatChangedCard(title: String, changes: LibraryChanges) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                changesSummary(changes),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            ChangedFileList(changes.exerciseFiles, max = 8)
            if (changes.imageFiles.isNotEmpty()) {
                Text(
                    "${changes.imageFiles.size} image file(s) changed upstream. Images are not part of the database delta.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ChangedFileList(files: List<String>, max: Int) {
    if (files.isEmpty()) return
    val shown = files.take(max)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        shown.forEach { path ->
            val label = path.removePrefix("exercises/").removeSuffix(".json").replace('_', ' ')
            Text("• $label", style = MaterialTheme.typography.bodyMedium)
        }
        if (files.size > shown.size) {
            Text(
                "+ ${files.size - shown.size} more",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun changesSummary(changes: LibraryChanges): String {
    val parts = mutableListOf<String>()
    if (changes.exerciseFiles.isNotEmpty()) {
        parts += "${changes.exerciseFiles.size} exercise file${if (changes.exerciseFiles.size == 1) "" else "s"}"
    }
    if (changes.datasetBundleChanged) parts += "the aggregate dataset"
    if (changes.imageFiles.isNotEmpty()) {
        parts += "${changes.imageFiles.size} image${if (changes.imageFiles.size == 1) "" else "s"}"
    }
    if (changes.otherFiles.isNotEmpty()) {
        parts += "${changes.otherFiles.size} other file${if (changes.otherFiles.size == 1) "" else "s"}"
    }
    return if (parts.isEmpty()) "No files changed." else "Changed: " + parts.joinToString(", ") + "."
}

@Composable
private fun SourceRepoCard(state: UpdateUiState, viewModel: UpdateViewModel) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("GitHub source", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                "The gateway reads commits and changed files from this repository through the GitHub REST API. " +
                    "A fork of free-exercise-db works for a live demo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = state.repoDraft,
                onValueChange = viewModel::onRepoDraftChange,
                singleLine = true,
                enabled = !state.busy,
                isError = state.repoError != null,
                label = { Text("Repository (owner/name)") },
                supportingText = { Text(state.repoError ?: "Default: ${GatewayConfig.DEFAULT_REPO}") },
                modifier = Modifier.fillMaxWidth()
            )
            val dirty = state.library != null && state.repoDraft.trim() != state.library.configuredRepo
            OutlinedButton(
                onClick = viewModel::saveSourceRepo,
                enabled = !state.busy && dirty,
                modifier = Modifier.align(Alignment.End)
            ) {
                Text("Save repository")
            }
        }
    }
}

@Composable
private fun NoticeCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Text(
            message,
            modifier = Modifier.padding(12.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun ErrorCard(message: String, details: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                "Something went wrong",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            if (details.isNotEmpty()) {
                Text(
                    details.take(8).joinToString("\n") { "• $it" },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                if (details.size > 8) {
                    Text(
                        "+ ${details.size - 8} more",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    }
}

@Composable
private fun ActivityLogCard(logs: List<String>, onRefresh: () -> Unit, enabled: Boolean) {
    Card(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Local gateway log",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Stored on this device only",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onRefresh, enabled = enabled) { Text("Refresh") }
            }
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                val recent = logs.takeLast(18)
                Text(
                    if (recent.isEmpty()) "No activity yet." else recent.joinToString("\n"),
                    modifier = Modifier.padding(10.dp),
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        lineHeight = 14.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private val DISPLAY_TIME: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm").withZone(ZoneId.systemDefault())

private fun formatTime(value: String): String = try {
    DISPLAY_TIME.format(Instant.parse(value))
} catch (e: Exception) {
    value
}
