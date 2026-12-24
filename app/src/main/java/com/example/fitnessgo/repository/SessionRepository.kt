package com.example.fitnessgo.repository

import com.example.fitnessgo.data.user.PeriodSummary
import com.example.fitnessgo.data.user.SessionWithSets
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface SessionRepository {
    fun observeWorkoutDates(from: LocalDate, to: LocalDate): Flow<Set<LocalDate>>
    fun observeSessionsOn(date: LocalDate): Flow<List<SessionWithSets>>
    fun observeSummary(from: LocalDate, to: LocalDate): Flow<PeriodSummary>
}