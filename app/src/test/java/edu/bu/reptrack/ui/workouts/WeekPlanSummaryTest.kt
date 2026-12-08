package edu.bu.reptrack.ui.workouts

import edu.bu.reptrack.domain.workout.PlanDay
import edu.bu.reptrack.domain.workout.PlanDayStatus
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Test

class WeekPlanSummaryTest {

    private val monday = LocalDate.parse("2026-12-07")

    private fun day(offset: Long, training: Boolean, routine: String?, status: PlanDayStatus) = PlanDay(
        date = monday.plusDays(offset),
        isToday = offset == 1L,
        isTrainingDay = training,
        routineId = routine?.lowercase(),
        routineName = routine,
        status = status,
    )

    @Test
    fun listsOnlyTrainingDays_notAWorkoutOnADayOff() {
        // Plan: Monday, Thursday and Friday. The extra workout on Tuesday belongs in the day strip.
        val week = listOf(
            day(0, true, "Upper body", PlanDayStatus.MISSED),
            day(1, false, "Upper body", PlanDayStatus.DONE),
            day(2, false, null, PlanDayStatus.REST),
            day(3, true, "Upper body", PlanDayStatus.PLANNED),
            day(4, true, "Lower body", PlanDayStatus.PLANNED),
            day(5, false, null, PlanDayStatus.REST),
            day(6, false, null, PlanDayStatus.REST),
        )

        assertEquals("Mon Upper body  ·  Thu Upper body  ·  Fri Lower body", weekPlanSummary(week, Locale.US))
    }

    @Test
    fun keepsATrainingDayThatIsDone() {
        val week = listOf(
            day(0, true, "Full body A", PlanDayStatus.DONE),
            day(2, true, "Full body B", PlanDayStatus.PLANNED),
        )

        assertEquals("Mon Full body A  ·  Wed Full body B", weekPlanSummary(week, Locale.US))
    }

    @Test
    fun isEmptyWithoutTrainingDays() {
        val week = listOf(
            day(1, false, "Upper body", PlanDayStatus.DONE),
            day(2, false, null, PlanDayStatus.REST),
        )

        assertEquals("", weekPlanSummary(week, Locale.US))
    }
}
