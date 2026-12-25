package com.example.fitnessgo.ui.common

import androidx.compose.material3.*
import androidx.compose.runtime.*

@Composable
fun NameDialog(
    title: String, initial: String = "", confirmLabel: String = "Save",
    onConfirm: (String) -> Unit, onDismiss: () -> Unit
) {
    var text by remember { mutableStateOf(initial) }
    AppDialog(
        title, onDismiss,
        { OutlinedTextField(text, { text = it }, singleLine = true, label = { Text("Name") }) },
        confirmLabel, confirmEnabled = text.isNotBlank(), onConfirm = { onConfirm(text.trim()) }
    )
}

@Composable
fun ConfirmDialog(
    title: String, message: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit,
    dismissLabel: String = "Cancel"
) = AppDialog(title, onDismiss, { Text(message) }, confirmLabel, onConfirm = onConfirm, dismissLabel = dismissLabel)

@Composable
internal fun AppDialog(
    title: String, onDismiss: () -> Unit, text: @Composable () -> Unit, confirmLabel: String,
    confirmEnabled: Boolean = true, onConfirm: () -> Unit, dismissLabel: String? = "Cancel"
) {
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) }, text = text,
        confirmButton = { AppButton(confirmLabel, onConfirm, enabled = confirmEnabled) },
        dismissButton = if (dismissLabel != null) {
            { AppButton(dismissLabel, onDismiss, primary = false) }
        } else null
    )
}
