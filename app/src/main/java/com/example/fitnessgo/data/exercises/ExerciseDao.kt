package com.example.fitnessgo.data.exercises

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExercises(exercises: List<ExerciseEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMuscles(muscles: List<ExerciseMuscleEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertInstructions(instructions: List<ExerciseInstructionEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertImages(images: List<ExerciseImageEntity>)

    @Query("SELECT COUNT(*) FROM exercises WHERE id = :exerciseId")
    suspend fun countExercise(exerciseId: String): Int

    @Query("DELETE FROM exercise_images WHERE exerciseId = :exerciseId")
    suspend fun deleteImagesFor(exerciseId: String)

    @Query("DELETE FROM exercise_instructions WHERE exerciseId = :exerciseId")
    suspend fun deleteInstructionsFor(exerciseId: String)

    @Query("DELETE FROM exercise_muscles WHERE exerciseId = :exerciseId")
    suspend fun deleteMusclesFor(exerciseId: String)

    @Query("DELETE FROM exercises WHERE id = :exerciseId")
    suspend fun deleteExercise(exerciseId: String)

    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun count(): Int

    @Query(
        """
        SELECT e.id, e.name, e.level, e.equipment, e.force,
               (SELECT i.path FROM exercise_images i
                 WHERE i.exerciseId = e.id AND i.position = 0 LIMIT 1) AS thumbPath
        FROM exercises e
        WHERE (:query IS NULL OR e.name LIKE '%' || :query || '%')
          AND (:level IS NULL OR e.level = :level)
          AND (:equipment IS NULL OR e.equipment = :equipment)
          AND (:muscle IS NULL OR e.id IN
                (SELECT m.exerciseId FROM exercise_muscles m WHERE m.muscle = :muscle))
        ORDER BY e.name
        """
    )
    fun search(
        query: String?,
        level: String?,
        equipment: String?,
        muscle: String?
    ): Flow<List<ExerciseListItem>>

    @Transaction
    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun getDetails(id: String): ExerciseWithDetails?

    @Query("SELECT DISTINCT level FROM exercises ORDER BY level")
    suspend fun levels(): List<String>

    @Query("SELECT DISTINCT equipment FROM exercises WHERE equipment IS NOT NULL ORDER BY equipment")
    suspend fun equipmentTypes(): List<String>

    @Query("SELECT DISTINCT muscle FROM exercise_muscles ORDER BY muscle")
    suspend fun muscles(): List<String>
}
