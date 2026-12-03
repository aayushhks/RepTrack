package edu.bu.reptrack.ui.session

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.bu.reptrack.RepTrackApplication
import edu.bu.reptrack.data.exercise.ExerciseRepository
import edu.bu.reptrack.domain.exercise.CatalogMatch
import edu.bu.reptrack.domain.exercise.filterExercises
import edu.bu.reptrack.ui.plan.ExercisePickerUiState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * The catalog search for adding an exercise to the workout in progress. It only searches: the
 * pick itself goes back to the workout, which adds it. A typed name the catalog does not have can
 * be added as the user's own, like on the routine picker.
 */
class SessionPickerViewModel(
    catalog: ExerciseRepository,
    private val savedState: SavedStateHandle,
) : ViewModel() {

    private val query = savedState.getStateFlow(KEY_QUERY, "")

    val uiState: StateFlow<ExercisePickerUiState> = combine(
        catalog.observeExercises().catch { emit(emptyList()) },
        query,
    ) { all, text ->
        val typed = text.trim()
        ExercisePickerUiState(
            isLoading = false,
            query = text,
            results = filterExercises(all, text, category = null),
            customName = typed.takeIf { name ->
                name.isNotEmpty() && all.none { CatalogMatch.squash(it.name) == CatalogMatch.squash(name) }
            },
            catalogEmpty = all.isEmpty(),
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ExercisePickerUiState(),
    )

    fun onQueryChange(text: String) {
        savedState[KEY_QUERY] = text
    }

    companion object {
        private const val KEY_QUERY = "session_picker_query"

        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as RepTrackApplication).container
                SessionPickerViewModel(container.exerciseRepository, createSavedStateHandle())
            }
        }
    }
}
