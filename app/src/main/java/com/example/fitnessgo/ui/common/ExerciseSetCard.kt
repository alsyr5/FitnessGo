package com.example.fitnessgo.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import com.example.fitnessgo.data.user.ActiveSetEntity
import com.example.fitnessgo.data.user.WorkoutSetEntity
import com.example.fitnessgo.ui.theme.Sizes
import com.example.fitnessgo.ui.theme.Spacing

/** Display-ready set values; blank strings render the optional planned-value hint. */
data class EditableSet(
    val id: Long, val weight: String, val target: String,
    val weightHint: String? = null, val targetHint: String? = null
)

/** One exercise in either editor. The screen maps its state holder to these callbacks. */
data class ExerciseEditorItem(
    val id: Long, val title: String, val isTimed: Boolean, val sets: List<EditableSet>,
    val integerDigits: Int, val onOpen: () -> Unit,
    val onWeight: (Long, Double?) -> Unit, val onValue: (Long, Int?) -> Unit,
    val onAddSet: () -> Unit, val onRemoveSet: (Long) -> Unit,
    val onMoveUp: () -> Unit, val onMoveDown: () -> Unit, val onRemove: () -> Unit
)

fun WorkoutSetEntity.toEditableSet() = EditableSet(id, formatWeight(targetWeightKg), target.toString())

fun ActiveSetEntity.toEditableSet() = EditableSet(
    id, actualWeightKg?.let(::formatWeight).orEmpty(), actualValue?.toString().orEmpty(),
    weightHint = formatWeight(plannedWeightKg), targetHint = plannedTarget.toString()
)

/** The single exercise card and set editor used for templates and running sessions. */
@Composable
fun ExerciseSetCard(item: ExerciseEditorItem, isFirst: Boolean, isLast: Boolean, modifier: Modifier = Modifier) {
    AppCard(modifier, contentPadding = PaddingValues(bottom = Spacing.sm), verticalArrangement = Arrangement.Top) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = item.onOpen).padding(start = Spacing.lg, end = Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(item.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f).padding(vertical = Spacing.md))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            MoreMenu(
                listOf(
                    MenuAction("Move up", item.onMoveUp, !isFirst),
                    MenuAction("Move down", item.onMoveDown, !isLast),
                    MenuAction("Remove exercise", item.onRemove)
                )
            )
        }
        SetTable(
            item.sets, item.isTimed, item.onWeight, item.onValue, item.onAddSet, item.onRemoveSet,
            modifier = Modifier.padding(horizontal = Spacing.lg), maxDigits = item.integerDigits
        )
    }
}

@Composable
fun SetTable(
    sets: List<EditableSet>, isTimed: Boolean, onWeight: (Long, Double?) -> Unit, onValue: (Long, Int?) -> Unit,
    onAddSet: () -> Unit, onRemoveSet: (Long) -> Unit, modifier: Modifier = Modifier, maxDigits: Int = 3
) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = Spacing.xs)) {
            Text("SET", Modifier.width(Sizes.setIndexWidth), style = MaterialTheme.typography.labelSmall)
            Text("KG", Modifier.width(Sizes.setFieldWidth), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
            Spacer(Modifier.width(Spacing.sm))
            Text(if (isTimed) "SEC" else "REPS", Modifier.width(Sizes.setFieldWidth), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall)
        }
        sets.forEachIndexed { index, set ->
            key(set.id) {
                Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xxs), verticalAlignment = Alignment.CenterVertically) {
                    Text((index + 1).toString(), style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(Sizes.setIndexWidth))
                    NumberCell(set.weight, set.weightHint, true, maxDigits) { onWeight(set.id, it.toDoubleOrNull()) }
                    Spacer(Modifier.width(Spacing.sm))
                    NumberCell(set.target, set.targetHint, false, maxDigits) { onValue(set.id, it.toIntOrNull()) }
                    Spacer(Modifier.weight(1f))
                    IconButton({ onRemoveSet(set.id) }, enabled = sets.size > 1) {
                        Icon(Icons.Filled.Close, contentDescription = "Remove set")
                    }
                }
            }
        }
        TextButton(onAddSet) { Text("+ Add set") }
    }
}

@Composable
private fun NumberCell(initial: String, hint: String?, decimal: Boolean, maxDigits: Int, onText: (String) -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue(initial)) }
    BasicTextField(
        value = value,
        onValueChange = { new ->
            val clean = sanitizeNumber(new.text, decimal, maxDigits)
            value = if (clean == new.text) new else new.copy(text = clean, selection = TextRange(clean.length))
            onText(clean)
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        textStyle = MaterialTheme.typography.titleMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (value.text.isEmpty() && hint != null) {
                    Text(hint, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), maxLines = 1)
                }
                inner()
            }
        },
        modifier = Modifier.width(Sizes.setFieldWidth)
            .background(MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.shapes.small)
            .padding(vertical = Sizes.setFieldPadding)
            .onFocusChanged { if (it.isFocused) value = value.copy(selection = TextRange(0, value.text.length)) }
    )
}

/** Shared numeric input policy for both template and live-session cells. */
internal fun sanitizeNumber(raw: String, decimal: Boolean, maxDigits: Int): String {
    val out = StringBuilder()
    var dot = false
    for (c in raw.replace(',', '.')) {
        if (c.isDigit()) out.append(c)
        else if (decimal && c == '.' && !dot) { out.append(c); dot = true }
    }
    var text = out.toString()
    while (text.length > 1 && text[0] == '0' && text[1] != '.') text = text.substring(1)
    val whole = text.substringBefore('.').take(maxDigits)
    if (!decimal || '.' !in text) return whole
    if (whole.isEmpty()) return ""
    val fraction = text.substringAfter('.').take((maxDigits + 3 - whole.length - 1).coerceAtLeast(0))
    return "$whole.$fraction"
}

fun formatWeight(kg: Double): String = if (kg % 1.0 == 0.0) kg.toInt().toString() else kg.toString()
