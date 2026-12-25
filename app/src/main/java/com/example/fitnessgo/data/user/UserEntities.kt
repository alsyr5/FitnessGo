package com.example.fitnessgo.data.user

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "program", indices = [Index(value = ["syncId"], unique = true)])
data class ProgramEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(defaultValue = "''") val syncId: String = ""
)

@Entity(
    tableName = "workout",
    foreignKeys = [ForeignKey(
        entity = ProgramEntity::class,
        parentColumns = ["id"],
        childColumns = ["programId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("programId"), Index(value = ["syncId"], unique = true)]
)
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val programId: Long,
    val name: String,
    val position: Int,
    @ColumnInfo(defaultValue = "''") val syncId: String = ""
)

@Entity(
    tableName = "workout_exercise",
    foreignKeys = [ForeignKey(
        entity = WorkoutEntity::class, parentColumns = ["id"],
        childColumns = ["workoutId"], onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("workoutId")]
)
data class WorkoutExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val exerciseId: String,
    val exerciseName: String,
    val isTimed: Boolean,
    val position: Int
)

@Entity(
    tableName = "workout_set",
    foreignKeys = [ForeignKey(
        entity = WorkoutExerciseEntity::class, parentColumns = ["id"],
        childColumns = ["workoutExerciseId"], onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("workoutExerciseId")]
)
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutExerciseId: Long,
    val setNumber: Int,
    val target: Int,
    val targetWeightKg: Double = 0.0
)

@Entity(tableName = "session", indices = [Index(value = ["syncId"], unique = true)])
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long?,
    val workoutName: String,
    val programName: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val localDate: String,
    @ColumnInfo(defaultValue = "''") val syncId: String = "",
    @ColumnInfo(defaultValue = "0") val isDemo: Boolean = false
)

@Entity(
    tableName = "logged_set",
    foreignKeys = [ForeignKey(
        entity = SessionEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("sessionId"), Index("exerciseId")]
)
data class LoggedSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long,
    val exerciseId: String,
    val exerciseName: String,
    val isTimed: Boolean,
    val setNumber: Int,
    val weightKg: Double = 0.0,
    val reps: Int = 0,
    val seconds: Int = 0,
    val completedAt: Long
)

@Entity(tableName = "user_profile")
data class UserProfileEntity(
    @PrimaryKey val id: Int = 1,
    val heightCm: Double? = null,
    val weightKg: Double? = null
)
