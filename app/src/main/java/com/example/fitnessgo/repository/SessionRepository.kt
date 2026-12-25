package com.example.fitnessgo.repository

import com.example.fitnessgo.data.user.SessionDao
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class SessionRepository(private val dao: SessionDao) {
    fun observeWorkoutDates(from: LocalDate, to: LocalDate) =
        dao.observeWorkoutDates(from.toString(), to.toString())
            .map { dates -> dates.map { LocalDate.parse(it) }.toSet() }

    fun observeSessionsOn(date: LocalDate) =
        dao.observeSessionsOn(date.toString()).map { sessions ->
            sessions.map { session ->
                session.copy(sets = session.sets.sortedWith(compareBy({ it.completedAt }, { it.id })))
            }
        }

    fun observeSummary(from: LocalDate, to: LocalDate) =
        dao.observeSummary(from.toString(), to.toString())
}
