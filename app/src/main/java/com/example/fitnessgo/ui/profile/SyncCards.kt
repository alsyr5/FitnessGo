package com.example.fitnessgo.ui.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.example.fitnessgo.ui.common.AppCard
import com.example.fitnessgo.ui.theme.Spacing

@Composable
internal fun CloudSyncSection(
    card: CloudSyncCardUi,
    actionError: String?,
    onRequestLink: (String) -> Unit,
    onRequestReset: (String) -> Unit,
    onSyncNow: () -> Unit
) {
    when (card) {
        CloudSyncCardUi.Hidden -> Unit
        CloudSyncCardUi.Unavailable -> SyncUnavailableCard()
        is CloudSyncCardUi.NotLinked -> LinkSyncCard(card.busy) { onRequestLink(card.uid) }
        is CloudSyncCardUi.OtherAccount -> OtherAccountSyncCard(card.busy) { onRequestReset(card.uid) }
        is CloudSyncCardUi.Linked -> LinkedSyncCard(card, onSyncNow)
    }
    actionError?.let {
        AppCard(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
            Text("Couldn't update cloud sync", style = MaterialTheme.typography.titleSmall)
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
internal fun CloudStatusRow(status: CloudStatusUi?, onSyncNow: () -> Unit) {
    status ?: return
    Row(
        Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            status.label,
            style = MaterialTheme.typography.labelMedium,
            color = if (status.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        status.actionLabel?.let { label ->
            TextButton(onClick = onSyncNow, enabled = status.actionEnabled) { Text(label) }
        }
    }
}

@Composable
internal fun ProfileCard(
    state: ProfileCardUi,
    onHeightChange: (String) -> Unit,
    onWeightChange: (String) -> Unit,
    onSave: () -> Unit
) {
    AppCard {
        Text("BODY PROFILE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text("Height & weight", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OutlinedTextField(
                value = state.height,
                onValueChange = onHeightChange,
                label = { Text("Height (cm)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = state.weight,
                onValueChange = onWeightChange,
                label = { Text("Weight (kg)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }
        state.error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Button(onClick = onSave, enabled = !state.busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.busy) "Saving…" else "Save profile")
        }
        Text(
            "Saved locally right away. Link cloud sync to carry it to your other devices.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun LinkSyncCard(busy: Boolean, onLink: () -> Unit) {
    AppCard {
        Text("CLOUD SYNC", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text("Keep your account in sync", style = MaterialTheme.typography.titleMedium)
        Text(
            "Link this device to back up routines, progress, profile, and your in-progress workout to " +
                "Cloud Firestore. They will be available when you sign in on another device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(onClick = onLink, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Linking…" else "Link and sync this device")
        }
    }
}

@Composable
private fun OtherAccountSyncCard(busy: Boolean, onReset: () -> Unit) {
    AppCard(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Text("CLOUD SYNC", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text("Linked to a different account", style = MaterialTheme.typography.titleMedium)
        Text(
            "This device is linked to another FitnessGO account. Your local data will not be uploaded to " +
                "the account you are signed in with, and that account's cloud data will not be downloaded.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = onReset, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Resetting…" else "Use this account and reset this device")
        }
    }
}

@Composable
private fun LinkedSyncCard(state: CloudSyncCardUi.Linked, onSyncNow: () -> Unit) {
    AppCard {
        Text("CLOUD SYNC", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(state.title, style = MaterialTheme.typography.titleMedium)
        Text(
            state.detail,
            style = MaterialTheme.typography.bodyMedium,
            color = if (state.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        state.lastSyncedLabel?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onSyncNow, enabled = state.actionEnabled, modifier = Modifier.fillMaxWidth()) {
            Text(state.actionLabel)
        }
    }
}

@Composable
private fun SyncUnavailableCard() {
    AppCard(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Text("CLOUD SYNC", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text("Cloud sync is not configured", style = MaterialTheme.typography.titleMedium)
        Text(
            "Cloud Firestore is unavailable for this build. Offline workouts still work on this device.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
