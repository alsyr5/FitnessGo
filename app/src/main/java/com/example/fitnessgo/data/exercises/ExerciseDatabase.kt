package com.example.fitnessgo.data.exercises

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** Must match the schema generated into the bundled asset and every published update. */
const val EXERCISE_SCHEMA_VERSION = 1

@Database(
    entities = [
        ExerciseEntity::class,
        ExerciseMuscleEntity::class,
        ExerciseInstructionEntity::class,
        ExerciseImageEntity::class
    ],
    version = EXERCISE_SCHEMA_VERSION,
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
