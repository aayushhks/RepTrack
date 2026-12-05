package edu.bu.reptrack.data.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WatchWorkoutTest {

    private val workout = WatchWorkout(
        routineName = "Upper body",
        exercise = "Bench press",
        exerciseSets = 2,
        lastWeight = 60f,
        lastReps = 8,
        unitLabel = "kg",
        upNext = "Barbell row",
        totalSets = 5,
        startedAt = 1_000L,
        restEndsAt = 100_000L,
        restTotalMs = 90_000L,
    )

    @Test
    fun toMap_sendsHowLong_notClockTimes() {
        val map = workout.toMap(now = 61_000L)

        assertEquals("Upper body", map[WatchPaths.KEY_ROUTINE])
        assertEquals("Bench press", map[WatchPaths.KEY_EXERCISE])
        assertEquals(2, map[WatchPaths.KEY_EXERCISE_SETS])
        assertEquals(60f, map[WatchPaths.KEY_LAST_WEIGHT])
        assertEquals(8, map[WatchPaths.KEY_LAST_REPS])
        assertEquals("Barbell row", map[WatchPaths.KEY_UP_NEXT])
        assertEquals(5, map[WatchPaths.KEY_TOTAL_SETS])
        assertEquals(60_000L, map[WatchPaths.KEY_ELAPSED_MS])
        assertEquals(39_000L, map[WatchPaths.KEY_REST_LEFT_MS])
        assertEquals(90_000L, map[WatchPaths.KEY_REST_TOTAL_MS])
    }

    @Test
    fun toMap_noRest_noSetYet_nothingNext() {
        val map = workout.copy(restEndsAt = null, lastWeight = null, lastReps = null, upNext = null).toMap(now = 5_000L)

        assertEquals(0L, map[WatchPaths.KEY_REST_LEFT_MS])
        assertFalse(map.containsKey(WatchPaths.KEY_LAST_WEIGHT))
        assertFalse(map.containsKey(WatchPaths.KEY_LAST_REPS))
        assertFalse(map.containsKey(WatchPaths.KEY_UP_NEXT))
    }

    @Test
    fun toMap_aRestThatIsOver_isZero_notNegative() {
        assertEquals(0L, workout.toMap(now = 200_000L)[WatchPaths.KEY_REST_LEFT_MS])
    }
}
