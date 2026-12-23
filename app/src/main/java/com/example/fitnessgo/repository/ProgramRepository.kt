package com.example.fitnessgo.repository

import com.example.fitnessgo.data.user.ProgramEntity
import com.example.fitnessgo.data.user.ProgramSummary
import com.example.fitnessgo.data.user.WorkoutEntity
import kotlinx.coroutines.flow.Flow

interface ProgramRepository {
    fun observePrograms(): Flow<List<ProgramSummary>>
    suspend fun getProgram(id: Long): ProgramEntity?
    suspend fun createProgram(name: String): Long
    suspend fun renameProgram(id: Long, name: String)
    suspend fun deleteProgram(id: Long)

    fun observeWorkouts(programId: Long): Flow<List<WorkoutEntity>>
    suspend fun addWorkout(programId: Long, name: String): Long
    suspend fun renameWorkout(workout: WorkoutEntity, name: String)
    suspend fun deleteWorkout(workout: WorkoutEntity)
}