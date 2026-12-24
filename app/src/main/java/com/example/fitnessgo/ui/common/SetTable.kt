package com.example.fitnessgo.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.unit.dp
import com.example.fitnessgo.data.user.WorkoutSetEntity

@Composable
fun SetTable(
    sets: List<WorkoutSetEntity>,
    isTimed: Boolean,
    onTarget: (setId: Long, value: Int) -> Unit,
    onWeight: (setId: Long, kg: Double) -> Unit,
    onAddSet: () -> Unit,
    onRemoveSet: (WorkoutSetEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
            Text("SET", style = MaterialTheme.typography.labelSmall, modifier = Modifier.width(44.dp))
            Text("KG", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center,
                modifier = Modifier.width(88.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (isTimed) "SEC" else "REPS", style = MaterialTheme.typography.labelSmall,
                textAlign = TextAlign.Center, modifier = Modifier.width(88.dp))
        }
        sets.forEachIndexed { index, set ->
            key(set.id) {
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text((index + 1).toString(), style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.width(44.dp))
                    NumberCell(set.id, formatWeight(set.targetWeightKg), decimal = true) { text ->
                        onWeight(set.id, text.toDoubleOrNull() ?: 0.0)
                    }
                    Spacer(Modifier.width(8.dp))
                    NumberCell(set.id, set.target.toString(), decimal = false) { text ->
                        text.toIntOrNull()?.takeIf { it > 0 }?.let { onTarget(set.id, it) }
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { onRemoveSet(set) }, enabled = sets.size > 1) {
                        Icon(Icons.Filled.Close, "Remove set")
                    }
                }
            }
        }
        TextButton(onClick = onAddSet) { Text("+ Add set") }
    }
}

@Composable
private fun NumberCell(key: Any, initial: String, decimal: Boolean, onText: (String) -> Unit) {
    var value by remember(key) { mutableStateOf(TextFieldValue(initial)) }
    BasicTextField(
        value = value,
        onValueChange = { new ->
            val clean = sanitize(new.text, decimal)
            value = if (clean == new.text) new else new.copy(text = clean, selection = TextRange(clean.length))
            onText(clean)
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        textStyle = MaterialTheme.typography.titleMedium.copy(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = Modifier
            .width(88.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp))
            .padding(vertical = 10.dp)
            .onFocusChanged { if (it.isFocused) value = value.copy(selection = TextRange(0, value.text.length)) }
    )
}

private fun sanitize(raw: String, decimal: Boolean): String {
    var dot = false
    val out = StringBuilder()
    for (c in raw.replace(',', '.')) {
        if (c.isDigit()) out.append(c)
        else if (decimal && c == '.' && !dot) { out.append(c); dot = true }
    }
    return out.toString().take(if (decimal) 6 else 3)
}

fun formatWeight(kg: Double): String = if (kg % 1.0 == 0.0) kg.toInt().toString() else kg.toString()