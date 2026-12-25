package com.example.fitnessgo.sync

import com.example.fitnessgo.data.user.ActiveExerciseEntity
import com.example.fitnessgo.data.user.ActiveSessionEntity
import com.example.fitnessgo.data.user.ActiveSessionWithExercises
import com.example.fitnessgo.data.user.ActiveSetEntity
import com.example.fitnessgo.data.user.LoggedSetEntity
import com.example.fitnessgo.data.user.ProgramEntity
import com.example.fitnessgo.data.user.SessionEntity
import com.example.fitnessgo.data.user.UserProfileEntity
import com.example.fitnessgo.data.user.WorkoutEntity
import com.example.fitnessgo.data.user.WorkoutExerciseEntity
import com.example.fitnessgo.data.user.WorkoutSetEntity
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Closeable

class SyncEngineTest {
    private val emptyRemote = RemoteSnapshot(emptyList(), emptyList(), null, null, null)

    @Test
    fun mappingsRoundTripEveryAggregateIncludingNulls() {
        val program = ProgramDocument(
            name = "Strength",
            workouts = listOf(
                WorkoutDocument(
                    syncId = "workout-1", name = "Push", position = 2,
                    exercises = listOf(
                        WorkoutExerciseDocument(
                            exerciseId = "Bench", exerciseName = "Bench Press", isTimed = false, position = 1,
                            sets = listOf(WorkoutSetDocument(1, 10, 62.5))
                        )
                    )
                )
            )
        )
        assertEquals(program, FirestoreMappings.programFromMap(FirestoreMappings.programToMap(program)))

        val history = HistoryDocument(
            runId = "run-1", workoutName = "Push", programName = "Strength",
            startedAt = 100L, endedAt = null, localDate = "2026-12-25",
            sets = listOf(LoggedSetDocument("Bench", "Bench Press", false, 1, 60.0, 8, 0, 200L))
        )
        assertEquals(history, FirestoreMappings.historyFromMap(FirestoreMappings.historyToMap(history)))

        val profile = ProfileDocument(null, 72.4)
        assertEquals(profile, FirestoreMappings.profileFromMap(FirestoreMappings.profileToMap(profile)))

        val selection = CurrentProgramDocument(null)
        assertEquals(selection, FirestoreMappings.currentProgramFromMap(FirestoreMappings.currentProgramToMap(selection)))

        val active = activeDocument()
        assertEquals(active, FirestoreMappings.activeWorkoutFromMap(FirestoreMappings.activeWorkoutToMap(active)))
    }

    @Test
    fun unknownCloudVersionIsRejected() {
        val error = runCatching {
            FirestoreMappings.profileFromMap(mapOf("schemaVersion" to 2, "heightCm" to 180))
        }.exceptionOrNull()
        assertTrue(error is SyncException.UnsupportedVersion)
    }

    @Test
    fun buildWritesUsesStableRootIdsAndNestsChildren() {
        val writes = buildWrites(localData())
        assertEquals(5, writes.size)
        val program = writes.filterIsInstance<RemoteWrite.UpsertProgram>().single()
        assertEquals("p1", program.syncId)
        assertEquals("w1", program.document.workouts.single().syncId)
        assertEquals(3, program.document.workouts.single().exercises.single().sets.single().target)
        val history = writes.filterIsInstance<RemoteWrite.UpsertHistory>().single()
        assertEquals("h1", history.syncId)
        assertEquals("h1", history.document.runId)
        assertEquals(8, history.document.sets.single().reps)
        assertEquals(72.4, writes.filterIsInstance<RemoteWrite.UpsertProfile>().single().document.weightKg!!, 0.0)
        assertEquals("p1", writes.filterIsInstance<RemoteWrite.UpsertCurrentProgram>().single().document.programSyncId)
        val active = writes.filterIsInstance<RemoteWrite.UpsertActiveWorkout>().single()
        assertEquals("run-1", active.document.runId)
        assertEquals(9, active.document.exercises.single().sets.single().actualValue)
    }

