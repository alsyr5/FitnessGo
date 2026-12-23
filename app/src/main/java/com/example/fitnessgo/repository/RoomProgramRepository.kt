package com.example.fitnessgo.repository

import com.example.fitnessgo.data.user.*

class RoomProgramRepository(private val dao: ProgramDao) : ProgramRepository {

    override fun observePrograms() = dao.observePrograms()
    override suspend fun getProgram(id: Long) = dao.getProgram(id)
    override suspend fun createProgram(name: String) = dao.insertProgram(ProgramEntity(name = name))

    override suspend fun renameProgram(id: Long, name: String) {
        dao.getProgram(id)?.let { dao.updateProgram(it.copy(name = name)) }
    }

    override suspend fun deleteProgram(id: Long) {
        dao.getProgram(id)?.let { dao.deleteProgram(it) }
    }

    override fun observeWorkouts(programId: Long) = dao.observeWorkouts(programId)

    override suspend fun addWorkout(programId: Long, name: String): Long {
        val position = dao.nextWorkoutPosition(programId)
        return dao.insertWorkout(WorkoutEntity(programId = programId, name = name, position = position))
    }

    override suspend fun renameWorkout(workout: WorkoutEntity, name: String) =
        dao.updateWorkout(workout.copy(name = name))

    override suspend fun deleteWorkout(workout: WorkoutEntity) = dao.deleteWorkout(workout)
}