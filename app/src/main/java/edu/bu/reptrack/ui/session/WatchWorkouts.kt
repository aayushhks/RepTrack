package edu.bu.reptrack.ui.session

import edu.bu.reptrack.data.watch.WatchWorkout
import edu.bu.reptrack.domain.units.Units
import edu.bu.reptrack.domain.units.WeightUnit

/**
 * What the watch should show for this workout screen, or null once the workout has ended.
 * The exercise "being done" is the one with the latest set; before the first set, the first one.
 * Plain Kotlin so it is easy to test.
 */
fun watchWorkoutOf(state: WorkoutSessionUiState, unit: WeightUnit): WatchWorkout? {
    if (state.outcome != null) return null
    val withSets = state.exercises.filter { it.sets.isNotEmpty() }
    val current = withSets.maxByOrNull { exercise -> exercise.sets.maxOf { it.loggedAt } }
        ?: state.exercises.firstOrNull()
    val lastSet = current?.sets?.maxByOrNull { it.loggedAt }
    return WatchWorkout(
        routineName = state.routineName,
        exercise = current?.name.orEmpty(),
        exerciseSets = current?.sets?.size ?: 0,
        lastWeight = lastSet?.let { Units.kgToDisplay(it.weightKg, unit) },
        lastReps = lastSet?.reps,
        unitLabel = unit.label,
        upNext = state.exercises.firstOrNull { it.sets.isEmpty() && it.name != current?.name }?.name,
        totalSets = state.setCount,
        startedAt = state.startedAt,
        restEndsAt = state.rest?.endsAt,
        restTotalMs = state.rest?.totalMs ?: 0L,
    )
}