    @Test
    fun tombstonesBecomeDeleteWritesWithoutNeedingTheLocalRow() {
        val base = localData()
        val local = base.copy(
            programs = emptyList(),
            workouts = emptyList(),
            exercises = emptyList(),
            workoutSets = emptyList(),
            records = listOf(
                SyncRecordEntity("program:p1", "p1", null, 4, dirty = true, deleted = true),
                SyncRecordEntity("active", "run-1", null, 3, dirty = true, deleted = true)
            )
        )
        val writes = buildWrites(local)
        assertEquals(RemoteWrite.DeleteProgram("p1", "program:p1", 4), writes[0])
        assertEquals(RemoteWrite.DeleteActiveWorkout("active", 3), writes[1])
    }

    @Test
    fun syncPushesAcknowledgesThenPullsAndReportsNoPendingWork() = runTest {
        val store = FakeStore(localData())
        val remote = FakeRemote(emptyRemote)
        val result = SyncEngine(store, remote, clock = { 500L }).sync("owner")

        assertTrue(result.ownerMatches)
        assertEquals(5, result.pushed)
        assertEquals(0, result.remaining)
        assertEquals(
            listOf("fetch", "push", "push", "push", "push", "push", "fetch", "apply", "markSynced"),
            remote.events + store.events
        )
        assertTrue(store.data.records.none { it.dirty })
        assertEquals(500L, store.data.state.lastSyncedAt)
    }

    @Test
    fun editDuringInFlightPushStaysPendingInsteadOfBeingMarkedSynced() = runTest {
        val store = FakeStore(localData())
        val remote = FakeRemote(emptyRemote)
        remote.onPush = { write ->
            store.bumpRevision(write.key)
        }
        val result = SyncEngine(store, remote).sync("owner")

        assertEquals(0, result.pushed)
        assertEquals(5, result.remaining)
        assertTrue(store.data.records.all { it.dirty })
        assertEquals(2L, store.data.records.first { it.key == "program:p1" }.revision)
    }

    @Test
    fun pullIsSkippedWhenOwnerDoesNotMatchAuthenticatedUid() = runTest {
        val store = FakeStore(localData())
        val remote = FakeRemote(emptyRemote)
        val result = SyncEngine(store, remote).sync("different-owner")

        assertFalse(result.ownerMatches)
        assertTrue(remote.events.isEmpty())
        assertEquals(5, store.data.records.count { it.dirty })
    }

    @Test
    fun newerRemoteSchemaStopsUploadsBeforeAnyLocalDocumentIsOverwritten() = runTest {
        val store = FakeStore(localData())
        val remote = FakeRemote(emptyRemote).apply {
            failure = SyncException.UnsupportedVersion(2)
        }
        val error = runCatching { SyncEngine(store, remote).sync("owner") }.exceptionOrNull()

        assertTrue(error is SyncException.UnsupportedVersion)
        assertEquals(listOf("fetch"), remote.events)
        assertEquals(5, store.data.records.count { it.dirty })
    }

    @Test
    fun pullSnapshotIsAppliedOnlyAfterEveryWriteIsAcknowledged() = runTest {
        val store = FakeStore(localData())
        val fetched = RemoteSnapshot(
            programs = emptyList(), history = emptyList(),
            profile = ProfileDocument(181.0, 75.0), currentProgram = null, activeWorkout = null
        )
        val remote = FakeRemote(fetched)
        SyncEngine(store, remote, clock = { 900L }).sync("owner")

        assertEquals(fetched, store.lastPulled)
        assertEquals(900L, store.lastPullTime)
        assertNull(store.error)
    }

    private class FakeStore(initial: LocalSyncData) : SyncLocalStore {
        var data = initial
        val events = mutableListOf<String>()
        var lastPulled: RemoteSnapshot? = null
        var lastPullTime: Long? = null
        var error: Throwable? = null

        override suspend fun snapshot(): LocalSyncData = data

        override suspend fun acknowledge(key: String, expectedRevision: Long, now: Long): Boolean {
            val record = data.records.firstOrNull { it.key == key } ?: return false
            if (!record.dirty || record.revision != expectedRevision) return false
            replace(record.copy(dirty = false, syncedAt = now))
            return true
        }

        override suspend fun applyRemote(remote: RemoteSnapshot, now: Long) {
            events += "apply"
            lastPulled = remote
            lastPullTime = now
        }

        override suspend fun markSynced(now: Long) {
            events += "markSynced"
            data = data.copy(state = data.state.copy(lastSyncedAt = now))
        }

