package com.example.fitnessgo.sync

import com.example.fitnessgo.data.user.UserProfileEntity
import java.io.Closeable

interface SyncRemoteGateway {
    suspend fun fetchAll(uid: String): RemoteSnapshot
    suspend fun push(uid: String, write: RemoteWrite)
    fun observeChanges(uid: String, onChange: () -> Unit): Closeable
}

data class SyncResult(
    val ownerMatches: Boolean,
    val pushed: Int,
    val remaining: Int
)

/**
 * A single sync pass: upload the latest local snapshot for every pending aggregate, wait for
 * acknowledgement, then fetch/apply the cloud view. Room revision checks make every step
 * idempotent and leave edits made during a pass pending for the next pass.
 */
class SyncEngine(
    private val store: SyncLocalStore,
    private val remote: SyncRemoteGateway,
    private val clock: () -> Long = System::currentTimeMillis
) {
    suspend fun sync(uid: String): SyncResult {
        val now = clock()
        val local = store.snapshot()
        if (local.state.ownerUid != uid) return SyncResult(ownerMatches = false, pushed = 0, remaining = 0)

        val writes = buildWrites(local)
        // Validate the remote schema before any upload. An account written by a newer app must
        // not have its documents overwritten by an older client that cannot understand them.
        if (writes.isNotEmpty()) remote.fetchAll(uid)

        var pushed = 0
        for (write in writes) {
            remote.push(uid, write)
            if (store.acknowledge(write.key, write.revision, now)) pushed++
        }
        // Fetching after all acks means a clean local aggregate now accepts the accepted
        // cloud view. Pending/tombstoned local aggregates are still protected in applyRemote().
        store.applyRemote(remote.fetchAll(uid), now)
        store.markSynced(now)
        return SyncResult(
            ownerMatches = true,
            pushed = pushed,
            remaining = store.snapshot().records.count { it.dirty }
        )
    }
}

/** Pure conversion from Room's aggregate tables to upload documents, useful in JVM tests. */
fun buildWrites(local: LocalSyncData): List<RemoteWrite> {
    val programs = local.programs.associateBy { it.id }
    val programsBySyncId = local.programs.associateBy { it.syncId }
    val workoutsByProgram = local.workouts.groupBy { it.programId }
    val exercisesByWorkout = local.exercises.groupBy { it.workoutId }
    val setsByExercise = local.workoutSets.groupBy { it.workoutExerciseId }
    val sessionsBySyncId = local.sessions.associateBy { it.syncId }
    val setsBySession = local.loggedSets.groupBy { it.sessionId }

    return local.records.filter { it.dirty }.map { record ->
        when {
            record.key.startsWith("program:") -> {
                if (record.deleted) {
                    RemoteWrite.DeleteProgram(record.syncId, record.key, record.revision)
                } else {
                    val program = programsBySyncId[record.syncId]
                        ?: throw SyncException.MalformedDocument("A pending routine is missing from this device.")
                    val doc = ProgramDocument(
                        name = program.name,
                        workouts = workoutsByProgram[program.id].orEmpty()
                            .sortedWith(compareBy({ it.position }, { it.id }))
                            .map { workout ->
                                WorkoutDocument(
                                    syncId = workout.syncId,
                                    name = workout.name,
                                    position = workout.position,
                                    exercises = exercisesByWorkout[workout.id].orEmpty()
                                        .sortedWith(compareBy({ it.position }, { it.id }))
                                        .map { exercise ->
                                            WorkoutExerciseDocument(
                                                exerciseId = exercise.exerciseId,
                                                exerciseName = exercise.exerciseName,
                                                isTimed = exercise.isTimed,
                                                position = exercise.position,
                                                sets = setsByExercise[exercise.id].orEmpty()
                                                    .sortedWith(compareBy({ it.setNumber }, { it.id }))
                                                    .map { set ->
                                                        WorkoutSetDocument(
                                                            setNumber = set.setNumber,
                                                            target = set.target,
                                                            targetWeightKg = set.targetWeightKg
                                                        )
                                                    }
                                            )
                                        }
                                )
                            }
                    )
                    RemoteWrite.UpsertProgram(record.syncId, doc, record.key, record.revision)
                }
            }

            record.key.startsWith("history:") -> {
                val session = sessionsBySyncId[record.syncId]
                    ?: throw SyncException.MalformedDocument("A pending workout history record is missing from this device.")
                val doc = HistoryDocument(
                    runId = record.syncId,
                    workoutName = session.workoutName,
                    programName = session.programName,
                    startedAt = session.startedAt,
                    endedAt = session.endedAt,
                    localDate = session.localDate,
                    sets = setsBySession[session.id].orEmpty()
                        .sortedWith(compareBy({ it.setNumber }, { it.id }))
                        .map { set ->
                            LoggedSetDocument(
                                exerciseId = set.exerciseId,
                                exerciseName = set.exerciseName,
                                isTimed = set.isTimed,
                                setNumber = set.setNumber,
                                weightKg = set.weightKg,
                                reps = set.reps,
                                seconds = set.seconds,
                                completedAt = set.completedAt
                            )
                        }
                )
                RemoteWrite.UpsertHistory(record.syncId, doc, record.key, record.revision)
            }

            record.key == SyncTracker.KEY_PROFILE -> {
                val profile = local.profile ?: UserProfileEntity()
                RemoteWrite.UpsertProfile(
                    ProfileDocument(profile.heightCm, profile.weightKg), record.key, record.revision
                )
            }

            record.key == SyncTracker.KEY_SELECTION -> {
                val programSyncId = record.syncId.takeIf { it.isNotBlank() && programsBySyncId.containsKey(it) }
                RemoteWrite.UpsertCurrentProgram(
                    CurrentProgramDocument(programSyncId), record.key, record.revision
                )
            }

            record.key == SyncTracker.KEY_ACTIVE -> {
                if (record.deleted) {
                    RemoteWrite.DeleteActiveWorkout(record.key, record.revision)
                } else {
                    val active = local.active
                        ?: throw SyncException.MalformedDocument("The pending active workout is missing from this device.")
                    val runId = active.session.runId.ifBlank {
                        throw SyncException.MalformedDocument("The active workout has no run id.")
                    }
                    val doc = ActiveWorkoutDocument(
                        runId = runId,
                        programSyncId = programs[active.session.programId]?.syncId,
                        programName = active.session.programName,
                        workoutSyncId = active.session.workoutSyncId.takeIf { it.isNotBlank() },
                        workoutName = active.session.workoutName,
                        startedAt = active.session.startedAt,
                        localDate = active.session.localDate,
                        baselineExerciseIds = active.session.baselineExerciseIds,
                        exercises = active.exercises
                            .sortedWith(compareBy({ it.exercise.position }, { it.exercise.id }))
                            .map { item ->
                                ActiveExerciseDocument(
                                    exerciseId = item.exercise.exerciseId,
                                    exerciseName = item.exercise.exerciseName,
                                    isTimed = item.exercise.isTimed,
                                    position = item.exercise.position,
                                    sets = item.sets.sortedWith(compareBy({ it.position }, { it.id }))
                                        .map { set ->
                                            ActiveSetDocument(
                                                position = set.position,
                                                plannedTarget = set.plannedTarget,
                                                plannedWeightKg = set.plannedWeightKg,
                                                actualValue = set.actualValue,
                                                actualWeightKg = set.actualWeightKg
                                            )
                                        }
                                )
                            }
                    )
                    RemoteWrite.UpsertActiveWorkout(doc, record.key, record.revision)
                }
            }

            else -> throw SyncException.MalformedDocument("Unknown pending sync record '${record.key}'.")
        }
    }
}
