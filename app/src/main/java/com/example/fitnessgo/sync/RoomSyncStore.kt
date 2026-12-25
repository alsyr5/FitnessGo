package com.example.fitnessgo.sync

import androidx.room.withTransaction
import com.example.fitnessgo.data.user.ActiveExerciseEntity
import com.example.fitnessgo.data.user.ActiveSessionEntity
import com.example.fitnessgo.data.user.ActiveSessionWithExercises
import com.example.fitnessgo.data.user.ActiveSetEntity
import com.example.fitnessgo.data.user.CurrentProgramStateEntity
import com.example.fitnessgo.data.user.LoggedSetEntity
import com.example.fitnessgo.data.user.ProgramEntity
import com.example.fitnessgo.data.user.SessionEntity
import com.example.fitnessgo.data.user.UserDatabase
import com.example.fitnessgo.data.user.UserProfileEntity
import com.example.fitnessgo.data.user.WorkoutEntity
import com.example.fitnessgo.data.user.WorkoutExerciseEntity
import com.example.fitnessgo.data.user.WorkoutSetEntity
import java.util.UUID

data class LocalSyncData(
    val state: SyncStateEntity,
    val records: List<SyncRecordEntity>,
    val programs: List<ProgramEntity>,
    val workouts: List<WorkoutEntity>,
    val exercises: List<WorkoutExerciseEntity>,
    val workoutSets: List<WorkoutSetEntity>,
    val sessions: List<SessionEntity>,
    val loggedSets: List<LoggedSetEntity>,
    val profile: UserProfileEntity?,
    val currentProgramLocalId: Long?,
    val active: ActiveSessionWithExercises?
)

interface SyncLocalStore {
    suspend fun snapshot(): LocalSyncData
    suspend fun acknowledge(key: String, expectedRevision: Long, now: Long): Boolean
    suspend fun applyRemote(remote: RemoteSnapshot, now: Long)
    suspend fun markSynced(now: Long)
    suspend fun link(uid: String)
    suspend fun resetAndLink(uid: String)
}

/**
 * Room implementation of the sync source of truth. The aggregate reads deliberately assemble
 * complete snapshots; those are the same values uploaded to Firestore.
 */
class RoomSyncStore(private val database: UserDatabase) : SyncLocalStore {
    private val syncDao = database.syncDao()
    private val programDao = database.programDao()
    private val sessionDao = database.sessionDao()
    private val profileDao = database.profileDao()
    private val activeDao = database.activeSessionDao()

    override suspend fun snapshot(): LocalSyncData = database.withTransaction {
        ensureLocalRecords()
        LocalSyncData(
            state = syncDao.getState() ?: SyncStateEntity().also { syncDao.upsertState(it) },
            records = syncDao.getRecords(),
            programs = programDao.getPrograms(),
            workouts = programDao.getWorkouts(),
            exercises = programDao.getWorkoutExercises(),
            workoutSets = programDao.getWorkoutSets(),
            sessions = sessionDao.getSessions(),
            loggedSets = sessionDao.getLoggedSets(),
            profile = profileDao.getProfile(),
            currentProgramLocalId = activeDao.getStoredProgramId(),
            active = activeDao.getActive()
        )
    }

    override suspend fun acknowledge(key: String, expectedRevision: Long, now: Long): Boolean =
        database.withTransaction {
            val current = syncDao.getRecord(key) ?: return@withTransaction false
            if (!current.dirty || current.revision != expectedRevision) return@withTransaction false
            syncDao.upsertRecord(current.copy(dirty = false, syncedAt = now))
            true
        }

    override suspend fun markSynced(now: Long) {
        database.withTransaction {
            val state = syncDao.getState() ?: SyncStateEntity()
            syncDao.upsertState(state.copy(lastSyncedAt = now))
        }
    }

    override suspend fun link(uid: String) {
        database.withTransaction {
            ensureLocalRecords()
            val state = syncDao.getState() ?: SyncStateEntity()
            if (state.ownerUid != null && state.ownerUid != uid) {
                throw SyncException.Failed("This device is linked to another account.")
            }
            syncDao.upsertState(state.copy(ownerUid = uid))
        }
    }

    override suspend fun resetAndLink(uid: String) {
        // clearAllTables clears only the user-data database, never the exercise library files.
        database.clearAllTables()
        syncDao.upsertState(SyncStateEntity(ownerUid = uid))
    }

