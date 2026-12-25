package com.example.fitnessgo.repository

import androidx.room.withTransaction
import com.example.fitnessgo.data.user.UserDatabase
import com.example.fitnessgo.data.user.WorkoutExerciseEntity
import com.example.fitnessgo.data.user.WorkoutExerciseWithSets
import com.example.fitnessgo.data.user.WorkoutSetEntity
import com.example.fitnessgo.sync.SyncTracker
import kotlinx.coroutines.flow.map
import java.util.UUID

private const val DEFAULT_SETS = 3
private const val DEFAULT_REPS = 10
private const val DEFAULT_SECONDS = 30

class RoomWorkoutRepository(private val database: UserDatabase) : WorkoutRepository {
    private val dao = database.programDao()
    private val sync = SyncTracker(database.syncDao())

    override fun observeWorkout(workoutId: Long) =
        dao.observeWorkoutWithExercises(workoutId).map { w ->
            w?.copy(
                exercises = w.exercises
                    .map { e -> e.copy(sets = e.sets.sortedBy { it.setNumber }) }
                    .sortedBy { it.exercise.position }
            )
        }

    override fun observeWorkoutExercise(id: Long) =
        dao.observeWorkoutExercise(id).map { e -> e?.copy(sets = e.sets.sortedBy { it.setNumber }) }

    override fun observeExerciseIds(workoutId: Long) =
        dao.observeExerciseIds(workoutId).map { it.toSet() }

    override suspend fun addExercises(workoutId: Long, items: List<NewExercise>) {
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

    override suspend fun addSet(exercise: WorkoutExerciseWithSets) {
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

    override suspend fun setTarget(setId: Long, value: Int) {
        database.withTransaction {
            val programId = dao.programIdForWorkoutSet(setId)
            dao.updateSetTarget(setId, value.coerceIn(1, 999))
            markProgram(programId)
        }
    }

    override suspend fun setWeight(setId: Long, kg: Double) {
        database.withTransaction {
            val programId = dao.programIdForWorkoutSet(setId)
            dao.updateSetWeight(setId, kg.coerceIn(0.0, 999.0))
            markProgram(programId)
        }
    }

    override suspend fun removeSet(set: WorkoutSetEntity) {
        database.withTransaction {
            val programId = dao.programIdForWorkoutSet(set.id)
            dao.deleteWorkoutSet(set)
            markProgram(programId)
        }
    }

    override suspend fun swap(a: WorkoutExerciseEntity, b: WorkoutExerciseEntity) {
        database.withTransaction {
            val programId = dao.programIdForWorkoutExercise(a.id)
            dao.updateWorkoutExercise(a.copy(position = b.position))
            dao.updateWorkoutExercise(b.copy(position = a.position))
            markProgram(programId)
        }
    }

    override suspend fun removeExercise(item: WorkoutExerciseEntity) {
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
