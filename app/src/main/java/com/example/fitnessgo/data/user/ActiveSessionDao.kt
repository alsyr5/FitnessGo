package com.example.fitnessgo.data.user

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ActiveSessionDao {
    @Transaction
    @Query("SELECT * FROM active_session WHERE id = 1")
    fun observeActive(): Flow<ActiveSessionWithExercises?>

    @Transaction
    @Query("SELECT * FROM active_session WHERE id = 1")
    suspend fun getActive(): ActiveSessionWithExercises?

    @Query("SELECT * FROM active_session WHERE id = 1")
    suspend fun getSession(): ActiveSessionEntity?

    @Query("SELECT programId FROM current_program_state WHERE id = 1")
    suspend fun getStoredProgramId(): Long?

    @Query("SELECT COUNT(*) FROM current_program_state WHERE id = 1")
    suspend fun currentProgramRowCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: ActiveSessionEntity)

    /** Cascades to active_exercise and active_set. */
    @Query("DELETE FROM active_session")
    suspend fun deleteActiveSession()

    @Insert
    suspend fun insertExercise(exercise: ActiveExerciseEntity): Long

    @Update
    suspend fun updateExercise(exercise: ActiveExerciseEntity)

    @Query("DELETE FROM active_exercise WHERE id = :id")
    suspend fun deleteExercise(id: Long)

    @Query("SELECT * FROM active_exercise WHERE id = :id")
    suspend fun getExercise(id: Long): ActiveExerciseEntity?

    @Query("SELECT * FROM active_exercise WHERE sessionId = :sessionId ORDER BY position, id")
    suspend fun getExercises(sessionId: Int): List<ActiveExerciseEntity>

    @Query("SELECT * FROM active_set WHERE id = :id")
    suspend fun getSet(id: Long): ActiveSetEntity?

    @Query("SELECT * FROM active_set WHERE activeExerciseId = :activeExerciseId ORDER BY position, id")
    suspend fun getSets(activeExerciseId: Long): List<ActiveSetEntity>

    @Query("SELECT COUNT(*) FROM active_set WHERE activeExerciseId = :activeExerciseId")
    suspend fun countSets(activeExerciseId: Long): Int

    @Insert
    suspend fun insertSet(set: ActiveSetEntity): Long

    @Insert
    suspend fun insertSets(sets: List<ActiveSetEntity>)

    @Query("DELETE FROM active_set WHERE id = :id")
    suspend fun deleteSet(id: Long)

    @Query("UPDATE active_set SET actualValue = :value WHERE id = :id")
    suspend fun updateActualValue(id: Long, value: Int?)

    @Query("UPDATE active_set SET actualWeightKg = :kg WHERE id = :id")
    suspend fun updateActualWeight(id: Long, kg: Double?)

    /**
     * The stored current program, resolved against the program table so a deleted program reads
     * as "no current program" instead of a dangling id. Null when the state row is missing too.
     */
    @Query(
        "SELECT c.programId FROM current_program_state c " +
        "INNER JOIN program p ON p.id = c.programId WHERE c.id = 1"
    )
    fun observeCurrentProgramId(): Flow<Long?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCurrentProgram(state: CurrentProgramStateEntity)
}
