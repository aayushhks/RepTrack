package edu.bu.reptrack.ui.workouts

import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.PlanType
import edu.bu.reptrack.domain.profile.StarterPlan
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.domain.workout.StarterRoutines
import edu.bu.reptrack.domain.workout.SuggestedRoutines
import edu.bu.reptrack.domain.workout.UnfinishedWorkout
import edu.bu.reptrack.domain.workout.WeekActivity
import edu.bu.reptrack.domain.workout.WeekRings
import edu.bu.reptrack.domain.workout.WorkoutSession
import edu.bu.reptrack.domain.workout.WorkoutTemplate
import edu.bu.reptrack.ui.run.RunInProgress
import edu.bu.reptrack.ui.theme.RepTrackTheme
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compose UI tests for the Workouts tab, drawn from a fixed state. */
@RunWith(AndroidJUnit4::class)
class WorkoutsScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var startedRoutine: String? = null
    private var runStarted = false
    private var setUpClicked = false
    private var chosenPlace: TrainingPlace? = null
    private var planOpened = false
    private var openedRoutine: String? = null
    private var createdName: String? = null
    private var addedSuggestion: String? = null
    private var createdOpened = false
    private var resumed: UnfinishedWorkout? = null
    private var savedUnfinished = false

    private fun show(state: WorkoutsUiState, runInProgress: RunInProgress? = null) {
        composeRule.setContent {
            RepTrackTheme {
                WorkoutsScreen(
                    state = state,
                    onPlaceSelected = { chosenPlace = it },
                    onStartWorkout = { startedRoutine = it },
                    onStartRun = { runStarted = true },
                    onSetUpPlan = { setUpClicked = true },
                    onOpenPlan = { planOpened = true },
                    onOpenRoutine = { openedRoutine = it },
                    onCreateRoutine = { createdName = it },
                    onAddSuggested = { addedSuggestion = it },
                    onCreatedRoutineOpened = { createdOpened = true },
                    onResumeWorkout = { resumed = it },
                    onSaveUnfinished = { savedUnfinished = true },
                    runInProgress = runInProgress,
                )
            }
        }
    }

    @Test
    fun routines_overFive_areFolded_andShowAllOpensThem() {
        val many = (1..7).map { WorkoutTemplate("r$it", "Routine $it", listOf("Squat")) }
        show(stateFor(null).copy(routines = many))

        composeRule.onNodeWithTag("open_r5").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("open_r6").assertDoesNotExist()

        composeRule.onNodeWithTag("routines_toggle").performScrollTo().performClick()

        composeRule.onNodeWithTag("open_r7").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theEmptyWorkoutButton_isGone_newWorkoutIsTheWayToStart() {
        show(stateFor(null))

        composeRule.onNodeWithTag("start_free").assertDoesNotExist()
        composeRule.onNodeWithText("New workout").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun newRoutine_asksForAName_thenReportsIt() {
        show(stateFor(null))

        composeRule.onNodeWithTag("new_routine").performScrollTo().performClick()
        composeRule.onNodeWithTag("plan_name_input").performTextInput("Chest day")
        composeRule.onNodeWithTag("plan_name_save").performClick()

        assertEquals("Chest day", createdName)
    }

    @Test
    fun suggestedRoutines_askBeforeAddingOne() {
        show(stateFor(null).copy(suggestedRoutines = SuggestedRoutines.forPlan(PlanType.UPPER_LOWER)))

        composeRule.onNodeWithTag("suggested_routines").performScrollTo().performClick()
        composeRule.onNodeWithTag("suggested_push").performClick()

        // Tapping one only asks; nothing is added until the user confirms.
        composeRule.onNodeWithText("Add Push to your workouts?").assertIsDisplayed()
        assertEquals(null, addedSuggestion)
        composeRule.onNodeWithTag("suggested_confirm_add").performClick()

        assertEquals("push", addedSuggestion)
    }

    @Test
    fun suggestedRoutines_backFromTheQuestion_addsNothing_andShowsTheListAgain() {
        show(stateFor(null).copy(suggestedRoutines = SuggestedRoutines.forPlan(PlanType.UPPER_LOWER)))

        composeRule.onNodeWithTag("suggested_routines").performScrollTo().performClick()
        composeRule.onNodeWithTag("suggested_push").performClick()
        composeRule.onNodeWithTag("suggested_confirm_back").performClick()

        assertEquals(null, addedSuggestion)
        composeRule.onNodeWithTag("suggested_push").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun noSuggestions_hidesTheRow() {
        show(stateFor(null).copy(suggestedRoutines = emptyList()))

        composeRule.onNodeWithTag("suggested_routines").assertDoesNotExist()
    }

    @Test
    fun aRoutineJustMade_opensRightAway() {
        show(stateFor(null).copy(createdRoutineId = "custom_1"))

        composeRule.waitForIdle()

        assertEquals("custom_1", openedRoutine)
        assertTrue(createdOpened)
    }

    private fun stateFor(profile: UserProfile?): WorkoutsUiState {
        val goal = profile?.goal ?: FitnessGoal.STAY_FIT
        val place = profile?.place ?: TrainingPlace.GYM
        val plan = StarterPlan.suggest(goal, place)
        return WorkoutsUiState(
            isLoading = false,
            profile = profile,
            place = place,
            plan = plan,
            routines = StarterRoutines.forPlan(plan.type),
        )
    }

    @Test
    fun withProfile_showsPlanAndWeightGap() {
        show(stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)))

        composeRule.onNodeWithTag("plan_name").assertTextEquals("Upper and lower split")
        composeRule.onNodeWithText("4 days a week").assertIsDisplayed()
        composeRule.onNodeWithText("Goal: Build muscle").assertIsDisplayed()
        composeRule.onNodeWithTag("weight_gap").assertTextEquals("6 kg to lose")
    }

    @Test
    fun startButton_sendsTheRoutineId() {
        show(stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)))

        composeRule.onNodeWithTag("start_lower").performScrollTo().performClick()

        assertEquals("lower", startedRoutine)
    }

    @Test
    fun withoutProfile_offersSetUp() {
        show(stateFor(profile = null))

        composeRule.onNodeWithText("Set up your plan").performClick()

        assertTrue(setUpClicked)
    }

    @Test
    fun tappingHome_reportsThePlace() {
        show(stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)))

        composeRule.onNodeWithText("Home").performClick()

        assertEquals(TrainingPlace.HOME, chosenPlace)
    }

    @Test
    fun walkOrRunCard_startsARun() {
        show(stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)))

        composeRule.onNodeWithText("Walk or run").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("start_run").performScrollTo().performClick()

        assertTrue(runStarted)
    }

    @Test
    fun aRunStillRecording_saysSo_andOpensItInsteadOfStartingOne() {
        show(
            stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)),
            runInProgress = RunInProgress(startedAt = System.currentTimeMillis(), distanceM = 1_240.0),
        )

        composeRule.onNodeWithText("Walk or run in progress").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1.24 km so far", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("open_run").performScrollTo().assertIsDisplayed().assertTextEquals("Open")
        // No second Start button for a run while one is on.
        composeRule.onNodeWithTag("start_run").assertDoesNotExist()

        composeRule.onNodeWithTag("open_run").performClick()
        assertTrue(runStarted)
    }

    @Test
    fun streakAndWeek_areShown_andReadAsOneSentence() {
        val now = LocalDate.parse("2026-11-18").atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val day = 24 * 60 * 60_000L
        val week = WeekActivity.thisWeek(listOf(now - 2 * day), listOf(now - day), now, ZoneOffset.UTC)
        show(
            stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM))
                .copy(week = week, streakDays = 2, goalProgress = 0.33f),
        )

        composeRule.onNodeWithTag("streak").assertContentDescriptionEquals("2 days in a row")
        composeRule.onNodeWithTag("week_strip").assertContentDescriptionEquals("This week: 1 workout and 1 walk or run")
        composeRule.onNode(hasContentDescription("33 percent of the way to your goal weight")).assertIsDisplayed()
    }

    @Test
    fun weekRings_showEachGoal_andReadAsOneSentence() {
        // The card shows with the week, as it always does once the tab has loaded.
        val week = WeekActivity.thisWeek(emptyList(), emptyList(), System.currentTimeMillis(), ZoneOffset.UTC)
        show(
            stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM))
                .copy(week = week, rings = WeekRings(workouts = 2, workoutsGoal = 4, activeMinutes = 95, distanceM = 4_200.0)),
        )

        composeRule.onNodeWithTag("week_rings")
            .assertContentDescriptionEquals("This week: 2 of 4 workouts, 95 of 150 active minutes, 4.2 of 10.0 km walked or run")
        composeRule.onNodeWithTag("ring_workouts").assertContentDescriptionEquals("Workouts: 2 of 4")
        composeRule.onNodeWithTag("ring_minutes").assertContentDescriptionEquals("Active minutes: 95 of 150")
        composeRule.onNodeWithTag("ring_distance").assertContentDescriptionEquals("km walked or run: 4.2 of 10.0")
    }

    @Test
    fun aPlannedDayThatWentByEmpty_showsACross_andIsReadOut() {
        val now = LocalDate.parse("2026-11-18").atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        val day = 24 * 60 * 60_000L
        val week = WeekActivity.thisWeek(
            workoutTimes = listOf(now - 2 * day),
            runTimes = emptyList(),
            nowMillis = now,
            zone = ZoneOffset.UTC,
            plannedDays = setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
        )
        show(stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)).copy(week = week))

        composeRule.onNodeWithTag("day_monday_done", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("day_tuesday_missed", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("day_wednesday_due", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("day_friday_planned", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("week_strip")
            .assertContentDescriptionEquals("This week: 1 workout and 0 walks or runs, 1 planned day missed")
    }

    @Test
    fun todayCard_startsTheNextRoutine() {
        val state = stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM))
        show(state.copy(nextRoutine = state.routines.last()))

        composeRule.onNodeWithTag("today_card").assertIsDisplayed()
        composeRule.onNodeWithTag("start_lower").performScrollTo().performClick()

        assertEquals("lower", startedRoutine)
    }

    @Test
    fun weekPlanCard_opensTheWeekPlan() {
        show(stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)))

        composeRule.onNodeWithTag("week_plan_card").performScrollTo().performClick()

        assertTrue(planOpened)
    }

    @Test
    fun routines_openToSeeTheirExercises() {
        show(stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)))

        // The Up next card, then another routine's card.
        composeRule.onNodeWithTag("open_upper").performScrollTo().performClick()
        assertEquals("upper", openedRoutine)
        composeRule.onNodeWithTag("open_lower").performScrollTo().performClick()
        assertEquals("lower", openedRoutine)
    }

    @Test
    fun ownPlan_saysMyPlan_hidesGymOrHome_andEmptyRoutinesHaveNoStart() {
        val push = WorkoutTemplate("custom_1", "Push", listOf("Bench press"))
        val legs = WorkoutTemplate("custom_2", "Legs", emptyList())
        show(
            stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)).copy(
                routines = listOf(push, legs),
                nextRoutine = push,
                isCustomPlan = true,
            ),
        )

        composeRule.onNodeWithTag("plan_name").assertTextEquals("Built by you")
        composeRule.onNodeWithText("Home").assertDoesNotExist()
        composeRule.onNodeWithTag("start_custom_1").assertExists()
        composeRule.onNodeWithTag("open_custom_2").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("start_custom_2").assertDoesNotExist()
    }

    // ---- A workout left unfinished ----

    private val leftUnfinished = UnfinishedWorkout(
        session = WorkoutSession(9, "custom_3", "Leg day", startedAt = System.currentTimeMillis() - 40 * 60_000L, finishedAt = null),
        setCount = 3,
        lastSetAt = System.currentTimeMillis() - 10 * 60_000L,
    )

    @Test
    fun noUnfinishedWorkout_showsNoCard() {
        show(stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)))

        composeRule.onNodeWithTag("unfinished_card").assertDoesNotExist()
    }

    @Test
    fun unfinishedWorkout_showsItsNameAndSets_andResumeOpensIt() {
        show(stateFor(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)).copy(unfinished = leftUnfinished))

        composeRule.onNodeWithTag("unfinished_card").assertIsDisplayed()
        composeRule.onNodeWithText("Leg day").assertIsDisplayed()
        composeRule.onNodeWithTag("unfinished_summary").assertTextContains("3 sets, the last at", substring = true)
        composeRule.onNodeWithTag("resume_workout")
            .assertContentDescriptionEquals("Resume Leg day")
            .performClick()

        assertEquals(leftUnfinished, resumed)
    }

    @Test
    fun unfinishedWorkout_canBeSavedToHistory_instead() {
        show(stateFor(profile = null).copy(unfinished = leftUnfinished))

        composeRule.onNodeWithTag("save_unfinished")
            .assertContentDescriptionEquals("Save Leg day to your history as it is")
            .performClick()

        assertTrue(savedUnfinished)
        assertEquals(null, resumed)
    }
}
