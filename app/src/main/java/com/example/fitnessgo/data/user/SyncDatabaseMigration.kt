package com.example.fitnessgo.data.user

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.UUID

/**
 * Version 2 -> 3: keeps every local id/foreign key, gives syncable roots stable ids, adds
 * sync metadata, and marks legacy temporary demo sessions so they never enter cloud history.
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `program` ADD COLUMN `syncId` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `workout` ADD COLUMN `syncId` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `session` ADD COLUMN `syncId` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `session` ADD COLUMN `isDemo` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `active_session` ADD COLUMN `runId` TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE `active_session` ADD COLUMN `workoutSyncId` TEXT NOT NULL DEFAULT ''")

        backfillIds(db, "program")
        backfillIds(db, "workout")
        backfillIds(db, "session")
        db.execSQL("UPDATE `session` SET `isDemo` = 1 WHERE `workoutId` IS NULL")
        db.execSQL(
            "UPDATE `active_session` SET `runId` = ?, `workoutSyncId` = COALESCE(" +
                "(SELECT `syncId` FROM `workout` WHERE `workout`.`id` = `active_session`.`workoutId`), '') " +
                "WHERE `id` = 1",
            arrayOf<Any>(newSyncId())
        )

        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_program_syncId` ON `program` (`syncId`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_workout_syncId` ON `workout` (`syncId`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_session_syncId` ON `session` (`syncId`)")

        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sync_state` (" +
                "`id` INTEGER NOT NULL, `ownerUid` TEXT, `unresolvedProgramSyncId` TEXT, " +
                "`lastSyncedAt` INTEGER, PRIMARY KEY(`id`))"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sync_record` (" +
                "`key` TEXT NOT NULL, `syncId` TEXT NOT NULL, `localId` INTEGER, " +
                "`revision` INTEGER NOT NULL, `dirty` INTEGER NOT NULL, `deleted` INTEGER NOT NULL, " +
                "`syncedAt` INTEGER, PRIMARY KEY(`key`))"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_sync_record_dirty` ON `sync_record` (`dirty`)")
        db.execSQL(
            "INSERT OR IGNORE INTO `sync_state` (`id`, `ownerUid`, `unresolvedProgramSyncId`, `lastSyncedAt`) " +
                "VALUES (1, NULL, NULL, NULL)"
        )

        // Existing real data is pending until its owner explicitly links this device.
        db.execSQL(
            "INSERT INTO `sync_record` (`key`, `syncId`, `localId`, `revision`, `dirty`, `deleted`, `syncedAt`) " +
                "SELECT 'program:' || `syncId`, `syncId`, `id`, 1, 1, 0, NULL FROM `program`"
        )
        db.execSQL(
            "INSERT INTO `sync_record` (`key`, `syncId`, `localId`, `revision`, `dirty`, `deleted`, `syncedAt`) " +
                "SELECT 'history:' || `syncId`, `syncId`, `id`, 1, 1, 0, NULL FROM `session` WHERE `isDemo` = 0"
        )
        db.execSQL(
            "INSERT INTO `sync_record` (`key`, `syncId`, `localId`, `revision`, `dirty`, `deleted`, `syncedAt`) " +
                "SELECT 'profile', '', 1, 1, 1, 0, NULL FROM `user_profile` WHERE `id` = 1"
        )
        db.execSQL(
            "INSERT INTO `sync_record` (`key`, `syncId`, `localId`, `revision`, `dirty`, `deleted`, `syncedAt`) " +
                "SELECT 'selection', COALESCE(p.`syncId`, ''), c.`programId`, 1, 1, 0, NULL " +
                "FROM `current_program_state` c LEFT JOIN `program` p ON p.`id` = c.`programId` WHERE c.`id` = 1"
        )
        db.execSQL(
            "INSERT INTO `sync_record` (`key`, `syncId`, `localId`, `revision`, `dirty`, `deleted`, `syncedAt`) " +
                "SELECT 'active', `runId`, 1, 1, 1, 0, NULL FROM `active_session` WHERE `id` = 1"
        )
    }
}

private fun backfillIds(db: SupportSQLiteDatabase, table: String) {
    val ids = mutableListOf<Long>()
    db.query("SELECT `id` FROM `$table`").use { cursor ->
        while (cursor.moveToNext()) ids += cursor.getLong(0)
    }
    for (id in ids) {
        db.execSQL("UPDATE `$table` SET `syncId` = ? WHERE `id` = ?", arrayOf<Any>(newSyncId(), id))
    }
}

internal fun newSyncId(): String = UUID.randomUUID().toString()
