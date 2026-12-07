package edu.bu.reptrack.ui.workouts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.bu.reptrack.RepTrackApplication
import edu.bu.reptrack.data.plan.NewRoutine
import edu.bu.reptrack.data.plan.PlanRepository
import edu.bu.reptrack.data.plan.addToOwnPlan
import edu.bu.reptrack.data.profile.ProfileRepository
import edu.bu.reptrack.data.run.ActiveRun
import edu.bu.reptrack.data.run.RunRepository
import edu.bu.reptrack.data.weight.WeightRepository
import edu.bu.reptrack.data.workout.WorkoutRepository
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.StarterPlan
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.domain.weight.WeightTrend
import edu.bu.reptrack.domain.run.RunSummary
import edu.bu.reptrack.domain.weight.WeightEntry
import edu.bu.reptrack.domain.workout.DayActivity
import edu.bu.reptrack.domain.workout.PlanDay
import edu.bu.reptrack.domain.workout.CustomPlan
import edu.bu.reptrack.domain.workout.PlanSnapshot
import edu.bu.reptrack.domain.workout.RoutineName
import edu.bu.reptrack.domain.workout.SessionSummary
import edu.bu.reptrack.domain.workout.StarterRoutines
import edu.bu.reptrack.domain.workout.SuggestedRoutine
import edu.bu.reptrack.domain.workout.SuggestedRoutines
import edu.bu.reptrack.domain.workout.UnfinishedWorkout
import edu.bu.reptrack.domain.workout.WeekActivity
import edu.bu.reptrack.domain.workout.WeekPlan
import edu.bu.reptrack.domain.workout.WeekRings
import edu.bu.reptrack.domain.workout.WorkoutTemplate
import edu.bu.reptrack.domain.workout.startOfWeekMillis
import java.time.DayOfWeek
import java.time.ZoneId
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A walk or run being recorded right now: when it started, and how far it has gone. */
data class RunInProgress(val startedAt: Long, val distanceM: Double)

/** Everything the Workouts tab needs to draw itself. */
data class WorkoutsUiState(
    val isLoading: Boolean = true,
    /** Null when the user skipped goal setup. */
    val profile: UserProfile? = null,
    val place: TrainingPlace = TrainingPlace.GYM,
    val plan: StarterPlan = StarterPlan.suggest(WorkoutsViewModel.DEFAULT_GOAL, place),
    val routines: List<WorkoutTemplate> = StarterRoutines.forPlan(plan.type),
    /** The plan's routine to do next, shown big at the top. */
    val nextRoutine: WorkoutTemplate? = routines.firstOrNull(),
    /** Monday to Sunday, with what was done on each day and which were planned. */
    val week: List<DayActivity> = emptyList(),
    /** This week's workouts, active minutes and distance, each against its goal. */
    val rings: WeekRings = WeekRings(workouts = 0, workoutsGoal = 3, activeMinutes = 0, distanceM = 0.0),
    /** Days in a row with a workout or a run. */
    val streakDays: Int = 0,
    val workoutsThisWeek: Int = 0,
    /** From 0 to 1, from the first weigh-in to the goal. Null without a goal or weigh-ins. */
    val goalProgress: Float? = null,
    /** The days the user trains: their own pick, or the plan's default days. */
    val trainingDays: Set<DayOfWeek> = WeekPlan.defaultDays(plan.daysPerWeek),
    /** Monday to Sunday: the routine planned or done each day, or a day off. */
    val weekPlan: List<PlanDay> = emptyList(),
    /** The user made their own plan, so gym or home does not change it. */
    val isCustomPlan: Boolean = false,
    /** Extra workouts that fit the plan, without the ones the user has. None without a plan. */
    val suggestedRoutines: List<SuggestedRoutine> = emptyList(),
    /** A routine was just made: the screen opens it, so the user can add exercises. */
    val createdRoutineId: String? = null,
    /** The last routine could not be saved. */
    val saveFailed: Boolean = false,
    /** A workout that was started but never finished, for example because the app was closed. Null if none. */
    val unfinished: UnfinishedWorkout? = null,
) {
    /** The plan's other routines, listed under the one up next. */
    val otherRoutines: List<WorkoutTemplate> get() = routines.filter { it.id != nextRoutine?.id }
}

