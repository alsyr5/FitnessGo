package com.example.fitnessgo.repository

import com.example.fitnessgo.data.user.SessionDao
import com.example.fitnessgo.data.user.PeriodSummary
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class RoomSessionRepository(private val dao: SessionDao) : SessionRepository {

    override fun observeWorkoutDates(from: LocalDate, to: LocalDate): Flow<Set<LocalDate>> =
        dao.observeWorkoutDates(from.toString(), to.toString())
            .map { list -> list.map { LocalDate.parse(it) }.toSet() }

    override fun observeSessionsOn(date: LocalDate) =
        dao.observeSessionsOn(date.toString()).map { sessions ->
            sessions.map { s -> s.copy(sets = s.sets.sortedWith(compareBy({ it.completedAt }, { it.id }))) }
        }

    override fun observeSummary(from: LocalDate, to: LocalDate): Flow<PeriodSummary> =
        dao.observeSummary(from.toString(), to.toString())
}