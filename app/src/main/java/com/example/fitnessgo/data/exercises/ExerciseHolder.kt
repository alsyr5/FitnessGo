package com.example.fitnessgo.data.exercises

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

private const val BUNDLED_ASSET = "databases/fitnessgo.db"
private const val BUNDLED_NAME = "exercises_v1.db"
class ExerciseHolder(private val context: Context) {
    private val current = MutableStateFlow(openBundled())

    val dao: Flow<ExerciseDao> = current.map { it.exerciseDao() }

    private fun openBundled(): ExerciseDatabase =
        Room.databaseBuilder(context, ExerciseDatabase::class.java, BUNDLED_NAME)
            .createFromAsset(BUNDLED_ASSET)
            .build()
}