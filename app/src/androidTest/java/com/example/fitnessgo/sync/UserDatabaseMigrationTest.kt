package com.example.fitnessgo.sync

import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.fitnessgo.data.user.MIGRATION_2_3
import com.example.fitnessgo.data.user.MIGRATION_3_4
import com.example.fitnessgo.data.user.UserDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UserDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        UserDatabase::class.java
    )

    @Test
    fun migrate2To3KeepsIdsAndBackfillsSyncMetadata() {
        helper.createDatabase(TEST_DB, 2).apply {
            execSQL("INSERT INTO program (id, name) VALUES (1, 'Strength')")
            execSQL("INSERT INTO workout (id, programId, name, position) VALUES (1, 1, 'Push', 0)")
            execSQL("INSERT INTO workout_exercise (id, workoutId, exerciseId, exerciseName, isTimed, position) VALUES (1, 1, 'Bench', 'Bench Press', 0, 0)")
            execSQL("INSERT INTO workout_set (id, workoutExerciseId, setNumber, target, targetWeightKg) VALUES (1, 1, 1, 10, 60.0)")
            execSQL("INSERT INTO session (id, workoutId, workoutName, programName, startedAt, endedAt, localDate) VALUES (10, 1, 'Push', 'Strength', 100, 200, '2026-12-25')")
            execSQL("INSERT INTO session (id, workoutId, workoutName, programName, startedAt, endedAt, localDate) VALUES (11, NULL, 'Leg Day', 'Demo program', 300, 400, '2026-12-24')")
            execSQL("INSERT INTO logged_set (id, sessionId, exerciseId, exerciseName, isTimed, setNumber, weightKg, reps, seconds, completedAt) VALUES (1, 10, 'Bench', 'Bench Press', 0, 1, 60.0, 8, 0, 200)")
            execSQL("INSERT INTO user_profile (id, heightCm, weightKg) VALUES (1, 180.0, 72.5)")
            execSQL("INSERT INTO active_session (id, programId, programName, workoutId, workoutName, startedAt, localDate, baselineExerciseIds) VALUES (1, 1, 'Strength', 1, 'Push', 500, '2026-12-25', '[\"Bench\"]')")
            execSQL("INSERT INTO active_exercise (id, sessionId, exerciseId, exerciseName, isTimed, position) VALUES (1, 1, 'Bench', 'Bench Press', 0, 0)")
            execSQL("INSERT INTO active_set (id, activeExerciseId, position, plannedTarget, plannedWeightKg, actualValue, actualWeightKg) VALUES (1, 1, 0, 10, 60.0, 8, 62.5)")
            execSQL("INSERT INTO current_program_state (id, programId) VALUES (1, 1)")
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB, 3, true, MIGRATION_2_3)
        val programSyncId = db.string("SELECT syncId FROM program WHERE id = 1")
        val workoutSyncId = db.string("SELECT syncId FROM workout WHERE id = 1")
        val historySyncId = db.string("SELECT syncId FROM session WHERE id = 10")
        val demoSyncId = db.string("SELECT syncId FROM session WHERE id = 11")
        val activeRunId = db.string("SELECT runId FROM active_session WHERE id = 1")

        assertTrue(programSyncId.length == 36)
        assertTrue(workoutSyncId.length == 36)
        assertTrue(historySyncId.length == 36)
        assertTrue(demoSyncId.length == 36)
        assertNotEquals(historySyncId, demoSyncId)
        assertEquals(workoutSyncId, db.string("SELECT workoutSyncId FROM active_session WHERE id = 1"))
        assertEquals(1L, db.long("SELECT programId FROM workout WHERE id = 1"))
        assertEquals(0L, db.long("SELECT isDemo FROM session WHERE id = 10"))
        assertEquals(1L, db.long("SELECT isDemo FROM session WHERE id = 11"))
        assertEquals("Strength", db.string("SELECT name FROM program WHERE id = 1"))
        assertEquals(8L, db.long("SELECT reps FROM logged_set WHERE id = 1"))
        assertEquals(72.5, db.double("SELECT weightKg FROM user_profile WHERE id = 1"), 0.0)
        assertEquals(62.5, db.double("SELECT actualWeightKg FROM active_set WHERE id = 1"), 0.0)

        // Program, one real history, profile, selection, active. The demo session is excluded.
        assertEquals(5L, db.long("SELECT COUNT(*) FROM sync_record"))
        assertEquals(programSyncId, db.string("SELECT syncId FROM sync_record WHERE `key` = 'selection'"))
        assertTrue(db.long("SELECT dirty FROM sync_record WHERE `key` = 'program:$programSyncId'") == 1L)
        assertEquals(0L, db.long("SELECT COUNT(*) FROM sync_record WHERE `key` = 'history:$demoSyncId'"))
        assertEquals(activeRunId, db.string("SELECT syncId FROM sync_record WHERE `key` = 'active'"))
        assertEquals(1L, db.long("SELECT revision FROM sync_record WHERE `key` = 'profile'"))
        db.close()
    }

    @Test
    fun migrate3To4RemovesLegacySampleSessionsAndKeepsRealHistory() {
        helper.createDatabase(TEST_DB_3_4, 3).apply {
            execSQL(
                "INSERT INTO session (id, workoutId, workoutName, programName, startedAt, endedAt, localDate, syncId, isDemo) " +
                    "VALUES (10, 1, 'Push', 'Strength', 100, 200, '2026-12-25', 'real-session', 0)"
            )
            execSQL(
                "INSERT INTO session (id, workoutId, workoutName, programName, startedAt, endedAt, localDate, syncId, isDemo) " +
                    "VALUES (11, NULL, 'Leg Day', 'Demo program', 300, 400, '2026-12-24', 'legacy-session', 1)"
            )
            execSQL(
                "INSERT INTO logged_set (id, sessionId, exerciseId, exerciseName, isTimed, setNumber, weightKg, reps, seconds, completedAt) " +
                    "VALUES (1, 10, 'Bench', 'Bench Press', 0, 1, 60.0, 8, 0, 200)"
            )
            execSQL(
                "INSERT INTO logged_set (id, sessionId, exerciseId, exerciseName, isTimed, setNumber, weightKg, reps, seconds, completedAt) " +
                    "VALUES (2, 11, 'Squat', 'Barbell Squat', 0, 1, 80.0, 8, 0, 400)"
            )
            execSQL(
                "INSERT INTO sync_record (`key`, `syncId`, `localId`, `revision`, `dirty`, `deleted`, `syncedAt`) " +
                    "VALUES ('history:real-session', 'real-session', 10, 1, 0, 0, 123)"
            )
            execSQL(
                "INSERT INTO sync_record (`key`, `syncId`, `localId`, `revision`, `dirty`, `deleted`, `syncedAt`) " +
                    "VALUES ('history:legacy-session', 'legacy-session', 11, 1, 0, 0, 123)"
            )
            execSQL(
                "INSERT INTO sync_record (`key`, `syncId`, `localId`, `revision`, `dirty`, `deleted`, `syncedAt`) " +
                    "VALUES ('profile', '', 1, 1, 0, 0, 123)"
            )
            close()
        }

        val db = helper.runMigrationsAndValidate(TEST_DB_3_4, 4, true, MIGRATION_3_4)

        assertEquals(1L, db.long("SELECT COUNT(*) FROM session"))
        assertEquals("real-session", db.string("SELECT syncId FROM session WHERE id = 10"))
        assertEquals(1L, db.long("SELECT COUNT(*) FROM logged_set"))
        assertEquals(10L, db.long("SELECT sessionId FROM logged_set WHERE id = 1"))
        assertEquals(2L, db.long("SELECT COUNT(*) FROM sync_record"))
        assertEquals(0L, db.long("SELECT COUNT(*) FROM sync_record WHERE `key` = 'history:legacy-session'"))
        assertEquals(1L, db.long("SELECT COUNT(*) FROM sync_record WHERE `key` = 'profile'"))

        val sessionColumns = mutableSetOf<String>()
        db.query("PRAGMA table_info(`session`)").use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            while (cursor.moveToNext()) sessionColumns += cursor.getString(nameIndex)
        }
        assertTrue("isDemo" !in sessionColumns)
        db.close()
    }

    private fun androidx.sqlite.db.SupportSQLiteDatabase.string(sql: String): String =
        query(sql).use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getString(0)
        }

    private fun androidx.sqlite.db.SupportSQLiteDatabase.long(sql: String): Long =
        query(sql).use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getLong(0)
        }

    private fun androidx.sqlite.db.SupportSQLiteDatabase.double(sql: String): Double =
        query(sql).use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getDouble(0)
        }

    companion object {
        private const val TEST_DB = "migration-2-3-test"
        private const val TEST_DB_3_4 = "migration-3-4-test"
    }
}
