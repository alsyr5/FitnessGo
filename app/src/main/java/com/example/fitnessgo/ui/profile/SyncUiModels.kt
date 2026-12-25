package com.example.fitnessgo.ui.profile

import com.example.fitnessgo.sync.SyncUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Everything the account screen renders; no Compose code decides sync wording or availability. */
data class CloudSyncUiState(
    val card: CloudSyncCardUi,
    val progress: CloudStatusUi?,
    val profile: ProfileCardUi,
    val actionError: String?
)

sealed interface CloudSyncCardUi {
    data object Hidden : CloudSyncCardUi
    data object Unavailable : CloudSyncCardUi
    data class NotLinked(val uid: String, val busy: Boolean) : CloudSyncCardUi
    data class OtherAccount(val uid: String, val busy: Boolean) : CloudSyncCardUi
    data class Linked(
        val title: String,
        val detail: String,
        val lastSyncedLabel: String?,
        val actionLabel: String,
        val actionEnabled: Boolean,
        val isError: Boolean
    ) : CloudSyncCardUi
}

data class CloudStatusUi(
    val label: String,
    val actionLabel: String?,
    val actionEnabled: Boolean,
    val isError: Boolean
)

data class ProfileCardUi(
    val height: String,
    val weight: String,
    val busy: Boolean,
    val error: String?
)

internal fun SyncUiState.toCloudSyncCardUi(actionBusy: Boolean): CloudSyncCardUi = when (this) {
    SyncUiState.SignedOut -> CloudSyncCardUi.Hidden
    SyncUiState.Unavailable -> CloudSyncCardUi.Unavailable
    is SyncUiState.NotLinked -> CloudSyncCardUi.NotLinked(accountUid, actionBusy)
    is SyncUiState.OtherAccount -> CloudSyncCardUi.OtherAccount(accountUid, actionBusy)
    is SyncUiState.Linked -> when {
        running -> CloudSyncCardUi.Linked(
            title = "Syncing…",
            detail = pendingDetail(pendingCount),
            lastSyncedLabel = lastSyncedAt?.let(::lastSyncedLabel),
            actionLabel = "Sync now",
            actionEnabled = false,
            isError = false
        )
        error != null -> CloudSyncCardUi.Linked(
            title = "Sync failed",
            detail = error,
            lastSyncedLabel = lastSyncedAt?.let(::lastSyncedLabel),
            actionLabel = "Retry sync",
            actionEnabled = true,
            isError = true
        )
        pendingCount > 0 -> CloudSyncCardUi.Linked(
            title = "Saved on this device — waiting to sync",
            detail = pendingDetail(pendingCount),
            lastSyncedLabel = lastSyncedAt?.let(::lastSyncedLabel),
            actionLabel = "Sync now",
            actionEnabled = true,
            isError = false
        )
        lastSyncedAt != null -> CloudSyncCardUi.Linked(
            title = "Up to date",
            detail = "Your routines, workouts, profile, and current workout are synced with Cloud Firestore.",
            lastSyncedLabel = lastSyncedLabel(lastSyncedAt),
            actionLabel = "Sync now",
            actionEnabled = true,
            isError = false
        )
        else -> CloudSyncCardUi.Linked(
            title = "Ready to sync",
            detail = "Your routines, workouts, profile, and current workout will sync with Cloud Firestore.",
            lastSyncedLabel = null,
            actionLabel = "Sync now",
            actionEnabled = true,
            isError = false
        )
    }
}

internal fun SyncUiState.toCloudStatusUi(): CloudStatusUi? {
    val linked = this as? SyncUiState.Linked ?: return null
    return when {
        linked.running -> CloudStatusUi("Cloud sync · Syncing…", null, false, false)
        linked.error != null -> CloudStatusUi("Cloud sync · Failed", "Retry", true, true)
        linked.pendingCount > 0 ->
            CloudStatusUi("Cloud sync · Saved here, waiting to sync", "Sync now", true, false)
        else -> CloudStatusUi("Cloud sync · Up to date", null, false, false)
    }
}

private fun pendingDetail(count: Int): String =
    "$count pending ${if (count == 1) "change" else "changes"}"

private fun lastSyncedLabel(millis: Long): String =
    "Last synced " + DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.getDefault())
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))
