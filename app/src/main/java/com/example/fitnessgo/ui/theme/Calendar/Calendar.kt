package com.example.fitnessgo.ui.theme.Calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarGrid(
    modifier: Modifier = Modifier,
    yearMonth: YearMonth = YearMonth.now(),
    selectedDate: LocalDate? = LocalDate.now(),
    completedWorkoutDates: Set<LocalDate> = emptySet(),
    onDateClick: (LocalDate) -> Unit = {}
) {
    val today = LocalDate.now()
    val firstDayOfWeek = yearMonth.atDay(1).dayOfWeek
    // Monday = 0 ... Sunday = 6
    val leadingBlanks = (firstDayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
    val totalDays = yearMonth.lengthOfMonth()

    // null = blank padding cell before the 1st
    val cells: List<Int?> = List(leadingBlanks) { null } + (1..totalDays).toList()

    Column(modifier = modifier.padding(12.dp)) {
        Text(
            text = "${yearMonth.month.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${yearMonth.year}",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            DayOfWeek.entries.forEach { day ->
                Text(
                    text = day.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(7),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            userScrollEnabled = false, // Let parent scroll if combined with workout details
            modifier = Modifier.fillMaxWidth()
        ) {
            items(cells.size) { index ->
                val dayNumber = cells[index]
                if (dayNumber == null) {
                    Box(modifier = Modifier.aspectRatio(1f))
                } else {
                    val date = yearMonth.atDay(dayNumber)
                    DayBlock(
                        date = date,
                        isToday = date == today,
                        isSelected = date == selectedDate,
                        hasWorkout = date in completedWorkoutDates,
                        onClick = { onDateClick(date) }
                    )
                }
            }
        }
    }
}

@Composable
private fun DayBlock(
    date: LocalDate,
    isToday: Boolean,
    isSelected: Boolean,
    hasWorkout: Boolean,
    onClick: () -> Unit
) {
    val containerColor = when {
        isSelected -> MaterialTheme.colorScheme.primaryContainer
        hasWorkout -> Color(0xFFFFF59D) // Soft yellow like your original block
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
    }

    val borderModifier = if (isToday) {
        Modifier.border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp))
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(8.dp))
            .then(borderModifier)
            .background(containerColor)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = date.dayOfMonth.toString(),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun CalendarGridPreview() {
    var selected by remember { mutableStateOf<LocalDate?>(LocalDate.now()) }
    val sampleWorkouts = remember {
        val ym = YearMonth.now()
        setOf(ym.atDay(2), ym.atDay(5), ym.atDay(11))
    }

    CalendarGrid(
        selectedDate = selected,
        completedWorkoutDates = sampleWorkouts,
        onDateClick = { selected = it }
    )
}