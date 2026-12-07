package edu.bu.reptrack.ui.run

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.bu.reptrack.RepTrackApplication
import edu.bu.reptrack.data.profile.ProfileRepository
import edu.bu.reptrack.data.run.ActiveRun
import edu.bu.reptrack.data.run.RunRecorder
import edu.bu.reptrack.domain.run.RunMath
import edu.bu.reptrack.service.RunServiceController
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update

/** How the run screen ended, so the screen knows where to go next. */
enum class RunOutcome { SAVED, DISCARDED }

/** Everything the run screen needs to draw itself. */
data class RunUiState(
    val isRunning: Boolean = false,
    val elapsedMs: Long = 0,
    val distanceM: Double = 0.0,
    val paceSecondsPerKm: Long? = null,
    val calories: Int = 0,
    /** Running, but no good fix yet. */
    val waitingForGps: Boolean = false,
    /** Location stopped working during the run. */
    val locationFailed: Boolean = false,
    val permissionDenied: Boolean = false,
    /** Only approximate location was allowed, so fixes are too fuzzy to count. */
    val approximateOnly: Boolean = false,
    /** False when no body weight is saved, so calories use a default weight. */
    val weightKnown: Boolean = true,
    /** Discard was tapped: asks before the run is thrown away. */
    val showDiscardDialog: Boolean = false,
    val isSaving: Boolean = false,
    /** Saving failed. The run is still being recorded, so Finish can be tried again. */
    val saveFailed: Boolean = false,
    val outcome: RunOutcome? = null,
    /** The saved run's id once [outcome] is SAVED, so the app can open it on its map. */
    val savedRunId: Long? = null,
) {
    /** Like a workout needs one set, a run needs a little distance before it can be saved. */
    val canFinish: Boolean get() = isRunning && !isSaving && distanceM >= MIN_SAVE_DISTANCE_M

    companion object {
        const val MIN_SAVE_DISTANCE_M = RunSession.MIN_SAVE_DISTANCE_M
    }
}

/**
 * Runs the walk or run screen. The recording lives in [RunRecorder] and the saving in
 * [RunSession], which both outlive this ViewModel, so the user can leave this screen, use the
 * rest of the app and come back while a run goes on. This ViewModel adds the clock, the calories
 * and the screen's own flags. When the run is saved, from here or from a paired watch, the
 * screen opens it on its map.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RunViewModel(
    private val recorder: RunRecorder,
    private val session: RunSession,
    private val service: RunServiceController,
    profiles: ProfileRepository,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private data class LocalState(
        val permissionDenied: Boolean = false,
        val approximateOnly: Boolean = false,
        val showDiscardDialog: Boolean = false,
        val outcome: RunOutcome? = null,
        val savedRunId: Long? = null,
    )

    private val local = MutableStateFlow(LocalState())

    /** Ticks once a second while a run is going, so the timer moves even when standing still. */
    private val clock = recorder.active.flatMapLatest { run ->
        if (run == null) {
            flowOf(0L)
        } else {
            flow {
                while (true) {
                    emit(now())
                    delay(TICK_MS)
                }
            }
        }
    }

    /** Body weight for calories. Null when the user skipped goal setup. */
    private val weightKg: StateFlow<Float?> = profiles.profile
        .map { it?.weightKg }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val saving = combine(session.isSaving, session.saveFailed) { isSaving, failed -> isSaving to failed }

    val uiState: StateFlow<RunUiState> = combine(recorder.active, clock, weightKg, local, saving) { run, time, weight, state, save ->
        buildState(run, time, weight, state, isSaving = save.first, saveFailed = save.second)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RunUiState(),
    )

    init {
        // Finish on the phone or on the watch: either way, the screen opens the saved run.
        session.saved
            .onEach { id -> local.update { it.copy(outcome = RunOutcome.SAVED, savedRunId = id) } }
            .launchIn(viewModelScope)
    }

    /** Called after the screen checked that location is allowed. */
    fun start(approximateOnly: Boolean = false) {
        local.update { it.copy(permissionDenied = false, approximateOnly = approximateOnly) }
        recorder.start()
        service.start()
    }

    /** The answer from the permission dialog. */
    fun onPermissionResult(granted: Boolean, approximateOnly: Boolean) {
        if (granted) start(approximateOnly) else local.update { it.copy(permissionDenied = true) }
    }

    /**
     * Saves the run and its route to history. Does nothing until the run has some distance.
     * If saving fails, the run keeps recording and the screen says so.
     */
    fun finish() {
        session.finish()
    }

    /** Discard was tapped. Throwing a run away can not be undone, so it asks first. */
    fun requestDiscard() {
        if (recorder.active.value == null) return
        local.update { it.copy(showDiscardDialog = true) }
    }

    fun dismissDiscard() {
        local.update { it.copy(showDiscardDialog = false) }
    }

    /** Stops the run without saving it, and closes the screen. */
    fun discard() {
        session.discard()
        local.update { it.copy(showDiscardDialog = false, outcome = RunOutcome.DISCARDED) }
    }

    private fun buildState(
        run: ActiveRun?,
        time: Long,
        weight: Float?,
        state: LocalState,
        isSaving: Boolean,
        saveFailed: Boolean,
    ): RunUiState {
        val elapsed = if (run == null) 0L else (time - run.startedAt).coerceAtLeast(0L)
        val distance = run?.progress?.distanceM ?: 0.0
        return RunUiState(
            isRunning = run != null,
            elapsedMs = elapsed,
            distanceM = distance,
            paceSecondsPerKm = RunMath.paceSecondsPerKm(distance, elapsed),
            calories = RunMath.caloriesKcal(weight ?: DEFAULT_WEIGHT_KG, distance, elapsed),
            waitingForGps = run != null && !run.progress.hasFix && !run.locationFailed,
            locationFailed = run?.locationFailed == true,
            permissionDenied = state.permissionDenied,
            approximateOnly = state.approximateOnly,
            weightKnown = weight != null,
            showDiscardDialog = state.showDiscardDialog,
            isSaving = isSaving,
            saveFailed = saveFailed,
            outcome = state.outcome,
            savedRunId = state.savedRunId,
        )
    }

    companion object {
        private const val TICK_MS = 1_000L

        /** Used for calories when the user skipped entering their weight. */
        const val DEFAULT_WEIGHT_KG = RunSession.DEFAULT_WEIGHT_KG

        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as RepTrackApplication).container
                RunViewModel(
                    recorder = container.runRecorder,
                    session = container.runSession,
                    service = container.runServiceController,
                    profiles = container.profileRepository,
                )
            }
        }
    }
}
