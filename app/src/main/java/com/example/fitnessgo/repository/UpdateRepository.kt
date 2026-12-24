package com.example.fitnessgo.repository

import com.example.fitnessgo.gateway.ChangeClassification
import com.example.fitnessgo.gateway.LibraryManifest
import com.example.fitnessgo.gateway.RemoteCommit

data class LocalLibraryState(
    val configuredRepo: String,
    val libraryVersion: Int?,
    val displayName: String,
    val exerciseCount: Int,
    val sourceCommit: String?,
    val sourceRepo: String?,
    val publishedAt: String?,
    val activeManifest: LibraryManifest?,
    val lastCheckedAt: String?
)

sealed interface CheckOutcome {
    data class Available(
        val repo: String,
        val commit: RemoteCommit,
        val classification: ChangeClassification
    ) : CheckOutcome

    data class UpToDate(
        val repo: String,
        val commit: RemoteCommit,
        val message: String
    ) : CheckOutcome

    data class NoDataChange(
        val repo: String,
        val commit: RemoteCommit,
        val classification: ChangeClassification,
        val message: String
    ) : CheckOutcome

    data class Failed(val message: String) : CheckOutcome
}

sealed interface ApplyOutcome {
    data class Applied(
        val manifest: LibraryManifest,
        val alreadyPublished: Boolean
    ) : ApplyOutcome

    data class NoUpdate(val message: String) : ApplyOutcome

    data class Failed(
        val message: String,
        val validationErrors: List<String> = emptyList()
    ) : ApplyOutcome
}

/**
 * App-side port for the library update flow. The UI and view model depend on this interface,
 * not on the gateway classes, so the data source can be replaced without touching screens.
 */
interface UpdateRepository {
    suspend fun localState(): LocalLibraryState
    suspend fun checkForUpdates(): CheckOutcome
    suspend fun applyUpdate(onStage: (String) -> Unit = {}): ApplyOutcome

    /** Completes a publication that was verified earlier but whose activation was interrupted. */
    suspend fun recoverPendingPublication(): ApplyOutcome?
    fun saveSourceRepo(input: String): String
    suspend fun recentLogs(maxLines: Int = 40): List<String>
}
