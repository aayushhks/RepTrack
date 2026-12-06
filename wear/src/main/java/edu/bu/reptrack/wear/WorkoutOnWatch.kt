package edu.bu.reptrack.wear

/**
 * The names the phone and the watch use to talk. Kept the same as WatchPaths in the phone app
 * (data/watch/WatchSync.kt): a change there needs the same change here.
 */
object WatchPaths {
    const val WORKOUT = "/reptrack/workout"
    const val SKIP_REST = "/reptrack/skip_rest"
    const val RUN = "/reptrack/run"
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
 * The workout the phone is running, as the watch shows it. Times are watch clock times, worked
 * out when the update arrived, so the watch counts on its own between updates.
 */
data class WorkoutOnWatch(
    val routineName: String,
    val exercise: String,
    val exerciseSets: Int,
    /** The latest set, already in the user's unit. Null before the first set; 0 is bodyweight. */
    val lastWeight: Float?,
    val lastReps: Int?,
    val unitLabel: String,
    val upNext: String?,
    val totalSets: Int,
    val startedAt: Long,
    val restEndsAt: Long?,
    val restTotalMs: Long,
    /** The phone that sent it, so "Skip rest" goes back to the same phone. */
    val phoneNodeId: String?,
) {
    companion object {
        /**
         * Reads an update from the phone. Null when it is not a workout (no routine name).
         * Plain Kotlin so it is easy to test: the Data Layer map is turned into a Map first.
         */
        fun fromMap(values: Map<String, Any?>, receivedAt: Long, phoneNodeId: String?): WorkoutOnWatch? {
            val routine = values[WatchPaths.KEY_ROUTINE] as? String ?: return null
            val elapsed = (values[WatchPaths.KEY_ELAPSED_MS] as? Long ?: 0L).coerceAtLeast(0L)
            val restLeft = (values[WatchPaths.KEY_REST_LEFT_MS] as? Long ?: 0L).coerceAtLeast(0L)
            return WorkoutOnWatch(
                routineName = routine,
                exercise = values[WatchPaths.KEY_EXERCISE] as? String ?: "",
                exerciseSets = values[WatchPaths.KEY_EXERCISE_SETS] as? Int ?: 0,
                lastWeight = values[WatchPaths.KEY_LAST_WEIGHT] as? Float,
                lastReps = values[WatchPaths.KEY_LAST_REPS] as? Int,
                unitLabel = values[WatchPaths.KEY_UNIT] as? String ?: "kg",
                upNext = (values[WatchPaths.KEY_UP_NEXT] as? String)?.takeIf { it.isNotBlank() },
                totalSets = values[WatchPaths.KEY_TOTAL_SETS] as? Int ?: 0,
                startedAt = receivedAt - elapsed,
                restEndsAt = if (restLeft > 0L) receivedAt + restLeft else null,
                restTotalMs = values[WatchPaths.KEY_REST_TOTAL_MS] as? Long ?: 0L,
                phoneNodeId = phoneNodeId,
            )
        }
    }
}
