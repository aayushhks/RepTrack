package edu.bu.reptrack.ui.run

import edu.bu.reptrack.data.run.ActiveRun
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** A walk or run being recorded right now: when it started, and how far it has gone. */
data class RunInProgress(val startedAt: Long, val distanceM: Double)

/** The distance shown for a run in progress changes in steps of this many meters. */
private const val ROUND_TO_M = 10.0

fun ActiveRun.toInProgress(): RunInProgress =
    RunInProgress(startedAt, (progress.distanceM / ROUND_TO_M).roundToInt() * ROUND_TO_M)

/**
 * The run being recorded, for screens that only show that one is on and how far it has gone.
 * Rounded to 10 m, so a GPS fix only redraws them every few steps. It starts with the current
 * run, so a screen opened mid-run never shows Start for a moment.
 */
fun StateFlow<ActiveRun?>.inProgress(scope: CoroutineScope): StateFlow<RunInProgress?> =
    map { it?.toInProgress() }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), value?.toInProgress())
