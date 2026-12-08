package edu.bu.reptrack.ui.workouts

import androidx.lifecycle.SavedStateHandle
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.PlanType
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.data.run.ActiveRun
import edu.bu.reptrack.ui.run.RunInProgress
import edu.bu.reptrack.domain.run.RunProgress
import edu.bu.reptrack.domain.run.RunSummary
import edu.bu.reptrack.domain.workout.PlanDayStatus
import edu.bu.reptrack.domain.workout.SuggestedRoutines
import edu.bu.reptrack.data.plan.NewRoutine
import edu.bu.reptrack.testing.FakePlanRepository
import edu.bu.reptrack.testing.FakeProfileRepository
import edu.bu.reptrack.testing.FakeRunRepository
import edu.bu.reptrack.testing.FakeWeightRepository
import edu.bu.reptrack.testing.FakeWorkoutRepository
import edu.bu.reptrack.testing.MainDispatcherRule
import edu.bu.reptrack.domain.workout.DayMark
import edu.bu.reptrack.domain.workout.WeekRings
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeProfileRepository()
    private val zone = ZoneOffset.UTC

    // Noon UTC on a date, so the day never shifts. "Today" is Wednesday, November 18, 2026.
    private fun at(date: String) = LocalDate.parse(date).atTime(12, 0).toInstant(zone).toEpochMilli()
    private var clock = at("2026-11-18")
    private val workouts = FakeWorkoutRepository(now = { clock })
    private val runs = FakeRunRepository()
    private val weights = FakeWeightRepository()
    private val plan = FakePlanRepository()

    private fun newViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        WorkoutsViewModel(repository, savedState, workouts, runs, weights, plan, now = { clock }, zone = zone)

    private val muscleAtGym = UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)

    // uiState only updates while someone collects it, like the screen does.
    private fun TestScope.startCollecting(viewModel: WorkoutsViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    @Test
    fun startsLoading_beforeAnythingCollects() {
        val viewModel = newViewModel()

        assertTrue(viewModel.uiState.value.isLoading)
    }

    @Test
    fun noProfile_meansNoPlan_andNothingIsSuggested() = runTest {
        val viewModel = newViewModel()
        startCollecting(viewModel)

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertNull(state.profile)
        assertTrue(state.routines.isEmpty())
        assertNull(state.nextRoutine)
        assertTrue(state.weekPlan.isEmpty())
        assertTrue(state.suggestedRoutines.isEmpty())
    }

    @Test
    fun noProfile_butAnOwnWorkout_showsIt_withoutSuggestions() = runTest {
        plan.startCustomPlan(listOf(NewRoutine("Mine", listOf("Squat"))), emptyMap())
        val viewModel = newViewModel()
        startCollecting(viewModel)

        val state = viewModel.uiState.value
        assertEquals(listOf("Mine"), state.routines.map { it.name })
        assertTrue(state.suggestedRoutines.isEmpty())
    }

    @Test
    fun makingAWorkout_withNoPlan_startsAnOwnPlan_withJustThatWorkout() = runTest {
        val viewModel = newViewModel()
        startCollecting(viewModel)

        viewModel.createRoutine("Chest day")

        val state = viewModel.uiState.value
        assertEquals(listOf("Chest day"), state.routines.map { it.name })
        assertEquals(state.routines.single().id, state.createdRoutineId)
    }

    @Test
    fun savedProfile_drivesThePlanAndRoutines() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel()
        startCollecting(viewModel)

        val state = viewModel.uiState.value
        assertEquals(muscleAtGym, state.profile)
        assertEquals(PlanType.UPPER_LOWER, state.plan.type)
        assertEquals(listOf("upper", "lower"), state.routines.map { it.id })
    }

    @Test
    fun switchingToHome_changesPlanToBodyweight() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel()
        startCollecting(viewModel)

        viewModel.onPlaceSelected(TrainingPlace.HOME)

        val state = viewModel.uiState.value
        assertEquals(TrainingPlace.HOME, state.place)
        assertEquals(PlanType.BODYWEIGHT_STRENGTH, state.plan.type)
        // The saved profile does not change.
        assertEquals(TrainingPlace.GYM, repository.savedProfile?.place)
    }

    @Test
    fun profileSavedLater_updatesTheScreen() = runTest {
        val viewModel = newViewModel()
        startCollecting(viewModel)

        repository.saveProfile(muscleAtGym)

        assertEquals(muscleAtGym, viewModel.uiState.value.profile)
    }

    @Test
    fun chosenPlace_comesBackFromSavedState() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel(SavedStateHandle(mapOf("place" to "HOME")))
        startCollecting(viewModel)

        assertEquals(TrainingPlace.HOME, viewModel.uiState.value.place)
    }

    private suspend fun finishWorkout(routineId: String, name: String, date: String) {
        clock = at(date)
        val id = workouts.startSession(routineId, name)
        workouts.addSet(id, "Squat", 60f, 10)
        workouts.finishSession(id)
        clock = at("2026-11-18")
    }

    @Test
    fun nextRoutine_followsTheLastFinishedOne() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel()
        startCollecting(viewModel)
        assertEquals("upper", viewModel.uiState.value.nextRoutine?.id)

        finishWorkout("upper", "Upper body", "2026-11-16")

        val state = viewModel.uiState.value
        assertEquals("lower", state.nextRoutine?.id)
        assertEquals(listOf("upper"), state.otherRoutines.map { it.id })
    }

    @Test
    fun weekStrip_streakAndCount_comeFromWorkoutsAndRuns() = runTest {
        val viewModel = newViewModel()
        startCollecting(viewModel)

        finishWorkout("full_body_a", "Full body A", "2026-11-16")
        runs.saveRun(RunSummary(startedAt = at("2026-11-17"), finishedAt = at("2026-11-17"), distanceM = 3_000.0, durationMs = 900_000, calories = 200))
        finishWorkout("full_body_b", "Full body B", "2026-11-18")

        val state = viewModel.uiState.value
        assertEquals(3, state.streakDays)
        assertEquals(2, state.workoutsThisWeek)
        assertEquals(7, state.week.size)
        assertTrue(state.week[2].isToday)
    }

    @Test
    fun goalProgress_comesFromTheWeightLog() = runTest {
        repository.saveProfile(muscleAtGym.copy(weightKg = 79f)) // goal 76
        weights.addWeight(82f, loggedAt = at("2026-11-01"))
        weights.addWeight(79f, loggedAt = at("2026-11-15"))
        val viewModel = newViewModel()
        startCollecting(viewModel)

        assertEquals(0.5f, viewModel.uiState.value.goalProgress!!, 0.001f)
    }

    @Test
    fun noWeighIns_meansNoGoalProgress() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel()
        startCollecting(viewModel)

        assertNull(viewModel.uiState.value.goalProgress)
    }

    @Test
    fun weightLogReadFailure_stillShowsThePlan() = runTest {
        repository.saveProfile(muscleAtGym)
        weights.failReads = true
        val viewModel = newViewModel()
        startCollecting(viewModel)

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals(PlanType.UPPER_LOWER, state.plan.type)
        assertNull(state.goalProgress)
    }

    // ---- The week plan and edited routines ----

    @Test
    fun weekPlan_putsTheRoutinesOnTheDefaultDays() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel()
        startCollecting(viewModel)

        // Upper/lower, 4 days: Monday, Tuesday, Thursday, Friday. Today is Wednesday, nothing done yet.
        val state = viewModel.uiState.value
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY), state.trainingDays)
        val week = state.weekPlan
        assertEquals(7, week.size)
        assertEquals(PlanDayStatus.MISSED, week[0].status)
        assertEquals(PlanDayStatus.REST, week[2].status)
        assertEquals("upper", week[3].routineId)
        assertEquals("lower", week[4].routineId)
    }

    @Test
    fun ownTrainingDays_replaceTheDefaultOnes() = runTest {
        repository.saveProfile(muscleAtGym)
        plan.days.value = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY)
        val viewModel = newViewModel()
        startCollecting(viewModel)

        val week = viewModel.uiState.value.weekPlan
        assertEquals(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY), viewModel.uiState.value.trainingDays)
        assertEquals(PlanDayStatus.TODAY, week[2].status)
        assertEquals(viewModel.uiState.value.nextRoutine?.id, week[2].routineId)
    }

    @Test
    fun editedRoutine_showsItsNewExercises() = runTest {
        repository.saveProfile(muscleAtGym)
        plan.edits.value = mapOf("upper" to listOf("Incline bench press", "Pull-up"))
        val viewModel = newViewModel()
        startCollecting(viewModel)

        val upper = viewModel.uiState.value.routines.first { it.id == "upper" }
        assertEquals(listOf("Incline bench press", "Pull-up"), upper.exercises)
        assertTrue(upper.isEdited)
    }

    @Test
    fun ownPlan_replacesTheSuggestedOne_andUpNextIsTodaysRoutine() = runTest {
        repository.saveProfile(muscleAtGym)
        plan.ownRoutines.value = listOf("custom_1" to "Push", "custom_2" to "Legs")
        plan.edits.value = mapOf("custom_1" to listOf("Bench press"), "custom_2" to listOf("Squat"))
        // Today is Wednesday.
        plan.schedule.value = mapOf(DayOfWeek.MONDAY to "custom_1", DayOfWeek.WEDNESDAY to "custom_2")
        val viewModel = newViewModel()
        startCollecting(viewModel)

        val state = viewModel.uiState.value
        assertTrue(state.isCustomPlan)
        assertEquals(listOf("Push", "Legs"), state.routines.map { it.name })
        assertEquals("Legs", state.nextRoutine?.name)
        assertEquals(2, state.trainingDays.size)
    }

    @Test
    fun suggestedRoutines_followThePlan_andSkipWhatTheUserHas() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel()
        startCollecting(viewModel)
        val gym = viewModel.uiState.value.suggestedRoutines
        assertEquals(SuggestedRoutines.forPlan(PlanType.UPPER_LOWER), gym)

        viewModel.onPlaceSelected(TrainingPlace.HOME)

        val home = viewModel.uiState.value.suggestedRoutines
        assertEquals(SuggestedRoutines.forPlan(PlanType.BODYWEIGHT_STRENGTH), home)
        assertTrue(home.none { it in gym })
    }

    @Test
    fun aWeightLossGymPlan_getsItsOwnSuggestions() = runTest {
        repository.saveProfile(muscleAtGym.copy(goal = FitnessGoal.LOSE_WEIGHT))
        val viewModel = newViewModel()
        startCollecting(viewModel)

        assertEquals(SuggestedRoutines.forPlan(PlanType.FULL_BODY), viewModel.uiState.value.suggestedRoutines)
    }

    @Test
    fun newRoutine_onTheSuggestedPlan_keepsItsRoutines_andOpensTheNewOne() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel()
        startCollecting(viewModel)
        val before = viewModel.uiState.value.routines.map { it.name }

        viewModel.createRoutine("  My   chest day ")

        val state = viewModel.uiState.value
        assertTrue(state.isCustomPlan)
        assertEquals(before + "My chest day", state.routines.map { it.name })
        assertEquals(state.routines.last().id, state.createdRoutineId)

        viewModel.onCreatedRoutineOpened()
        assertNull(viewModel.uiState.value.createdRoutineId)
    }

    @Test
    fun newRoutine_onTheSuggestedPlan_keepsPlannedWeights() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel()
        startCollecting(viewModel)
        val upper = viewModel.uiState.value.routines.first()
        plan.targets.value = mapOf(upper.id to mapOf(upper.exercises.first() to 60f))

        viewModel.createRoutine("Extra")

        val firstCopy = viewModel.uiState.value.routines.first()
        assertEquals(60f, plan.targets.value.getValue(firstCopy.id).getValue(firstCopy.exercises.first()))
    }

    @Test
    fun addingASuggestedRoutine_putsItsExercisesInTheNewRoutine() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel()
        startCollecting(viewModel)

        viewModel.addSuggested("push")

        val added = viewModel.uiState.value.routines.last()
        assertEquals("Push", added.name)
        assertEquals(listOf("Bench press", "Overhead press", "Incline dumbbell press", "Lateral raise", "Triceps pushdown"), added.exercises)
        assertTrue(viewModel.uiState.value.suggestedRoutines.none { it.id == "push" })
    }

    @Test
    fun aBlankRoutineName_isIgnored() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel()
        startCollecting(viewModel)

        viewModel.createRoutine("   ")

        assertFalse(viewModel.uiState.value.isCustomPlan)
    }

    @Test
    fun aFailedSave_isShown() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel()
        startCollecting(viewModel)
        plan.failWrites = true

        viewModel.createRoutine("Extra")

        assertTrue(viewModel.uiState.value.saveFailed)
        assertNull(viewModel.uiState.value.createdRoutineId)
    }

    // ---- A workout left unfinished ----

    @Test
    fun noUnfinishedWorkout_showsNoCard() = runTest {
        val viewModel = newViewModel()
        startCollecting(viewModel)

        assertNull(viewModel.uiState.value.unfinished)
    }

    @Test
    fun aWorkoutLeftUnfinished_isOffered_withItsSets() = runTest {
        val id = workouts.startSession("push", "Push")
        workouts.addSet(id, "Bench press", 60f, 8)
        clock += 60_000L
        workouts.addSet(id, "Bench press", 60f, 6)
        val viewModel = newViewModel()
        startCollecting(viewModel)

        val unfinished = viewModel.uiState.value.unfinished!!
        assertEquals(id, unfinished.session.id)
        assertEquals("Push", unfinished.session.name)
        assertEquals(2, unfinished.setCount)
        assertEquals(clock, unfinished.lastSetAt)
        // It is not in the history, so the week and streak do not count it yet.
        assertEquals(0, viewModel.uiState.value.workoutsThisWeek)
    }

    @Test
    fun aStartedWorkoutWithNoSets_isNotOffered() = runTest {
        workouts.startSession("push", "Push")
        val viewModel = newViewModel()
        startCollecting(viewModel)

        assertNull(viewModel.uiState.value.unfinished)
    }

    @Test
    fun savingIt_putsItInTheHistory_endingAtItsLastSet() = runTest {
        val id = workouts.startSession("push", "Push")
        workouts.addSet(id, "Bench press", 60f, 8)
        val lastSetAt = clock
        val viewModel = newViewModel()
        startCollecting(viewModel)
        clock += 86_400_000L

        viewModel.saveUnfinished()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.unfinished)
        assertEquals(lastSetAt, workouts.allSessions.single().finishedAt)
        assertEquals(1, viewModel.uiState.value.workoutsThisWeek)
    }

    // ---- This week's rings and planned days ----

    @Test
    fun theRings_followThisWeeksWorkoutsAndRuns_againstThePlan() = runTest {
        repository.saveProfile(muscleAtGym)
        clock = at("2026-11-16")
        val id = workouts.startSession("upper", "Upper body")
        workouts.addSet(id, "Bench press", 60f, 8)
        clock += 45 * 60_000L
        workouts.finishSession(id)
        clock = at("2026-11-18")
        runs.saveRun(
            edu.bu.reptrack.domain.run.RunSummary(startedAt = clock - 30 * 60_000L, finishedAt = clock, distanceM = 4_000.0, durationMs = 30 * 60_000L, calories = 250),
            emptyList(),
        )
        val viewModel = newViewModel()
        startCollecting(viewModel)

        val state = viewModel.uiState.value
        assertEquals(1, state.rings.workouts)
        assertEquals(state.trainingDays.size, state.rings.workoutsGoal)
        assertEquals(75, state.rings.activeMinutes)
        assertEquals(4_000.0, state.rings.distanceM, 0.01)
    }

    @Test
    fun theRings_useTheWeeklyGoalsFromTheProfile() = runTest {
        repository.saveProfile(muscleAtGym.copy(weeklyMinutesGoal = 300, weeklyDistanceGoalM = 20_000.0))
        val viewModel = newViewModel()
        startCollecting(viewModel)

        val rings = viewModel.uiState.value.rings
        assertEquals(300, rings.minutesGoal)
        assertEquals(20_000.0, rings.distanceGoalM, 0.01)
    }

    @Test
    fun theRings_withNoGoalsSet_useTheDefaults() = runTest {
        repository.saveProfile(muscleAtGym)
        val viewModel = newViewModel()
        startCollecting(viewModel)

        val rings = viewModel.uiState.value.rings
        assertEquals(WeekRings.MINUTES_GOAL, rings.minutesGoal)
        assertEquals(WeekRings.DISTANCE_GOAL_M, rings.distanceGoalM, 0.01)
    }

    @Test
    fun aPlannedDayThatWentByEmpty_isMarkedMissed() = runTest {
        repository.saveProfile(muscleAtGym)
        plan.setTrainingDays(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY))
        val viewModel = newViewModel()
        startCollecting(viewModel)

        val marks = viewModel.uiState.value.week.map { it.mark }
        assertEquals(DayMark.MISSED, marks[0])
        assertEquals(DayMark.DUE, marks[2])
    }

    @Test
    fun withoutAPlan_noDayIsMissed() = runTest {
        val viewModel = newViewModel()
        startCollecting(viewModel)

        assertTrue(viewModel.uiState.value.week.none { it.mark == DayMark.MISSED })
    }

    // ---- A walk or run still recording ----

    @Test
    fun aRunStillRecording_isOffered_withItsDistanceRoundedTo10m() = runTest {
        val startedAt = clock - 10 * 60_000L
        val active = MutableStateFlow<ActiveRun?>(ActiveRun(startedAt, RunProgress(distanceM = 1_234.0)))
        val viewModel = WorkoutsViewModel(
            repository, SavedStateHandle(), workouts, runs, weights, plan, now = { clock }, zone = zone, activeRun = active,
        )

        // There from the first frame, so the card never shows Start for a moment.
        assertEquals(RunInProgress(startedAt, 1_230.0), viewModel.runInProgress.value)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.runInProgress.collect {} }
        active.value = ActiveRun(startedAt, RunProgress(distanceM = 1_236.0))
        assertEquals(1_240.0, viewModel.runInProgress.value!!.distanceM, 0.01)

        active.value = null
        assertNull(viewModel.runInProgress.value)
    }

    @Test
    fun noRunRecording_meansNothingToGoBackTo() = runTest {
        assertNull(newViewModel().runInProgress.value)
    }
}