/**
 * Builds the Workouts tab from the saved profile, finished workouts and runs, the weight log,
 * and the user's changes to their plan. The user can switch between gym and home here without
 * changing their saved profile. That choice lives in [SavedStateHandle], so it survives rotation.
 */
class WorkoutsViewModel(
    profileRepository: ProfileRepository,
    private val savedState: SavedStateHandle,
    workouts: WorkoutRepository,
    runs: RunRepository,
    weights: WeightRepository,
    private val planRepository: PlanRepository,
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
    activeRun: StateFlow<ActiveRun?> = MutableStateFlow(null),
) : ViewModel() {

    /**
     * The walk or run being recorded, if any, so the tab offers to go back to it instead of
     * starting one. It keeps recording after the app is closed, so it is still there when the app
     * opens again. Kept apart from [uiState] and rounded to 10 m, so GPS updates do not rebuild the tab.
     */
    val runInProgress: StateFlow<RunInProgress?> = activeRun
        .map { it?.toInProgress() }
        .distinctUntilChanged()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), activeRun.value?.toInProgress())

    private fun ActiveRun.toInProgress() =
        RunInProgress(startedAt, (progress.distanceM / ROUND_TO_M).roundToInt() * ROUND_TO_M)

    private val chosenPlace = savedState.getStateFlow<String?>(KEY_PLACE, null)

    private val workoutRepository = workouts

    private data class Local(val createdRoutineId: String? = null, val saveFailed: Boolean = false)

    private val local = MutableStateFlow(Local())

    private data class Saved(
        val profile: UserProfile?,
        val placeName: String?,
        val history: List<SessionSummary>,
        val runs: List<RunSummary>,
        val weights: List<WeightEntry>,
        val unfinished: UnfinishedWorkout? = null,
    )

    private val saved = combine(
        combine(
            profileRepository.profile,
            chosenPlace,
            // If history can not be read, the plan and routines still show; only the streak,
            // week strip and goal ring are left empty.
            workouts.observeHistory().catch { emit(emptyList()) },
            runs.observeRuns().catch { emit(emptyList()) },
            weights.observeWeights().catch { emit(emptyList()) },
        ) { profile, placeName, history, runList, weightList -> Saved(profile, placeName, history, runList, weightList) },
        // If it can not be read, the tab just does not offer to pick a workout up again.
        workouts.observeUnfinished().catch { emit(null) },
    ) { saved, unfinished -> saved.copy(unfinished = unfinished) }

    val uiState: StateFlow<WorkoutsUiState> = combine(
        saved,
        // Without the plan changes, the built-in routines and days still show.
        planRepository.observeRoutineEdits().catch { emit(emptyMap()) },
        planRepository.observeTrainingDays().catch { emit(emptySet()) },
        planRepository.observeCustomPlan().catch { emit(CustomPlan()) },
        local,
    ) { (profile, placeName, history, runList, weightList, unfinished), edits, chosenDays, custom, mine ->
        // A place picked on this screen wins over the one saved in the profile.
        val place = placeName?.let { TrainingPlace.valueOf(it) } ?: profile?.place ?: TrainingPlace.GYM
        val workoutTimes = history.map { it.session.finishedAt ?: it.session.startedAt }
        val runTimes = runList.map { it.finishedAt }
        val snapshot = PlanSnapshot.of(
            goal = profile?.goal ?: DEFAULT_GOAL,
            place = place,
            edits = edits,
            chosenDays = chosenDays,
            history = history,
            runTimes = runTimes,
            nowMillis = now(),
            zone = zone,
            custom = custom,
        )
        val goalProgress = profile?.let {
            val start = weightList.firstOrNull() ?: return@let null
            val latest = weightList.last()
            WeightTrend.goalProgress(start.weightKg, latest.weightKg, it.goalWeightKg)
        }

        // Without a profile and without a plan of their own, the user has no plan: nothing is suggested.
        val hasPlan = profile != null || snapshot.isCustom
        WorkoutsUiState(
            isLoading = false,
            profile = profile,
            place = place,
            plan = snapshot.plan,
            routines = if (hasPlan) snapshot.routines else emptyList(),
            nextRoutine = if (hasPlan) snapshot.next else null,
            // Planned days only count with a plan: without one, no day can be missed.
            week = WeekActivity.thisWeek(
                workoutTimes,
                runTimes,
                now(),
                zone,
                plannedDays = if (hasPlan) snapshot.trainingDays else emptySet(),
            ),
            // The weekly goals the user set at setup, or the defaults when they left them empty.
            rings = WeekRings.thisWeek(
                history,
                runList,
                snapshot.trainingDays.size,
                now(),
                zone,
                minutesGoal = profile?.weeklyMinutesGoal ?: WeekRings.MINUTES_GOAL,
                distanceGoalM = profile?.weeklyDistanceGoalM ?: WeekRings.DISTANCE_GOAL_M,
            ),
            streakDays = WeekActivity.streakDays(workoutTimes + runTimes, now(), zone),
            workoutsThisWeek = workoutTimes.count { it >= startOfWeekMillis(now(), zone) },
            goalProgress = goalProgress,
            trainingDays = snapshot.trainingDays,
            weekPlan = if (hasPlan) snapshot.week else emptyList(),
            isCustomPlan = snapshot.isCustom,
            suggestedRoutines = if (profile == null) {
                emptyList()
            } else {
                SuggestedRoutines.forPlan(snapshot.plan.type)
                    .filter { suggested -> snapshot.routines.none { it.name.equals(suggested.name, ignoreCase = true) } }
            },
            createdRoutineId = mine.createdRoutineId,
            saveFailed = mine.saveFailed,
            unfinished = unfinished,
        )
    }.stateIn(
            scope = viewModelScope,
            // Keep listening for 5 seconds after the screen goes away, so a rotation does not restart it.
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = WorkoutsUiState(),
        )

    fun onPlaceSelected(place: TrainingPlace) {
        savedState[KEY_PLACE] = place.name
    }

    /** Adds an empty routine called [name] to the user's own plan, and opens it. */
    fun createRoutine(name: String) {
        val clean = RoutineName.clean(name) ?: return
        addToPlan(NewRoutine(clean))
    }

    /** Adds one of the [SuggestedRoutines] to the user's own plan, and opens it. */
    fun addSuggested(id: String) {
        val suggested = SuggestedRoutines.find(id) ?: return
        addToPlan(NewRoutine(suggested.name, suggested.exercises))
    }

    /**
     * Saves the unfinished workout to history as it was, ending at its last set, instead of
     * picking it up again. If that fails, the card stays, so the user can try again.
     */
    fun saveUnfinished() {
        val id = uiState.value.unfinished?.session?.id ?: return
        viewModelScope.launch {
            try {
                workoutRepository.saveUnfinished(id)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // Nothing changed, and the card is still there to try again.
            }
        }
    }

    /** The screen opened the new routine. */
    fun onCreatedRoutineOpened() {
        local.update { it.copy(createdRoutineId = null) }
    }

    private fun addToPlan(routine: NewRoutine) {
        val state = uiState.value
        local.update { it.copy(saveFailed = false) }
        viewModelScope.launch {
            try {
                val id = planRepository.addToOwnPlan(routine, state.isCustomPlan, state.routines, state.trainingDays)
                local.update { it.copy(createdRoutineId = id) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                local.update { it.copy(saveFailed = true) }
            }
        }
    }

    companion object {
        /** Used when the user skipped goal setup. */
        val DEFAULT_GOAL = FitnessGoal.STAY_FIT

        private const val KEY_PLACE = "place"

        /** The distance on the in-progress card changes in steps of this many meters. */
        private const val ROUND_TO_M = 10.0

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as RepTrackApplication
                WorkoutsViewModel(
                    profileRepository = app.container.profileRepository,
                    savedState = createSavedStateHandle(),
                    workouts = app.container.workoutRepository,
                    runs = app.container.runRepository,
                    weights = app.container.weightRepository,
                    planRepository = app.container.planRepository,
                    activeRun = app.container.runRecorder.active,
                )
            }
        }
    }
}
