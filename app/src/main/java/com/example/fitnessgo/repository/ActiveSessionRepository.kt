package com.example.fitnessgo.repository

import com.example.fitnessgo.data.user.ActiveSessionWithExercises
import kotlinx.coroutines.flow.Flow

/** One entry of the final exercise-order snapshot offered after a successful Complete. */
data class TemplateExerciseItem(
    val exerciseId: String,
    val name: String,
    val isTimed: Boolean
)

data class TemplateOffer(
    val workoutId: Long,
    val exercises: List<TemplateExerciseItem>
)

data class CompleteOutcome(
    val sessionId: Long,
    val templateChanged: Boolean,
    val offer: TemplateOffer
)

/**
 * Persistent running-session copy. Every mutation is scoped to the active rows; the only
 * method that ever writes template tables is [applyExerciseListToTemplate].
 */
interface ActiveSessionRepository {
    fun observeActive(): Flow<ActiveSessionWithExercises?>
    fun observeCurrentProgramId(): Flow<Long?>

    suspend fun start(workoutId: Long, programId: Long, now: Long, localDate: String): Boolean
    suspend fun setActualValue(setId: Long, value: Int?)
    suspend fun setActualWeight(setId: Long, kg: Double?)
    suspend fun addSet(activeExerciseId: Long)
    suspend fun removeSet(setId: Long)
    suspend fun moveExercise(activeExerciseId: Long, direction: Int)
    suspend fun removeExercise(activeExerciseId: Long)
    suspend fun addExercises(items: List<NewExercise>)
    suspend fun cancel()
    suspend fun complete(now: Long): CompleteOutcome?
    suspend fun applyExerciseListToTemplate(offer: TemplateOffer)
    suspend fun setCurrentProgram(programId: Long?)
}
