package edu.bu.reptrack.ui.session

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.bu.reptrack.RepTrackApplication
import edu.bu.reptrack.data.plan.PlanRepository
import edu.bu.reptrack.data.watch.NoWatch
import edu.bu.reptrack.data.watch.WatchSync
import edu.bu.reptrack.data.workout.WorkoutRepository
import edu.bu.reptrack.domain.units.UnitPrefs
import edu.bu.reptrack.domain.units.Units
import edu.bu.reptrack.domain.units.WeightUnit
import edu.bu.reptrack.domain.workout.LiftHistory
import edu.bu.reptrack.domain.workout.Lifts
import edu.bu.reptrack.domain.workout.LoggedSet
import edu.bu.reptrack.domain.workout.PastSet
import edu.bu.reptrack.domain.workout.Rest
import edu.bu.reptrack.domain.workout.SessionSwaps
import edu.bu.reptrack.domain.workout.SetInput
import edu.bu.reptrack.domain.workout.StarterRoutines
import edu.bu.reptrack.domain.workout.WorkoutTemplate
import edu.bu.reptrack.domain.workout.exercisesToShow
import edu.bu.reptrack.domain.workout.findRoutine
import edu.bu.reptrack.domain.workout.totalVolumeKg
import edu.bu.reptrack.ui.navigation.Routes
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** How the session ended, so the screen knows where to go next. */
enum class SessionOutcome { FINISHED, DISCARDED }

/** A save that did not go through. The screen says so instead of the app crashing. */
enum class SessionError { SET_NOT_SAVED, CHANGE_NOT_SAVED, FINISH_FAILED }

/** One exercise card: its logged sets and what is typed in its boxes right now. */
data class ExerciseUi(
    val name: String,
    val sets: List<LoggedSet> = emptyList(),
    val weightInput: String = "",
    val repsInput: String = "",
    val weightError: Boolean = false,
    val repsError: Boolean = false,
    /** When this exercise was last done, and its sets then. Null and empty: never done before. */
    val lastAt: Long? = null,
    val lastSets: List<PastSet> = emptyList(),
    /** Last time's numbers for the next set, shown faintly in empty boxes and used if they stay empty. */
    val weightHint: String = "",
    val repsHint: String = "",
    /** What "Add set" would log right now, from the boxes or the hints. Null: not a valid set yet. */
    val nextSet: PastSet? = null,
    /** Sets of this workout that beat the user's best for this exercise. */
    val recordSetIds: Set<Long> = emptySet(),
)

/** The edit dialog for one set. */
data class EditSetUi(
    val set: LoggedSet,
    val weightInput: String,
    val repsInput: String,
    val weightError: Boolean = false,
    val repsError: Boolean = false,
)

/**
 * The rest countdown. The end time is a clock time, not a number of seconds left,
 * so the countdown stays right after rotation, the app going to the background, or being killed.
 */
data class RestTimerUi(val endsAt: Long, val totalMs: Long)

/** Everything the workout screen needs to draw itself. */
data class WorkoutSessionUiState(
    val routineName: String = "",
    /** When the workout began, for the timer at the top. */
    val startedAt: Long = 0L,
    val exercises: List<ExerciseUi> = emptyList(),
    val setCount: Int = 0,
    val totalVolumeKg: Float = 0f,
    val editing: EditSetUi? = null,
    val showLeaveDialog: Boolean = false,
    val outcome: SessionOutcome? = null,
    /** Null when no rest is running. */
    val rest: RestTimerUi? = null,
    /** The last save that failed, until the user dismisses it or a save works. */
    val error: SessionError? = null,
) {
    val canFinish: Boolean get() = setCount > 0
}

