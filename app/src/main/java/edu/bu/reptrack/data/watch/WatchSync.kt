package edu.bu.reptrack.data.watch

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/**
 * The names the phone and the watch use to talk. Kept the same as WatchPaths in the wear
 * module: a change here needs the same change there.
 */
object WatchPaths {
    /** The workout going on now, as one Data Layer item. Deleted when the workout ends. */
    const val WORKOUT = "/reptrack/workout"

    /** A message from the watch: the user tapped "Skip rest". */
    const val SKIP_REST = "/reptrack/skip_rest"

    const val KEY_ROUTINE = "routine"
    const val KEY_EXERCISE = "exercise"
    const val KEY_EXERCISE_SETS = "exercise_sets"
    const val KEY_LAST_WEIGHT = "last_weight"
    const val KEY_LAST_REPS = "last_reps"
    const val KEY_UNIT = "unit"
    const val KEY_UP_NEXT = "up_next"
    const val KEY_TOTAL_SETS = "total_sets"
    const val KEY_ELAPSED_MS = "elapsed_ms"
    const val KEY_REST_LEFT_MS = "rest_left_ms"
    const val KEY_REST_TOTAL_MS = "rest_total_ms"
}

/**
 * What the watch shows during a workout. The weight is already in the user's unit, with its
 * label, so the watch does not need to know the user's settings. Times are phone clock times.
 */
data class WatchWorkout(
    val routineName: String,
    /** The exercise being done now: the one with the latest set, or the first one. Empty: none yet. */
    val exercise: String,
    val exerciseSets: Int,
    /** The latest set of [exercise], or null before its first set. 0: bodyweight. */
    val lastWeight: Float?,
    val lastReps: Int?,
    val unitLabel: String,
    /** The next exercise with no sets yet, if there is one. */
    val upNext: String?,
    val totalSets: Int,
    val startedAt: Long,
    /** When the rest ends, or null when no rest is running. */
    val restEndsAt: Long?,
    val restTotalMs: Long,
) {
    /**
     * The values to send. Times go as "how long" rather than clock times, so a watch whose
     * clock is a little off from the phone's still counts right.
     */
    fun toMap(now: Long): Map<String, Any> = buildMap {
        put(WatchPaths.KEY_ROUTINE, routineName)
        put(WatchPaths.KEY_EXERCISE, exercise)
        put(WatchPaths.KEY_EXERCISE_SETS, exerciseSets)
        lastWeight?.let { put(WatchPaths.KEY_LAST_WEIGHT, it) }
        lastReps?.let { put(WatchPaths.KEY_LAST_REPS, it) }
        put(WatchPaths.KEY_UNIT, unitLabel)
        upNext?.let { put(WatchPaths.KEY_UP_NEXT, it) }
        put(WatchPaths.KEY_TOTAL_SETS, totalSets)
        put(WatchPaths.KEY_ELAPSED_MS, (now - startedAt).coerceAtLeast(0L))
        put(WatchPaths.KEY_REST_LEFT_MS, restEndsAt?.let { (it - now).coerceAtLeast(0L) } ?: 0L)
        put(WatchPaths.KEY_REST_TOTAL_MS, restTotalMs)
    }
}

/** Keeps a paired watch up to date with the workout. The real version uses the Wear OS Data Layer. */
interface WatchSync {
    /** Shows [workout] on the watch, or clears it when null. Returns at once; sending happens in the background. */
    fun show(workout: WatchWorkout?)

    /** Each time "Skip rest" is tapped on the watch. */
    val skipRest: Flow<Unit>
}

/** For tests and previews: no watch. */
object NoWatch : WatchSync {
    override fun show(workout: WatchWorkout?) = Unit
    override val skipRest: Flow<Unit> = emptyFlow()
}
