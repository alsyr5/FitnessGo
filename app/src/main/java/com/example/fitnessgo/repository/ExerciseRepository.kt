package com.example.fitnessgo.repository

import com.example.fitnessgo.data.exercises.ExerciseHolder
import com.example.fitnessgo.data.exercises.ExerciseListItem
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseRepository(private val library: ExerciseHolder) {
    fun search(query: String, level: String?, equipment: String?, muscle: String?): Flow<List<ExerciseListItem>> =
        library.dao.flatMapLatest { it.search(query, level, equipment, muscle) }

    suspend fun getDetails(id: String) = library.dao.first().getDetails(id)
    suspend fun levels() = library.dao.first().levels()
    suspend fun equipmentTypes() = library.dao.first().equipmentTypes()
    suspend fun muscles() = library.dao.first().muscles()
}
