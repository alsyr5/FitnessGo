package com.example.fitnessgo.repository

import com.example.fitnessgo.data.user.*
import kotlinx.coroutines.flow.Flow

data class NewExercise(val exerciseId: String, val name: String, val isTimed: Boolean)

interface WorkoutRepository {
    fun observeWorkout(workoutId: Long): Flow<WorkoutWithExercises?>
    fun observeWorkoutExercise(id: Long): Flow<WorkoutExerciseWithSets?>
    fun observeExerciseIds(workoutId: Long): Flow<Set<String>>
    suspend fun addExercises(workoutId: Long, items: List<NewExercise>)
    suspend fun addSet(exercise: WorkoutExerciseWithSets)
    suspend fun setTarget(setId: Long, value: Int)
    suspend fun setWeight(setId: Long, kg: Double)
    suspend fun removeSet(set: WorkoutSetEntity)
    suspend fun swap(a: WorkoutExerciseEntity, b: WorkoutExerciseEntity)
    suspend fun removeExercise(item: WorkoutExerciseEntity)
}