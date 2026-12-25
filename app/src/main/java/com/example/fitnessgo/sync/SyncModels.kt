package com.example.fitnessgo.sync

const val SYNC_SCHEMA_VERSION = 1

sealed class SyncException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    class UnsupportedVersion(val version: Int) : SyncException("This account uses a newer sync format (v$version). Update FitnessGO to continue syncing.")
    class MalformedDocument(message: String) : SyncException(message)
    class Failed(message: String, cause: Throwable? = null) : SyncException(message, cause)
}

data class ProgramDocument(
    val name: String,
    val workouts: List<WorkoutDocument>,
    val schemaVersion: Int = SYNC_SCHEMA_VERSION
)

data class WorkoutDocument(
    val syncId: String,
    val name: String,
    val position: Int,
    val exercises: List<WorkoutExerciseDocument>
)

data class WorkoutExerciseDocument(
    val exerciseId: String,
    val exerciseName: String,
    val isTimed: Boolean,
    val position: Int,
    val sets: List<WorkoutSetDocument>
)

data class WorkoutSetDocument(
    val setNumber: Int,
    val target: Int,
    val targetWeightKg: Double
)

data class HistoryDocument(
    val runId: String,
    val workoutName: String,
    val programName: String,
    val startedAt: Long,
    val endedAt: Long?,
    val localDate: String,
    val sets: List<LoggedSetDocument>,
    val schemaVersion: Int = SYNC_SCHEMA_VERSION
)

data class LoggedSetDocument(
    val exerciseId: String,
    val exerciseName: String,
    val isTimed: Boolean,
    val setNumber: Int,
    val weightKg: Double,
    val reps: Int,
    val seconds: Int,
    val completedAt: Long
)

data class ProfileDocument(
    val heightCm: Double?,
    val weightKg: Double?,
    val schemaVersion: Int = SYNC_SCHEMA_VERSION
)

data class CurrentProgramDocument(
    val programSyncId: String?,
    val schemaVersion: Int = SYNC_SCHEMA_VERSION
)

data class ActiveWorkoutDocument(
    val runId: String,
    val programSyncId: String?,
    val programName: String,
    val workoutSyncId: String?,
    val workoutName: String,
    val startedAt: Long,
    val localDate: String,
    val baselineExerciseIds: String,
    val exercises: List<ActiveExerciseDocument>,
    val schemaVersion: Int = SYNC_SCHEMA_VERSION
)

data class ActiveExerciseDocument(
    val exerciseId: String,
    val exerciseName: String,
    val isTimed: Boolean,
    val position: Int,
    val sets: List<ActiveSetDocument>
)

data class ActiveSetDocument(
    val position: Int,
    val plannedTarget: Int,
    val plannedWeightKg: Double,
    val actualValue: Int?,
    val actualWeightKg: Double?
)

data class RemoteSnapshot(
    val programs: List<Pair<String, ProgramDocument>>,
    val history: List<Pair<String, HistoryDocument>>,
    val profile: ProfileDocument?,
    val currentProgram: CurrentProgramDocument?,
    val activeWorkout: ActiveWorkoutDocument?
)

sealed interface RemoteWrite {
    val key: String
    val revision: Long

    data class UpsertProgram(
        val syncId: String, val document: ProgramDocument,
        override val key: String, override val revision: Long
    ) : RemoteWrite

    data class DeleteProgram(
        val syncId: String,
        override val key: String, override val revision: Long
    ) : RemoteWrite

    data class UpsertHistory(
        val syncId: String, val document: HistoryDocument,
        override val key: String, override val revision: Long
    ) : RemoteWrite

    data class UpsertProfile(
        val document: ProfileDocument,
        override val key: String, override val revision: Long
    ) : RemoteWrite

    data class UpsertCurrentProgram(
        val document: CurrentProgramDocument,
        override val key: String, override val revision: Long
    ) : RemoteWrite

    data class UpsertActiveWorkout(
        val document: ActiveWorkoutDocument,
        override val key: String, override val revision: Long
    ) : RemoteWrite

    data class DeleteActiveWorkout(
        override val key: String, override val revision: Long
    ) : RemoteWrite
}
