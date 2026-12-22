package com.example.fitnessgo.data

import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class LibraryHolder(private val context: Context) {
    private val current = MutableStateFlow(openBundled())

    val dao: Flow<ExerciseDao> = current.map { it.exerciseDao() }

    private fun openBundled(): LibraryDatabase =
        Room.databaseBuilder(context, LibraryDatabase::class.java, "library_v1.db")
            .createFromAsset("databbase/fitnessgo.db")
            .build()
}