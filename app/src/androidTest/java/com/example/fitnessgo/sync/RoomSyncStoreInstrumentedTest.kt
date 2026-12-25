package com.example.fitnessgo.sync

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.fitnessgo.data.user.UserDatabase
import com.example.fitnessgo.repository.ProfileRepository
import com.example.fitnessgo.repository.RoomProgramRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomSyncStoreInstrumentedTest {
    private lateinit var database: UserDatabase
    private lateinit var store: RoomSyncStore

    @Before
    fun setUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        database = Room.inMemoryDatabaseBuilder(context, UserDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        store = RoomSyncStore(database)
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun applyRemoteRestoresEveryAggregateAndAMatchingCompletedRunSuppressesActive() = runBlocking {
        val remote = RemoteSnapshot(
            programs = listOf("program-cloud" to programDocument()),
            history = listOf("run-cloud" to historyDocument("run-cloud")),
            profile = ProfileDocument(181.5, 74.2),
            currentProgram = CurrentProgramDocument("program-cloud"),
            activeWorkout = activeDocument("run-cloud")
        )
        store.applyRemote(remote, now = 1000L)

        val program = database.programDao().getProgramBySyncId("program-cloud")
        assertNotNull(program)
        val workout = database.programDao().getWorkoutBySyncId("workout-cloud")
        assertNotNull(workout)
        assertEquals(program!!.id, workout!!.programId)
        assertEquals(program.id, database.activeSessionDao().getStoredProgramId())
        val localSession = database.sessionDao().getSessionBySyncId("run-cloud")
        assertNotNull(localSession)
        assertEquals(1, database.sessionDao().getLoggedSets().size)
        val profile = database.profileDao().getProfile()
        assertEquals(181.5, profile!!.heightCm!!, 0.0)
        assertEquals(74.2, profile.weightKg!!, 0.0)
        // History for the same run arrived, so a stale remote active document is not restored.
        assertNull(database.activeSessionDao().getActive())
        assertTrue(database.syncDao().getRecords().none { it.dirty })
        assertEquals("", database.syncDao().getState()!!.unresolvedProgramSyncId ?: "")
    }

    @Test
    fun activeWorkoutRoundTripsWhenItHasNotBeenCompleted() = runBlocking {
        store.applyRemote(
            RemoteSnapshot(
                programs = listOf("program-cloud" to programDocument()),
                history = emptyList(),
                profile = null,
                currentProgram = CurrentProgramDocument("program-cloud"),
                activeWorkout = activeDocument("run-live")
            ),
            now = 1000L
        )
        val active = database.activeSessionDao().getActive()
        assertNotNull(active)
        assertEquals("run-live", active!!.session.runId)
        assertEquals("workout-cloud", active.session.workoutSyncId)
        val workout = database.programDao().getWorkoutBySyncId("workout-cloud")
        assertEquals(workout!!.id, active.session.workoutId)
        assertEquals(8, active.exercises.single().sets.single().actualValue)
        assertEquals(62.5, active.exercises.single().sets.single().actualWeightKg!!, 0.0)
    }

    @Test
    fun selectionIsHeldUnresolvedUntilItsProgramArrives() = runBlocking {
        store.applyRemote(
            RemoteSnapshot(emptyList(), emptyList(), null, CurrentProgramDocument("program-later"), null),
            now = 1000L
        )
        assertNull(database.activeSessionDao().getStoredProgramId())
        assertEquals("program-later", database.syncDao().getState()!!.unresolvedProgramSyncId)
        val selection = database.syncDao().getRecord(SyncTracker.KEY_SELECTION)!!
        assertTrue(!selection.dirty)

        store.applyRemote(
            RemoteSnapshot(
                listOf("program-later" to programDocument("program-later")), emptyList(), null,
                CurrentProgramDocument("program-later"), null
            ),
            now = 2000L
        )
        val program = database.programDao().getProgramBySyncId("program-later")!!
        assertEquals(program.id, database.activeSessionDao().getStoredProgramId())
        assertNull(database.syncDao().getState()!!.unresolvedProgramSyncId)
    }

    @Test
    fun localRepositoryWritesCreatePendingMetadataAndDeletionTombstones() = runBlocking {
        val programs = RoomProgramRepository(database)
        val id = programs.createProgram("My Routine")
        val program = database.programDao().getProgram(id)!!
        val created = database.syncDao().getRecord(SyncTracker.program(program.syncId))!!
        assertTrue(created.dirty)
        assertEquals(1L, created.revision)

        programs.renameProgram(id, "Renamed")
        assertEquals(2L, database.syncDao().getRecord(SyncTracker.program(program.syncId))!!.revision)

        programs.deleteProgram(id)
        val deleted = database.syncDao().getRecord(SyncTracker.program(program.syncId))!!
        assertTrue(deleted.dirty)
        assertTrue(deleted.deleted)
        assertNull(database.programDao().getProgram(id))

        val profiles = ProfileRepository(database)
        profiles.save(180.0, null)
        val profileRecord = database.syncDao().getRecord(SyncTracker.KEY_PROFILE)!!
        assertTrue(profileRecord.dirty)
        assertEquals(180.0, database.profileDao().getProfile()!!.heightCm!!, 0.0)
    }

    @Test
    fun remoteUpdateReplacesChildrenWithoutDuplicatingRoot() = runBlocking {
        store.applyRemote(
            RemoteSnapshot(
                listOf("same-program" to programDocument("same-program")), emptyList(), null,
                CurrentProgramDocument("same-program"), null
            ),
            now = 1000L
        )
        val originalId = database.programDao().getProgramBySyncId("same-program")!!.id
        val updated = programDocument("same-program", name = "Renamed remotely", target = 12)
        store.applyRemote(
            RemoteSnapshot(
                listOf("same-program" to updated), emptyList(), null,
                CurrentProgramDocument("same-program"), null
            ),
            now = 2000L
        )
        val program = database.programDao().getProgramBySyncId("same-program")!!
        assertEquals(originalId, program.id)
        assertEquals("Renamed remotely", program.name)
        assertEquals(1, database.programDao().getWorkouts().size)
        assertEquals(12, database.programDao().getWorkoutSets().single().target)
    }

    private fun programDocument(id: String = "program-cloud", name: String = "Cloud Routine", target: Int = 10) =
        ProgramDocument(
            name = name,
            workouts = listOf(
                WorkoutDocument(
                    syncId = "workout-cloud", name = "Push", position = 0,
                    exercises = listOf(
                        WorkoutExerciseDocument(
                            exerciseId = "Bench", exerciseName = "Bench Press", isTimed = false, position = 0,
                            sets = listOf(WorkoutSetDocument(1, target, 60.0))
                        )
                    )
                )
            )
        )

    private fun historyDocument(runId: String) = HistoryDocument(
        runId = runId, workoutName = "Push", programName = "Cloud Routine",
        startedAt = 10L, endedAt = 20L, localDate = "2026-12-25",
        sets = listOf(LoggedSetDocument("Bench", "Bench Press", false, 1, 60.0, 8, 0, 20L))
    )

    private fun activeDocument(runId: String) = ActiveWorkoutDocument(
        runId = runId, programSyncId = "program-cloud", programName = "Cloud Routine",
        workoutSyncId = "workout-cloud", workoutName = "Push", startedAt = 30L,
        localDate = "2026-12-25", baselineExerciseIds = "[\"Bench\"]",
        exercises = listOf(
            ActiveExerciseDocument(
                exerciseId = "Bench", exerciseName = "Bench Press", isTimed = false, position = 0,
                sets = listOf(ActiveSetDocument(0, 10, 60.0, 8, 62.5))
            )
        )
    )
}
