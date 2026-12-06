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

    /** How much of the rest is left, from 1 down to 0, for the ring. */
    fun restFraction(leftMs: Long, totalMs: Long): Float =
        if (totalMs <= 0L) 0f else (leftMs.toFloat() / totalMs).coerceIn(0f, 1f)
}
