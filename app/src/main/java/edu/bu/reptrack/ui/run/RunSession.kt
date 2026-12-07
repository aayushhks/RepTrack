package edu.bu.reptrack.ui.run

import edu.bu.reptrack.data.run.ActiveRun
import edu.bu.reptrack.data.run.RunRecorder
import edu.bu.reptrack.data.run.RunRepository
import edu.bu.reptrack.data.watch.WatchSync
import edu.bu.reptrack.domain.run.RunMath
import edu.bu.reptrack.domain.run.RunSummary
import edu.bu.reptrack.domain.units.DistanceUnit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The walk or run going on now, for the whole app instead of one screen. It saves the run when
 * Finish is tapped, on the phone or on a paired watch, and keeps the watch showing the run. There
 * is one per app, so the user can leave the run screen and use the rest of the app while the run
 * records, and Finish on the watch still works.
 */
class RunSession(
    private val recorder: RunRecorder,
    private val runs: RunRepository,
    private val watch: WatchSync,
    /** Body weight for calories. Null when the user skipped goal setup. */
    weightKg: Flow<Float?>,
    /** Kilometers or miles, so the watch shows the same as the phone. */
    distanceUnit: Flow<DistanceUnit>,
    /** Lives as long as the app, so a save that has started finishes even if the screen closes. */
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val weight: StateFlow<Float?> = weightKg.stateIn(scope, SharingStarted.Eagerly, null)

    private val _isSaving = MutableStateFlow(false)

    /** True while the run is being saved. */
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _saveFailed = MutableStateFlow(false)

    /** The last save failed. The run is still recording, so Finish can be tried again. */
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    private val _saved = MutableSharedFlow<Long>(extraBufferCapacity = 1)

    /** Each saved run's id, wherever Finish was tapped, so an open run screen can show it on its map. */
    val saved: SharedFlow<Long> = _saved.asSharedFlow()

    init {
        // The watch follows the recording, not a screen. It counts the time on its own, so it is
        // only sent something when a GPS fix changes the distance or calories, not every second.
        // When the run ends it is sent nothing, which clears it.
        combine(recorder.active, weight, distanceUnit) { run, kg, unit ->
            run?.let { watchRunOf(it, now(), kg ?: DEFAULT_WEIGHT_KG, unit) }
        }
            .distinctUntilChanged()
            .onEach { watch.showRun(it) }
            .launchIn(scope)
        watch.finishRun
            .onEach { finish() }
            .launchIn(scope)
    }

    /**
     * Saves the run and its route, then stops recording. Does nothing without a run, before it
     * has [MIN_SAVE_DISTANCE_M], or while it is already being saved. If saving fails, the run
     * keeps recording, so nothing is lost, and [saveFailed] says so.
     */
    fun finish() {
        val run = recorder.active.value ?: return
        if (run.progress.distanceM < MIN_SAVE_DISTANCE_M) return
        if (!_isSaving.compareAndSet(expect = false, update = true)) return
        _saveFailed.value = false
        val summary = run.toSummary(finishedAt = now(), weightKg = weight.value ?: DEFAULT_WEIGHT_KG)
        scope.launch {
            val id = try {
                runs.saveRun(summary, run.progress.route)
            } catch (cancelled: CancellationException) {
                _isSaving.value = false
                throw cancelled
            } catch (failure: Exception) {
                _isSaving.value = false
                _saveFailed.value = true
                return@launch
            }
            recorder.stop()
            _isSaving.value = false
            _saved.emit(id)
        }
    }

    /** Stops the run without saving it. */
    fun discard() {
        recorder.stop()
        _saveFailed.value = false
    }

    private fun ActiveRun.toSummary(finishedAt: Long, weightKg: Float): RunSummary {
        val duration = (finishedAt - startedAt).coerceAtLeast(0L)
        return RunSummary(
            startedAt = startedAt,
            finishedAt = finishedAt,
            distanceM = progress.distanceM,
            durationMs = duration,
            calories = RunMath.caloriesKcal(weightKg, progress.distanceM, duration),
        )
    }

    companion object {
        /** Like a workout needs one set, a run needs a little distance before it can be saved. */
        const val MIN_SAVE_DISTANCE_M = 10.0

        /** Used for calories when the user skipped entering their weight. */
        const val DEFAULT_WEIGHT_KG = 70f
    }
}
