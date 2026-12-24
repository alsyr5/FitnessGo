package com.example.fitnessgo.data.user

import androidx.room.Database
import androidx.room.RoomDatabase

@Database (
    entities = [
        ProgramEntity::class, WorkoutEntity::class, WorkoutExerciseEntity::class,
        SessionEntity::class, LoggedSetEntity::class, UserProfileEntity::class,
        WorkoutSetEntity::class,
        ActiveSessionEntity::class, ActiveExerciseEntity::class, ActiveSetEntity::class,
        CurrentProgramStateEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class UserDatabase : RoomDatabase() {
    abstract fun programDao(): ProgramDao
    abstract fun sessionDao(): SessionDao
    abstract fun profileDao(): ProfileDao
    abstract fun activeSessionDao(): ActiveSessionDao
}
