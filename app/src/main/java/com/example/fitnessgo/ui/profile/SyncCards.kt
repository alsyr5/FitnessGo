package com.example.fitnessgo.ui.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.example.fitnessgo.ui.common.*
import com.example.fitnessgo.ui.theme.Spacing

@Composable
internal fun CloudSyncSection(
    card: CloudSyncCardUi, actionError: String?, onRequestLink: (String) -> Unit,
    onRequestReset: (String) -> Unit, onSyncNow: () -> Unit
) {
    when (card) {
        CloudSyncCardUi.Hidden -> Unit
        CloudSyncCardUi.Unavailable -> AppCard(tone = CardTone.Muted, eyebrow = "CLOUD SYNC", title = "Cloud sync is not configured") {
            Text("Cloud Firestore is unavailable for this build. Offline workouts still work on this device.",
                style = MaterialTheme.typography.bodyMedium)
        }
        is CloudSyncCardUi.NotLinked -> AppCard(eyebrow = "CLOUD SYNC", title = "Keep your account in sync") {
            Text("Link this device to back up routines, progress, profile, and your in-progress workout to " +
                "Cloud Firestore. They will be available when you sign in on another device.",
                style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = 0.72f))
            AppButton("Link and sync this device", { onRequestLink(card.uid) }, Modifier.fillMaxWidth(),
                enabled = !card.busy, loading = card.busy, loadingText = "Linking…")
        }
        is CloudSyncCardUi.OtherAccount -> AppCard(tone = CardTone.Muted, eyebrow = "CLOUD SYNC", title = "Linked to a different account") {
            Text("This device is linked to another FitnessGO account. Your local data will not be uploaded to " +
                "the account you are signed in with, and that account's cloud data will not be downloaded.",
                style = MaterialTheme.typography.bodyMedium)
            AppButton("Use this account and reset this device", { onRequestReset(card.uid) }, Modifier.fillMaxWidth(),
                enabled = !card.busy, loading = card.busy, loadingText = "Resetting…")
        }
        is CloudSyncCardUi.Linked -> AppCard(eyebrow = "CLOUD SYNC", title = card.title) {
            Text(card.detail, style = MaterialTheme.typography.bodyMedium,
                color = if (card.isError) MaterialTheme.colorScheme.error else LocalContentColor.current.copy(alpha = 0.72f))
            card.lastSyncedLabel?.let { Text(it, style = MaterialTheme.typography.bodySmall,
                color = LocalContentColor.current.copy(alpha = 0.72f)) }
            AppButton(card.actionLabel, onSyncNow, Modifier.fillMaxWidth(), enabled = card.actionEnabled, primary = false)
        }
    }
    actionError?.let { AppCard(tone = CardTone.Error, title = "Couldn't update cloud sync") {
        Text(it, style = MaterialTheme.typography.bodyMedium)
    } }
}

@Composable
internal fun CloudStatusRow(status: CloudStatusUi?, onSyncNow: () -> Unit) {
    status ?: return
    Row(Modifier.fillMaxWidth().padding(start = Spacing.lg, end = Spacing.sm, top = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
        Text(status.label, style = MaterialTheme.typography.labelMedium,
            color = if (status.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f))
        status.actionLabel?.let { AppButton(it, onSyncNow, enabled = status.actionEnabled, primary = false) }
    }
}

@Composable
internal fun ProfileCard(state: ProfileCardUi, onHeightChange: (String) -> Unit, onWeightChange: (String) -> Unit, onSave: () -> Unit) {
    AppCard(eyebrow = "BODY PROFILE", title = "Height & weight") {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            ProfileField("Height (cm)", state.height, onHeightChange)
            ProfileField("Weight (kg)", state.weight, onWeightChange)
        }
        state.error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        AppButton("Save profile", onSave, Modifier.fillMaxWidth(),
            enabled = !state.busy, loading = state.busy, loadingText = "Saving…")
        Text("Saved locally right away. Link cloud sync to carry it to your other devices.",
            style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.72f))
    }
}

@Composable
private fun RowScope.ProfileField(label: String, value: String, onValueChange: (String) -> Unit) = OutlinedTextField(
    value, onValueChange, Modifier.weight(1f), label = { Text(label) }, singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
)
