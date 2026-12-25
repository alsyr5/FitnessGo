package com.example.fitnessgo.repository

import androidx.room.withTransaction
import com.example.fitnessgo.data.user.*
import com.example.fitnessgo.sync.SyncTracker
import kotlinx.coroutines.flow.map

private const val DEFAULT_SETS = 3
private const val DEFAULT_REPS = 10
private const val DEFAULT_SECONDS = 30

data class NewExercise(val exerciseId: String, val name: String, val isTimed: Boolean)

class WorkoutRepository(private val database: UserDatabase) {
    private val dao = database.programDao()
    private val sync = SyncTracker(database.syncDao())

    fun observeWorkout(workoutId: Long) =
        dao.observeWorkoutWithExercises(workoutId).map { workout ->
            workout?.copy(
                exercises = workout.exercises
                    .map { exercise -> exercise.copy(sets = exercise.sets.sortedBy { it.setNumber }) }
                    .sortedBy { it.exercise.position }
            )
        }

    fun observeWorkoutExercise(id: Long) =
        dao.observeWorkoutExercise(id).map { exercise ->
            exercise?.copy(sets = exercise.sets.sortedBy { it.setNumber })
        }

    fun observeExerciseIds(workoutId: Long) =
        dao.observeExerciseIds(workoutId).map { it.toSet() }

    suspend fun addExercises(workoutId: Long, items: List<NewExercise>) {
        if (items.isEmpty()) return
        database.withTransaction {
            val programId = dao.programIdForWorkout(workoutId)
            var position = dao.nextWorkoutExercisePosition(workoutId)
            for (item in items) {
                val id = dao.insertWorkoutExercise(
                    WorkoutExerciseEntity(
                        workoutId = workoutId, exerciseId = item.exerciseId,
                        exerciseName = item.name, isTimed = item.isTimed, position = position++
                    )
                )
                val target = if (item.isTimed) DEFAULT_SECONDS else DEFAULT_REPS
                dao.insertWorkoutSets((1..DEFAULT_SETS).map {
                    WorkoutSetEntity(workoutExerciseId = id, setNumber = it, target = target)
                })
            }
            markProgram(programId)
        }
    }

    suspend fun addSet(exercise: WorkoutExerciseWithSets) {
        database.withTransaction {
            val programId = dao.programIdForWorkoutExercise(exercise.exercise.id)
            val last = exercise.sets.lastOrNull()
            dao.insertWorkoutSet(
                WorkoutSetEntity(
                    workoutExerciseId = exercise.exercise.id,
                    setNumber = (last?.setNumber ?: 0) + 1,
                    target = last?.target ?: if (exercise.exercise.isTimed) DEFAULT_SECONDS else DEFAULT_REPS,
                    targetWeightKg = last?.targetWeightKg ?: 0.0
                )
            )
            markProgram(programId)
        }
    }

    suspend fun setTarget(setId: Long, value: Int) {
        database.withTransaction {
            val programId = dao.programIdForWorkoutSet(setId)
            dao.updateSetTarget(setId, value.coerceIn(1, 999))
            markProgram(programId)
        }
    }

    suspend fun setWeight(setId: Long, kg: Double) {
        database.withTransaction {
            val programId = dao.programIdForWorkoutSet(setId)
            dao.updateSetWeight(setId, kg.coerceIn(0.0, 999.0))
            markProgram(programId)
        }
    }

    suspend fun removeSet(set: WorkoutSetEntity) {
        database.withTransaction {
            val programId = dao.programIdForWorkoutSet(set.id)
            dao.deleteWorkoutSet(set)
            markProgram(programId)
        }
    }

    suspend fun swap(a: WorkoutExerciseEntity, b: WorkoutExerciseEntity) {
        database.withTransaction {
            val programId = dao.programIdForWorkoutExercise(a.id)
            dao.updateWorkoutExercise(a.copy(position = b.position))
            dao.updateWorkoutExercise(b.copy(position = a.position))
            markProgram(programId)
        }
    }

    suspend fun removeExercise(item: WorkoutExerciseEntity) {
        database.withTransaction {
            val programId = dao.programIdForWorkoutExercise(item.id)
            dao.deleteWorkoutExercise(item)
            markProgram(programId)
        }
    }

    private suspend fun markProgram(programId: Long?) {
        programId ?: return
        val program = dao.getProgram(programId) ?: return
        sync.markDirty(SyncTracker.program(program.syncId), program.id, program.syncId)
    }
}
