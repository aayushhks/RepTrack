package edu.bu.reptrack.domain.workout

import edu.bu.reptrack.domain.run.RunSummary
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WeekRingsTest {

    private val zone = ZoneOffset.UTC
    private fun at(date: String, hour: Int = 12) = LocalDate.parse(date).atTime(hour, 0).toInstant(zone).toEpochMilli()

    // Wednesday, November 18, 2026. The week started on Monday the 16th.
    private val now = at("2026-11-18")
    private val minute = 60_000L

    private fun workout(start: Long, minutes: Long) =
        SessionSummary(WorkoutSession(start, "upper", "Upper body", startedAt = start, finishedAt = start + minutes * minute), 3, 9, 1000f)

    private fun run(end: Long, minutes: Long, meters: Double) =
        RunSummary(startedAt = end - minutes * minute, finishedAt = end, distanceM = meters, durationMs = minutes * minute, calories = 200)

    @Test
    fun countsOnlyThisWeek_workoutsMinutesAndDistance() {
        val rings = WeekRings.thisWeek(
            history = listOf(workout(at("2026-11-16"), 50), workout(at("2026-11-17"), 40), workout(at("2026-11-13"), 60)),
            runs = listOf(run(at("2026-11-18"), 30, 5_200.0), run(at("2026-11-14"), 30, 4_000.0)),
            trainingDays = 4,
            nowMillis = now,
            zone = zone,
        )

        assertEquals(2, rings.workouts)
        assertEquals(4, rings.workoutsGoal)
        assertEquals(120, rings.activeMinutes)
        assertEquals(5_200.0, rings.distanceM, 0.01)
        assertEquals(0.5f, rings.workoutsFraction, 0.001f)
        assertEquals(0.8f, rings.minutesFraction, 0.001f)
        assertEquals(0.52f, rings.distanceFraction, 0.001f)
        assertFalse(rings.allClosed)
    }

    @Test
    fun aWorkoutPickedUpDaysLater_countsAtMostThreeHours() {
        val rings = WeekRings.thisWeek(listOf(workout(at("2026-11-16", 8), 2 * 24 * 60)), emptyList(), 3, now, zone)

        assertEquals(180, rings.activeMinutes)
    }

    @Test
    fun goingPastAGoal_showsAFullRing_andAllThreeClose() {
        val rings = WeekRings(workouts = 5, workoutsGoal = 4, activeMinutes = 200, distanceM = 12_000.0)

        assertEquals(1f, rings.workoutsFraction)
        assertEquals(1f, rings.minutesFraction)
        assertEquals(1f, rings.distanceFraction)
        assertTrue(rings.allClosed)
    }

    @Test
    fun anEmptyWeek_isAllZero_andAPlanWithNoDaysStillHasAGoalOfOne() {
        val rings = WeekRings.thisWeek(emptyList(), emptyList(), trainingDays = 0, nowMillis = now, zone = zone)

        assertEquals(0, rings.workouts)
        assertEquals(1, rings.workoutsGoal)
        assertEquals(0f, rings.minutesFraction)
        assertEquals(WeekRings.MINUTES_GOAL, rings.minutesGoal)
    }

    @Test
    fun theUsersOwnGoals_setHowFullTheRingsAre() {
        val rings = WeekRings.thisWeek(
            history = listOf(workout(at("2026-11-16"), 60)),
            runs = listOf(run(at("2026-11-17"), 40, 5_000.0)),
            trainingDays = 3,
            nowMillis = now,
            zone = zone,
            minutesGoal = 300,
            distanceGoalM = 20_000.0,
        )

        assertEquals(300, rings.minutesGoal)
        assertEquals(20_000.0, rings.distanceGoalM, 0.01)
        assertEquals(100f / 300f, rings.minutesFraction, 0.001f)
        assertEquals(0.25f, rings.distanceFraction, 0.001f)
    }

    @Test
    fun theDefaults_areTheWhoMinimum_andThatTimeAsABriskWalk() {
        assertEquals(150, WeekRings.MINUTES_GOAL)
        // 150 minutes at 2.5 mph is 6.25 miles, about 10 km.
        val briskWalkMeters = 150.0 / 60.0 * 2.5 * 1_609.344
        assertEquals(briskWalkMeters, WeekRings.DISTANCE_GOAL_M, 100.0)
    }
}
