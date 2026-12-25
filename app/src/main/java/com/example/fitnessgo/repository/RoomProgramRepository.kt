package com.example.fitnessgo.repository

import androidx.room.withTransaction
import com.example.fitnessgo.data.user.CurrentProgramStateEntity
import com.example.fitnessgo.data.user.ProgramEntity
import com.example.fitnessgo.data.user.UserDatabase
import com.example.fitnessgo.data.user.WorkoutEntity
import com.example.fitnessgo.sync.SyncTracker
import java.util.UUID

class RoomProgramRepository(private val database: UserDatabase) : ProgramRepository {
    private val dao = database.programDao()
    private val activeDao = database.activeSessionDao()
    private val sync = SyncTracker(database.syncDao())

    override fun observePrograms() = dao.observePrograms()
    override suspend fun getProgram(id: Long) = dao.getProgram(id)

    override suspend fun createProgram(name: String): Long = database.withTransaction {
        val syncId = UUID.randomUUID().toString()
        val id = dao.insertProgram(ProgramEntity(name = name, syncId = syncId))
        sync.markDirty(SyncTracker.program(syncId), id, syncId)
        id
    }

    override suspend fun renameProgram(id: Long, name: String) {
        database.withTransaction {
            val program = dao.getProgram(id) ?: return@withTransaction
            dao.updateProgram(program.copy(name = name))
            sync.markDirty(SyncTracker.program(program.syncId), program.id, program.syncId)
        }
    }

    override suspend fun deleteProgram(id: Long) {
        database.withTransaction {
            val program = dao.getProgram(id) ?: return@withTransaction
            val wasSelected = activeDao.getStoredProgramId() == id
            dao.deleteProgram(program)
            sync.markDeleted(SyncTracker.program(program.syncId), program.syncId)
            val state = database.syncDao().getState()
            val unresolvedMatches = state?.unresolvedProgramSyncId == program.syncId
            if (wasSelected || unresolvedMatches) {
                if (wasSelected) activeDao.upsertCurrentProgram(CurrentProgramStateEntity(programId = null))
                sync.markSelection(activeDao.getStoredProgramId(), null)
            }
        }
    }

    override fun observeWorkouts(programId: Long) = dao.observeWorkouts(programId)

    override suspend fun addWorkout(programId: Long, name: String): Long = database.withTransaction {
        val program = dao.getProgram(programId) ?: return@withTransaction 0L
        val position = dao.nextWorkoutPosition(programId)
        val id = dao.insertWorkout(
            WorkoutEntity(
                programId = programId,
                name = name,
                position = position,
                syncId = UUID.randomUUID().toString()
            )
        )
        sync.markDirty(SyncTracker.program(program.syncId), program.id, program.syncId)
        id
    }

    override suspend fun renameWorkout(workout: WorkoutEntity, name: String) {
        database.withTransaction {
            dao.updateWorkout(workout.copy(name = name))
            markProgram(workout.programId)
        }
    }

    override suspend fun deleteWorkout(workout: WorkoutEntity) {
        database.withTransaction {
            val programId = workout.programId
            dao.deleteWorkout(workout)
            markProgram(programId)
        }
    }

    private suspend fun markProgram(programId: Long) {
        val program = dao.getProgram(programId) ?: return
        sync.markDirty(SyncTracker.program(program.syncId), program.id, program.syncId)
    }
}
