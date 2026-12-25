package com.example.fitnessgo.ui.updates

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.exercises.EXERCISE_SCHEMA_VERSION
import com.example.fitnessgo.gateway.GatewayConfig
import com.example.fitnessgo.gateway.LibraryChanges
import com.example.fitnessgo.repository.LocalLibraryState
import com.example.fitnessgo.ui.common.*
import com.example.fitnessgo.ui.theme.Sizes
import com.example.fitnessgo.ui.theme.Spacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun LibraryUpdateScreen(
    onBack: (() -> Unit)? = null,
    viewModel: UpdateViewModel = viewModel(factory = UpdateViewModel.Factory)
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    AppScreen(title = "Exercise library", onBack = onBack) { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Text(
                "Exercise data updates automatically once a day when this device has internet. " +
                    "The local gateway on this device checks GitHub for exercise changes and patches only the " +
                    "exercises that changed. No server is involved.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            state.error?.let { ErrorCard(it, state.errorDetails) }
            if (state.loading && state.library == null) LoadingRow("Reading the installed library…")
            else state.library?.let { CurrentLibraryCard(it) }
            state.available?.let { AvailableUpdateCard(it) }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                Button(viewModel::checkForUpdates, Modifier.fillMaxWidth(), enabled = !state.busy && !state.loading) {
                    Icon(Icons.Filled.Refresh, null, Modifier.size(Sizes.inlineSpinner))
                    Spacer(Modifier.width(Spacing.sm))
                    Text(if (state.busy) "Working…" else "Check for updates")
                }
                FilledTonalButton(
                    viewModel::downloadAndApply, Modifier.fillMaxWidth(),
                    enabled = !state.busy && state.available != null
                ) { Text("Download & apply update") }
            }
            if (state.busy) LoadingRow(state.stage ?: "Working…", compact = true)
            else state.notice?.let { NoticeCard(it) }
            state.library?.activeManifest?.changes?.takeIf { it.hasChanges }?.let { changes ->
                WhatChangedCard("What's new in ${state.library?.displayName.orEmpty()}", changes)
            }
            SourceRepoCard(state, viewModel)
            ActivityLogCard(state.logs, viewModel::refresh, enabled = !state.busy)
            Spacer(Modifier.height(Spacing.sm))
        }
    }
}

@Composable
private fun CurrentLibraryCard(library: LocalLibraryState) {
    AppCard {
        Text("INSTALLED ON THIS DEVICE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalAlignment = Alignment.Bottom) {
            Text(library.displayName, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Text(countLabel(library.exerciseCount, "exercise"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        library.sourceCommit?.let { commit ->
            InfoRow("Source commit", GatewayConfig.shortSha(commit) + (library.sourceRepo?.let { " · $it" } ?: ""))
        }
        library.publishedAt?.let { InfoRow("Installed update", formatTime(it)) }
        InfoRow("Database schema", "v$EXERCISE_SCHEMA_VERSION")
        library.lastCheckedAt?.let { InfoRow("Last checked", formatTime(it)) }
        library.activeManifest?.let { InfoRow("SHA-256", it.checksum.take(16) + "…") }
        if (library.activeManifest == null) {
            Text(
                "Offline fallback bundled with the app, built from the upstream dataset at the commit above.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(Spacing.md))
        Text(value, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun AvailableUpdateCard(update: AvailableUpdate) {
    AppCard(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        val muted = LocalContentColor.current.copy(alpha = 0.72f)
        Text("UPDATE AVAILABLE", style = MaterialTheme.typography.labelSmall)
        Text(
            update.commit.message.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() } ?: "New exercise data",
            style = MaterialTheme.typography.titleMedium
        )
        val date = update.commit.committedAt?.let { formatTime(it) } ?: "date unknown"
        Text("${update.repo} · ${GatewayConfig.shortSha(update.commit.sha)} · $date", style = MaterialTheme.typography.bodySmall, color = muted)
        Text("Changed since the installed library's source commit: ${update.classification.describe()}.", style = MaterialTheme.typography.bodyMedium)
        ChangedFileList(update.classification.exerciseFiles.map { it.filename }, max = 6)
        Text(
            "Only these changed exercise files are downloaded and patched. All other exercises stay untouched.",
            style = MaterialTheme.typography.bodySmall, color = muted
        )
    }
}

@Composable
private fun WhatChangedCard(title: String, changes: LibraryChanges) {
    SectionCard(title = title, subtitle = changesSummary(changes)) {
        ChangedFileList(changes.exerciseFiles, max = 8)
        if (changes.imageFiles.isNotEmpty()) {
            Text(
                countLabel(changes.imageFiles.size, "image file") + " changed upstream. Images are not part of the database delta.",
                style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.72f)
            )
        }
    }
}

@Composable
private fun ChangedFileList(files: List<String>, max: Int) {
    if (files.isEmpty()) return
    val shown = files.take(max)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        shown.forEach { path ->
            Text("• ${path.removePrefix("exercises/").removeSuffix(".json").replace('_', ' ')}", style = MaterialTheme.typography.bodyMedium)
        }
        if (files.size > shown.size) {
            Text("+ ${files.size - shown.size} more", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun changesSummary(changes: LibraryChanges): String {
    val parts = listOfNotNull(
        changes.exerciseFiles.size.takeIf { it > 0 }?.let { countLabel(it, "exercise file") },
        "the aggregate dataset".takeIf { changes.datasetBundleChanged },
        changes.imageFiles.size.takeIf { it > 0 }?.let { countLabel(it, "image") },
        changes.otherFiles.size.takeIf { it > 0 }?.let { countLabel(it, "other file") }
    )
    return if (parts.isEmpty()) "No files changed." else "Changed: ${parts.joinToString()}."
}

@Composable
private fun SourceRepoCard(state: UpdateUiState, viewModel: UpdateViewModel) {
    SectionCard(title = "GitHub source") {
        Text(
            "The gateway reads commits and changed files from this repository through the GitHub REST API. " +
                "A fork of free-exercise-db works for a live demo.",
            style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.72f)
        )
        OutlinedTextField(
            state.repoDraft, viewModel::onRepoDraftChange, Modifier.fillMaxWidth(),
            enabled = !state.busy, isError = state.repoError != null,
            label = { Text("Repository (owner/name)") },
            supportingText = { Text(state.repoError ?: "Default: ${GatewayConfig.DEFAULT_REPO}") },
            singleLine = true
        )
        val dirty = state.library != null && state.repoDraft.trim() != state.library.configuredRepo
        OutlinedButton(viewModel::saveSourceRepo, Modifier.align(Alignment.End), enabled = !state.busy && dirty) {
            Text("Save repository")
        }
    }
}

@Composable
private fun NoticeCard(message: String) {
    AppCard(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Text(message, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ErrorCard(message: String, details: List<String>) {
    AppCard(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Text("Something went wrong", style = MaterialTheme.typography.titleSmall)
        Text(message, style = MaterialTheme.typography.bodyMedium)
        if (details.isNotEmpty()) {
            Text(
                details.take(8).joinToString("\n") { "• $it" },
                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
            )
            if (details.size > 8) Text("+ ${details.size - 8} more", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun ActivityLogCard(logs: List<String>, onRefresh: () -> Unit, enabled: Boolean) {
    SectionCard(
        title = "Local gateway log", subtitle = "Stored on this device only",
        action = { TextButton(onRefresh, enabled = enabled) { Text("Refresh") } }
    ) {
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
            val recent = logs.takeLast(18)
            Text(
                if (recent.isEmpty()) "No activity yet." else recent.joinToString("\n"),
                Modifier.padding(Spacing.sm),
                style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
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
