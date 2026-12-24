package com.example.fitnessgo.data.user

import androidx.room.Embedded
import androidx.room.Relation

data class WorkoutExerciseWithSets(
    @Embedded val exercise: WorkoutExerciseEntity,
    @Relation(parentColumn = "id", entityColumn = "workoutExerciseId")
    val sets: List<WorkoutSetEntity>
)

data class WorkoutWithExercises(
    @Embedded val workout: WorkoutEntity,
    @Relation(entity = WorkoutExerciseEntity::class, parentColumn = "id", entityColumn = "workoutId")
    val exercises: List<WorkoutExerciseWithSets>
)

data class SessionWithSets(
    @Embedded val session: SessionEntity,
    @Relation(parentColumn = "id", entityColumn = "sessionId")
    val sets: List<LoggedSetEntity>
)

data class ProgramSummary(val id: Long, val name: String, val workoutCount: Int)

data class LoggedExercise(
    val exerciseId: String,
    val exerciseName: String,
    val isTimed: Boolean,
    val sessionCount: Int
)

data class ExerciseProgressPoint(
    val sessionId: Long,
    val date: String,
    val volume: Double,
    val maxWeight: Double,
    val totalSeconds: Int
)

data class PeriodSummary(val workouts: Int, val volume: Double)