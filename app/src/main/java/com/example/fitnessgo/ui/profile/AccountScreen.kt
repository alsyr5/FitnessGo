package com.example.fitnessgo.ui.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.auth.Account
import com.example.fitnessgo.data.user.UserProfileEntity
import com.example.fitnessgo.sync.SyncUiState
import com.example.fitnessgo.ui.common.AppCard
import com.example.fitnessgo.ui.common.AppScreen
import com.example.fitnessgo.ui.common.ConfirmDialog
import com.example.fitnessgo.ui.common.LoadingRow
import com.example.fitnessgo.ui.theme.Sizes
import com.example.fitnessgo.ui.theme.Spacing
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun AccountScreen(viewModel: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory)) {
    val syncViewModel: SyncViewModel = viewModel(factory = SyncViewModel.Factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val sync by syncViewModel.sync.collectAsStateWithLifecycle()
    val profile by syncViewModel.profile.collectAsStateWithLifecycle()
    val actionBusy by syncViewModel.actionBusy.collectAsStateWithLifecycle()
    val actionError by syncViewModel.actionError.collectAsStateWithLifecycle()
    val profileBusy by syncViewModel.profileBusy.collectAsStateWithLifecycle()
    val profileError by syncViewModel.profileError.collectAsStateWithLifecycle()
    var confirmLink by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    AppScreen(title = "Account") { padding ->
        Column(
            Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            when (val session = state.session) {
                AuthSession.Loading -> LoadingRow("Checking your sign-in status…")
                AuthSession.Unavailable -> FirebaseSetupCard()
                AuthSession.SignedOut -> GoogleSignInCard(
                    busy = state.busy,
                    onSignIn = { viewModel.signIn(context) }
                )
                is AuthSession.SignedIn -> SignedInCard(
                    account = session.account,
                    busy = state.busy,
                    onSignOut = { viewModel.signOut(context) }
                )
            }
            state.error?.let { AuthErrorCard(it) }
            when (val cloud = sync) {
                is SyncUiState.NotLinked -> LinkSyncCard(
                    busy = actionBusy,
                    onLink = { confirmLink = cloud.accountUid }
                )
                is SyncUiState.OtherAccount -> OtherAccountSyncCard(
                    busy = actionBusy,
                    onReset = { confirmReset = cloud.accountUid }
                )
                is SyncUiState.Linked -> LinkedSyncCard(
                    state = cloud,
                    onSyncNow = syncViewModel::syncNow
                )
                SyncUiState.Unavailable -> if (state.session is AuthSession.SignedIn) SyncUnavailableCard()
                SyncUiState.SignedOut -> Unit
            }
            actionError?.let { AuthErrorCard(it, "Couldn't update cloud sync") }
            ProfileCard(
                profile = profile,
                busy = profileBusy,
                error = profileError,
                onSave = syncViewModel::saveProfile
            )
            Spacer(Modifier.height(Spacing.sm))
        }
    }
    confirmLink?.let { uid ->
        ConfirmDialog(
            title = "Link and sync this device?",
            message = "Routines and workout history from this device and the cloud account will be combined. " +
                "This device's existing profile, current program, and in-progress workout take priority over " +
                "the cloud copies. After linking, changes sync automatically while you are signed in as this account.",
            confirmLabel = "Link and sync",
            onConfirm = {
                confirmLink = null
                syncViewModel.link(uid)
            },
            onDismiss = { confirmLink = null }
        )
    }
    confirmReset?.let { uid ->
        ConfirmDialog(
            title = "Reset this device and use this account?",
            message = "This removes all local FitnessGO account data on this device, including unsynced edits. " +
                "The previous owner's cloud copy is not changed. The device will then restore this account's " +
                "cloud data. This cannot be undone.",
            confirmLabel = "Reset and use account",
            onConfirm = {
                confirmReset = null
                syncViewModel.resetAndLink(uid)
            },
            onDismiss = { confirmReset = null }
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
private fun LinkedSyncCard(state: SyncUiState.Linked, onSyncNow: () -> Unit) {
    val label = when {
        state.running -> "Syncing…"
        state.error != null -> "Sync failed"
        state.pendingCount > 0 -> "Saved on this device — waiting to sync"
        state.lastSyncedAt != null -> "Up to date"
        else -> "Ready to sync"
    }
    AppCard {
        Text("CLOUD SYNC", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(label, style = MaterialTheme.typography.titleMedium)
        state.error?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        } ?: Text(
            if (state.pendingCount > 0) {
                "${state.pendingCount} pending ${if (state.pendingCount == 1) "change" else "changes"}"
            } else {
                "Your routines, workouts, profile, and current workout are synced with Cloud Firestore."
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        state.lastSyncedAt?.let {
            Text(
                "Last synced ${formatSyncTime(it)}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(onClick = onSyncNow, enabled = !state.running, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.error != null) "Retry sync" else "Sync now")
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

@Composable
private fun ProfileCard(
    profile: UserProfileEntity?,
    busy: Boolean,
    error: String?,
    onSave: (String, String) -> Unit
) {
    var height by remember(profile?.heightCm, profile?.weightKg) { mutableStateOf(profile?.heightCm.toInput()) }
    var weight by remember(profile?.heightCm, profile?.weightKg) { mutableStateOf(profile?.weightKg.toInput()) }
    AppCard {
        Text("BODY PROFILE", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text("Height & weight", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            OutlinedTextField(
                value = height,
                onValueChange = { height = it },
                label = { Text("Height (cm)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = weight,
                onValueChange = { weight = it },
                label = { Text("Weight (kg)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f)
            )
        }
        error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        Button(onClick = { onSave(height, weight) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Text(if (busy) "Saving…" else "Save profile")
        }
        Text(
            "Saved locally right away. Link cloud sync to carry it to your other devices.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun GoogleSignInCard(busy: Boolean, onSignIn: () -> Unit) {
    AppCard {
        Text(
            "GOOGLE SIGN-IN",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text("Sign in to FitnessGO", style = MaterialTheme.typography.titleLarge)

        Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
            if (busy) {
                CircularProgressIndicator(
                    Modifier.size(Sizes.inlineSpinner),
                    color = LocalContentColor.current,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(Spacing.sm))
                Text("Waiting for Google…")
            } else {
                Icon(Icons.Filled.AccountCircle, contentDescription = null, modifier = Modifier.size(Sizes.smallSpinner))
                Spacer(Modifier.width(Spacing.sm))
                Text("Sign in with Google")
            }
        }
    }
}

@Composable
private fun SignedInCard(account: Account, busy: Boolean, onSignOut: () -> Unit) {
    AppCard {
        Text(
            "SIGNED IN WITH GOOGLE",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            Surface(
                modifier = Modifier.size(56.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        account.initial(),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(
                    account.displayName ?: "Google user",
                    style = MaterialTheme.typography.titleLarge
                )
                account.email?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        HorizontalDivider(Modifier.padding(vertical = Spacing.xs), color = MaterialTheme.colorScheme.outlineVariant)
        AccountInfoRow("Provider", "Google · Firebase Authentication")
        AccountInfoRow("Firebase UID", account.uid)

        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth(), enabled = !busy) {
            if (busy) {
                CircularProgressIndicator(
                    Modifier.size(Sizes.inlineSpinner),
                    color = LocalContentColor.current,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(Spacing.sm))
                Text("Signing out…")
            } else {
                Text("Sign out")
            }
        }
    }
}

@Composable
private fun AccountInfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(Spacing.md))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun FirebaseSetupCard() {
    AppCard(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Text(
            "FIREBASE SETUP REQUIRED",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text("Google sign-in is not configured", style = MaterialTheme.typography.titleMedium)
        Text(
            "Enable Google in Firebase Authentication, register the debug SHA-1 fingerprint for this " +
                "app, download the updated app/google-services.json with a web OAuth client, and " +
                "rebuild the app. Offline workouts remain available without it.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun AuthErrorCard(message: String, title: String = "Unable to sign in") {
    AppCard(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(message, style = MaterialTheme.typography.bodyMedium)
    }
}

private fun Double?.toInput(): String = when {
    this == null -> ""
    this % 1.0 == 0.0 -> toInt().toString()
    else -> toString()
}

private fun formatSyncTime(millis: Long): String =
    DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.getDefault())
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

private fun Account.initial(): String {
    val source = displayName?.takeIf { it.isNotBlank() } ?: email.orEmpty()
    return source.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "G"
}
