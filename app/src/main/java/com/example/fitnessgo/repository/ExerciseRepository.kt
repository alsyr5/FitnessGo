package com.example.fitnessgo.repository

import com.example.fitnessgo.data.exercises.ExerciseListItem
import com.example.fitnessgo.data.exercises.ExerciseWithDetails
import kotlinx.coroutines.flow.Flow

interface ExerciseRepository {
    fun search(
        query: String,
        level: String?,
        equipment: String?,
        muscle: String?
    ): Flow<List<ExerciseListItem>>

    suspend fun getDetails(id: String): ExerciseWithDetails?

    suspend fun levels(): List<String>
    suspend fun equipmentTypes(): List<String>
    suspend fun muscles(): List<String>
}