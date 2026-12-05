package edu.bu.reptrack.domain.workout

/** The workout timer at the top of the workout screen. Plain Kotlin so it is easy to test. */
object WorkoutClock {

    /** Time since the workout began: "4:07" under an hour, "1:02:45" after. Never negative. */
    fun format(elapsedMs: Long): String {
        val totalSeconds = elapsedMs.coerceAtLeast(0L) / 1000
        val hours = totalSeconds / 3600
        val minutes = totalSeconds % 3600 / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }
}
