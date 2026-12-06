package edu.bu.reptrack.ui.session

import androidx.lifecycle.SavedStateHandle
import edu.bu.reptrack.domain.units.UnitPrefs
import edu.bu.reptrack.domain.units.Units
import edu.bu.reptrack.domain.units.WeightUnit
import edu.bu.reptrack.domain.workout.PastSet
import edu.bu.reptrack.domain.workout.Rest
import edu.bu.reptrack.testing.FakePlanRepository
import edu.bu.reptrack.testing.FakeWatchSync
import edu.bu.reptrack.testing.FakeWorkoutRepository
import edu.bu.reptrack.testing.MainDispatcherRule
import edu.bu.reptrack.ui.navigation.Routes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutSessionViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var clock = 1_000L
    private val repository = FakeWorkoutRepository(now = { clock })
    private val plan = FakePlanRepository()

    private fun newViewModel(extra: Map<String, Any?> = emptyMap()) =
        WorkoutSessionViewModel(repository, SavedStateHandle(mapOf("routineId" to "full_body_a") + extra), plan) { clock }

    private fun WorkoutSessionViewModel.log(exercise: String, weight: String, reps: String) {
        onWeightChange(exercise, weight)
        onRepsChange(exercise, reps)
        addSet(exercise)
    }

    private fun WorkoutSessionViewModel.squat() = uiState.value.exercises.first { it.name == "Squat" }

    @Test
    fun opensWithTheRoutinesExercises_andNothingSaved() = runTest {
        val state = newViewModel().uiState.value

        assertEquals("Full body A", state.routineName)
        assertEquals(listOf("Squat", "Bench press", "Barbell row", "Plank"), state.exercises.map { it.name })
        assertFalse(state.canFinish)
        // Opening a routine alone must not create a session.
        assertTrue(repository.allSessions.isEmpty())
    }

    @Test
    fun loggingSets_createsOneSession_andKeepsTheTypedValues() = runTest {
        val viewModel = newViewModel()

        viewModel.log("Squat", "60", "10")
        viewModel.addSet("Squat")
        advanceUntilIdle()

        assertEquals(1, repository.allSessions.size)
        assertEquals("full_body_a", repository.allSessions.single().routineId)
        assertEquals(listOf(1, 2), viewModel.squat().sets.map { it.setNumber })
        assertEquals("60", viewModel.squat().weightInput)
        assertEquals("10", viewModel.squat().repsInput)
        assertEquals(2, viewModel.uiState.value.setCount)
        assertEquals(1200f, viewModel.uiState.value.totalVolumeKg)
    }

    @Test
    fun missingReps_showsAnError_andSavesNothing() = runTest {
        val viewModel = newViewModel()

        viewModel.onWeightChange("Squat", "60")
        viewModel.addSet("Squat")
        advanceUntilIdle()

        assertTrue(viewModel.squat().repsError)
        assertTrue(repository.allSessions.isEmpty())
    }

    @Test
    fun typingAgain_clearsTheError() = runTest {
        val viewModel = newViewModel()
        viewModel.addSet("Squat")

        viewModel.onRepsChange("Squat", "8")

        assertFalse(viewModel.squat().repsError)
    }

    @Test
    fun emptyWeight_isSavedAsBodyweight() = runTest {
        val viewModel = newViewModel()

        viewModel.log("Plank", "", "1")
        advanceUntilIdle()

        assertEquals(0f, repository.allSets.single().weightKg)
    }

    @Test
    fun editingASet_savesTheNewValues() = runTest {
        val viewModel = newViewModel()
        viewModel.log("Squat", "60", "10")
        advanceUntilIdle()

        viewModel.onEditSet(viewModel.squat().sets.single())
        assertEquals("60", viewModel.uiState.value.editing?.weightInput)
        viewModel.onEditRepsChange("12")
        viewModel.saveEdit()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.editing)
        assertEquals(12, repository.allSets.single().reps)
    }

    @Test
    fun badEdit_keepsTheDialogOpen_withAnError() = runTest {
        val viewModel = newViewModel()
        viewModel.log("Squat", "60", "10")
        advanceUntilIdle()

        viewModel.onEditSet(viewModel.squat().sets.single())
        viewModel.onEditRepsChange("")
        viewModel.saveEdit()

        assertTrue(viewModel.uiState.value.editing?.repsError == true)
        assertEquals(10, repository.allSets.single().reps)
    }

    @Test
    fun deletingFromTheDialog_removesTheSet_andRenumbers() = runTest {
        val viewModel = newViewModel()
        viewModel.log("Squat", "60", "10")
        viewModel.log("Squat", "70", "8")
        advanceUntilIdle()

        viewModel.onEditSet(viewModel.squat().sets.first())
        viewModel.deleteEditingSet()
        advanceUntilIdle()

        val remaining = viewModel.squat().sets.single()
        assertEquals(70f, remaining.weightKg)
        assertEquals(1, remaining.setNumber)
    }

    @Test
    fun finish_savesTheWorkout() = runTest {
        val viewModel = newViewModel()
        viewModel.log("Squat", "60", "10")
        advanceUntilIdle()
        clock = 5_000L

        viewModel.finish()
        advanceUntilIdle()

        assertEquals(SessionOutcome.FINISHED, viewModel.uiState.value.outcome)
        assertEquals(5_000L, repository.allSessions.single().finishedAt)
    }

    @Test
    fun finish_withNoSets_doesNothing() = runTest {
        val viewModel = newViewModel()

        viewModel.finish()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.outcome)
    }

    @Test
    fun leaving_withNoSets_doesNotAsk() = runTest {
        val viewModel = newViewModel()

        viewModel.requestLeave()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showLeaveDialog)
        assertEquals(SessionOutcome.DISCARDED, viewModel.uiState.value.outcome)
    }

    @Test
    fun leaving_withSets_asksFirst_andDiscardDeletesEverything() = runTest {
        val viewModel = newViewModel()
        viewModel.log("Squat", "60", "10")
        advanceUntilIdle()

        viewModel.requestLeave()
        assertTrue(viewModel.uiState.value.showLeaveDialog)
        assertNull(viewModel.uiState.value.outcome)

        viewModel.discard()
        advanceUntilIdle()

        assertEquals(SessionOutcome.DISCARDED, viewModel.uiState.value.outcome)
        assertTrue(repository.allSessions.isEmpty())
        assertTrue(repository.allSets.isEmpty())
    }

    @Test
    fun keepLogging_closesTheDialog_andKeepsTheSets() = runTest {
        val viewModel = newViewModel()
        viewModel.log("Squat", "60", "10")
        advanceUntilIdle()

        viewModel.requestLeave()
        viewModel.dismissLeave()

        assertFalse(viewModel.uiState.value.showLeaveDialog)
        assertEquals(1, repository.allSets.size)
    }

    @Test
    fun session_comesBackFromSavedState() = runTest {
        // As if Android killed the app mid-workout and restored the saved session id.
        val id = repository.startSession("full_body_a", "Full body A")
        repository.addSet(id, "Squat", 60f, 10)

        val viewModel = newViewModel(mapOf("session_id" to id))
        advanceUntilIdle()

        assertNotNull(viewModel.squat().sets.singleOrNull())
        assertTrue(viewModel.uiState.value.canFinish)
    }

    // ---- Planned weight ----

    @Test
    fun inPounds_typedWeightIsStoredInKilograms_andShownBackInPounds() = runTest {
        plan.targets.value = mapOf("full_body_a" to mapOf("Squat" to 45.36f))
        val viewModel = WorkoutSessionViewModel(
            repository,
            SavedStateHandle(mapOf("routineId" to "full_body_a")),
            plan,
            units = flowOf(UnitPrefs(weight = WeightUnit.LB)),
        ) { clock }
        advanceUntilIdle()
        assertEquals("100", viewModel.squat().weightInput)

        viewModel.onWeightChange("Squat", "135")
        viewModel.onRepsChange("Squat", "5")
        viewModel.addSet("Squat")
        advanceUntilIdle()

        assertEquals(61.2f, repository.allSets.single().weightKg, 0.05f)
        assertEquals(135f, Units.kgToDisplay(viewModel.squat().sets.single().weightKg, WeightUnit.LB), 0.1f)
    }

    @Test
    fun aPlannedWeight_fillsTheWeightBox_andLoggingUsesIt() = runTest {
        plan.targets.value = mapOf("full_body_a" to mapOf("Squat" to 60f))
        val viewModel = newViewModel()
        advanceUntilIdle()

        assertEquals("60", viewModel.squat().weightInput)

        viewModel.onRepsChange("Squat", "8")
        viewModel.addSet("Squat")
        advanceUntilIdle()

        assertEquals(60f, viewModel.squat().sets.single().weightKg)
    }

    @Test
    fun typingOverAPlannedWeight_winsAndStays() = runTest {
        plan.targets.value = mapOf("full_body_a" to mapOf("Squat" to 60f))
        val viewModel = newViewModel()
        advanceUntilIdle()

        viewModel.onWeightChange("Squat", "70")

        assertEquals("70", viewModel.squat().weightInput)
    }

    @Test
    fun clearingThePlannedWeight_meansBodyweight() = runTest {
        plan.targets.value = mapOf("full_body_a" to mapOf("Squat" to 60f))
        val viewModel = newViewModel()
        advanceUntilIdle()

        viewModel.onWeightChange("Squat", "")
        viewModel.onRepsChange("Squat", "8")
        viewModel.addSet("Squat")
        advanceUntilIdle()

        assertEquals(0f, viewModel.squat().sets.single().weightKg)
    }

    // ---- Adding exercises as you go ----

    @Test
    fun aFreeWorkout_startsEmpty_andBelongsToNoRoutine() = runTest {
        val viewModel = WorkoutSessionViewModel(repository, SavedStateHandle(mapOf("routineId" to Routes.FREE_WORKOUT)), plan) { clock }
        assertTrue(viewModel.uiState.value.exercises.isEmpty())

        viewModel.addExercise("Bench press")
        viewModel.onWeightChange("Bench press", "50")
        viewModel.onRepsChange("Bench press", "8")
        viewModel.addSet("Bench press")
        advanceUntilIdle()

        assertEquals(listOf("Bench press"), viewModel.uiState.value.exercises.map { it.name })
        assertNull(repository.allSessions.single().routineId)
    }

    @Test
    fun addedExercises_comeAfterTheRoutinesOwn_withoutDuplicates() = runTest {
        val viewModel = newViewModel()

        viewModel.addExercise("Lunge")
        viewModel.addExercise("lunge")
        viewModel.addExercise("Squat")
        viewModel.addExercise("   ")

        assertEquals(listOf("Squat", "Bench press", "Barbell row", "Plank", "Lunge"), viewModel.uiState.value.exercises.map { it.name })
    }

    @Test
    fun addedExercises_comeBackAfterTheAppIsKilled() = runTest {
        val viewModel = newViewModel(mapOf("added_exercises" to arrayListOf("Lunge")))

        assertEquals("Lunge", viewModel.uiState.value.exercises.last().name)
    }

    // ---- Rest timer ----

    @Test
    fun noRest_beforeTheFirstSet() = runTest {
        assertNull(newViewModel().uiState.value.rest)
    }

    @Test
    fun loggingASet_doesNotStartTheRest() = runTest {
        val viewModel = newViewModel()
        viewModel.log("Squat", "60", "10")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.rest)
    }

    @Test
    fun startRest_runsForTheChosenTime() = runTest {
        val viewModel = newViewModel()

        viewModel.startRest(60)

        val rest = viewModel.uiState.value.rest
        assertEquals(clock + 60_000, rest?.endsAt)
        assertEquals(60_000L, rest?.totalMs)
    }

    @Test
    fun startRest_keepsTheTimeInsideLimits() = runTest {
        val viewModel = newViewModel()

        viewModel.startRest(1)
        assertEquals(Rest.MIN_SECONDS * 1000L, viewModel.uiState.value.rest?.totalMs)

        viewModel.startRest(100_000)
        assertEquals(Rest.MAX_SECONDS * 1000L, viewModel.uiState.value.rest?.totalMs)
    }

    @Test
    fun plusAndMinus_moveTheEnd() = runTest {
        val viewModel = newViewModel()
        viewModel.startRest(90)
        val start = viewModel.uiState.value.rest!!.endsAt

        viewModel.adjustRest(15)
        assertEquals(start + 15_000, viewModel.uiState.value.rest?.endsAt)
        assertEquals(105_000L, viewModel.uiState.value.rest?.totalMs)

        viewModel.adjustRest(-15)
        assertEquals(start, viewModel.uiState.value.rest?.endsAt)
    }

    @Test
    fun minusPastZero_endsTheRest() = runTest {
        val viewModel = newViewModel()
        viewModel.startRest(90)
        clock += 80_000

        viewModel.adjustRest(-15)

        assertNull(viewModel.uiState.value.rest)
    }

    @Test
    fun skip_clearsTheRest() = runTest {
        val viewModel = newViewModel()
        viewModel.startRest(90)

        viewModel.skipRest()

        assertNull(viewModel.uiState.value.rest)
    }

    @Test
    fun rest_comesBackFromSavedState() = runTest {
        val viewModel = newViewModel(mapOf("rest_ends_at" to 50_000L, "rest_total_ms" to 90_000L))
        advanceUntilIdle()

        assertEquals(50_000L, viewModel.uiState.value.rest?.endsAt)
    }

    @Test
    fun setSaveFailure_saysSo_andKeepsTheTypedNumbers() = runTest {
        val viewModel = newViewModel()
        repository.failWrites = true

        viewModel.log("Squat", "60", "10")

        val state = viewModel.uiState.value
        assertEquals(SessionError.SET_NOT_SAVED, state.error)
        assertEquals("60", viewModel.squat().weightInput)
        assertEquals("10", viewModel.squat().repsInput)
        assertNull(state.rest)
    }

    @Test
    fun aSaveThatWorks_clearsTheError_andDismissClearsItToo() = runTest {
        val viewModel = newViewModel()
        repository.failWrites = true
        viewModel.log("Squat", "60", "10")
        repository.failWrites = false

        viewModel.addSet("Squat")

        assertNull(viewModel.uiState.value.error)
        assertEquals(1, viewModel.squat().sets.size)

        repository.failWrites = true
        viewModel.finish()
        assertEquals(SessionError.FINISH_FAILED, viewModel.uiState.value.error)
        assertNull(viewModel.uiState.value.outcome)

        viewModel.dismissError()
        assertNull(viewModel.uiState.value.error)
    }

    @Test
    fun editedRoutine_isTheOneShown() = runTest {
        plan.edits.value = mapOf("full_body_a" to listOf("Goblet squat", "Push-up"))

        val names = newViewModel().uiState.value.exercises.map { it.name }

        assertEquals(listOf("Goblet squat", "Push-up"), names)
    }

    @Test
    fun ownRoutine_givesItsNameAndExercises_andTheSessionIsSavedUnderIt() = runTest {
        plan.ownRoutines.value = listOf("custom_1" to "Push day")
        plan.edits.value = mapOf("custom_1" to listOf("Bench press", "Dips"))
        val viewModel = WorkoutSessionViewModel(repository, SavedStateHandle(mapOf("routineId" to "custom_1")), plan) { clock }

        assertEquals("Push day", viewModel.uiState.value.routineName)
        assertEquals(listOf("Bench press", "Dips"), viewModel.uiState.value.exercises.map { it.name })

        viewModel.log("Dips", "0", "12")
        advanceUntilIdle()

        assertEquals("Push day", repository.allSessions.single().name)
        assertEquals("custom_1", repository.allSessions.single().routineId)
    }

    // ---- Swapping an exercise ----

    private fun WorkoutSessionViewModel.names() = uiState.value.exercises.map { it.name }

    @Test
    fun swap_isForThisWorkoutOnly_andTakesTheSamePlace() = runTest {
        val viewModel = newViewModel()

        viewModel.swapExercise("Bench press", "Push-up")

        assertEquals(listOf("Squat", "Push-up", "Barbell row", "Plank"), viewModel.names())
        assertEquals("Bench press", viewModel.routineExerciseFor("Push-up"))
        // The routine itself is as it was, so next time starts the usual way.
        assertNull(plan.edits.value["full_body_a"])
    }

    @Test
    fun swap_survivesTheAppBeingKilled() = runTest {
        val savedState = SavedStateHandle(mapOf("routineId" to "full_body_a"))
        WorkoutSessionViewModel(repository, savedState, plan) { clock }.swapExercise("Squat", "Goblet squat")

        val again = WorkoutSessionViewModel(repository, savedState, plan) { clock }

        assertEquals(listOf("Goblet squat", "Bench press", "Barbell row", "Plank"), again.names())
    }

    @Test
    fun swap_keepsTheSetsAlreadyLogged() = runTest {
        val viewModel = newViewModel()
        viewModel.log("Bench press", "60", "8")
        advanceUntilIdle()

        viewModel.swapExercise("Bench press", "Dumbbell bench press")

        assertEquals(listOf("Squat", "Bench press", "Dumbbell bench press", "Barbell row", "Plank"), viewModel.names())
        assertEquals(1, viewModel.uiState.value.exercises.first { it.name == "Bench press" }.sets.size)
    }

    @Test
    fun swappingBack_givesTheRoutinesExerciseAgain() = runTest {
        val viewModel = newViewModel()
        viewModel.swapExercise("Bench press", "Push-up")

        viewModel.swapExercise("Push-up", "Bench press")

        assertEquals(listOf("Squat", "Bench press", "Barbell row", "Plank"), viewModel.names())
    }

    @Test
    fun swapToAnExerciseAlreadyInTheWorkout_changesNothing() = runTest {
        val viewModel = newViewModel()

        viewModel.swapExercise("Bench press", "Plank")

        assertEquals(listOf("Squat", "Bench press", "Barbell row", "Plank"), viewModel.names())
    }

    @Test
    fun keptSwap_comesFromTheRoutine() = runTest {
        val viewModel = newViewModel()

        // "Keep for next time" in the picker saves the routine, then sends the swap back too.
        plan.setRoutineExercises("full_body_a", listOf("Squat", "Push-up", "Barbell row", "Plank"))
        viewModel.swapExercise("Bench press", "Push-up")

        assertEquals(listOf("Squat", "Push-up", "Barbell row", "Plank"), viewModel.names())
    }

    @Test
    fun keptSwap_thenSwappedAgain_staysInThatPlace() = runTest {
        val viewModel = newViewModel()
        // The swap comes back before the workout sees the routine change.
        viewModel.swapExercise("Bench press", "Push-up")
        plan.setRoutineExercises("full_body_a", listOf("Squat", "Push-up", "Barbell row", "Plank"))

        assertEquals("Push-up", viewModel.routineExerciseFor("Push-up"))
        viewModel.swapExercise("Push-up", "Dips")

        assertEquals(listOf("Squat", "Dips", "Barbell row", "Plank"), viewModel.names())
    }

    @Test
    fun swap_ofAnExerciseAddedDuringTheWorkout_replacesItInItsPlace() = runTest {
        val viewModel = WorkoutSessionViewModel(repository, SavedStateHandle(mapOf("routineId" to Routes.FREE_WORKOUT)), plan) { clock }
        viewModel.addExercise("Bench press")
        viewModel.addExercise("Squat")

        assertEquals("Bench press", viewModel.routineExerciseFor("Bench press"))
        viewModel.swapExercise("Bench press", "Push-up")

        assertEquals(listOf("Push-up", "Squat"), viewModel.names())
    }

    // ---- Last time and records ----

    /** A finished workout from before, at the current clock. */
    private suspend fun pastWorkout(vararg sets: Triple<String, Float, Int>) {
        val id = repository.startSession("full_body_a", "Full body A")
        sets.forEach { (name, kg, reps) -> repository.addSet(id, name, kg, reps) }
        repository.finishSession(id)
    }

    private fun WorkoutSessionViewModel.card(name: String) = uiState.value.exercises.first { it.name == name }

    @Test
    fun lastTime_showsOnTheCard_andGivesTheNextSet() = runTest {
        clock = 500L
        pastWorkout(Triple("Bench press", 60f, 8), Triple("Bench press", 60f, 8), Triple("Bench press", 55f, 10))
        clock = 1_000L

        val viewModel = newViewModel()
        advanceUntilIdle()

        val bench = viewModel.card("Bench press")
        assertEquals(500L, bench.lastAt)
        assertEquals(3, bench.lastSets.size)
        assertEquals("60", bench.weightHint)
        assertEquals("8", bench.repsHint)
        assertEquals(PastSet(60f, 8), bench.nextSet)
        // Never done before: nothing to show.
        assertNull(viewModel.card("Squat").lastAt)
        assertEquals("", viewModel.card("Squat").repsHint)
    }

    @Test
    fun addSet_withEmptyBoxes_logsLastTimesNumbers_thenMovesToTheNextSet() = runTest {
        pastWorkout(Triple("Bench press", 60f, 8), Triple("Bench press", 55f, 10))
        val viewModel = newViewModel()
        advanceUntilIdle()

        viewModel.addSet("Bench press")
        advanceUntilIdle()

        val logged = viewModel.card("Bench press").sets.single()
        assertEquals(60f, logged.weightKg)
        assertEquals(8, logged.reps)
        assertEquals("55", viewModel.card("Bench press").weightHint)
        assertEquals("10", viewModel.card("Bench press").repsHint)
    }

    @Test
    fun typedNumbers_winOverLastTime() = runTest {
        pastWorkout(Triple("Bench press", 60f, 8))
        val viewModel = newViewModel()
        advanceUntilIdle()

        viewModel.onWeightChange("Bench press", "62.5")
        assertEquals(PastSet(62.5f, 8), viewModel.card("Bench press").nextSet)
        viewModel.addSet("Bench press")
        advanceUntilIdle()

        assertEquals(62.5f, viewModel.card("Bench press").sets.single().weightKg)
    }

    @Test
    fun neverDone_emptyBoxes_stillAskForReps() = runTest {
        val viewModel = newViewModel()
        advanceUntilIdle()

        assertNull(viewModel.card("Squat").nextSet)
        viewModel.addSet("Squat")
        advanceUntilIdle()

        assertTrue(viewModel.card("Squat").repsError)
        assertTrue(viewModel.card("Squat").sets.isEmpty())
    }

    @Test
    fun aSetThatBeatsTheBest_isMarked() = runTest {
        pastWorkout(Triple("Squat", 100f, 5))
        val viewModel = newViewModel()
        advanceUntilIdle()

        viewModel.log("Squat", "90", "5")
        viewModel.log("Squat", "105", "5")
        advanceUntilIdle()

        val squat = viewModel.card("Squat")
        assertEquals(setOf(squat.sets[1].id), squat.recordSetIds)
    }

    @Test
    fun aWorkoutStillGoing_isNotLastTime() = runTest {
        val unfinished = repository.startSession("full_body_a", "Full body A")
        repository.addSet(unfinished, "Plank", 0f, 60)

        val viewModel = newViewModel()
        advanceUntilIdle()

        assertNull(viewModel.card("Plank").lastAt)
    }

    @Test
    fun theTimer_keepsItsStart_afterTheAppIsKilled() = runTest {
        val savedState = SavedStateHandle(mapOf("routineId" to "full_body_a"))
        clock = 1_000L
        WorkoutSessionViewModel(repository, savedState, plan) { clock }
        clock = 90_000L

        val again = WorkoutSessionViewModel(repository, savedState, plan) { clock }

        assertEquals(1_000L, again.uiState.value.startedAt)
    }

    // ---- The watch ----

    private fun TestScope.withWatch(): Pair<WorkoutSessionViewModel, FakeWatchSync> {
        val watch = FakeWatchSync()
        val viewModel = WorkoutSessionViewModel(repository, SavedStateHandle(mapOf("routineId" to "full_body_a")), plan, watch = watch) { clock }
        return viewModel to watch
    }

    @Test
    fun theWatch_showsTheWorkout_andFollowsTheSets() = runTest {
        val (viewModel, watch) = withWatch()
        advanceUntilIdle()

        assertEquals("Full body A", watch.latest!!.routineName)
        assertEquals("Squat", watch.latest!!.exercise)
        assertEquals("Bench press", watch.latest!!.upNext)

        viewModel.log("Bench press", "60", "8")
        advanceUntilIdle()

        assertEquals("Bench press", watch.latest!!.exercise)
        assertEquals(60f, watch.latest!!.lastWeight)
        assertEquals(8, watch.latest!!.lastReps)
        assertEquals(1, watch.latest!!.totalSets)
        assertEquals("Squat", watch.latest!!.upNext)
    }

    @Test
    fun skipRest_onTheWatch_skipsItOnThePhone() = runTest {
        val (viewModel, watch) = withWatch()
        viewModel.startRest(90)
        advanceUntilIdle()
        assertEquals(clock + 90_000L, watch.latest!!.restEndsAt)

        watch.tapSkipRest()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.rest)
        assertNull(watch.latest!!.restEndsAt)
    }

    @Test
    fun finishing_clearsTheWatch() = runTest {
        val (viewModel, watch) = withWatch()
        viewModel.log("Squat", "100", "5")
        advanceUntilIdle()

        viewModel.finish()
        advanceUntilIdle()

        assertNull(watch.latest)
    }

    // ---- Picking up an unfinished workout ----

    /** A workout left unfinished at 1 000 ms with two squat sets, like after the app was closed from recent apps. */
    private suspend fun leftUnfinished(routineId: String? = "full_body_a", name: String = "Full body A"): Long {
        val id = repository.startSession(routineId, name)
        repository.addSet(id, "Squat", 60f, 10)
        repository.addSet(id, "Squat", 60f, 8)
        return id
    }

    private fun resume(id: Long, startedAt: Long = 1_000L, routineId: String = "full_body_a") =
        WorkoutSessionViewModel(
            repository,
            SavedStateHandle(
                mapOf(Routes.ARG_ROUTINE_ID to routineId, Routes.ARG_RESUME_ID to id, Routes.ARG_STARTED_AT to startedAt),
            ),
            plan,
        ) { clock }

    @Test
    fun resuming_showsTheSavedSets_andKeepsTheStartTime() = runTest {
        val id = leftUnfinished()
        clock = 3_600_000L

        val viewModel = resume(id)
        advanceUntilIdle()

        assertEquals(listOf(10, 8), viewModel.squat().sets.map { it.reps })
        assertEquals(2, viewModel.uiState.value.setCount)
        assertTrue(viewModel.uiState.value.canFinish)
        // The timer carries on from when the workout first began, not from now.
        assertEquals(1_000L, viewModel.uiState.value.startedAt)
    }

    @Test
    fun resuming_addsNewSetsToTheSameWorkout() = runTest {
        val id = leftUnfinished()
        val viewModel = resume(id)
        advanceUntilIdle()

        viewModel.log("Squat", "60", "6")
        advanceUntilIdle()

        assertEquals(1, repository.allSessions.size)
        assertEquals(listOf(1, 2, 3), viewModel.squat().sets.map { it.setNumber })
    }

    @Test
    fun resuming_thenFinishing_savesItToHistory() = runTest {
        val id = leftUnfinished()
        val viewModel = resume(id)
        advanceUntilIdle()
        clock = 5_000L

        viewModel.finish()
        advanceUntilIdle()

        assertEquals(SessionOutcome.FINISHED, viewModel.uiState.value.outcome)
        assertEquals(5_000L, repository.allSessions.single().finishedAt)
    }

    @Test
    fun resumingAFreeWorkout_showsItsExercisesFromTheSets() = runTest {
        val id = leftUnfinished(routineId = null, name = "Workout")

        val viewModel = resume(id, routineId = Routes.FREE_WORKOUT)
        advanceUntilIdle()

        assertEquals(listOf("Squat"), viewModel.uiState.value.exercises.map { it.name })
    }

    @Test
    fun resuming_aWorkoutWhoseRoutineIsGone_showsItsSavedName() = runTest {
        val id = leftUnfinished(routineId = "custom_9", name = "Leg day")

        val viewModel = resume(id, routineId = "custom_9")
        advanceUntilIdle()

        assertEquals("Leg day", viewModel.uiState.value.routineName)
        assertEquals(listOf("Squat"), viewModel.uiState.value.exercises.map { it.name })
    }

    @Test
    fun aNewWorkout_ignoresTheResumeDefaults() = runTest {
        // Navigation fills in -1 when the workout is not picked up again.
        val viewModel = newViewModel(mapOf(Routes.ARG_RESUME_ID to -1L, Routes.ARG_STARTED_AT to -1L))

        assertEquals(1_000L, viewModel.uiState.value.startedAt)
        assertEquals(0, viewModel.uiState.value.setCount)
        assertTrue(repository.allSessions.isEmpty())
    }
}
