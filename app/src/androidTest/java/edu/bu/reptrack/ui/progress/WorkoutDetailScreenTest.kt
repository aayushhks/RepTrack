package edu.bu.reptrack.ui.progress

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import edu.bu.reptrack.domain.workout.LoggedSet
import edu.bu.reptrack.domain.workout.WorkoutSession
import edu.bu.reptrack.ui.theme.RepTrackTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compose UI tests for the past workout screen, drawn from a fixed state. */
@RunWith(AndroidJUnit4::class)
class WorkoutDetailScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var backClicked = false
    private var retried = false

    private fun show(state: WorkoutDetailUiState) {
        composeRule.setContent {
            RepTrackTheme {
                WorkoutDetailScreen(state = state, onBack = { backClicked = true }, onRetry = { retried = true })
            }
        }
    }

    private val sets = listOf(
        LoggedSet(1, 1, "Bench press", 1, 60f, 10, 1),
        LoggedSet(2, 1, "Bench press", 2, 62.5f, 8, 2),
        LoggedSet(3, 1, "Push-up", 1, 0f, 15, 3),
    )

    @Test
    fun showsTheExercisesWithTheirSets() {
        show(
            WorkoutDetailUiState(
                isLoading = false,
                session = WorkoutSession(1, "upper", "Upper body", 0, 40 * 60_000L),
                exercises = groupSetsByExercise(sets),
            ),
        )

        composeRule.onNodeWithTag("workout_detail_title").assertIsDisplayed()
        composeRule.onNodeWithTag("workout_detail_exercise_Bench press").assertIsDisplayed()
        composeRule.onNodeWithText("60 kg × 10").assertIsDisplayed()
        composeRule.onNodeWithText("62.5 kg × 8").assertIsDisplayed()
        composeRule.onNodeWithText("15 reps").assertIsDisplayed()
    }

    @Test
    fun backButton_reportsTheTap() {
        show(WorkoutDetailUiState(isLoading = false, session = WorkoutSession(1, null, "Workout", 0, 60_000L)))

        composeRule.onNodeWithTag("workout_detail_back").performClick()

        assertTrue(backClicked)
    }

    @Test
    fun notFound_andLoadFailed_haveTheirOwnMessages() {
        show(WorkoutDetailUiState(isLoading = false, loadFailed = true))

        composeRule.onNodeWithTag("workout_detail_error").assertIsDisplayed()
        composeRule.onNodeWithText("Try again").performClick()
        assertTrue(retried)
    }

    @Test
    fun notFound_saysSo() {
        show(WorkoutDetailUiState(isLoading = false, notFound = true))

        composeRule.onNodeWithTag("workout_detail_not_found").assertIsDisplayed()
    }
}
