package com.example.fitnessgo.data.user

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Version 3 -> 4: removes sessions created by the retired temporary seeding tool and drops
 * their marker column. Real workout history and its logged sets are preserved.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "DELETE FROM `sync_record` WHERE `key` LIKE 'history:%' AND `localId` IN " +
                "(SELECT `id` FROM `session` WHERE `isDemo` = 1)"
        )
        db.execSQL(
            "DELETE FROM `logged_set` WHERE `sessionId` IN " +
                "(SELECT `id` FROM `session` WHERE `isDemo` = 1)"
        )
        db.execSQL("DELETE FROM `session` WHERE `isDemo` = 1")

        // SQLite versions supported by minSdk do not all support DROP COLUMN, so rebuild both
        // tables. Back up logged sets without constraints, then recreate them after the parent
        // table so foreign keys remain valid whether or not the migration runs with foreign_keys on.
        db.execSQL(
            "CREATE TABLE `logged_set_backup` AS SELECT `id`, `sessionId`, `exerciseId`, " +
                "`exerciseName`, `isTimed`, `setNumber`, `weightKg`, `reps`, `seconds`, `completedAt` " +
                "FROM `logged_set`"
        )
        db.execSQL(
            "CREATE TABLE `session_new` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `workoutId` INTEGER, " +
                "`workoutName` TEXT NOT NULL, `programName` TEXT NOT NULL, `startedAt` INTEGER NOT NULL, " +
                "`endedAt` INTEGER, `localDate` TEXT NOT NULL, `syncId` TEXT NOT NULL DEFAULT '')"
        )
        db.execSQL(
            "INSERT INTO `session_new` (`id`, `workoutId`, `workoutName`, `programName`, `startedAt`, " +
                "`endedAt`, `localDate`, `syncId`) SELECT `id`, `workoutId`, `workoutName`, `programName`, " +
                "`startedAt`, `endedAt`, `localDate`, `syncId` FROM `session`"
        )
        db.execSQL("DROP TABLE `logged_set`")
        db.execSQL("DROP TABLE `session`")
        db.execSQL("ALTER TABLE `session_new` RENAME TO `session`")
        db.execSQL(
            "CREATE TABLE `logged_set` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `sessionId` INTEGER NOT NULL, " +
                "`exerciseId` TEXT NOT NULL, `exerciseName` TEXT NOT NULL, `isTimed` INTEGER NOT NULL, " +
                "`setNumber` INTEGER NOT NULL, `weightKg` REAL NOT NULL, `reps` INTEGER NOT NULL, " +
                "`seconds` INTEGER NOT NULL, `completedAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`sessionId`) REFERENCES `session`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "INSERT INTO `logged_set` (`id`, `sessionId`, `exerciseId`, `exerciseName`, `isTimed`, " +
                "`setNumber`, `weightKg`, `reps`, `seconds`, `completedAt`) SELECT `id`, `sessionId`, " +
                "`exerciseId`, `exerciseName`, `isTimed`, `setNumber`, `weightKg`, `reps`, `seconds`, " +
                "`completedAt` FROM `logged_set_backup`"
        )
        db.execSQL("DROP TABLE `logged_set_backup`")
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_session_syncId` ON `session` (`syncId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_logged_set_sessionId` ON `logged_set` (`sessionId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_logged_set_exerciseId` ON `logged_set` (`exerciseId`)"
        )
    }
}
