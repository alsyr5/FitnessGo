package com.example.fitnessgo.ui.common

import com.example.fitnessgo.data.user.LoggedSetEntity
import com.example.fitnessgo.data.user.SessionEntity
import com.example.fitnessgo.data.user.SessionWithSets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutSummaryUiTest {

    @Test
    fun summaryMapsHeaderAndFormatsGroupedSavedSets() {
        val startedAt = 1_000L
        val summary = SessionWithSets(
            session = SessionEntity(
                id = 11, workoutId = 3, workoutName = "Push Day", programName = "Push Pull Legs",
                startedAt = startedAt, endedAt = startedAt + 60_000L, localDate = "2026-12-25"
            ),
            sets = listOf(
                set(id = 1, exerciseId = "bench", name = "Bench Press", weightKg = 20.0, reps = 10),
                set(id = 2, exerciseId = "bench", name = "Bench Press", weightKg = 82.5, reps = 8),
                set(id = 3, exerciseId = "plank", name = "Plank", isTimed = true, seconds = 30),
                set(id = 4, exerciseId = "pullup", name = "Pull-up", reps = 12),
                set(id = 5, exerciseId = "plank", name = "Plank", isTimed = true, seconds = 45)
            )
        ).toWorkoutSummaryUi()

        assertEquals("Push Day", summary.title)
        assertEquals("Push Pull Legs · ${formatTime(startedAt)} · 1 min", summary.subtitle)
        assertEquals(listOf("Bench Press", "Plank", "Pull-up"), summary.exercises.map { it.name })
        assertEquals(listOf("860 kg", "75 s", "12 reps"), summary.exercises.map { it.volume })
        assertEquals(
            listOf("20 × 10  ·  82.5 × 8", "30s  ·  45s", "12 reps"),
            summary.exercises.map { it.sets }
        )
    }

    @Test
    fun summaryOmitsBlankProgramAndRunningSessionDuration() {
        val startedAt = 2_000L
        val summary = SessionWithSets(
            session = SessionEntity(
                id = 12, workoutId = 4, workoutName = "Mobility", programName = " ",
                startedAt = startedAt, endedAt = null, localDate = "2026-12-25"
            ),
            sets = emptyList()
        ).toWorkoutSummaryUi()

        assertEquals("Mobility", summary.title)
        assertEquals(formatTime(startedAt), summary.subtitle)
        assertTrue(summary.exercises.isEmpty())
    }

    private fun set(
        id: Long,
        exerciseId: String,
        name: String,
        weightKg: Double = 0.0,
        reps: Int = 0,
        seconds: Int = 0,
        isTimed: Boolean = false
    ) = LoggedSetEntity(
        id = id, sessionId = 11, exerciseId = exerciseId, exerciseName = name, isTimed = isTimed,
        setNumber = id.toInt(), weightKg = weightKg, reps = reps, seconds = seconds, completedAt = 1_000L
    )
}
