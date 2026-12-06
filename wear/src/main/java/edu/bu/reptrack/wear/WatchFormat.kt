package edu.bu.reptrack.wear

import java.util.Locale

/** Numbers on the watch screen. Plain Kotlin so it is easy to test. */
object WatchFormat {

    /** "4:07" under an hour, "1:02:45" after. Never negative. */
    fun clock(ms: Long): String {
        val totalSeconds = ms.coerceAtLeast(0L) / 1000
        val hours = totalSeconds / 3600
        val minutes = totalSeconds % 3600 / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
        }
    }

    /** A rest countdown rounds up, so it shows "0:01" until the last second is really over. */
    fun countdown(ms: Long): String = clock(((ms.coerceAtLeast(0L) + 999) / 1000) * 1000)

    /** "60", "62.5", "132.3": at most one decimal, none when it is a whole number. */
    fun weight(value: Float): String {
        val tenths = Math.round(value * 10f)
        return if (tenths % 10 == 0) (tenths / 10).toString() else String.format(Locale.ROOT, "%.1f", tenths / 10f)
    }

    /** "2.45": kilometers, or miles, with two decimals like on the phone. */
    fun distance(meters: Double, miles: Boolean): String =
        String.format(Locale.ROOT, "%.2f", meters.coerceAtLeast(0.0) / if (miles) METERS_PER_MILE else 1000.0)

    /**
     * Minutes per kilometer or per mile, like "5:44". Null for the first 50 m, like on the phone,
     * since a pace from a few steps jumps around too much to be useful.
     */
    fun pace(meters: Double, elapsedMs: Long, miles: Boolean): String? {
        if (meters < MIN_PACE_DISTANCE_M || elapsedMs <= 0L) return null
        val perUnit = if (miles) METERS_PER_MILE else 1000.0
        val secondsPerUnit = Math.round(elapsedMs / 1000.0 / (meters / perUnit))
        return clock(secondsPerUnit * 1000)
    }

    /** How much of the rest is left, from 1 down to 0, for the ring. */
    fun restFraction(leftMs: Long, totalMs: Long): Float =
        if (totalMs <= 0L) 0f else (leftMs.toFloat() / totalMs).coerceIn(0f, 1f)

    private const val METERS_PER_MILE = 1609.344
    private const val MIN_PACE_DISTANCE_M = 50.0
}
