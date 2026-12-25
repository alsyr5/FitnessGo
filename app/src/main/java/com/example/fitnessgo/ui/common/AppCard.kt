package com.example.fitnessgo.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.example.fitnessgo.ui.theme.Spacing

enum class CardTone { Surface, Muted, Accent, Error }

/**
 * The only card primitive. Radius, tone, padding and header hierarchy live here so screens
 * cannot drift from one another.
 */
@Composable
fun AppCard(
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, enabled: Boolean = true,
    tone: CardTone = CardTone.Surface, eyebrow: String? = null, title: String? = null,
    subtitle: String? = null, trailing: (@Composable () -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(Spacing.lg),
    content: @Composable ColumnScope.() -> Unit = {}
) {
    val scheme = MaterialTheme.colorScheme
    val (container, contentColor) = when (tone) {
        CardTone.Surface -> scheme.surfaceContainerLow to scheme.onSurface
        CardTone.Muted -> scheme.surfaceVariant to scheme.onSurfaceVariant
        CardTone.Accent -> scheme.secondaryContainer to scheme.onSecondaryContainer
        CardTone.Error -> scheme.errorContainer to scheme.onErrorContainer
    }
    val colors = CardDefaults.cardColors(
        containerColor = container, contentColor = contentColor,
        disabledContainerColor = container, disabledContentColor = scheme.onSurfaceVariant
    )
    val body: @Composable () -> Unit = {
        Column(Modifier.padding(contentPadding), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (eyebrow != null || title != null) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                        eyebrow?.let {
                            Text(it, style = MaterialTheme.typography.labelMedium, color = scheme.primary)
                        }
                        title?.let { Text(it, style = MaterialTheme.typography.titleMedium) }
                        subtitle?.let {
                            Text(
                                it, style = MaterialTheme.typography.bodySmall,
                                color = LocalContentColor.current.copy(alpha = 0.72f)
                            )
                        }
                    }
                    trailing?.invoke()
                }
            }
            content()
        }
    }
    if (onClick != null) Card(onClick, modifier.fillMaxWidth(), enabled, colors = colors) { body() }
    else Card(modifier.fillMaxWidth(), colors = colors) { body() }
}

/** Key/value line shared by every information card. */
@Composable
fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.72f))
        Spacer(Modifier.width(Spacing.md))
        Text(value, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
    }
}

data class MenuAction(val label: String, val onClick: () -> Unit, val enabled: Boolean = true)

@Composable
fun MoreMenu(actions: List<MenuAction>, contentDescription: String = "More options") {
    var expanded by remember { mutableStateOf(false) }
    Box {
        AppIconButton(Icons.Filled.MoreVert, contentDescription, { expanded = true })
        DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            actions.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label) }, enabled = action.enabled,
                    onClick = { expanded = false; action.onClick() }
                )
            }
        }
    }
}
