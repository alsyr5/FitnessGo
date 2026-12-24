package com.example.fitnessgo.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.example.fitnessgo.ui.theme.Spacing

/** Base surface for panels. Content padding and section colours come from the theme. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, enabled: Boolean = true,
    colors: CardColors = CardDefaults.cardColors(), contentPadding: PaddingValues = PaddingValues(Spacing.lg),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.sm),
    content: @Composable ColumnScope.() -> Unit
) {
    val body: @Composable () -> Unit = { Column(Modifier.padding(contentPadding), verticalArrangement = verticalArrangement) { content() } }
    if (onClick != null) Card(onClick, modifier.fillMaxWidth(), enabled, colors = colors) { body() }
    else Card(modifier.fillMaxWidth(), colors = colors) { body() }
}

/** Card with a consistent title row and an optional trailing action. */
@Composable
fun SectionCard(
    title: String, modifier: Modifier = Modifier, subtitle: String? = null,
    action: (@Composable () -> Unit)? = null, colors: CardColors = CardDefaults.cardColors(),
    content: @Composable ColumnScope.() -> Unit
) {
    AppCard(modifier, colors = colors) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.72f))
                }
            }
            action?.invoke()
        }
        content()
    }
}

data class MenuAction(val label: String, val onClick: () -> Unit, val enabled: Boolean = true)

@Composable
fun MoreMenu(actions: List<MenuAction>, contentDescription: String = "More options") {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) { Icon(Icons.Filled.MoreVert, contentDescription) }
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

/** Clickable list row with a title, supporting text, and an overflow action menu. */
@Composable
fun ManageCard(
    title: String, subtitle: String, onClick: () -> Unit, actions: List<MenuAction>, modifier: Modifier = Modifier
) {
    AppCard(
        modifier, onClick = onClick, verticalArrangement = Arrangement.Top,
        contentPadding = PaddingValues(start = Spacing.lg, top = Spacing.xs, end = Spacing.xs, bottom = Spacing.xs)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = LocalContentColor.current.copy(alpha = 0.72f))
            }
            MoreMenu(actions)
        }
    }
}