        override suspend fun link(uid: String) = Unit
        override suspend fun resetAndLink(uid: String) = Unit

        fun bumpRevision(key: String) {
            val record = data.records.first { it.key == key }
            replace(record.copy(revision = record.revision + 1, dirty = true))
        }

        private fun replace(record: SyncRecordEntity) {
            data = data.copy(records = data.records.map { if (it.key == record.key) record else it })
        }
    }

    private class FakeRemote(private val snapshot: RemoteSnapshot) : SyncRemoteGateway {
        val events = mutableListOf<String>()
        var onPush: (RemoteWrite) -> Unit = {}
        var failure: Throwable? = null
        override suspend fun fetchAll(uid: String): RemoteSnapshot {
            events += "fetch"
            failure?.let { throw it }
            return snapshot
        }

        override suspend fun push(uid: String, write: RemoteWrite) {
            events += "push"
            onPush(write)
        }

        override fun observeChanges(uid: String, onChange: () -> Unit): Closeable = Closeable {}
    }

    private fun activeDocument() = ActiveWorkoutDocument(
        runId = "run-1", programSyncId = "p1", programName = "Strength",
        workoutSyncId = "w1", workoutName = "Push", startedAt = 100L, localDate = "2026-12-25",
        baselineExerciseIds = "[]",
        exercises = listOf(
            ActiveExerciseDocument(
                "Bench", "Bench Press", false, 0,
                listOf(ActiveSetDocument(0, 10, 60.0, 9, 62.5))
            )
        )
    )

    private fun localData(): LocalSyncData {
        val program = ProgramEntity(id = 1, name = "Strength", syncId = "p1")
        val workout = WorkoutEntity(id = 1, programId = 1, name = "Push", position = 0, syncId = "w1")
        val exercise = WorkoutExerciseEntity(
            id = 1, workoutId = 1, exerciseId = "Bench", exerciseName = "Bench Press",
            isTimed = false, position = 0
        )
        val templateSet = WorkoutSetEntity(id = 1, workoutExerciseId = 1, setNumber = 1, target = 3, targetWeightKg = 60.0)
        val session = SessionEntity(
            id = 1, workoutId = null, workoutName = "Push", programName = "Strength",
            startedAt = 100L, endedAt = 200L, localDate = "2026-12-25", syncId = "h1"
        )
        val set = LoggedSetEntity(
            id = 1, sessionId = 1, exerciseId = "Bench", exerciseName = "Bench Press",
            isTimed = false, setNumber = 1, weightKg = 60.0, reps = 8, completedAt = 200L
        )
        val active = ActiveSessionWithExercises(
            session = ActiveSessionEntity(
                id = 1, programId = 1, programName = "Strength", workoutId = 1, workoutName = "Push",
                startedAt = 300L, localDate = "2026-12-25", baselineExerciseIds = "[]",
                runId = "run-1", workoutSyncId = "w1"
            ),
            exercises = listOf(
                com.example.fitnessgo.data.user.ActiveExerciseWithSets(
                    exercise = ActiveExerciseEntity(
                        id = 1, sessionId = 1, exerciseId = "Bench", exerciseName = "Bench Press",
                        isTimed = false, position = 0
                    ),
                    sets = listOf(
                        ActiveSetEntity(
                            id = 1, activeExerciseId = 1, position = 0, plannedTarget = 10,
                            plannedWeightKg = 60.0, actualValue = 9, actualWeightKg = 62.5
                        )
                    )
                )
            )
        )
        return LocalSyncData(
            state = SyncStateEntity(ownerUid = "owner"),
            records = listOf(
                SyncRecordEntity("program:p1", "p1", 1, 1, dirty = true),
                SyncRecordEntity("history:h1", "h1", 1, 1, dirty = true),
                SyncRecordEntity("profile", "", 1, 1, dirty = true),
                SyncRecordEntity("selection", "p1", 1, 1, dirty = true),
                SyncRecordEntity("active", "run-1", 1, 1, dirty = true)
            ),
            programs = listOf(program), workouts = listOf(workout), exercises = listOf(exercise),
            workoutSets = listOf(templateSet), sessions = listOf(session), loggedSets = listOf(set),
            profile = UserProfileEntity(heightCm = 180.0, weightKg = 72.4),
            currentProgramLocalId = 1, active = active
        )
    }
}
