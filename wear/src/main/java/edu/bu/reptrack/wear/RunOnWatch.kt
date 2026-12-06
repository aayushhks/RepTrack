package edu.bu.reptrack.wear

/**
 * The walk or run the phone is recording, as the watch shows it. [startedAt] is a watch clock
 * time, worked out when the update arrived, so the watch counts the time and pace on its own.
 */
data class RunOnWatch(
    val startedAt: Long,
    val distanceM: Double,
    val calories: Int,
    val miles: Boolean,
    val waitingForGps: Boolean,
    val gpsLost: Boolean,
    /** The run has enough distance to be saved, so Finish is offered. */
    val canFinish: Boolean,
    /** The phone that sent it, so "Finish" goes back to the same phone. */
    val phoneNodeId: String?,
) {
    companion object {
        /** Reads an update from the phone. Null when it is not a run (no time in it). */
        fun fromMap(values: Map<String, Any?>, receivedAt: Long, phoneNodeId: String?): RunOnWatch? {
            val elapsed = (values[WatchPaths.KEY_ELAPSED_MS] as? Long ?: return null).coerceAtLeast(0L)
            return RunOnWatch(
                startedAt = receivedAt - elapsed,
                distanceM = (values[WatchPaths.KEY_DISTANCE_M] as? Double ?: 0.0).coerceAtLeast(0.0),
                calories = (values[WatchPaths.KEY_CALORIES] as? Int ?: 0).coerceAtLeast(0),
                miles = values[WatchPaths.KEY_MILES] as? Boolean ?: false,
                waitingForGps = values[WatchPaths.KEY_WAITING_FOR_GPS] as? Boolean ?: false,
                gpsLost = values[WatchPaths.KEY_GPS_LOST] as? Boolean ?: false,
                canFinish = values[WatchPaths.KEY_CAN_FINISH] as? Boolean ?: false,
                phoneNodeId = phoneNodeId,
            )
        }
    }
}
