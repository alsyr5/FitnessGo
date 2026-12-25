package com.example.fitnessgo.repository

import androidx.room.withTransaction
import com.example.fitnessgo.data.user.*
import com.example.fitnessgo.domain.*
import com.example.fitnessgo.sync.SyncTracker
import kotlinx.coroutines.flow.*
import java.util.UUID

/** Persistent running-session copy; template tables change only in [applyExerciseListToTemplate]. */
class ActiveSessionRepository(private val database: UserDatabase) {
    private val activeDao = database.activeSessionDao()
    private val programDao = database.programDao()
    private val sessionDao = database.sessionDao()
    private val sync = SyncTracker(database.syncDao())

    fun observeActive(): Flow<ActiveSessionWithExercises?> = activeDao.observeActive().map { it?.normalized() }
    fun observeCurrentProgramId(): Flow<Long?> = activeDao.observeCurrentProgramId()

    suspend fun start(workoutId: Long, programId: Long, now: Long, localDate: String): Boolean = database.withTransaction {
        val program = programDao.getProgram(programId) ?: return@withTransaction false
        val template = programDao.getWorkoutWithExercises(workoutId) ?: return@withTransaction false
        if (template.workout.programId != programId) return@withTransaction false
        val exercises = template.exercises.sortedWith(compareBy({ it.exercise.position }, { it.exercise.id }))
            .map { it.copy(sets = it.sets.sortedWith(compareBy({ it.setNumber }, { it.id }))) }
        activeDao.deleteActiveSession() // cascade removes any prior run
        val runId = UUID.randomUUID().toString()
        activeDao.insertSession(ActiveSessionEntity(
            1, programId, program.name, workoutId, template.workout.name, now, localDate,
            encodeExerciseIds(exercises.map { it.exercise.exerciseId }), runId, template.workout.syncId
        ))
        exercises.forEachIndexed { exerciseIndex, item ->
            val activeExerciseId = activeDao.insertExercise(ActiveExerciseEntity(
                sessionId = 1, exerciseId = item.exercise.exerciseId, exerciseName = item.exercise.exerciseName,
                isTimed = item.exercise.isTimed, position = exerciseIndex
            ))
            if (item.sets.isNotEmpty()) activeDao.insertSets(item.sets.mapIndexed { setIndex, set ->
                ActiveSetEntity(activeExerciseId = activeExerciseId, position = setIndex, plannedTarget = set.target,
                    plannedWeightKg = set.targetWeightKg, actualValue = null, actualWeightKg = null)
            })
        }
        activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = programId))
        sync.markActive(1, runId)
        sync.markSelection(programId, program.syncId)
        true
    }

    suspend fun setActualValue(setId: Long, value: Int?) = database.withTransaction {
        activeDao.updateActualValue(setId, normalizeActualValue(value)); touchActive()
    }

    suspend fun setActualWeight(setId: Long, kg: Double?) = database.withTransaction {
        activeDao.updateActualWeight(setId, normalizeActualWeight(kg)); touchActive()
    }

    suspend fun addSet(activeExerciseId: Long) {
        database.withTransaction {
            val exercise = activeDao.getExercise(activeExerciseId) ?: return@withTransaction
            val sets = activeDao.getSets(activeExerciseId)
            val last = sets.lastOrNull()
            activeDao.insertSet(ActiveSetEntity(
                activeExerciseId = activeExerciseId, position = (sets.maxOfOrNull { it.position } ?: -1) + 1,
                plannedTarget = last?.plannedTarget ?: defaultPlannedTarget(exercise.isTimed),
                plannedWeightKg = last?.plannedWeightKg ?: 0.0, actualValue = null, actualWeightKg = null
            ))
            touchActive()
        }
    }

    suspend fun removeSet(setId: Long) {
        database.withTransaction {
            val set = activeDao.getSet(setId) ?: return@withTransaction
            if (activeDao.countSets(set.activeExerciseId) <= 1) return@withTransaction
            activeDao.deleteSet(setId); touchActive()
        }
    }

    suspend fun moveExercise(activeExerciseId: Long, direction: Int) {
        if (direction == 0) return
        database.withTransaction {
            val exercise = activeDao.getExercise(activeExerciseId) ?: return@withTransaction
            val exercises = activeDao.getExercises(exercise.sessionId)
            val index = exercises.indexOfFirst { it.id == activeExerciseId }
            if (index < 0) return@withTransaction
            val other = exercises.getOrNull(index + if (direction > 0) 1 else -1) ?: return@withTransaction
            activeDao.updateExercise(exercise.copy(position = other.position))
            activeDao.updateExercise(other.copy(position = exercise.position))
            touchActive()
        }
    }

    suspend fun removeExercise(activeExerciseId: Long) {
        database.withTransaction { activeDao.deleteExercise(activeExerciseId); touchActive() } // sets cascade
    }

    suspend fun addExercises(items: List<NewExercise>) {
        if (items.isEmpty()) return
        database.withTransaction {
            val session = activeDao.getSession() ?: return@withTransaction
            val existing = activeDao.getExercises(session.id)
            val existingIds = existing.mapTo(mutableSetOf()) { it.exerciseId }
            var position = (existing.maxOfOrNull { it.position } ?: -1) + 1
            for (item in items) {
                if (!existingIds.add(item.exerciseId)) continue
                val exerciseId = activeDao.insertExercise(ActiveExerciseEntity(
                    sessionId = session.id, exerciseId = item.exerciseId, exerciseName = item.name,
                    isTimed = item.isTimed, position = position++
                ))
                val target = defaultPlannedTarget(item.isTimed)
                activeDao.insertSets((0 until DEFAULT_SET_COUNT).map {
                    ActiveSetEntity(activeExerciseId = exerciseId, position = it, plannedTarget = target,
                        plannedWeightKg = 0.0, actualValue = null, actualWeightKg = null)
                })
            }
            touchActive()
        }
    }

    suspend fun cancel() {
        database.withTransaction {
            val runId = activeDao.getSession()?.runId
            activeDao.deleteActiveSession()
            if (!runId.isNullOrBlank()) sync.markActiveDeleted(runId)
        }
    }

    suspend fun complete(now: Long): CompleteOutcome? = database.withTransaction {
        val active = activeDao.getActive() ?: return@withTransaction null
        val exercises = active.exercises.sortedWith(compareBy({ it.exercise.position }, { it.exercise.id }))
            .map { it.copy(sets = it.sets.sortedWith(compareBy({ it.position }, { it.id }))) }
        if (exercises.none { item -> item.sets.any(::isSetRecorded) }) return@withTransaction null
        val snapshot = active.session
        val historySyncId = snapshot.runId.ifBlank { UUID.randomUUID().toString() }
        val session = SessionEntity(
            workoutId = snapshot.workoutId, workoutName = snapshot.workoutName, programName = snapshot.programName,
            startedAt = snapshot.startedAt, endedAt = now, localDate = snapshot.localDate, syncId = historySyncId
        )
        val sessionId = sessionDao.insertSession(session)
        val loggedSets = mutableListOf<LoggedSetEntity>()
        for (item in exercises) {
            var setNumber = 0
            for (set in item.sets) {
                val actual = set.actualValue ?: continue
                val loggedSet = LoggedSetEntity(
                    sessionId = sessionId, exerciseId = item.exercise.exerciseId, exerciseName = item.exercise.exerciseName,
                    isTimed = item.exercise.isTimed, setNumber = ++setNumber,
                    weightKg = normalizeActualWeight(set.actualWeightKg) ?: 0.0,
                    reps = if (item.exercise.isTimed) 0 else actual, seconds = if (item.exercise.isTimed) actual else 0, completedAt = now
                )
                loggedSets += loggedSet.copy(id = sessionDao.insertSet(loggedSet))
            }
        }
        val finalIds = exercises.map { it.exercise.exerciseId }
        val outcome = CompleteOutcome(
            session = SessionWithSets(session.copy(id = sessionId), loggedSets),
            templateChanged = hasExerciseListChanged(snapshot.baselineExerciseIds, finalIds),
            offer = buildTemplateOffer(snapshot.workoutId, exercises)
        )
        activeDao.deleteActiveSession()
        sync.markDirty(SyncTracker.history(historySyncId), sessionId, historySyncId)
        sync.markActiveDeleted(historySyncId)
        val currentProgram = programDao.getProgram(snapshot.programId)
        activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = currentProgram?.id))
        sync.markSelection(currentProgram?.id, currentProgram?.syncId)
        outcome
    }

    suspend fun applyExerciseListToTemplate(offer: TemplateOffer) {
        database.withTransaction {
            val template = programDao.getWorkoutWithExercises(offer.workoutId) ?: return@withTransaction
            val unusedById = template.exercises.sortedWith(compareBy({ it.exercise.position }, { it.exercise.id }))
                .groupBy { it.exercise.exerciseId }.mapValues { it.value.toMutableList() }
            val keptRowIds = mutableSetOf<Long>()
            val rowsToInsert = mutableListOf<WorkoutExerciseEntity>()
            offer.exercises.forEachIndexed { index, item ->
                val match = unusedById[item.exerciseId]?.removeFirstOrNull()
                if (match != null) {
                    // Keep the existing row and its sets; only its position in the template changes.
                    keptRowIds += match.exercise.id
                    if (match.exercise.position != index) programDao.updateWorkoutExercise(match.exercise.copy(position = index))
                } else rowsToInsert += WorkoutExerciseEntity(
                    workoutId = offer.workoutId, exerciseId = item.exerciseId, exerciseName = item.name,
                    isTimed = item.isTimed, position = index
                )
            }
            template.exercises.forEach { if (it.exercise.id !in keptRowIds) programDao.deleteWorkoutExercise(it.exercise) }
            for (row in rowsToInsert) {
                val newRowId = programDao.insertWorkoutExercise(row)
                val target = defaultPlannedTarget(row.isTimed)
                programDao.insertWorkoutSets((1..DEFAULT_SET_COUNT).map {
                    WorkoutSetEntity(workoutExerciseId = newRowId, setNumber = it, target = target, targetWeightKg = 0.0)
                })
            }
            programDao.getProgram(template.workout.programId)?.let {
                sync.markDirty(SyncTracker.program(it.syncId), it.id, it.syncId)
            }
        }
    }

    suspend fun setCurrentProgram(programId: Long?) {
        database.withTransaction {
            val program = programId?.let { programDao.getProgram(it) }
            activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = program?.id))
            sync.markSelection(program?.id, program?.syncId)
        }
    }

    private suspend fun touchActive() {
        activeDao.getSession()?.runId?.let { sync.markActive(1, it) }
    }

    private fun ActiveSessionWithExercises.normalized() = copy(
        exercises = exercises.sortedWith(compareBy({ it.exercise.position }, { it.exercise.id })).map {
            it.copy(sets = it.sets.sortedWith(compareBy({ it.position }, { it.id })))
        }
    )
}
