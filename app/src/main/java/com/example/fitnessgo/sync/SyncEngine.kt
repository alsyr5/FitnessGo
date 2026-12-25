package com.example.fitnessgo.sync

import com.example.fitnessgo.data.user.UserProfileEntity
import java.io.Closeable

interface SyncRemoteGateway {
    suspend fun fetchAll(uid: String): RemoteSnapshot
    suspend fun push(uid: String, write: RemoteWrite)
    fun observeChanges(uid: String, onChange: () -> Unit): Closeable
}

data class SyncResult(val ownerMatches: Boolean, val pushed: Int, val remaining: Int)

/** One idempotent sync pass: push pending local aggregates, acknowledge, then pull the cloud view. */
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
        // Validate remote schema before overwriting documents written by a newer app.
        if (writes.isNotEmpty()) remote.fetchAll(uid)
        var pushed = 0
        for (write in writes) {
            remote.push(uid, write)
            if (store.acknowledge(write.key, write.revision, now)) pushed++
        }
        store.applyRemote(remote.fetchAll(uid), now)
        store.markSynced(now)
        return SyncResult(true, pushed, store.snapshot().records.count { it.dirty })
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
            record.key.startsWith("program:") -> if (record.deleted) {
                RemoteWrite.DeleteProgram(record.syncId, record.key, record.revision)
            } else {
                val program = programsBySyncId[record.syncId]
                    ?: throw SyncException.MalformedDocument("A pending routine is missing from this device.")
                val doc = ProgramDocument(program.name, workoutsByProgram[program.id].orEmpty()
                    .sortedWith(compareBy({ it.position }, { it.id })).map { workout ->
                        WorkoutDocument(workout.syncId, workout.name, workout.position,
                            exercisesByWorkout[workout.id].orEmpty().sortedWith(compareBy({ it.position }, { it.id }))
                                .map { exercise ->
                                    WorkoutExerciseDocument(exercise.exerciseId, exercise.exerciseName, exercise.isTimed,
                                        exercise.position, setsByExercise[exercise.id].orEmpty()
                                            .sortedWith(compareBy({ it.setNumber }, { it.id }))
                                            .map { WorkoutSetDocument(it.setNumber, it.target, it.targetWeightKg) })
                                })
                    })
                RemoteWrite.UpsertProgram(record.syncId, doc, record.key, record.revision)
            }

            record.key.startsWith("history:") -> {
                val session = sessionsBySyncId[record.syncId]
                    ?: throw SyncException.MalformedDocument("A pending workout history record is missing from this device.")
                val doc = HistoryDocument(record.syncId, session.workoutName, session.programName, session.startedAt,
                    session.endedAt, session.localDate, setsBySession[session.id].orEmpty()
                        .sortedWith(compareBy({ it.setNumber }, { it.id })).map {
                            LoggedSetDocument(it.exerciseId, it.exerciseName, it.isTimed, it.setNumber, it.weightKg,
                                it.reps, it.seconds, it.completedAt)
                        })
                RemoteWrite.UpsertHistory(record.syncId, doc, record.key, record.revision)
            }

            record.key == SyncTracker.KEY_PROFILE -> {
                val profile = local.profile ?: UserProfileEntity()
                RemoteWrite.UpsertProfile(ProfileDocument(profile.heightCm, profile.weightKg), record.key, record.revision)
            }

            record.key == SyncTracker.KEY_SELECTION -> RemoteWrite.UpsertCurrentProgram(
                CurrentProgramDocument(record.syncId.takeIf { it.isNotBlank() && it in programsBySyncId }),
                record.key, record.revision
            )

            record.key == SyncTracker.KEY_ACTIVE -> if (record.deleted) {
                RemoteWrite.DeleteActiveWorkout(record.key, record.revision)
            } else {
                val active = local.active
                    ?: throw SyncException.MalformedDocument("The pending active workout is missing from this device.")
                val runId = active.session.runId.ifBlank {
                    throw SyncException.MalformedDocument("The active workout has no run id.")
                }
                val doc = ActiveWorkoutDocument(runId, programs[active.session.programId]?.syncId,
                    active.session.programName, active.session.workoutSyncId.takeIf { it.isNotBlank() },
                    active.session.workoutName, active.session.startedAt, active.session.localDate,
                    active.session.baselineExerciseIds, active.exercises
                        .sortedWith(compareBy({ it.exercise.position }, { it.exercise.id })).map { item ->
                            ActiveExerciseDocument(item.exercise.exerciseId, item.exercise.exerciseName, item.exercise.isTimed,
                                item.exercise.position, item.sets.sortedWith(compareBy({ it.position }, { it.id }))
                                    .map { ActiveSetDocument(it.position, it.plannedTarget, it.plannedWeightKg, it.actualValue, it.actualWeightKg) })
                        })
                RemoteWrite.UpsertActiveWorkout(doc, record.key, record.revision)
            }

            else -> throw SyncException.MalformedDocument("Unknown pending sync record '${record.key}'.")
        }
    }
}
