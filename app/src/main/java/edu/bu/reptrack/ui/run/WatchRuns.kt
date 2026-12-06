package edu.bu.reptrack.ui.run

import edu.bu.reptrack.data.run.ActiveRun
import edu.bu.reptrack.data.watch.WatchRun
import edu.bu.reptrack.domain.run.RunMath
import edu.bu.reptrack.domain.units.DistanceUnit
import kotlin.math.floor

/**
 * What the watch shows for [run] at [now]. The distance is rounded down to 10 m, so the watch is
 * only sent an update every few steps instead of on every GPS fix.
 */
fun watchRunOf(run: ActiveRun, now: Long, weightKg: Float, unit: DistanceUnit): WatchRun {
    val elapsed = (now - run.startedAt).coerceAtLeast(0L)
    val distance = run.progress.distanceM
    return WatchRun(
        startedAt = run.startedAt,
        distanceM = floor(distance / WATCH_STEP_M) * WATCH_STEP_M,
        calories = RunMath.caloriesKcal(weightKg, distance, elapsed),
        miles = unit == DistanceUnit.MI,
        waitingForGps = !run.progress.hasFix && !run.locationFailed,
        gpsLost = run.locationFailed,
        canFinish = distance >= RunUiState.MIN_SAVE_DISTANCE_M,
    )
}

/** How finely the distance on the watch moves. */
private const val WATCH_STEP_M = 10.0
