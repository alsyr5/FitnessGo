package com.example.fitnessgo.data.exercises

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
abstract class ExerciseDatabase : RoomDatabase() {

    abstract fun exerciseDao(): ExerciseDao

    companion object {
        @Volatile
        private var instance: ExerciseDatabase? = null

        fun getInstance(context: Context): ExerciseDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ExerciseDatabase::class.java,
                    "fitnessgo.db"
                )
                    .createFromAsset("databases/fitnessgo.db")
                    .build().also { instance = it }
            }
    }
}