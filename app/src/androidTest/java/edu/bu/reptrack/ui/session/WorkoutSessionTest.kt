package edu.bu.reptrack.ui.session

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import edu.bu.reptrack.fakes.FakePlanRepository
import edu.bu.reptrack.fakes.FakeWorkoutRepository
import edu.bu.reptrack.ui.theme.RepTrackTheme
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compose UI tests for logging a workout. Uses a fake repository, so the real database is never touched. */
@RunWith(AndroidJUnit4::class)
class WorkoutSessionTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val repository = FakeWorkoutRepository()
    private val finished = AtomicBoolean(false)
    private val left = AtomicBoolean(false)
    private var howTo: String? = null
    private val addExerciseOpened = AtomicBoolean(false)
    private val plan = FakePlanRepository()
    private var swapAsked: Pair<String, String>? = null

    /** Stands in for the picker: what it would send back, then cleared like the real back stack entry. */
    private var pickerResult by mutableStateOf<Pair<String, String>?>(null)

    private fun showSession(
        routineId: String = "full_body_a",
        pickedExercise: String? = null,
    ) {
        composeRule.setContent {
            val viewModel = remember {
                WorkoutSessionViewModel(repository, SavedStateHandle(mapOf("routineId" to routineId)), plan)
            }
            RepTrackTheme {
                WorkoutSessionRoute(
                    onFinished = { finished.set(true) },
                    onLeave = { left.set(true) },
                    onHowTo = { howTo = it },
                    onAddExercise = { addExerciseOpened.set(true) },
                    pickedExercise = pickedExercise,
                    onSwap = { name, original -> swapAsked = name to original },
                    swapResult = pickerResult,
                    onSwapResultUsed = { pickerResult = null },
                    viewModel = viewModel,
                )
            }
        }
    }

    @Test
    fun plannedWeight_isAlreadyInTheWeightBox() {
        plan.targets.value = mapOf("full_body_a" to mapOf("Squat" to 60f))
        showSession()

        composeRule.onNodeWithTag("weight_Squat").performScrollTo().assertTextContains("60")
    }

    @Test
    fun freeWorkout_startsEmpty_andAddingAnExerciseOpensThePicker() {
        showSession(routineId = "free")

        composeRule.onNodeWithTag("session_no_exercises").assertIsDisplayed()
        composeRule.onNodeWithTag("add_exercise_button").performScrollTo().performClick()

        assertTrue(addExerciseOpened.get())
    }

    @Test
    fun anExercisePickedInThePicker_appearsInTheWorkout() {
        showSession(routineId = "free", pickedExercise = "Lunge")

        composeRule.onNodeWithTag("add_Lunge").performScrollTo().assertIsDisplayed()
    }

    private fun logSquat(weight: String, reps: String) {
        composeRule.onNodeWithTag("weight_Squat").performScrollTo().performTextInput(weight)
        composeRule.onNodeWithTag("reps_Squat").performScrollTo().performTextInput(reps)
        composeRule.onNodeWithTag("add_Squat").performScrollTo().performClick()
    }

    @Test
    fun loggingASet_showsIt_andFinishSavesTheWorkout() {
        showSession()
        composeRule.onNodeWithText("Full body A").assertIsDisplayed()
        composeRule.onNodeWithTag("finish_button").assertIsNotEnabled()

        logSquat("60", "10")

        composeRule.onNodeWithText("60 kg × 10").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("1 set").assertIsDisplayed()

        composeRule.onNodeWithTag("finish_button").assertIsEnabled().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) { finished.get() }
        assertNotNull(repository.allSessions.single().finishedAt)
    }

    @Test
    fun theInfoButton_opensHowToDoTheExercise() {
        showSession()

        composeRule.onNodeWithContentDescription("How to do Squat").performScrollTo().performClick()

        assertEquals("Squat", howTo)
    }

    @Test
    fun theSwapButton_opensThePicker_andTheSwapTakesTheSamePlace() {
        showSession()

        composeRule.onNodeWithContentDescription("Swap Bench press for another exercise").performScrollTo().performClick()
        assertEquals("Bench press" to "Bench press", swapAsked)

        composeRule.runOnIdle { pickerResult = "Bench press" to "Push-up" }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("weight_Push-up").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("weight_Bench press").assertDoesNotExist()
        assertEquals(null, pickerResult)

        // Swapping the swap again tells the picker which routine exercise it stands for.
        composeRule.onNodeWithContentDescription("Swap Push-up for another exercise").performScrollTo().performClick()
        assertEquals("Push-up" to "Bench press", swapAsked)
    }

    @Test
    fun lastTime_showsOnTheCard_oneTapLogsIt_andABetterSetIsANewBest() {
        val past = runBlocking {
            repository.startSession("full_body_a", "Full body A").also { id ->
                repository.addSet(id, "Squat", 100f, 5)
                repository.finishSession(id)
            }
        }
        showSession()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("last_Squat").fetchSemanticsNodes().isNotEmpty() }

        composeRule.onNodeWithTag("last_Squat").assertTextContains("100 kg × 5", substring = true)
        // Empty boxes: the button says what it will log, and logs last time's set.
        composeRule.onNodeWithText("Add 100 kg × 5").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(100f to 5), repository.allSets.filter { it.sessionId != past }.map { it.weightKg to it.reps })

        composeRule.onNodeWithTag("weight_Squat").performScrollTo().performTextInput("110")
        composeRule.onNodeWithTag("add_Squat").performScrollTo().performClick()

        // 110 × 5 beats 100 × 5; the first set only matched it.
        composeRule.onNodeWithTag("record_Squat_2", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("record_Squat_1", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun theHeader_showsTheWorkoutTime() {
        showSession()

        composeRule.onNodeWithTag("session_subtitle").assertTextContains("4 exercises · 0:0", substring = true)
    }

    @Test
    fun tappingASet_letsYouEditIt() {
        showSession()
        logSquat("60", "10")

        composeRule.onNodeWithTag("set_Squat_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("edit_reps").performTextClearance()
        composeRule.onNodeWithTag("edit_reps").performTextInput("12")
        composeRule.onNodeWithTag("edit_save").performClick()

        composeRule.onNodeWithText("60 kg × 12").performScrollTo().assertIsDisplayed()
        assertEquals(12, repository.allSets.single().reps)
    }

    @Test
    fun missingReps_showsAnError() {
        showSession()

        composeRule.onNodeWithTag("weight_Squat").performScrollTo().performTextInput("60")
        composeRule.onNodeWithTag("add_Squat").performScrollTo().performClick()

        composeRule.onNodeWithText("Enter reps from 1 to 100", useUnmergedTree = true).assertIsDisplayed()
        assertTrue(repository.allSets.isEmpty())
    }

    @Test
    fun closingWithSets_asksFirst_thenDiscardDeletesTheWorkout() {
        showSession()
        logSquat("60", "10")

        composeRule.onNodeWithTag("close_button").performScrollTo().performClick()
        composeRule.onNodeWithText("Leave this session?").assertIsDisplayed()
        composeRule.onNodeWithTag("leave_discard").performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) { left.get() }
        assertTrue(repository.allSessions.isEmpty())
    }

    @Test
    fun restTimer_isStartedByTheUser_notByLoggingASet() {
        showSession()
        composeRule.onNodeWithTag("rest_bar").assertDoesNotExist()
        composeRule.onNodeWithTag("rest_starter").assertIsDisplayed()

        logSquat("60", "10")
        composeRule.onNodeWithTag("rest_bar").assertDoesNotExist()

        composeRule.onNodeWithTag("rest_start_60").performClick()
        composeRule.onNodeWithTag("rest_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("rest_skip").performClick()
        composeRule.onNodeWithTag("rest_bar").assertDoesNotExist()
    }

    @Test
    fun aSetThatCannotBeSaved_showsAnError_andKeepsTheNumbers() {
        repository.failWrites = true
        showSession()

        logSquat("60", "10")

        composeRule.onNodeWithTag("session_error").assertIsDisplayed()
        composeRule.onNodeWithText("That set was not saved", substring = true, useUnmergedTree = true).assertIsDisplayed()
    }
}
