package edu.bu.reptrack.domain.workout

import edu.bu.reptrack.domain.run.RunSummary
import java.time.ZoneId

/**
 * The three rings for this week on the Workouts tab, each from 0 to its goal:
 * workouts done against the plan's training days, then active minutes and distance walked or run
 * against the user's own weekly goals, or the defaults when they left them empty.
 * Pure Kotlin so it is easy to test.
 */
data class WeekRings(
    val workouts: Int,
    val workoutsGoal: Int,
    val activeMinutes: Int,
    val minutesGoal: Int = MINUTES_GOAL,
    val distanceM: Double,
    val distanceGoalM: Double = DISTANCE_GOAL_M,
) {
    /** How full each ring is, from 0 to 1. Going past the goal still shows a full ring. */
    val workoutsFraction: Float get() = fraction(workouts.toDouble(), workoutsGoal.toDouble())
    val minutesFraction: Float get() = fraction(activeMinutes.toDouble(), minutesGoal.toDouble())
    val distanceFraction: Float get() = fraction(distanceM, distanceGoalM)

    /** All three goals met this week. */
    val allClosed: Boolean
        get() = workoutsFraction >= 1f && minutesFraction >= 1f && distanceFraction >= 1f

    companion object {
        /** The WHO's and CDC's weekly minimum of moderate activity for adults. */
        const val MINUTES_GOAL = 150

        /**
         * Neither gives a distance, so this is those 150 minutes as a brisk walk at 2.5 mph, the
         * pace the CDC counts as moderate: about 6.2 miles, rounded to 10 km.
         */
        const val DISTANCE_GOAL_M = 10_000.0

        /**
         * A workout counts for at most this long. One picked up again days later would
         * otherwise fill the minutes ring on its own.
         */
        const val MAX_COUNTED_MS = 3 * 60 * 60_000L

        /** This week's rings from the finished workouts and runs, Monday to now. */
        fun thisWeek(
            history: List<SessionSummary>,
            runs: List<RunSummary>,
            trainingDays: Int,
            nowMillis: Long,
            zone: ZoneId,
            minutesGoal: Int = MINUTES_GOAL,
            distanceGoalM: Double = DISTANCE_GOAL_M,
        ): WeekRings {
            val weekStart = startOfWeekMillis(nowMillis, zone)
            // Workout start and end of each finished workout this week.
            val workouts = history.mapNotNull { summary ->
                val end = summary.session.finishedAt ?: return@mapNotNull null
                if (end >= weekStart) summary.session.startedAt to end else null
            }
            val weekRuns = runs.filter { it.finishedAt >= weekStart }
            val workoutMs = workouts.sumOf { (start, end) -> (end - start).coerceIn(0L, MAX_COUNTED_MS) }
            val runMs = weekRuns.sumOf { it.durationMs.coerceAtLeast(0L) }
            return WeekRings(
                workouts = workouts.size,
                workoutsGoal = trainingDays.coerceAtLeast(1),
                activeMinutes = ((workoutMs + runMs) / 60_000L).toInt(),
                minutesGoal = minutesGoal.coerceAtLeast(1),
                distanceM = weekRuns.sumOf { it.distanceM.coerceAtLeast(0.0) },
                distanceGoalM = distanceGoalM.coerceAtLeast(1.0),
            )
        }

        private fun fraction(value: Double, goal: Double): Float =
            if (goal <= 0.0) 0f else (value / goal).coerceIn(0.0, 1.0).toFloat()
    }
}
