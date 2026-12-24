package com.example.fitnessgo.repository

import com.example.fitnessgo.data.user.*
import kotlinx.coroutines.flow.map

private const val DEFAULT_SETS = 3
private const val DEFAULT_REPS = 10
private const val DEFAULT_SECONDS = 30

class RoomWorkoutRepository(private val dao: ProgramDao) : WorkoutRepository {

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
    }

    override suspend fun addSet(exercise: WorkoutExerciseWithSets) {
        val last = exercise.sets.lastOrNull()
        dao.insertWorkoutSet(
            WorkoutSetEntity(
                workoutExerciseId = exercise.exercise.id,
                setNumber = (last?.setNumber ?: 0) + 1,
                target = last?.target ?: if (exercise.exercise.isTimed) DEFAULT_SECONDS else DEFAULT_REPS,
                targetWeightKg = last?.targetWeightKg ?: 0.0
            )
        )
    }

    override suspend fun setTarget(setId: Long, value: Int) = dao.updateSetTarget(setId, value.coerceIn(1, 999))
    override suspend fun setWeight(setId: Long, kg: Double) = dao.updateSetWeight(setId, kg.coerceIn(0.0, 999.0))
    override suspend fun removeSet(set: WorkoutSetEntity) = dao.deleteWorkoutSet(set)

    override suspend fun swap(a: WorkoutExerciseEntity, b: WorkoutExerciseEntity) {
        dao.updateWorkoutExercise(a.copy(position = b.position))
        dao.updateWorkoutExercise(b.copy(position = a.position))
    }

    override suspend fun removeExercise(item: WorkoutExerciseEntity) = dao.deleteWorkoutExercise(item)
}