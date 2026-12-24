package com.example.fitnessgo.data.user

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Version 1 -> 2: adds the four running-session tables only. Existing programs, workouts,
 * templates and finished history are left untouched. The SQL mirrors the exported schema 2.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `active_session` (" +
                "`id` INTEGER NOT NULL, " +
                "`programId` INTEGER NOT NULL, " +
                "`programName` TEXT NOT NULL, " +
                "`workoutId` INTEGER NOT NULL, " +
                "`workoutName` TEXT NOT NULL, " +
                "`startedAt` INTEGER NOT NULL, " +
                "`localDate` TEXT NOT NULL, " +
                "`baselineExerciseIds` TEXT NOT NULL, " +
                "PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `active_exercise` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`sessionId` INTEGER NOT NULL, " +
                "`exerciseId` TEXT NOT NULL, " +
                "`exerciseName` TEXT NOT NULL, " +
                "`isTimed` INTEGER NOT NULL, " +
                "`position` INTEGER NOT NULL, " +
                "FOREIGN KEY(`sessionId`) REFERENCES `active_session`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_active_exercise_sessionId` " +
                "ON `active_exercise` (`sessionId`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `active_set` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`activeExerciseId` INTEGER NOT NULL, " +
                "`position` INTEGER NOT NULL, " +
                "`plannedTarget` INTEGER NOT NULL, " +
                "`plannedWeightKg` REAL NOT NULL, " +
                "`actualValue` INTEGER, " +
                "`actualWeightKg` REAL, " +
                "FOREIGN KEY(`activeExerciseId`) REFERENCES `active_exercise`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_active_set_activeExerciseId` " +
                "ON `active_set` (`activeExerciseId`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `current_program_state` (" +
                "`id` INTEGER NOT NULL, " +
                "`programId` INTEGER, " +
                "PRIMARY KEY(`id`))"
        )
    }
}
