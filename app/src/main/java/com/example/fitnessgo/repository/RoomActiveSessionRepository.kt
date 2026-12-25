package com.example.fitnessgo.repository

import androidx.room.withTransaction
import com.example.fitnessgo.data.user.ActiveExerciseEntity
import com.example.fitnessgo.data.user.ActiveSessionEntity
import com.example.fitnessgo.data.user.ActiveSessionWithExercises
import com.example.fitnessgo.data.user.ActiveSetEntity
import com.example.fitnessgo.data.user.CurrentProgramStateEntity
import com.example.fitnessgo.data.user.LoggedSetEntity
import com.example.fitnessgo.data.user.SessionEntity
import com.example.fitnessgo.data.user.UserDatabase
import com.example.fitnessgo.data.user.WorkoutExerciseEntity
import com.example.fitnessgo.data.user.WorkoutSetEntity
import com.example.fitnessgo.domain.DEFAULT_SET_COUNT
import com.example.fitnessgo.domain.buildTemplateOffer
import com.example.fitnessgo.domain.defaultPlannedTarget
import com.example.fitnessgo.domain.encodeExerciseIds
import com.example.fitnessgo.domain.hasExerciseListChanged
import com.example.fitnessgo.domain.isSetRecorded
import com.example.fitnessgo.domain.normalizeActualValue
import com.example.fitnessgo.domain.normalizeActualWeight
import com.example.fitnessgo.sync.SyncTracker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class RoomActiveSessionRepository(private val database: UserDatabase) : ActiveSessionRepository {
    private val activeDao = database.activeSessionDao()
    private val programDao = database.programDao()
    private val sessionDao = database.sessionDao()
    private val sync = SyncTracker(database.syncDao())

    override fun observeActive(): Flow<ActiveSessionWithExercises?> =
        activeDao.observeActive().map { it?.normalized() }

    override fun observeCurrentProgramId(): Flow<Long?> =
        activeDao.observeCurrentProgramId()

    override suspend fun start(
        workoutId: Long,
        programId: Long,
        now: Long,
        localDate: String
    ): Boolean = database.withTransaction {
        val program = programDao.getProgram(programId) ?: return@withTransaction false
        val template = programDao.getWorkoutWithExercises(workoutId)
            ?: return@withTransaction false
        if (template.workout.programId != programId) return@withTransaction false

        val exercises = template.exercises
            .sortedWith(compareBy({ it.exercise.position }, { it.exercise.id }))
            .map { item ->
                item.copy(
                    sets = item.sets.sortedWith(compareBy({ it.setNumber }, { it.id }))
                )
            }

        // Replace any prior running copy (cascade removes its exercises/sets).
        activeDao.deleteActiveSession()
        val runId = UUID.randomUUID().toString()
        activeDao.insertSession(
            ActiveSessionEntity(
                id = 1,
                programId = programId,
                programName = program.name,
                workoutId = workoutId,
                workoutName = template.workout.name,
                startedAt = now,
                localDate = localDate,
                baselineExerciseIds = encodeExerciseIds(exercises.map { it.exercise.exerciseId }),
                runId = runId,
                workoutSyncId = template.workout.syncId
            )
        )
        exercises.forEachIndexed { exerciseIndex, item ->
            val activeExerciseId = activeDao.insertExercise(
                ActiveExerciseEntity(
                    sessionId = 1,
                    exerciseId = item.exercise.exerciseId,
                    exerciseName = item.exercise.exerciseName,
                    isTimed = item.exercise.isTimed,
                    position = exerciseIndex
                )
            )
            if (item.sets.isNotEmpty()) {
                activeDao.insertSets(
                    item.sets.mapIndexed { setIndex, set ->
                        ActiveSetEntity(
                            activeExerciseId = activeExerciseId,
                            position = setIndex,
                            plannedTarget = set.target,
                            plannedWeightKg = set.targetWeightKg,
                            actualValue = null,
                            actualWeightKg = null
                        )
                    }
                )
            }
        }
        activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = programId))
        sync.markActive(1, runId)
        sync.markSelection(programId, program.syncId)
        true
    }

    override suspend fun setActualValue(setId: Long, value: Int?) {
        database.withTransaction {
            activeDao.updateActualValue(setId, normalizeActualValue(value))
            touchActive()
        }
    }

    override suspend fun setActualWeight(setId: Long, kg: Double?) {
        database.withTransaction {
            activeDao.updateActualWeight(setId, normalizeActualWeight(kg))
            touchActive()
        }
    }

    override suspend fun addSet(activeExerciseId: Long) {
        database.withTransaction {
            val exercise = activeDao.getExercise(activeExerciseId) ?: return@withTransaction
            val sets = activeDao.getSets(activeExerciseId)
            val last = sets.lastOrNull()
            activeDao.insertSet(
                ActiveSetEntity(
                    activeExerciseId = activeExerciseId,
                    position = (sets.maxOfOrNull { it.position } ?: -1) + 1,
                    plannedTarget = last?.plannedTarget
                        ?: defaultPlannedTarget(exercise.isTimed),
                    plannedWeightKg = last?.plannedWeightKg ?: 0.0,
                    actualValue = null,
                    actualWeightKg = null
                )
            )
            touchActive()
        }
    }

    override suspend fun removeSet(setId: Long) {
        database.withTransaction {
            val set = activeDao.getSet(setId) ?: return@withTransaction
            if (activeDao.countSets(set.activeExerciseId) <= 1) return@withTransaction
            activeDao.deleteSet(setId)
            touchActive()
        }
    }

    override suspend fun moveExercise(activeExerciseId: Long, direction: Int) {
        if (direction == 0) return
        database.withTransaction {
            val exercise = activeDao.getExercise(activeExerciseId) ?: return@withTransaction
            val exercises = activeDao.getExercises(exercise.sessionId)
            val index = exercises.indexOfFirst { it.id == activeExerciseId }
            if (index < 0) return@withTransaction
            val otherIndex = index + if (direction > 0) 1 else -1
            if (otherIndex !in exercises.indices) return@withTransaction
            val other = exercises[otherIndex]
            activeDao.updateExercise(exercise.copy(position = other.position))
            activeDao.updateExercise(other.copy(position = exercise.position))
            touchActive()
        }
    }

    override suspend fun removeExercise(activeExerciseId: Long) {
        // The foreign key cascade removes the exercise's sets.
        database.withTransaction {
            activeDao.deleteExercise(activeExerciseId)
            touchActive()
        }
    }

    override suspend fun addExercises(items: List<NewExercise>) {
        if (items.isEmpty()) return
        database.withTransaction {
            val session = activeDao.getSession() ?: return@withTransaction
            val existing = activeDao.getExercises(session.id)
            val existingIds = existing.mapTo(mutableSetOf()) { it.exerciseId }
            var position = (existing.maxOfOrNull { it.position } ?: -1) + 1
            for (item in items) {
                if (!existingIds.add(item.exerciseId)) continue
                val activeExerciseId = activeDao.insertExercise(
                    ActiveExerciseEntity(
                        sessionId = session.id,
                        exerciseId = item.exerciseId,
                        exerciseName = item.name,
                        isTimed = item.isTimed,
                        position = position++
                    )
                )
                val target = defaultPlannedTarget(item.isTimed)
                activeDao.insertSets(
                    (0 until DEFAULT_SET_COUNT).map { setIndex ->
                        ActiveSetEntity(
                            activeExerciseId = activeExerciseId,
                            position = setIndex,
                            plannedTarget = target,
                            plannedWeightKg = 0.0,
                            actualValue = null,
                            actualWeightKg = null
                        )
                    }
                )
            }
            touchActive()
        }
    }

    override suspend fun cancel() {
        database.withTransaction {
            val runId = activeDao.getSession()?.runId
            activeDao.deleteActiveSession()
            if (!runId.isNullOrBlank()) sync.markActiveDeleted(runId)
        }
    }

    override suspend fun complete(now: Long): CompleteOutcome? = database.withTransaction {
        val active = activeDao.getActive() ?: return@withTransaction null
        val exercises = active.exercises
            .sortedWith(compareBy({ it.exercise.position }, { it.exercise.id }))
            .map { item ->
                item.copy(
                    sets = item.sets.sortedWith(compareBy({ it.position }, { it.id }))
                )
            }
        if (exercises.none { item -> item.sets.any(::isSetRecorded) }) {
            return@withTransaction null
        }

        val snapshot = active.session
        val historySyncId = snapshot.runId.ifBlank { UUID.randomUUID().toString() }
        val sessionId = sessionDao.insertSession(
            SessionEntity(
                workoutId = snapshot.workoutId,
                workoutName = snapshot.workoutName,
                programName = snapshot.programName,
                startedAt = snapshot.startedAt,
                endedAt = now,
                localDate = snapshot.localDate,
                syncId = historySyncId
            )
        )
        for (item in exercises) {
            var setNumber = 0
            for (set in item.sets) {
                val actual = set.actualValue ?: continue
                sessionDao.insertSet(
                    LoggedSetEntity(
                        sessionId = sessionId,
                        exerciseId = item.exercise.exerciseId,
                        exerciseName = item.exercise.exerciseName,
                        isTimed = item.exercise.isTimed,
                        setNumber = ++setNumber,
                        weightKg = normalizeActualWeight(set.actualWeightKg) ?: 0.0,
                        reps = if (item.exercise.isTimed) 0 else actual,
                        seconds = if (item.exercise.isTimed) actual else 0,
                        completedAt = now
                    )
                )
            }
        }

        val finalIds = exercises.map { it.exercise.exerciseId }
        val outcome = CompleteOutcome(
            sessionId = sessionId,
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

    override suspend fun applyExerciseListToTemplate(offer: TemplateOffer) {
        database.withTransaction {
            val template = programDao.getWorkoutWithExercises(offer.workoutId)
                ?: return@withTransaction
            val unusedById = template.exercises
                .sortedWith(compareBy({ it.exercise.position }, { it.exercise.id }))
                .groupBy { it.exercise.exerciseId }
                .mapValues { it.value.toMutableList() }

            val keptRowIds = mutableSetOf<Long>()
            val rowsToInsert = mutableListOf<WorkoutExerciseEntity>()
            offer.exercises.forEachIndexed { index, item ->
                val match = unusedById[item.exerciseId]?.removeFirstOrNull()
                if (match != null) {
                    // Keep the existing row (name/isTimed) and all of its sets untouched;
                    // only its position in the template changes.
                    keptRowIds += match.exercise.id
                    if (match.exercise.position != index) {
                        programDao.updateWorkoutExercise(match.exercise.copy(position = index))
                    }
                } else {
                    rowsToInsert += WorkoutExerciseEntity(
                        workoutId = offer.workoutId,
                        exerciseId = item.exerciseId,
                        exerciseName = item.name,
                        isTimed = item.isTimed,
                        position = index
                    )
                }
            }

            // Template exercises no longer offered are removed (their sets cascade).
            template.exercises.forEach { item ->
                if (item.exercise.id !in keptRowIds) {
                    programDao.deleteWorkoutExercise(item.exercise)
                }
            }
            for (row in rowsToInsert) {
                val newRowId = programDao.insertWorkoutExercise(row)
                val target = defaultPlannedTarget(row.isTimed)
                programDao.insertWorkoutSets(
                    (1..DEFAULT_SET_COUNT).map { setNumber ->
                        WorkoutSetEntity(
                            workoutExerciseId = newRowId,
                            setNumber = setNumber,
                            target = target,
                            targetWeightKg = 0.0
                        )
                    }
                )
            }
            val program = programDao.getProgram(template.workout.programId)
            if (program != null) {
                sync.markDirty(SyncTracker.program(program.syncId), program.id, program.syncId)
            }
        }
    }

    override suspend fun setCurrentProgram(programId: Long?) {
        database.withTransaction {
            val resolved = programId?.takeIf { programDao.getProgram(it) != null }
            activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = resolved))
            val program = resolved?.let { programDao.getProgram(it) }
            sync.markSelection(program?.id, program?.syncId)
        }
    }

    private suspend fun touchActive() {
        val runId = activeDao.getSession()?.runId ?: return
        sync.markActive(1, runId)
    }

    private fun ActiveSessionWithExercises.normalized(): ActiveSessionWithExercises =
        copy(
            exercises = exercises
                .sortedWith(compareBy({ it.exercise.position }, { it.exercise.id }))
                .map { item ->
                    item.copy(
                        sets = item.sets.sortedWith(compareBy({ it.position }, { it.id }))
                    )
                }
        )
}
