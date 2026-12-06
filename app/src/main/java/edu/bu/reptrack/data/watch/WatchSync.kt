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

    /** The walk or run going on now, as one Data Layer item. Deleted when it ends. */
    const val RUN = "/reptrack/run"

    /** A message from the watch: the user tapped "Finish" on the run. */
    const val FINISH_RUN = "/reptrack/finish_run"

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

    // The run item. It uses KEY_ELAPSED_MS too.
    const val KEY_DISTANCE_M = "distance_m"
    const val KEY_CALORIES = "calories"
    const val KEY_MILES = "miles"
    const val KEY_WAITING_FOR_GPS = "waiting_for_gps"
    const val KEY_GPS_LOST = "gps_lost"
    const val KEY_CAN_FINISH = "can_finish"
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

/**
 * What the watch shows during a walk or run. The watch works out the time and pace itself from
 * [startedAt] and [distanceM], so this only changes when the distance or calories do.
 */
data class WatchRun(
    val startedAt: Long,
    val distanceM: Double,
    val calories: Int,
    /** The user shows distances in miles. */
    val miles: Boolean,
    /** Running, but no good GPS fix yet. */
    val waitingForGps: Boolean,
    /** Location stopped working during the run. */
    val gpsLost: Boolean,
    /** The run has enough distance to be saved, so the watch can offer Finish. */
    val canFinish: Boolean,
) {
    /** The values to send. The start goes as "how long ago", like the workout's. */
    fun toMap(now: Long): Map<String, Any> = mapOf(
        WatchPaths.KEY_ELAPSED_MS to (now - startedAt).coerceAtLeast(0L),
        WatchPaths.KEY_DISTANCE_M to distanceM,
        WatchPaths.KEY_CALORIES to calories,
        WatchPaths.KEY_MILES to miles,
        WatchPaths.KEY_WAITING_FOR_GPS to waitingForGps,
        WatchPaths.KEY_GPS_LOST to gpsLost,
        WatchPaths.KEY_CAN_FINISH to canFinish,
    )
}

/** Keeps a paired watch up to date with the workout or run. The real version uses the Wear OS Data Layer. */
interface WatchSync {
    /** Shows [workout] on the watch, or clears it when null. Returns at once; sending happens in the background. */
    fun show(workout: WatchWorkout?)

    /** Each time "Skip rest" is tapped on the watch. */
    val skipRest: Flow<Unit>

    /** Shows [run] on the watch, or clears it when null. Returns at once, like [show]. */
    fun showRun(run: WatchRun?)

    /** Each time "Finish" is tapped on the run on the watch. */
    val finishRun: Flow<Unit>
}

/** For tests and previews: no watch. */
object NoWatch : WatchSync {
    override fun show(workout: WatchWorkout?) = Unit
    override val skipRest: Flow<Unit> = emptyFlow()
    override fun showRun(run: WatchRun?) = Unit
    override val finishRun: Flow<Unit> = emptyFlow()
}
