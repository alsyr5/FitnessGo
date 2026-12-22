package com.example.fitnessgo.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ExerciseEntity::class,
        ExerciseMuscleEntity::class,
        ExerciseInstructionEntity::class,
        ExerciseImageEntity::class
    ],
    version = 1,
    exportSchema = true
)
abstract class LibraryDatabase : RoomDatabase() {

    abstract fun exerciseDao(): ExerciseDao

    companion object {
        @Volatile
        private var instance: LibraryDatabase? = null

        fun getInstance(context: Context): LibraryDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    LibraryDatabase::class.java,
                    "fitnessgo.db"
                )
                    .createFromAsset("databases/fitnessgo.db")
                    .build().also { instance = it }
            }
    }
}