package edu.bu.reptrack.ui.session

import edu.bu.reptrack.domain.units.WeightUnit
import edu.bu.reptrack.domain.workout.LoggedSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchWorkoutsTest {

    private fun set(id: Long, exercise: String, kg: Float, reps: Int, at: Long) = LoggedSet(id, 1, exercise, 1, kg, reps, at)

    private val state = WorkoutSessionUiState(
        routineName = "Full body A",
        startedAt = 1_000L,
        exercises = listOf(ExerciseUi("Squat"), ExerciseUi("Bench press"), ExerciseUi("Plank")),
    )

    @Test
    fun beforeAnySet_theFirstExercise_andTheNextOne() {
        val watch = watchWorkoutOf(state, WeightUnit.KG)!!

        assertEquals("Full body A", watch.routineName)
        assertEquals("Squat", watch.exercise)
        assertEquals(0, watch.exerciseSets)
        assertNull(watch.lastWeight)
        assertEquals("Bench press", watch.upNext)
        assertEquals(1_000L, watch.startedAt)
        assertNull(watch.restEndsAt)
    }

    @Test
    fun theExerciseWithTheLatestSet_isTheOneBeingDone() {
        val withSets = state.copy(
            exercises = listOf(
                ExerciseUi("Squat", listOf(set(1, "Squat", 100f, 5, at = 10))),
                ExerciseUi("Bench press", listOf(set(2, "Bench press", 60f, 8, at = 20), set(3, "Bench press", 62.5f, 6, at = 30))),
                ExerciseUi("Plank"),
            ),
            setCount = 3,
        )

        val watch = watchWorkoutOf(withSets, WeightUnit.KG)!!

        assertEquals("Bench press", watch.exercise)
        assertEquals(2, watch.exerciseSets)
        assertEquals(62.5f, watch.lastWeight)
        assertEquals(6, watch.lastReps)
        assertEquals("Plank", watch.upNext)
        assertEquals(3, watch.totalSets)
    }

    @Test
    fun weights_goInTheUsersUnit() {
        val inPounds = state.copy(exercises = listOf(ExerciseUi("Squat", listOf(set(1, "Squat", 100f, 5, at = 10)))))

        val watch = watchWorkoutOf(inPounds, WeightUnit.LB)!!

        assertEquals("lb", watch.unitLabel)
        assertEquals(220.46f, watch.lastWeight!!, 0.01f)
    }

    @Test
    fun aRunningRest_goesToTheWatch() {
        val watch = watchWorkoutOf(state.copy(rest = RestTimerUi(endsAt = 95_000L, totalMs = 90_000L)), WeightUnit.KG)!!

        assertEquals(95_000L, watch.restEndsAt)
        assertEquals(90_000L, watch.restTotalMs)
    }

    @Test
    fun aFreeWorkoutWithNoExercises_stillShows() {
        val watch = watchWorkoutOf(state.copy(exercises = emptyList()), WeightUnit.KG)!!

        assertEquals("", watch.exercise)
        assertNull(watch.upNext)
    }

    @Test
    fun anEndedWorkout_clearsTheWatch() {
        assertNull(watchWorkoutOf(state.copy(outcome = SessionOutcome.FINISHED), WeightUnit.KG))
        assertNull(watchWorkoutOf(state.copy(outcome = SessionOutcome.DISCARDED), WeightUnit.KG))
    }
}
