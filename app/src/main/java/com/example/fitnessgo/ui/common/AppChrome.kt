package com.example.fitnessgo.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.fitnessgo.ui.theme.Sizes
import com.example.fitnessgo.ui.theme.Spacing

/** Standard screen shell: one top-bar pattern, consistent insets, optional back/actions/FAB. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppScreen(
    title: String, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}, floatingActionButton: @Composable () -> Unit = {},
    bottomBar: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    if (onBack != null) IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = actions
            )
        },
        floatingActionButton = floatingActionButton, bottomBar = bottomBar, content = content
    )
}

/** The common card list: page gutters, rhythm, and FAB clearance are defined once. */
@Composable
fun AppList(
    modifier: Modifier = Modifier, state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = PaddingValues(
        start = Spacing.lg, end = Spacing.lg, top = Spacing.sm, bottom = Sizes.fabListClearance
    ),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.sm),
    content: LazyListScope.() -> Unit
) = LazyColumn(
    modifier = modifier, state = state, contentPadding = contentPadding,
    verticalArrangement = verticalArrangement, content = content
)

@Composable
fun AddFab(contentDescription: String, onClick: () -> Unit) = FloatingActionButton(onClick = onClick) {
    Icon(Icons.Filled.Add, contentDescription = contentDescription)
}

@Composable
fun EmptyState(title: String, message: String? = null, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterVertically)
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) = Box(modifier, contentAlignment = Alignment.Center) {
    CircularProgressIndicator()
}

@Composable
fun LoadingRow(label: String, modifier: Modifier = Modifier, compact: Boolean = false) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(
            modifier = Modifier.size(if (compact) Sizes.inlineSpinner else Sizes.smallSpinner), strokeWidth = 2.dp
        )
        Spacer(Modifier.width(Spacing.md))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
