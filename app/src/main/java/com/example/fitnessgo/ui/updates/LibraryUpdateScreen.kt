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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.data.exercises.EXERCISE_SCHEMA_VERSION
import com.example.fitnessgo.gateway.GatewayConfig
import com.example.fitnessgo.gateway.LibraryChanges
import com.example.fitnessgo.ui.common.*
import com.example.fitnessgo.ui.theme.Spacing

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
                    "The local gateway checks GitHub and patches only the changed exercises. No server is involved.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            state.error?.let { message ->
                AppCard(tone = CardTone.Error, title = "Something went wrong") {
                    Text(message, style = MaterialTheme.typography.bodyMedium)
                    if (state.errorDetails.isNotEmpty()) {
                        Text(state.errorDetails.take(8).joinToString("\n") { "• $it" },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                        if (state.errorDetails.size > 8) Text(
                            "+ ${state.errorDetails.size - 8} more", style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
            if (state.loading && state.library == null) LoadingRow("Reading the installed library…")
            else state.library?.let { library ->
                AppCard(
                    eyebrow = "INSTALLED ON THIS DEVICE", title = library.displayName,
                    trailing = { Text(countLabel(library.exerciseCount, "exercise"), style = MaterialTheme.typography.bodyMedium,
                        color = LocalContentColor.current.copy(alpha = 0.72f)) }
                ) {
                    library.sourceCommit?.let { InfoRow("Source commit", GatewayConfig.shortSha(it) + (library.sourceRepo?.let { repo -> " · $repo" } ?: "")) }
                    library.publishedAt?.let { InfoRow("Installed update", formatTimestamp(it)) }
                    InfoRow("Database schema", "v$EXERCISE_SCHEMA_VERSION")
                    library.lastCheckedAt?.let { InfoRow("Last checked", formatTimestamp(it)) }
                    library.activeManifest?.let { InfoRow("SHA-256", it.checksum.take(16) + "…") }
                    if (library.activeManifest == null) Text(
                        "Offline fallback bundled with the app, built from the upstream dataset at the commit above.",
                        style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.72f)
                    )
                }
            }
            state.available?.let { update ->
                AppCard(
                    tone = CardTone.Accent, eyebrow = "UPDATE AVAILABLE",
                    title = update.commit.message.lineSequence().firstOrNull()?.takeIf { it.isNotBlank() } ?: "New exercise data",
                    subtitle = "${update.repo} · ${GatewayConfig.shortSha(update.commit.sha)} · " +
                        (update.commit.committedAt?.let { formatTimestamp(it) } ?: "date unknown")
                ) {
                    val muted = LocalContentColor.current.copy(alpha = 0.72f)
                    Text("Changed since the installed library's source commit: ${update.classification.describe()}.",
                        style = MaterialTheme.typography.bodyMedium)
                    ChangedFileList(update.classification.exerciseFiles.map { it.filename }, 6)
                    Text("Only these changed files are downloaded and patched. All other exercises stay untouched.",
                        style = MaterialTheme.typography.bodySmall, color = muted)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                AppButton("Check for updates", viewModel::checkForUpdates, Modifier.fillMaxWidth(),
                    enabled = !state.busy && !state.loading, loading = state.busy, loadingText = "Working…", icon = Icons.Filled.Refresh)
                AppButton("Download & apply update", viewModel::downloadAndApply, Modifier.fillMaxWidth(),
                    enabled = !state.busy && state.available != null, primary = false)
            }
            if (state.busy) LoadingRow(state.stage ?: "Working…")
            else state.notice?.let { AppCard(tone = CardTone.Muted) { Text(it, style = MaterialTheme.typography.bodyMedium) } }
            state.library?.activeManifest?.changes?.takeIf { it.hasChanges }?.let { changes ->
                AppCard(title = "What's new in ${state.library?.displayName.orEmpty()}", subtitle = changesSummary(changes)) {
                    ChangedFileList(changes.exerciseFiles, 8)
                    if (changes.imageFiles.isNotEmpty()) Text(
                        countLabel(changes.imageFiles.size, "image file") + " changed upstream. Images are not part of the database delta.",
                        style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.72f)
                    )
                }
            }
            AppCard(title = "GitHub source") {
                Text(
                    "The gateway reads commits and changed files from this repository through the GitHub REST API. " +
                        "A fork of free-exercise-db works for a live demo.",
                    style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.72f)
                )
                OutlinedTextField(
                    state.repoDraft, viewModel::onRepoDraftChange, Modifier.fillMaxWidth(),
                    enabled = !state.busy, isError = state.repoError != null,
                    label = { Text("Repository (owner/name)") },
                    supportingText = { Text(state.repoError ?: "Default: ${GatewayConfig.DEFAULT_REPO}") }, singleLine = true
                )
                val dirty = state.library?.let { state.repoDraft.trim() != it.configuredRepo } == true
                AppButton("Save repository", viewModel::saveSourceRepo, Modifier.align(Alignment.End),
                    enabled = !state.busy && dirty, primary = false)
            }
            AppCard(
                title = "Local gateway log", subtitle = "Stored on this device only",
                trailing = { AppButton("Refresh", viewModel::refresh, enabled = !state.busy, primary = false) }
            ) {
                Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceVariant) {
                    val recent = state.logs.takeLast(18)
                    Text(if (recent.isEmpty()) "No activity yet." else recent.joinToString("\n"), Modifier.padding(Spacing.sm),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(Spacing.sm))
        }
    }
}

@Composable
private fun ChangedFileList(files: List<String>, max: Int) {
    if (files.isEmpty()) return
    val shown = files.take(max)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
        shown.forEach { Text("• ${it.removePrefix("exercises/").removeSuffix(".json").replace('_', ' ')}",
            style = MaterialTheme.typography.bodyMedium) }
        if (files.size > shown.size) Text("+ ${files.size - shown.size} more",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
