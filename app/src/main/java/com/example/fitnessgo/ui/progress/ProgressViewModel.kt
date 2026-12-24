package com.example.fitnessgo.ui.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fitnessgo.FitnessGoApp
import com.example.fitnessgo.data.user.PeriodSummary
import com.example.fitnessgo.data.user.SessionDao
import com.example.fitnessgo.data.user.SessionWithSets
import com.example.fitnessgo.debug.DemoData
import com.example.fitnessgo.repository.SessionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class ProgressViewModel(
    private val sessions: SessionRepository,
    private val demoDao: SessionDao
) : ViewModel() {

    private val _selected = MutableStateFlow(LocalDate.now())
    val selected: StateFlow<LocalDate> = _selected

    private val visibleMonth = _selected.map { YearMonth.from(it) }.distinctUntilChanged()
    private val share = SharingStarted.WhileSubscribed(5_000)

    val workoutDates: StateFlow<Set<LocalDate>> = visibleMonth
        .flatMapLatest { m -> sessions.observeWorkoutDates(m.atDay(1).minusDays(7), m.atEndOfMonth().plusDays(7)) }
        .stateIn(viewModelScope, share, emptySet())

    val summary: StateFlow<PeriodSummary> = visibleMonth
        .flatMapLatest { m -> sessions.observeSummary(m.atDay(1), m.atEndOfMonth()) }
        .stateIn(viewModelScope, share, PeriodSummary(0, 0.0))

    val daySessions: StateFlow<List<SessionWithSets>> = _selected
        .flatMapLatest { sessions.observeSessionsOn(it) }
        .stateIn(viewModelScope, share, emptyList())

    fun select(date: LocalDate) { _selected.value = date }
    fun shiftMonths(n: Long) { _selected.update { it.plusMonths(n) } }
    fun shiftWeeks(n: Long) { _selected.update { it.plusWeeks(n) } }
    fun today() { _selected.value = LocalDate.now() }

    fun seedDemo() { viewModelScope.launch { DemoData.seed(demoDao) } }
    fun clearDemo() { viewModelScope.launch { DemoData.clear(demoDao) } }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FitnessGoApp
                ProgressViewModel(app.container.sessionRepository, app.container.userDatabase.sessionDao())
            }
        }
    }
}