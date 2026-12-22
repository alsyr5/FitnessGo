package com.example.fitnessgo

import android.app.Application
import android.content.Context
import com.example.fitnessgo.data.LibraryHolder
import com.example.fitnessgo.repository.RoomExerciseRepository
import com.example.fitnessgo.repository.ExerciseRepository

class FitnessGoApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(applicationContext)
    }
}

class AppContainer(context: Context) {
    val libraryHolder = LibraryHolder(context)
    val exerciseRepository: ExerciseRepository = RoomExerciseRepository(libraryHolder)
}