    private suspend fun ensureLocalRecords() {
        val records = syncDao.getRecords().associateBy { it.key }.toMutableMap()
        var revision = 1L
        suspend fun dirty(key: String, syncId: String, localId: Long?) {
            if (records.containsKey(key)) return
            val record = SyncRecordEntity(key, syncId, localId, revision++, dirty = true)
            syncDao.upsertRecord(record)
            records[key] = record
        }
        if (syncDao.getState() == null) syncDao.upsertState(SyncStateEntity())
        for (program in programDao.getPrograms()) {
            dirty(SyncTracker.program(program.syncId), program.syncId, program.id)
        }
        for (session in sessionDao.getSessions()) {
            if (session.isDemo) continue
            dirty(SyncTracker.history(session.syncId), session.syncId, session.id)
        }
        if (profileDao.getProfile() != null) dirty(SyncTracker.KEY_PROFILE, "", 1)
        if (activeDao.currentProgramRowCount() > 0) {
            val programId = activeDao.getStoredProgramId()
            val syncId = programId?.let { programDao.getProgram(it)?.syncId }.orEmpty()
            dirty(SyncTracker.KEY_SELECTION, syncId, programId)
        }
        activeDao.getSession()?.let { dirty(SyncTracker.KEY_ACTIVE, it.runId, 1) }
    }

    override suspend fun applyRemote(remote: RemoteSnapshot, now: Long) {
        database.withTransaction {
            if (syncDao.getState() == null) syncDao.upsertState(SyncStateEntity())
            val remoteProgramIds = remote.programs.map { it.first }.toSet()

            for ((syncId, document) in remote.programs) {
                val key = SyncTracker.program(syncId)
                val record = syncDao.getRecord(key)
                if (record?.dirty == true) continue
                val localId = applyProgram(syncId, document)
                syncDao.upsertRecord(clean(key, syncId, localId, record?.revision ?: 0, false, now))
            }

            // A clean local routine absent from the full remote snapshot was deleted elsewhere.
            for (record in syncDao.getRecords().filter { it.key.startsWith("program:") }) {
                if (record.dirty || record.deleted || record.syncId in remoteProgramIds) continue
                val local = programDao.getProgramBySyncId(record.syncId)
                if (local != null) {
                    val selected = activeDao.getStoredProgramId() == local.id
                    programDao.deleteProgram(local)
                    if (selected) activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = null))
                }
                syncDao.upsertRecord(record.copy(localId = null, deleted = true, syncedAt = now))
            }

            for ((syncId, document) in remote.history) {
                val key = SyncTracker.history(syncId)
                val record = syncDao.getRecord(key)
                if (record?.dirty == true) continue
                val localId = applyHistory(syncId, document)
                syncDao.upsertRecord(clean(key, syncId, localId, record?.revision ?: 0, false, now))
            }

            remote.profile?.let { document ->
                val record = syncDao.getRecord(SyncTracker.KEY_PROFILE)
                if (record?.dirty != true) {
                    profileDao.save(
                        UserProfileEntity(
                            heightCm = document.heightCm,
                            weightKg = document.weightKg
                        )
                    )
                    syncDao.upsertRecord(
                        clean(SyncTracker.KEY_PROFILE, "", 1, record?.revision ?: 0, false, now)
                    )
                }
            }

            remote.currentProgram?.let { document ->
                val record = syncDao.getRecord(SyncTracker.KEY_SELECTION)
                if (record?.dirty != true) applySelection(document, record?.revision ?: 0, now)
            }

