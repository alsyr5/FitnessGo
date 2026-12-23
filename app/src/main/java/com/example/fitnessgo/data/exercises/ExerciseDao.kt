package com.example.fitnessgo.data.exercises

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {

    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun count(): Int

    @Query(
        """
        SELECT e.id, e.name, e.level, e.equipment, e.category,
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