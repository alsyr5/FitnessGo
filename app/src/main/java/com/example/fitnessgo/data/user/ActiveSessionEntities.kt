package com.example.fitnessgo.data.user

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.ColumnInfo

/**
 * The single (id = 1) running workout copy. Names and ids are snapshots and deliberately have
 * no foreign keys to programs/workouts: editing or deleting a template never breaks a run.
 */
@Entity(tableName = "active_session")
data class ActiveSessionEntity(
    @PrimaryKey val id: Int = 1,
    val programId: Long,
    val programName: String,
    val workoutId: Long,
    val workoutName: String,
    val startedAt: Long,
    val localDate: String,
    val baselineExerciseIds: String,
    @ColumnInfo(defaultValue = "''") val runId: String = "",
    @ColumnInfo(defaultValue = "''") val workoutSyncId: String = ""
)

@Entity(
    tableName = "active_exercise",
    foreignKeys = [ForeignKey(
        entity = ActiveSessionEntity::class,
        parentColumns = ["id"],
        childColumns = ["sessionId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("sessionId")]
)
data class ActiveExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Int = 1,
    val exerciseId: String,
    val exerciseName: String,
    val isTimed: Boolean,
    val position: Int
)

@Entity(
    tableName = "active_set",
    foreignKeys = [ForeignKey(
        entity = ActiveExerciseEntity::class,
        parentColumns = ["id"],
        childColumns = ["activeExerciseId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("activeExerciseId")]
)
data class ActiveSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val activeExerciseId: Long,
    val position: Int,
    val plannedTarget: Int,
    val plannedWeightKg: Double,
    val actualValue: Int? = null,
    val actualWeightKg: Double? = null
)

/** Single (id = 1) row remembering the current program while idle. */
@Entity(tableName = "current_program_state")
data class CurrentProgramStateEntity(
    @PrimaryKey val id: Int = 1,
    val programId: Long? = null
)
