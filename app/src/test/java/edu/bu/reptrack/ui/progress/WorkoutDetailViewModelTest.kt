package edu.bu.reptrack.ui.progress

import androidx.lifecycle.SavedStateHandle
import edu.bu.reptrack.domain.workout.LoggedSet
import edu.bu.reptrack.testing.FakeWorkoutRepository
import edu.bu.reptrack.testing.MainDispatcherRule
import edu.bu.reptrack.ui.navigation.Routes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutDetailViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var clock = 1_000L
    private val workouts = FakeWorkoutRepository(now = { clock })

    private fun TestScope.open(id: Long): WorkoutDetailViewModel {
        val viewModel = WorkoutDetailViewModel(workouts, SavedStateHandle(mapOf(Routes.ARG_WORKOUT_ID to id)))
        // uiState only updates while someone collects it, like the screen does.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private suspend fun log(id: Long, exercise: String, kg: Float, reps: Int) {
        clock += 1_000
        workouts.addSet(id, exercise, kg, reps)
    }

    @Test
    fun aPastWorkout_showsEachExerciseWithItsSetsInOrder() = runTest {
        val id = workouts.startSession("upper", "Upper body")
        log(id, "Bench press", 60f, 10)
        log(id, "Row", 50f, 12)
        log(id, "Bench press", 65f, 8)
        workouts.finishSession(id)

        val state = open(id).uiState.value

        assertFalse(state.isLoading)
        assertEquals("Upper body", state.session?.name)
        assertEquals(listOf("Bench press", "Row"), state.exercises.map { it.name })
        assertEquals(listOf(60f to 10, 65f to 8), state.exercises[0].sets.map { it.weightKg to it.reps })
        assertEquals(3, state.setCount)
        assertEquals(60f * 10 + 50f * 12 + 65f * 8, state.volumeKg, 0.01f)
    }

    @Test
    fun aWorkoutThatIsNotThere_saysSo() = runTest {
        val state = open(99).uiState.value

        assertTrue(state.notFound)
        assertFalse(state.isLoading)
    }

    @Test
    fun groupSetsByExercise_keepsFirstSeenOrder_andNumbersEachExerciseInOrder() {
        val sets = listOf(
            LoggedSet(3, 1, "Squat", 2, 80f, 5, 30),
            LoggedSet(1, 1, "Squat", 1, 70f, 5, 10),
            LoggedSet(2, 1, "Lunge", 1, 20f, 10, 20),
        )

        val grouped = groupSetsByExercise(sets)

        assertEquals(listOf("Squat", "Lunge"), grouped.map { it.name })
        assertEquals(listOf(1, 2), grouped[0].sets.map { it.setNumber })
        assertNotNull(grouped.firstOrNull { it.name == "Lunge" })
    }
}
