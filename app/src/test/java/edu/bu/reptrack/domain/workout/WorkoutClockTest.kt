package edu.bu.reptrack.domain.workout

import org.junit.Assert.assertEquals
import org.junit.Test

class WorkoutClockTest {

    @Test
    fun minutesAndSeconds_underAnHour() {
        assertEquals("0:00", WorkoutClock.format(0))
        assertEquals("0:59", WorkoutClock.format(59_999))
        assertEquals("4:07", WorkoutClock.format(247_000))
        assertEquals("59:59", WorkoutClock.format(3_599_000))
    }

    @Test
    fun hoursAfterAnHour() {
        assertEquals("1:00:00", WorkoutClock.format(3_600_000))
        assertEquals("1:02:45", WorkoutClock.format(3_765_000))
    }

    @Test
    fun aClockThatGoesBack_showsZero() {
        assertEquals("0:00", WorkoutClock.format(-5_000))
    }
}
