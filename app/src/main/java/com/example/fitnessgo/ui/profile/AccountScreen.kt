package com.example.fitnessgo.ui.profile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.auth.Account
import com.example.fitnessgo.ui.common.*
import com.example.fitnessgo.ui.theme.Sizes
import com.example.fitnessgo.ui.theme.Spacing

@Composable
fun AccountScreen(
    onOpenUpdates: () -> Unit = {},
    viewModel: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory)
) {
    val syncViewModel: SyncViewModel = viewModel(factory = SyncViewModel.Factory)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val syncUi by syncViewModel.uiState.collectAsStateWithLifecycle()
    var confirmLink by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    AppScreen(title = "Account") { padding ->
        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.lg, vertical = Spacing.md), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            when (val session = state.session) {
                AuthSession.Loading -> LoadingRow("Checking your sign-in status…")
                AuthSession.Unavailable -> AppCard(tone = CardTone.Muted, eyebrow = "FIREBASE SETUP REQUIRED",
                    title = "Google sign-in is not configured") {
                    Text("Enable Google in Firebase Authentication, register the debug SHA-1 fingerprint for this " +
                        "app, download the updated app/google-services.json with a web OAuth client, and rebuild the app. " +
                        "Offline workouts remain available without it.", style = MaterialTheme.typography.bodyMedium)
                }
                AuthSession.SignedOut -> AppCard(eyebrow = "GOOGLE SIGN-IN", title = "Sign in to FitnessGO") {
                    AppButton("Sign in with Google", { viewModel.signIn(context) }, Modifier.fillMaxWidth(),
                        enabled = !state.busy, loading = state.busy, loadingText = "Waiting for Google…",
                        icon = Icons.Filled.AccountCircle)
                }
                is AuthSession.SignedIn -> SignedInCard(session.account, state.busy) { viewModel.signOut(context) }
            }
            state.error?.let { AppCard(tone = CardTone.Error, title = "Unable to sign in") {
                Text(it, style = MaterialTheme.typography.bodyMedium)
            } }
            CloudSyncSection(syncUi.card, syncUi.actionError, { confirmLink = it }, { confirmReset = it }, syncViewModel::syncNow)
            ProfileCard(syncUi.profile, syncViewModel::onHeightChange, syncViewModel::onWeightChange, syncViewModel::saveProfile)
            AppCard(eyebrow = "SETTINGS", title = "Exercise library", subtitle = "Updates daily when connected",
                onClick = onOpenUpdates,
                trailing = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Open exercise library updates") })
            Spacer(Modifier.height(Spacing.sm))
        }
    }

    confirmLink?.let { uid ->
        ConfirmDialog("Link and sync this device?",
            "Routines and workout history from this device and the cloud account will be combined. " +
                "This device's existing profile, current program, and in-progress workout take priority over " +
                "the cloud copies. After linking, changes sync automatically while you are signed in as this account.",
            "Link and sync", { confirmLink = null; syncViewModel.link(uid) }, { confirmLink = null })
    }
    confirmReset?.let { uid ->
        ConfirmDialog("Reset this device and use this account?",
            "This removes all local FitnessGO account data on this device, including unsynced edits. " +
                "The previous owner's cloud copy is not changed. The device will then restore this account's " +
                "cloud data. This cannot be undone.",
            "Reset and use account", { confirmReset = null; syncViewModel.resetAndLink(uid) }, { confirmReset = null })
    }
}

@Composable
private fun SignedInCard(account: Account, busy: Boolean, onSignOut: () -> Unit) {
    AppCard(eyebrow = "SIGNED IN WITH GOOGLE", title = account.displayName ?: "Google user", subtitle = account.email,
        trailing = {
            Surface(Modifier.size(Sizes.avatar), shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                Box(contentAlignment = Alignment.Center) { Text(account.initial(), style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer) }
            }
        }) {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        InfoRow("Provider", "Google · Firebase Authentication")
        InfoRow("Firebase UID", account.uid)
        AppButton("Sign out", onSignOut, Modifier.fillMaxWidth(), primary = false,
            enabled = !busy, loading = busy, loadingText = "Signing out…")
    }
}

private fun Account.initial(): String =
    (displayName?.takeIf { it.isNotBlank() } ?: email.orEmpty())
        .firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "G"
