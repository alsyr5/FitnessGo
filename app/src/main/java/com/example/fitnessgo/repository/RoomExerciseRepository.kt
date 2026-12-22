package com.example.fitnessgo.repository

import android.R.attr.level
import com.example.fitnessgo.data.*
import com.fitnessgo.repository.ExerciseRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest

@OptIn(ExperimentalCoroutinesApi::class)
class RoomExerciseRepository(private val library: LibraryHolder) : ExerciseRepository {

    override fun search(query: String, level: String?, equipment: String?, muscle: String?): Flow<List<ExerciseListItem>> =
        library.dao.flatMapLatest { it.search(query, level, equipment, muscle)}

    override suspend fun getDetails(id: String) = library.dao.first().getDetails(id)
    override suspend fun levels() = library.dao.first().equipmentTypes()
    override suspend fun equipmentTypes() = library.dao.first().equipmentTypes()
    override suspend fun muscles() = library.dao.first().muscles()
}