            applyActive(remote.activeWorkout, now)
            resolveSelection(remoteProgramIds, now)
        }
    }

    private suspend fun applyProgram(syncId: String, document: ProgramDocument): Long {
        val existing = programDao.getProgramBySyncId(syncId)
        val programId = if (existing == null) {
            programDao.insertProgram(ProgramEntity(name = document.name, syncId = syncId))
        } else {
            programDao.updateProgram(existing.copy(name = document.name))
            programDao.deleteWorkoutsForProgram(existing.id)
            existing.id
        }
        for (workout in document.workouts.sortedWith(compareBy({ it.position }, { it.syncId }))) {
            val workoutId = programDao.insertWorkout(
                WorkoutEntity(
                    programId = programId,
                    name = workout.name,
                    position = workout.position,
                    syncId = workout.syncId.ifBlank { UUID.randomUUID().toString() }
                )
            )
            for (exercise in workout.exercises.sortedWith(compareBy({ it.position }, { it.exerciseId }))) {
                val exerciseId = programDao.insertWorkoutExercise(
                    WorkoutExerciseEntity(
                        workoutId = workoutId,
                        exerciseId = exercise.exerciseId,
                        exerciseName = exercise.exerciseName,
                        isTimed = exercise.isTimed,
                        position = exercise.position
                    )
                )
                programDao.insertWorkoutSets(
                    exercise.sets.map { set ->
                        WorkoutSetEntity(
                            workoutExerciseId = exerciseId,
                            setNumber = set.setNumber,
                            target = set.target,
                            targetWeightKg = set.targetWeightKg
                        )
                    }
                )
            }
        }
        return programId
    }

    private suspend fun applyHistory(syncId: String, document: HistoryDocument): Long {
        sessionDao.getSessionBySyncId(syncId)?.let { return it.id }
        val sessionId = sessionDao.insertSession(
            SessionEntity(
                workoutId = null,
                workoutName = document.workoutName,
                programName = document.programName,
                startedAt = document.startedAt,
                endedAt = document.endedAt,
                localDate = document.localDate,
                syncId = syncId,
                isDemo = false
            )
        )
        for (set in document.sets) {
            sessionDao.insertSet(
                LoggedSetEntity(
                    sessionId = sessionId,
                    exerciseId = set.exerciseId,
                    exerciseName = set.exerciseName,
                    isTimed = set.isTimed,
                    setNumber = set.setNumber,
                    weightKg = set.weightKg,
                    reps = set.reps,
                    seconds = set.seconds,
                    completedAt = set.completedAt
                )
            )
        }
        return sessionId
    }

    private suspend fun applySelection(document: CurrentProgramDocument, revision: Long, now: Long) {
        val programSyncId = document.programSyncId
        val program = programSyncId?.let { programDao.getProgramBySyncId(it) }
        if (programSyncId == null) {
            activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = null))
            syncDao.upsertRecord(clean(SyncTracker.KEY_SELECTION, "", null, revision, false, now))
            clearUnresolved()
        } else if (program != null) {
            activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = program.id))
            syncDao.upsertRecord(clean(SyncTracker.KEY_SELECTION, programSyncId, program.id, revision, false, now))
            clearUnresolved()
        } else {
            // It may arrive before its program. Keep the intent without making it look like an
            // explicit local "no selection" that should be uploaded back.
            activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = null))
            syncDao.upsertRecord(clean(SyncTracker.KEY_SELECTION, programSyncId, null, revision, false, now))
            val state = syncDao.getState() ?: SyncStateEntity()
            syncDao.upsertState(state.copy(unresolvedProgramSyncId = programSyncId))
        }
    }

    private suspend fun resolveSelection(remoteProgramIds: Set<String>, now: Long) {
        var state = syncDao.getState() ?: SyncStateEntity()
        val selection = syncDao.getRecord(SyncTracker.KEY_SELECTION)
        val selectedProgram = activeDao.getStoredProgramId()?.let { programDao.getProgram(it) }

        if (selection != null && !selection.dirty && selection.syncId.isNotBlank() &&
            selectedProgram == null && selection.syncId !in remoteProgramIds && state.unresolvedProgramSyncId == null
        ) {
            val programRecord = syncDao.getRecord(SyncTracker.program(selection.syncId))
            if (programRecord != null && !programRecord.dirty && programRecord.deleted) {
                activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = null))
                syncDao.upsertRecord(selection.copy(syncId = "", localId = null, syncedAt = now))
            }
        }

        val unresolved = state.unresolvedProgramSyncId ?: return
        val record = syncDao.getRecord(SyncTracker.KEY_SELECTION)
        if (record?.dirty == true) return
        val program = programDao.getProgramBySyncId(unresolved)
        if (program != null) {
            activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = program.id))
            syncDao.upsertRecord(clean(SyncTracker.KEY_SELECTION, unresolved, program.id, record?.revision ?: 0, false, now))
            state = state.copy(unresolvedProgramSyncId = null)
            syncDao.upsertState(state)
        } else {
            val programRecord = syncDao.getRecord(SyncTracker.program(unresolved))
            if (!remoteProgramIds.contains(unresolved) && programRecord?.deleted == true && programRecord.dirty.not()) {
                activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = null))
                syncDao.upsertRecord(clean(SyncTracker.KEY_SELECTION, "", null, record?.revision ?: 0, false, now))
                syncDao.upsertState(state.copy(unresolvedProgramSyncId = null))
            }
        }
    }

    private suspend fun applyActive(remote: ActiveWorkoutDocument?, now: Long) {
        val local = activeDao.getActive()
        val record = syncDao.getRecord(SyncTracker.KEY_ACTIVE)
        val localRun = local?.session?.runId
        val localCompleted = localRun?.let { sessionDao.getSessionBySyncId(it) }
        if (localCompleted != null && !localCompleted.isDemo) {
            // Completion wins over pending edits of the same run, even if history arrives first.
            activeDao.deleteActiveSession()
            syncDao.upsertRecord(
                clean(SyncTracker.KEY_ACTIVE, localCompleted.syncId, null, record?.revision ?: 0, true, now)
            )
            return
        }
        val remoteRun = remote?.runId
        if (remoteRun != null && sessionDao.getSessionBySyncId(remoteRun) != null) {
            // The active document is stale relative to already-synced completion history. Do not
            // resurrect it on a fresh device, and do not remove a different, newer local run.
            if (local == null || localRun == remoteRun) {
                if (local != null) activeDao.deleteActiveSession()
                syncDao.upsertRecord(
                    clean(SyncTracker.KEY_ACTIVE, remoteRun, null, record?.revision ?: 0, true, now)
                )
            }
            return
        }
        if (record?.dirty == true) return
        if (remote == null) {
            if (local != null) {
                activeDao.deleteActiveSession()
                syncDao.upsertRecord(
                    clean(SyncTracker.KEY_ACTIVE, local.session.runId, null, record?.revision ?: 0, true, now)
                )
            }
            return
        }

        activeDao.deleteActiveSession()
        val programId = remote.programSyncId?.let { programDao.getProgramBySyncId(it)?.id } ?: 0L
        val workoutId = remote.workoutSyncId?.let { programDao.getWorkoutBySyncId(it)?.id } ?: 0L
        activeDao.insertSession(
            ActiveSessionEntity(
                id = 1,
                programId = programId,
                programName = remote.programName,
                workoutId = workoutId,
                workoutName = remote.workoutName,
                startedAt = remote.startedAt,
                localDate = remote.localDate,
                baselineExerciseIds = remote.baselineExerciseIds,
                runId = remote.runId,
                workoutSyncId = remote.workoutSyncId.orEmpty()
            )
        )
        for (exercise in remote.exercises.sortedBy { it.position }) {
            val exerciseId = activeDao.insertExercise(
                ActiveExerciseEntity(
                    sessionId = 1,
                    exerciseId = exercise.exerciseId,
                    exerciseName = exercise.exerciseName,
                    isTimed = exercise.isTimed,
                    position = exercise.position
                )
            )
            activeDao.insertSets(
                exercise.sets.sortedBy { it.position }.map { set ->
                    ActiveSetEntity(
                        activeExerciseId = exerciseId,
                        position = set.position,
                        plannedTarget = set.plannedTarget,
                        plannedWeightKg = set.plannedWeightKg,
                        actualValue = set.actualValue,
                        actualWeightKg = set.actualWeightKg
                    )
                }
            )
        }
        syncDao.upsertRecord(
            clean(SyncTracker.KEY_ACTIVE, remote.runId, 1, record?.revision ?: 0, false, now)
        )
    }

    private suspend fun clearUnresolved() {
        val state = syncDao.getState()
        if (state?.unresolvedProgramSyncId != null) {
            syncDao.upsertState(state.copy(unresolvedProgramSyncId = null))
        }
    }

    private fun clean(
        key: String, syncId: String, localId: Long?, revision: Long, deleted: Boolean, now: Long
    ) = SyncRecordEntity(
        key = key,
        syncId = syncId,
        localId = localId,
        revision = revision,
        dirty = false,
        deleted = deleted,
        syncedAt = now
    )
}
