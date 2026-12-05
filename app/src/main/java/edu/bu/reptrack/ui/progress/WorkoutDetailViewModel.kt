package edu.bu.reptrack.ui.progress

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.bu.reptrack.RepTrackApplication
import edu.bu.reptrack.data.workout.WorkoutRepository
import edu.bu.reptrack.domain.workout.LoggedSet
import edu.bu.reptrack.domain.workout.WorkoutSession
import edu.bu.reptrack.domain.workout.totalVolumeKg
import edu.bu.reptrack.ui.navigation.Routes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** The sets of one exercise in a finished workout, in the order they were done. */
data class ExerciseSets(val name: String, val sets: List<LoggedSet>)

/** Everything the past workout screen needs to draw itself. */
data class WorkoutDetailUiState(
    val isLoading: Boolean = true,
    val session: WorkoutSession? = null,
    val exercises: List<ExerciseSets> = emptyList(),
    /** No workout has this id, for example it was deleted. */
    val notFound: Boolean = false,
    val loadFailed: Boolean = false,
) {
    val setCount: Int get() = exercises.sumOf { it.sets.size }
    val volumeKg: Float get() = totalVolumeKg(exercises.flatMap { it.sets })
}

/**
 * Groups sets by exercise. Exercises come in the order the first set of each was logged, and the
 * sets of an exercise in the order they were done. Plain Kotlin so it is easy to test.
 */
fun groupSetsByExercise(sets: List<LoggedSet>): List<ExerciseSets> =
    sets.sortedWith(compareBy({ it.loggedAt }, { it.id }))
        .groupBy { it.exerciseName }
        .map { (name, exerciseSets) -> ExerciseSets(name, exerciseSets.sortedWith(compareBy({ it.setNumber }, { it.id }))) }

/** A finished workout from the history: what was done, exercise by exercise. */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutDetailViewModel(
    workouts: WorkoutRepository,
    savedState: SavedStateHandle,
) : ViewModel() {

    /** From the navigation route, workout_detail/{workoutId}. */
    val workoutId: Long = checkNotNull(savedState.get<Long>(Routes.ARG_WORKOUT_ID)) { "workout_detail needs a workout id" }

    /** Bumped by Try again, which reads the workout again. */
    private val attempt = MutableStateFlow(0)

    val uiState: StateFlow<WorkoutDetailUiState> = attempt.flatMapLatest {
        combine(workouts.observeSession(workoutId), workouts.observeSets(workoutId)) { session, sets ->
            if (session == null) {
                WorkoutDetailUiState(isLoading = false, notFound = true)
            } else {
                WorkoutDetailUiState(isLoading = false, session = session, exercises = groupSetsByExercise(sets))
            }
        }.catch { emit(WorkoutDetailUiState(isLoading = false, loadFailed = true)) }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WorkoutDetailUiState(),
    )

    fun retry() {
        attempt.update { it + 1 }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as RepTrackApplication).container
                WorkoutDetailViewModel(workouts = container.workoutRepository, savedState = createSavedStateHandle())
            }
        }
    }
}