/**
 * Runs one workout. The session row is only created in Room when the first set is logged,
 * so opening a routine and backing out leaves nothing behind. The session id is kept in
 * [SavedStateHandle], so the workout comes back after rotation or the app being killed in the
 * background. If the app is closed for good, the Workouts tab offers to pick the workout up
 * again: it opens this screen with [Routes.ARG_RESUME_ID], and the saved sets load from Room.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutSessionViewModel(
    private val repository: WorkoutRepository,
    private val savedState: SavedStateHandle,
    plan: PlanRepository,
    /** The units the user picked: typed weights are read in them and shown back in them. */
    units: Flow<UnitPrefs> = flowOf(UnitPrefs()),
    /** A paired watch, which shows the workout and can skip the rest. */
    private val watch: WatchSync = NoWatch,
    private val now: () -> Long = System::currentTimeMillis,
) : ViewModel() {

    private val weightUnit: StateFlow<WeightUnit> = units.map { it.weight }
        .stateIn(viewModelScope, SharingStarted.Eagerly, WeightUnit.KG)

    private val routineId: String = savedState.get<String>(Routes.ARG_ROUTINE_ID).orEmpty()
    private val builtIn = StarterRoutines.find(routineId)

    /** Exercises the user added during the workout. In [SavedStateHandle], so they come back after the app is killed. */
    private val addedExercises = savedState.getStateFlow<ArrayList<String>>(KEY_ADDED, arrayListOf())


    /** The routine with the user's changes from the routine screen, or one of the user's own. */
    private val routine: StateFlow<WorkoutTemplate?> = combine(
        plan.observeRoutineEdits(),
        plan.observeCustomPlan(),
    ) { edits, custom -> findRoutine(routineId, edits, custom) }
        .catch { emit(builtIn) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, builtIn)

    private val routineName: String get() = routine.value?.name.orEmpty()

    /** The unfinished workout being picked up again, or null for a new one. */
    private val resumedId: Long? = savedState.get<Long>(Routes.ARG_RESUME_ID)?.takeIf { it > 0 }

    private val sessionId: StateFlow<Long?> = savedState.run {
        // A workout picked up again already has its session, with its sets in it.
        if (get<Long>(KEY_SESSION_ID) == null && resumedId != null) set(KEY_SESSION_ID, resumedId)
        getStateFlow(KEY_SESSION_ID, null)
    }

    /**
     * When the workout began. In [SavedStateHandle], so the timer carries on after the app is killed.
     * A workout picked up again keeps the time it first began.
     */
    private val startedAt: Long = savedState.get<Long>(KEY_STARTED_AT)
        ?: (savedState.get<Long>(Routes.ARG_STARTED_AT)?.takeIf { resumedId != null && it > 0 } ?: now())
            .also { savedState[KEY_STARTED_AT] = it }

    /**
     * The saved session's name, for a workout picked up again whose routine is gone, for example
     * deleted since it was left. Null for a new workout, which is named after its routine.
     */
    private val sessionName: StateFlow<String?> = (resumedId?.let { id -> repository.observeSession(id).map { it?.name } } ?: flowOf(null))
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Stops two quick taps from creating two sessions. */
    private val sessionLock = Mutex()

    /** Typed values and dialogs. Not saved to disk; losing a half-typed number is fine. */
    private data class Draft(
        val weight: String = "",
        val reps: String = "",
        val weightError: Boolean = false,
        val repsError: Boolean = false,
    )

    private data class LocalState(
        val drafts: Map<String, Draft> = emptyMap(),
        val editing: EditSetUi? = null,
        val showLeaveDialog: Boolean = false,
        val outcome: SessionOutcome? = null,
        val error: SessionError? = null,
    )

    private val local = MutableStateFlow(LocalState())

    /** Sets of this session, live from the repository. Empty until the first set is logged. */
    private val sets: StateFlow<List<LoggedSet>> = sessionId
        .flatMapLatest { id -> if (id == null) flowOf(emptyList()) else repository.observeSets(id) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    // The rest timer lives in SavedStateHandle, like the session id, so it survives the app being killed.
    private val restEndsAt = savedState.getStateFlow<Long?>(KEY_REST_ENDS_AT, null)
    private val restTotalMs = savedState.getStateFlow(KEY_REST_TOTAL_MS, Rest.DEFAULT_MS)
    private val rest = combine(restEndsAt, restTotalMs) { endsAt, total -> endsAt?.let { RestTimerUi(it, total) } }

    /** The weight the user planned for each exercise of this routine. The weight box starts with it. */
    private val targets: StateFlow<Map<String, Float>> = plan.observeTargetWeights()
        .map { it[routineId].orEmpty() }
        .catch { emit(emptyMap()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    // Exercises swapped for this workout only. Kept in SavedStateHandle too, so they survive the app being killed.
    private val swaps = savedState.getStateFlow<ArrayList<String>>(KEY_SWAPS, arrayListOf())

    /** The routine with this workout's swaps in place of the exercises they replace. */
    private val routineWithSwaps = combine(routine, swaps) { routine, flat -> routine to SessionSwaps.decode(flat) }

    /**
     * What was done before for each exercise of this workout: last time's sets and the best set.
     * Looked up again only when the exercises change, since finished workouts do not change meanwhile.
     */
    private val history: StateFlow<Map<String, LiftHistory>> = combine(routineWithSwaps, addedExercises) { (routine, swapped), added ->
        (routine?.exercises.orEmpty() + swapped.values + added).distinctBy { it.lowercase() }
    }
        .distinctUntilChanged()
        .mapLatest { names ->
            try {
                repository.liftHistory(names).mapKeys { it.key.lowercase() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // Without history the workout still works: just no "last time".
                emptyMap()
            }
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val uiState: StateFlow<WorkoutSessionUiState> = combine(
        combine(sets, local, rest, routineWithSwaps) { sets, local, rest, (routine, swapped) ->
            Inputs(sets, local, rest, routine, swapped)
        },
        targets,
        addedExercises,
        history,
        sessionName,
    ) { (sets, local, rest, routine, swapped), targets, added, history, savedName ->
        val state = buildState(sets, local, routine, swapped, targets, added, history).copy(rest = rest)
        // A routine that no longer exists has no name: the saved session still has one.
        if (state.routineName.isEmpty() && savedName != null) state.copy(routineName = savedName) else state
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = buildState(
            emptyList(),
            LocalState(),
            routine.value,
            SessionSwaps.decode(swaps.value),
            emptyMap(),
            addedExercises.value,
            emptyMap(),
        ),
    )

    init {
        // The watch shows what the workout screen shows, and its "Skip rest" works like the one here.
        uiState
            .map { watchWorkoutOf(it, weightUnit.value) }
            .distinctUntilChanged()
            .onEach { watch.show(it) }
            .launchIn(viewModelScope)
        watch.skipRest
            .onEach { skipRest() }
            .launchIn(viewModelScope)
    }

    override fun onCleared() {
        // Leaving the workout in any way clears it from the watch.
        watch.show(null)
    }

    private data class Inputs(
        val sets: List<LoggedSet>,
        val local: LocalState,
        val rest: RestTimerUi?,
        val routine: WorkoutTemplate?,
        val swapped: Map<String, String>,
    )

    /** Adds an exercise to this workout, after the ones already there. Does nothing if it is already in it. */
    fun addExercise(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val shown = uiState.value.exercises.map { it.name }
        if (shown.any { it.equals(clean, ignoreCase = true) }) return
        savedState[KEY_ADDED] = ArrayList(addedExercises.value + clean)
    }


    // ---- Typing in an exercise card ----

    fun onWeightChange(exercise: String, text: String) = updateDraft(exercise) {
        it.copy(weight = SetInput.cleanWeight(text), weightError = false)
    }

    fun onRepsChange(exercise: String, text: String) = updateDraft(exercise) {
        it.copy(reps = SetInput.cleanReps(text), repsError = false)
    }

    /** Logs a set. The typed values stay in the boxes, since the next set is often the same. */
    fun addSet(exercise: String) {
        val draft = local.value.drafts[exercise] ?: defaultDraft(exercise)
        // An empty box takes last time's number, which the screen shows faintly in it.
        val card = uiState.value.exercises.firstOrNull { it.name == exercise }
        val parsed = SetInput.parse(
            draft.weight.ifBlank { card?.weightHint.orEmpty() },
            draft.reps.ifBlank { card?.repsHint.orEmpty() },
            weightUnit.value,
        )
        if (parsed == null) {
            updateDraft(exercise) {
                it.copy(weightError = SetInput.isWeightBad(it.weight, weightUnit.value), repsError = SetInput.isRepsBad(it.reps))
            }
            return
        }
        // If it fails, the typed values are still in the boxes, so trying again is one tap.
        write(SessionError.SET_NOT_SAVED) {
            val id = ensureSession()
            repository.addSet(id, exercise, parsed.weightKg, parsed.reps)
        }
    }

    // ---- Swapping an exercise ----

    /**
     * Does [to] instead of [from] for this workout only. Sets already logged for [from] stay,
     * with its card. "Keep for next time" in the picker changes the routine itself as well.
     */
    fun swapExercise(from: String, to: String) {
        val shown = uiState.value.exercises.map { it.name }
        val added = addedExercises.value
        val fromRoutine = routine.value?.exercises.orEmpty().contains(SessionSwaps.originalOf(currentSwaps(), from))
        if (!fromRoutine && added.any { it.equals(from, ignoreCase = true) }) {
            // An exercise added during the workout is not in the routine, so it is swapped in that list.
            val name = to.trim()
            if (name.isEmpty() || shown.any { it.equals(name, ignoreCase = true) }) return
            savedState[KEY_ADDED] = ArrayList(added.map { if (it.equals(from, ignoreCase = true)) name else it })
            return
        }
        savedState[KEY_SWAPS] = SessionSwaps.encode(SessionSwaps.record(currentSwaps(), from, to, shown))
    }

    /** The routine's own exercise that [name] stands in for this workout, or [name] itself. */
    fun routineExerciseFor(name: String): String = SessionSwaps.originalOf(currentSwaps(), name)

    /**
     * This workout's swaps, without those for exercises the routine no longer has: after "Keep for
     * next time" the routine itself holds the new exercise, so the swap is not needed any more.
     */
    private fun currentSwaps(): Map<String, String> {
        val exercises = routine.value?.exercises.orEmpty()
        return SessionSwaps.decode(swaps.value).filterKeys { it in exercises }
    }

    // ---- Edit dialog ----

    fun onEditSet(set: LoggedSet) {
        local.update {
            it.copy(
                editing = EditSetUi(
                    set,
                    weightInput = Units.weightNumber(set.weightKg, weightUnit.value),
                    repsInput = set.reps.toString(),
                ),
            )
        }
    }

    fun onEditWeightChange(text: String) = updateEditing {
        it.copy(weightInput = SetInput.cleanWeight(text), weightError = false)
    }

    fun onEditRepsChange(text: String) = updateEditing {
        it.copy(repsInput = SetInput.cleanReps(text), repsError = false)
    }

    fun saveEdit() {
        val editing = local.value.editing ?: return
        val parsed = SetInput.parse(editing.weightInput, editing.repsInput, weightUnit.value)
        if (parsed == null) {
            updateEditing {
                it.copy(
                    weightError = SetInput.isWeightBad(it.weightInput, weightUnit.value),
                    repsError = SetInput.isRepsBad(it.repsInput),
                )
            }
            return
        }
        // Close the dialog right away so a second tap cannot save twice.
        local.update { it.copy(editing = null) }
        write(SessionError.CHANGE_NOT_SAVED) { repository.updateSet(editing.set.id, parsed.weightKg, parsed.reps) }
    }

    fun deleteEditingSet() {
        val editing = local.value.editing ?: return
        local.update { it.copy(editing = null) }
        write(SessionError.CHANGE_NOT_SAVED) { repository.deleteSet(editing.set.id) }
    }

    fun dismissEdit() {
        local.update { it.copy(editing = null) }
    }

    // ---- Rest timer ----

    /** The − and + buttons: shorter or longer rest. Taking it below zero ends the rest. */
    fun adjustRest(deltaSeconds: Int) {
        val endsAt = restEndsAt.value ?: return
        val newEnd = endsAt + deltaSeconds * 1000L
        val left = newEnd - now()
        if (left <= 0) {
            skipRest()
            return
        }
        savedState[KEY_REST_ENDS_AT] = newEnd
        // The bar is measured against the total, so a longer rest makes the total longer too.
        savedState[KEY_REST_TOTAL_MS] = maxOf(restTotalMs.value + deltaSeconds * 1000L, left)
    }

    /** Skip, or dismiss the rest once it is over. */
    fun skipRest() {
        savedState[KEY_REST_ENDS_AT] = null
    }

    /** Starts the rest timer for [seconds]. Only when the user asks: logging a set does not start it. */
    fun startRest(seconds: Int) {
        val totalMs = seconds.coerceIn(Rest.MIN_SECONDS, Rest.MAX_SECONDS) * 1000L
        savedState[KEY_REST_TOTAL_MS] = totalMs
        savedState[KEY_REST_ENDS_AT] = now() + totalMs
    }

    // ---- Finishing and leaving ----

    /** Saves the workout to history. Does nothing until at least one set is logged. */
    fun finish() {
        val id = sessionId.value ?: return
        if (sets.value.isEmpty()) return
        write(SessionError.FINISH_FAILED) {
            repository.finishSession(id)
            local.update { it.copy(outcome = SessionOutcome.FINISHED) }
        }
    }

    fun dismissError() {
        local.update { it.copy(error = null) }
    }

    /**
     * Runs a save. If the database throws (for example the phone is out of storage), the
     * screen shows [error] instead of the app crashing, and everything logged so far stays.
     */
    private fun write(error: SessionError, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
                local.update { if (it.error == error) it.copy(error = null) else it }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                local.update { it.copy(error = error) }
            }
        }
    }

    /** Back or close. With no sets there is nothing to lose, so it leaves straight away. */
    fun requestLeave() {
        if (sets.value.isEmpty()) discard() else local.update { it.copy(showLeaveDialog = true) }
    }

    fun dismissLeave() {
        local.update { it.copy(showLeaveDialog = false) }
    }

    /** Deletes the session and its sets, then leaves. */
    fun discard() {
        viewModelScope.launch {
            sessionId.value?.let { repository.deleteSession(it) }
            local.update { it.copy(showLeaveDialog = false, outcome = SessionOutcome.DISCARDED) }
        }
    }

    // ---- Helpers ----

    private suspend fun ensureSession(): Long = sessionLock.withLock {
        // A free workout belongs to no routine, so it does not move the plan's "up next".
        val owner = routineId.takeUnless { it.isEmpty() || it == Routes.FREE_WORKOUT }
        sessionId.value ?: repository.startSession(owner, routineName.ifEmpty { FALLBACK_NAME })
            .also { savedState[KEY_SESSION_ID] = it }
    }

    private fun updateDraft(exercise: String, change: (Draft) -> Draft) {
        local.update { state ->
            val current = state.drafts[exercise] ?: defaultDraft(exercise)
            state.copy(drafts = state.drafts + (exercise to change(current)))
        }
    }

    /** What the boxes hold before the user types: the planned weight, if there is one. */
    private fun defaultDraft(exercise: String, planned: Map<String, Float> = targets.value) =
        Draft(weight = planned[exercise]?.let { Units.weightNumber(it, weightUnit.value) }.orEmpty())

    private fun updateEditing(change: (EditSetUi) -> EditSetUi) {
        local.update { state -> state.copy(editing = state.editing?.let(change)) }
    }

    private fun buildState(
        sets: List<LoggedSet>,
        local: LocalState,
        routine: WorkoutTemplate?,
        swapped: Map<String, String>,
        planned: Map<String, Float>,
        added: List<String>,
        history: Map<String, LiftHistory>,
    ): WorkoutSessionUiState {
        val logged = sets.mapTo(HashSet()) { it.exerciseName }
        val fromRoutine = SessionSwaps.apply(routine?.exercises.orEmpty(), swapped, logged)
        val names = exercisesToShow((fromRoutine + added).distinctBy { it.lowercase() }, sets)
        val unit = weightUnit.value
        val exercises = names.map { name ->
            val draft = local.drafts[name] ?: defaultDraft(name, planned)
            val done = sets.filter { it.exerciseName == name }
            val past = history[name.lowercase()]
            val next = Lifts.nextFromLastTime(past, done.size)
            val weightHint = next?.weightKg?.takeIf { it > 0f }?.let { Units.weightNumber(it, unit) }.orEmpty()
            val repsHint = next?.reps?.toString().orEmpty()
            ExerciseUi(
                name = name,
                sets = done,
                weightInput = draft.weight,
                repsInput = draft.reps,
                weightError = draft.weightError,
                repsError = draft.repsError,
                lastAt = past?.lastAt,
                lastSets = past?.lastSets.orEmpty(),
                weightHint = weightHint,
                repsHint = repsHint,
                nextSet = SetInput.parse(draft.weight.ifBlank { weightHint }, draft.reps.ifBlank { repsHint }, unit)
                    ?.let { PastSet(it.weightKg, it.reps) },
                recordSetIds = Lifts.recordSetIds(done, past?.bestE1rmKg),
            )
        }
        return WorkoutSessionUiState(
            routineName = routine?.name.orEmpty(),
            startedAt = startedAt,
            exercises = exercises,
            setCount = sets.size,
            totalVolumeKg = totalVolumeKg(sets),
            editing = local.editing,
            showLeaveDialog = local.showLeaveDialog,
            outcome = local.outcome,
            error = local.error,
        )
    }

    companion object {
        private const val KEY_SESSION_ID = "session_id"
        private const val KEY_ADDED = "added_exercises"
        private const val KEY_REST_ENDS_AT = "rest_ends_at"
        private const val KEY_REST_TOTAL_MS = "rest_total_ms"
        private const val KEY_SWAPS = "swaps"
        private const val KEY_STARTED_AT = "started_at"

        /** Used only if the routine id is unknown, which should not happen. */
        private const val FALLBACK_NAME = "Workout"

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as RepTrackApplication
                WorkoutSessionViewModel(
                    app.container.workoutRepository,
                    createSavedStateHandle(),
                    app.container.planRepository,
                    units = app.container.profileRepository.units,
                    watch = app.container.watchSync,
                )
            }
        }
    }
}
