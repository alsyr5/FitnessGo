package com.example.fitnessgo.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.fitnessgo.FitnessGoApp
import com.example.fitnessgo.data.exercises.ExerciseListItem
import com.example.fitnessgo.repository.ExerciseRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

data class ExerciseFilters(
    val query: String = "",
    val level: String? = null,
    val equipment: String? = null,
    val muscle: String? = null
)

data class FilterOptions(
    val levels: List<String> = emptyList(),
    val equipment: List<String> = emptyList(),
    val muscles: List<String> = emptyList()
)

data class ExerciseListUiState(
    val filters: ExerciseFilters = ExerciseFilters(),
    val options: FilterOptions = FilterOptions(),
    val items: List<ExerciseListItem> = emptyList()
)
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class ExerciseListViewModel(private val repository: ExerciseRepository) : ViewModel() {

    private val filters = MutableStateFlow(ExerciseFilters())
    private val options = MutableStateFlow(FilterOptions())

    private val results: Flow<List<ExerciseListItem>> = filters
        .debounce { if (it.query.isBlank()) 0L else 250L}
        .distinctUntilChanged()
        .flatMapLatest { f -> repository.search(f.query.trim(), f.level, f.equipment, f.muscle)}

    val state: StateFlow<ExerciseListUiState> =
        combine(filters, options, results) { f, o, items -> ExerciseListUiState(f, o, items) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseListUiState())

    init {
        viewModelScope.launch {
            options.value = FilterOptions(
                levels = repository.levels(),
                equipment = repository.equipmentTypes(),
                muscles = repository.muscles()
            )
        }
    }

    fun onQueryChange(value: String) = filters.update { it.copy(query = value) }
    fun onLevelChange(value: String?) = filters.update { it.copy(level = value) }
    fun onEquipmentChange(value: String?) = filters.update { it.copy(equipment = value) }
    fun onMuscleChange(value: String?) = filters.update { it.copy(muscle = value) }
    fun clearFilters() { filters.value = ExerciseFilters() }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as FitnessGoApp
                ExerciseListViewModel(app.container.exerciseRepository)
            }
        }
    }
}
