package com.example.fitnessgo.data.user

import android.R.attr.version
import androidx.room.Database
import androidx.room.RoomDatabase

@Database (
    entities = [
        ProgramEntity::class, WorkoutEntity::class, WorkoutExerciseEntity::class,
        SessionEntity::class, LoggedSetEntity::class, UserProfileEntity::class,
        WorkoutSetEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class UserDatabase : RoomDatabase() {
    abstract fun programDao(): ProgramDao
    abstract fun sessionDao(): SessionDao
    abstract fun profileDao(): ProfileDao
}