package com.example.fitnessgo.data.user

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ProgramDao {
    @Query(
        "SELECT p.id AS id, p.name AS name, COUNT(w.id) AS workoutCount " +
        "FROM program p LEFT JOIN workout w ON w.programId = p.id " +
        "Group By p.id ORDER BY p.id DESC"
    )
    fun observePrograms(): Flow<List<ProgramSummary>>

    @Insert suspend fun insertProgram(program: ProgramEntity): Long
    @Update suspend fun updateProgram(program: ProgramEntity)
    @Delete suspend fun deleteProgram(program: ProgramEntity)

    @Query("SELECT * FROM program WHERE id = :id")
    suspend fun getProgram(id: Long): ProgramEntity?

    @Query("SELECT * FROM workout WHERE programId = :programId ORDER BY position")
    fun observeWorkouts(programId: Long): Flow<List<WorkoutEntity>>

    @Query("SELECT COALESCE(MAX(position), -1) +1 FROM workout WHERE programId = :programId")
    suspend fun nextWorkoutPosition(programId: Long): Int

    @Insert suspend fun insertWorkout(workout: WorkoutEntity): Long
    @Update suspend fun updateWorkout(workout: WorkoutEntity)
    @Delete suspend fun deleteWorkout(workout: WorkoutEntity)

    @Transaction
    @Query("SELECT * FROM workout WHERE id = :workoutId")
    fun observeWorkoutWithExercises(workoutId: Long): Flow<WorkoutWithExercises?>

    @Transaction
    @Query("SELECT * FROM workout WHERE id = :workoutId")
    suspend fun getWorkoutWithExercises(workoutId: Long): WorkoutWithExercises?

    @Query("SELECT COALESCE(MAX(position), -1) +1 FROM workout_exercise WHERE workoutId = :workoutId")
    suspend fun nextWorkoutExercisePosition(workoutId: Long): Int

    @Insert suspend fun insertWorkoutExercise(item: WorkoutExerciseEntity): Long
    @Update suspend fun updateWorkoutExercise(item: WorkoutExerciseEntity)
    @Delete suspend fun deleteWorkoutExercise(item: WorkoutExerciseEntity)

    @Insert suspend fun insertWorkoutSet(set: WorkoutSetEntity): Long
    @Insert suspend fun insertWorkoutSets(sets: List<WorkoutSetEntity>)
    @Update suspend fun updateWorkoutSet(set: WorkoutSetEntity)
    @Delete suspend fun deleteWorkoutSet(set: WorkoutSetEntity)

    @Query("SELECT exerciseId FROM workout_exercise WHERE workoutId = :workoutId")
    fun observeExerciseIds(workoutId: Long): Flow<List<String>>

    @Query("UPDATE workout_set SET target = :target WHERE id = :id")
    suspend fun updateSetTarget(id: Long, target: Int)

    @Query("UPDATE workout_set SET targetWeightKg = :kg WHERE id = :id")
    suspend fun updateSetWeight(id: Long, kg: Double)

    @Transaction
    @Query("SELECT * FROM workout_exercise WHERE id = :id")
    fun observeWorkoutExercise(id: Long): Flow<WorkoutExerciseWithSets?>
}

@Dao
interface SessionDao {
    @Insert suspend fun insertSession(session: SessionEntity): Long

    @Query("UPDATE session SET endedAt = :endedAt WHERE id = :sessionId")
    suspend fun finishSession(sessionId: Long, endedAt: Long)

    @Insert suspend fun insertSet(set: LoggedSetEntity): Long
    @Update suspend fun updateSet(set: LoggedSetEntity)
    @Delete suspend fun deleteSet(set: LoggedSetEntity)

    @Query("SELECT * FROM logged_set WHERE exerciseId = :exerciseId ORDER BY completedAt DESC LIMIT 1")
    suspend fun lastSetFor(exerciseId: String): LoggedSetEntity?

    @Transaction
    @Query("SELECT * FROM session WHERE id = :sessionId")
    fun observeSession(sessionId: Long): Flow<SessionWithSets?>

    @Query(
        "SELECT DISTINCT s.localDate FROM session s " +
        "JOIN logged_set l ON l.sessionId = s.id " +
        "WHERE s.localDate BETWEEN :from AND :to"
    )
    fun observeWorkoutDates(from: String, to: String): Flow<List<String>>

    @Transaction
    @Query("SELECT * FROM session WHERE localDate = :date ORDER BY startedAt")
    fun observeSessionsOn(date: String): Flow<List<SessionWithSets>>

    @Query(
        "SELECT COUNT(DISTINCT s.id) AS workouts, COALESCE(SUM(l.weightKg * l.reps), 0) AS volume " +
        "FROM session s JOIN logged_set l ON l.sessionId = s.id " +
        "WHERE s.localDate BETWEEN :from AND :to"
    )
    fun observeSummary(from: String, to: String): Flow<PeriodSummary>

    @Query(
        "SELECT exerciseId AS exerciseId, MAX(exerciseName) AS exerciseName, " +
        "MAX(isTimed) AS isTimed, COUNT(DISTINCT sessionId) AS sessionCount " +
        "FROM logged_set GROUP BY exerciseId ORDER BY MAX(completedAt) DESC"
    )
    fun observeLoggedExercises(): Flow<List<LoggedExercise>>

    @Query(
        "SELECT s.id AS sessionId, s.localDate AS date, " +
        "SUM(l.weightKg * l.reps) AS volume, MAX(l.weightKg) AS maxWeight, SUM(l.seconds) AS totalSeconds " +
        "FROM logged_set l JOIN session s ON s.id = l.sessionId " +
        "WHERE l.exerciseId = :exerciseId AND s.localdate >= :fromDate " +
        "GROUP BY s.id ORDER BY s.startedAt"
    )
    fun observeProgress(exerciseId: String, fromDate: String): Flow<List<ExerciseProgressPoint>>

    @Query("DELETE FROM session")
    suspend fun deleteAllSessions()
}

@Dao
interface ProfileDao {
    @Query("SELECT * FROM user_profile WHERE id = 1")
    fun observeProfile(): Flow<UserProfileEntity?>

    @Upsert suspend fun save(profile: UserProfileEntity)
}