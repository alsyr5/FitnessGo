package com.example.fitnessgo.debug

import com.example.fitnessgo.data.user.LoggedSetEntity
import com.example.fitnessgo.data.user.SessionDao
import com.example.fitnessgo.data.user.SessionEntity
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

object DemoData {
    private class Move(val id: String, val name: String, val base: Double, val timed: Boolean = false)

    private val days = listOf(
        "Push Day" to listOf(
            Move("Barbell_Bench_Press_-_Medium_Grip", "Barbell Bench Press - Medium Grip", 60.0),
            Move("Dumbbell_Shoulder_Press", "Dumbbell Shoulder Press", 20.0)
        ),
        "Pull Day" to listOf(
            Move("Bent_Over_Barbell_Row", "Bent Over Barbell Row", 50.0),
            Move("Pullups", "Pullups", 0.0),
            Move("Plank", "Plank", 0.0, timed = true)
        ),
        "Leg Day" to listOf(
            Move("Barbell_Squat", "Barbell Squat", 80.0),
            Move("Barbell_Deadlift", "Barbell Deadlift", 100.0)
        )
    )

    suspend fun seed(dao: SessionDao) {
        val zone = ZoneId.systemDefault()
        (44 downTo 0 step 3).forEachIndexed { i, daysAgo ->
            val (workoutName, moves) = days[i % 3]
            val progress = i / 3
            val date = LocalDate.now().minusDays(daysAgo.toLong())
            val start = date.atTime(18, 0).atZone(zone).toInstant().toEpochMilli()
            val sessionId = dao.insertSession(
                SessionEntity(
                    workoutId = null, workoutName = workoutName, programName = "Demo program",
                    startedAt = start, endedAt = start + 55 * 60_000L, localDate = date.toString(),
                    syncId = UUID.randomUUID().toString(), isDemo = true
                )
            )
            var clock = start
            for (move in moves) {
                val reps = listOf(10, 8, 8)
                for (n in 1..3) {
                    clock += 3 * 60_000L
                    dao.insertSet(
                        LoggedSetEntity(
                            sessionId = sessionId, exerciseId = move.id, exerciseName = move.name,
                            isTimed = move.timed, setNumber = n,
                            weightKg = if (move.timed) 0.0 else move.base + 2.5 * progress,
                            reps = if (move.timed) 0 else reps[n - 1],
                            seconds = if (move.timed) 30 + 5 * progress else 0,
                            completedAt = clock
                        )
                    )
                }
            }
        }
    }

    suspend fun clear(dao: SessionDao) = dao.deleteDemoSessions()
}
