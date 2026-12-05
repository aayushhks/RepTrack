package edu.bu.reptrack.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WorkoutOnWatchTest {

    private val fromPhone = mapOf<String, Any?>(
        WatchPaths.KEY_ROUTINE to "Upper body",
        WatchPaths.KEY_EXERCISE to "Bench press",
        WatchPaths.KEY_EXERCISE_SETS to 2,
        WatchPaths.KEY_LAST_WEIGHT to 60f,
        WatchPaths.KEY_LAST_REPS to 8,
        WatchPaths.KEY_UNIT to "kg",
        WatchPaths.KEY_UP_NEXT to "Barbell row",
        WatchPaths.KEY_TOTAL_SETS to 5,
        WatchPaths.KEY_ELAPSED_MS to 60_000L,
        WatchPaths.KEY_REST_LEFT_MS to 39_000L,
        WatchPaths.KEY_REST_TOTAL_MS to 90_000L,
    )

    @Test
    fun readsEverything_withTimesOnTheWatchClock() {
        val workout = WorkoutOnWatch.fromMap(fromPhone, receivedAt = 500_000L, phoneNodeId = "phone-1")!!

        assertEquals("Upper body", workout.routineName)
        assertEquals("Bench press", workout.exercise)
        assertEquals(2, workout.exerciseSets)
        assertEquals(60f, workout.lastWeight)
        assertEquals(8, workout.lastReps)
        assertEquals("Barbell row", workout.upNext)
        assertEquals(5, workout.totalSets)
        assertEquals(440_000L, workout.startedAt)
        assertEquals(539_000L, workout.restEndsAt)
        assertEquals(90_000L, workout.restTotalMs)
        assertEquals("phone-1", workout.phoneNodeId)
    }

    @Test
    fun noRest_noSetYet_nothingNext() {
        val workout = WorkoutOnWatch.fromMap(
            fromPhone - WatchPaths.KEY_LAST_WEIGHT - WatchPaths.KEY_LAST_REPS - WatchPaths.KEY_UP_NEXT +
                (WatchPaths.KEY_REST_LEFT_MS to 0L),
            receivedAt = 1_000L,
            phoneNodeId = null,
        )!!

        assertNull(workout.restEndsAt)
        assertNull(workout.lastWeight)
        assertNull(workout.upNext)
    }

    @Test
    fun withoutARoutineName_itIsNotAWorkout() {
        assertNull(WorkoutOnWatch.fromMap(emptyMap(), receivedAt = 1_000L, phoneNodeId = null))
    }
}
