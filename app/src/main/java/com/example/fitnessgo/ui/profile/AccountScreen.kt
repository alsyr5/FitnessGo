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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.fitnessgo.auth.Account
import com.example.fitnessgo.ui.common.AppCard
import com.example.fitnessgo.ui.common.AppScreen
import com.example.fitnessgo.ui.common.ConfirmDialog
import com.example.fitnessgo.ui.common.LoadingRow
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
            CloudSyncSection(
                card = syncUi.card,
                actionError = syncUi.actionError,
                onRequestLink = { confirmLink = it },
                onRequestReset = { confirmReset = it },
                onSyncNow = syncViewModel::syncNow
            )
            ProfileCard(
                state = syncUi.profile,
                onHeightChange = syncViewModel::onHeightChange,
                onWeightChange = syncViewModel::onWeightChange,
                onSave = syncViewModel::saveProfile
            )
            AppCard(onClick = onOpenUpdates) {
                Text("SETTINGS", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Exercise library", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Updates daily when connected",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Open exercise library updates"
                    )
                }
            }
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
private fun GoogleSignInCard(busy: Boolean, onSignIn: () -> Unit) {
    AppCard {
        Text("GOOGLE SIGN-IN", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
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
                Text(account.displayName ?: "Google user", style = MaterialTheme.typography.titleLarge)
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
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

private fun Account.initial(): String {
    val source = displayName?.takeIf { it.isNotBlank() } ?: email.orEmpty()
    return source.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "G"
}
