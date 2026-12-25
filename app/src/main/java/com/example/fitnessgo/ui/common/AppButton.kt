package com.example.fitnessgo.ui.common

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.fitnessgo.ui.theme.Sizes
import com.example.fitnessgo.ui.theme.Spacing

/** One button shape and layout; only primary actions get a filled container. */
@Composable
fun AppButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, primary: Boolean = true,
    loading: Boolean = false, loadingText: String = text, icon: ImageVector? = null
) {
    val content: @Composable RowScope.() -> Unit = {
        if (loading) {
            CircularProgressIndicator(
                Modifier.size(Sizes.inlineSpinner), color = LocalContentColor.current, strokeWidth = 2.dp
            )
            Spacer(Modifier.width(Spacing.sm))
            Text(loadingText, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            icon?.let {
                Icon(it, null, Modifier.size(Sizes.buttonIcon))
                Spacer(Modifier.width(Spacing.sm))
            }
            Text(text, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    val active = enabled && !loading
    Button(
        onClick, modifier.heightIn(min = Sizes.buttonHeight), enabled = active,
        shape = MaterialTheme.shapes.large, contentPadding = PaddingValues(horizontal = Spacing.md, vertical = Spacing.sm),
        colors = if (primary) ButtonDefaults.buttonColors() else ButtonDefaults.textButtonColors(), content = content
    )
}

@Composable
fun AppIconButton(
    icon: ImageVector, contentDescription: String?, onClick: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true
) = IconButton(onClick, modifier.clip(MaterialTheme.shapes.large).size(Sizes.buttonHeight), enabled) {
    Icon(icon, contentDescription, Modifier.size(Sizes.buttonIcon))
}

@Composable
fun AppFab(
    onClick: () -> Unit, contentDescription: String, label: String? = null,
    icon: ImageVector = Icons.Filled.Add
) {
    val shape = MaterialTheme.shapes.large
    if (label == null) FloatingActionButton(onClick, shape = shape) { Icon(icon, contentDescription) }
    else ExtendedFloatingActionButton(onClick, shape = shape) {
        Icon(icon, contentDescription)
        Spacer(Modifier.width(Spacing.sm))
        Text(label)
    }
}
