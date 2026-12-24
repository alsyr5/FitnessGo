package com.example.fitnessgo.ui.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs

private val RowHeight = 48.dp
private val WorkoutDayColor = Color(0xFFFFF59D)
private val WorkoutDayText = Color(0xFF1C1B1F)

@Composable
fun CalendarPanel(
    selected: LocalDate,
    workoutDates: Set<LocalDate>,
    collapse: CalendarCollapseState,
    onSelect: (LocalDate) -> Unit,
    onShiftMonth: (Long) -> Unit,
    onShiftWeek: (Long) -> Unit,
    onToday: () -> Unit,
    modifier: Modifier = Modifier
) {
    val month = YearMonth.from(selected)
    val weeks = remember(month) { buildWeeks(month) }
    val density = LocalDensity.current
    SideEffect {
        collapse.rangePx = with(density) { (RowHeight * (weeks.size - 1)).toPx() }.coerceAtLeast(1f)
    }

    val fraction = collapse.fraction
    val collapsed = fraction < 0.5f
    val currentCollapsed by rememberUpdatedState(collapsed)
    val selectedWeek = weeks.indexOfFirst { selected in it }.coerceAtLeast(0)
    val height: Dp = RowHeight * (1f + (weeks.size - 1) * fraction)
    val yOffset: Dp = -(RowHeight * (selectedWeek * (1f - fraction)))
    val today = LocalDate.now()
    val swipeThreshold = with(density) { 56.dp.toPx() }

    Column(modifier.padding(horizontal = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { if (collapsed) onShiftWeek(-1) else onShiftMonth(-1) }) {
                Text("‹", style = MaterialTheme.typography.headlineSmall)
            }
            Text(
                "${month.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${month.year}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { if (collapsed) onShiftWeek(1) else onShiftMonth(1) }) {
                Text("›", style = MaterialTheme.typography.headlineSmall)
            }
            TextButton(onClick = onToday) { Text("Today") }
        }
        Row(Modifier.fillMaxWidth()) {
            DayOfWeek.entries.forEach { day ->
                Text(
                    day.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(height)
                .clipToBounds()
                .pointerInput(Unit) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragCancel = { total = 0f },
                        onDragEnd = {
                            if (abs(total) > swipeThreshold) {
                                val direction = if (total < 0f) 1L else -1L
                                if (currentCollapsed) onShiftWeek(direction) else onShiftMonth(direction)
                            }
                        },
                        onHorizontalDrag = { change, dx -> change.consume(); total += dx }
                    )
                }
        ) {
            Column(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset(y = yOffset)) {
                weeks.forEach { week ->
                    Row(Modifier.fillMaxWidth().height(RowHeight)) {
                        week.forEach { date ->
                            DayCell(
                                date = date,
                                inMonth = YearMonth.from(date) == month,
                                isToday = date == today,
                                isSelected = date == selected,
                                hasWorkout = date in workoutDates,
                                onClick = { onSelect(date) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    hasWorkout: Boolean,
    onClick: () -> Unit,
    modifier: Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    val background = when {
        hasWorkout -> WorkoutDayColor.copy(alpha = if (inMonth) 1f else 0.45f)
        inMonth -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
        else -> Color.Transparent
    }
    val textColor = when {
        hasWorkout -> WorkoutDayText
        inMonth -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxHeight()
            .padding(2.dp)
            .clip(shape)
            .background(background)
            .then(if (isSelected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .clickable(onClick = onClick)
    ) {
        Text(
            date.dayOfMonth.toString(),
            color = textColor,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal
        )
        if (isToday) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(4.dp).clip(CircleShape)
                    .background(if (hasWorkout) WorkoutDayText else MaterialTheme.colorScheme.primary)
            )
        }
    }
}

private fun buildWeeks(month: YearMonth): List<List<LocalDate>> {
    val start = month.atDay(1).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val end = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
    return generateSequence(start) { it.plusWeeks(1) }
        .takeWhile { !it.isAfter(end) }
        .map { monday -> (0L..6L).map { monday.plusDays(it) } }
        .toList()
}