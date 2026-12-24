package com.example.fitnessgo.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.painter.ColorPainter
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage

/** Exercise assets share one URL scheme, placeholder, clipping and background. */
@Composable
fun ExerciseImage(
    path: String?, contentDescription: String?, modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.small,
    contentScale: ContentScale = ContentScale.Crop
) {
    val background = MaterialTheme.colorScheme.surfaceVariant
    val clipped = modifier.clip(shape).background(background)
    if (path == null) return Box(clipped)
    val placeholder = ColorPainter(background)
    AsyncImage(
        model = "file:///android_asset/exercise_images/$path", contentDescription = contentDescription,
        placeholder = placeholder, error = placeholder, contentScale = contentScale, modifier = clipped
    )
}
