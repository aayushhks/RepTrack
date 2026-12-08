package edu.bu.reptrack.ui.setup

import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import edu.bu.reptrack.fakes.FakeProfileRepository
import edu.bu.reptrack.fakes.FakeWeightRepository
import edu.bu.reptrack.ui.theme.RepTrackTheme
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compose UI tests for the goal setup screen, using a fake repository. */
@RunWith(AndroidJUnit4::class)
class GoalSetupTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val repository = FakeProfileRepository()
    private val weights = FakeWeightRepository()
    private val finished = AtomicBoolean(false)

    private fun showSetup(editing: Boolean = false) {
        composeRule.setContent {
            val viewModel = remember { GoalSetupViewModel(repository, weights, SavedStateHandle()) }
            RepTrackTheme {
                GoalSetupRoute(onFinished = { finished.set(true) }, viewModel = viewModel, editing = editing)
            }
        }
    }

    @Test
    fun editingStats_showsASaveButton_withoutThePlanOrSkip() {
        showSetup(editing = true)

        composeRule.onNodeWithText("EDIT YOUR STATS").assertIsDisplayed()
        composeRule.onNodeWithText("Save").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText("Start my plan").assertDoesNotExist()
        composeRule.onNodeWithText("Skip for now").assertDoesNotExist()
    }

    @Test
    fun fillingTheForm_savesProfile_andFinishes() {
        showSetup()
        composeRule.onNodeWithText("Start my plan").performScrollTo().assertIsNotEnabled()

        composeRule.onNodeWithTag("field_height").performScrollTo().performTextInput("178")
        composeRule.onNodeWithTag("field_weight").performScrollTo().performTextInput("82")
        composeRule.onNodeWithTag("field_goal_weight").performScrollTo().performTextInput("76")
        composeRule.onNodeWithText("Build muscle").performScrollTo().performClick()
        // A gender has to be picked before the plan can start.
        composeRule.onNodeWithText("Start my plan").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("gender_female").performScrollTo().performClick()

        composeRule.onNodeWithTag("plan_summary")
            .performScrollTo()
            .assertTextEquals("Upper and lower split, 4 days a week")

        composeRule.onNodeWithText("Start my plan").performScrollTo().assertIsEnabled().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) { finished.get() }
        assertEquals(76f, repository.savedProfile?.goalWeightKg)
        assertEquals(edu.bu.reptrack.domain.profile.Gender.FEMALE, repository.savedProfile?.gender)
        assertTrue(repository.setupDone)
    }

    @Test
    fun heightOutOfRange_showsError_andBlocksSave() {
        showSetup()

        composeRule.onNodeWithTag("field_height").performScrollTo().performTextInput("90")
        composeRule.onNodeWithTag("field_weight").performScrollTo().performTextInput("82")
        composeRule.onNodeWithTag("field_goal_weight").performScrollTo().performTextInput("76")

        composeRule.onNodeWithText("Enter a height between 100 and 250 cm", useUnmergedTree = true)
            .assertIsDisplayed()
        composeRule.onNodeWithText("Start my plan").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun loseWeight_withAGoalAboveTheWeight_showsError_untilAnotherGoalIsPicked() {
        showSetup()
        val error = "To lose weight, enter less than your weight"

        composeRule.onNodeWithTag("field_height").performScrollTo().performTextInput("178")
        composeRule.onNodeWithTag("field_weight").performScrollTo().performTextInput("120")
        composeRule.onNodeWithTag("field_goal_weight").performScrollTo().performTextInput("160")
        composeRule.onNodeWithTag("gender_male").performScrollTo().performClick()
        composeRule.onNodeWithText("Lose weight").performScrollTo().performClick()

        composeRule.onNodeWithText(error, useUnmergedTree = true).assertIsDisplayed()
        composeRule.onNodeWithText("Start my plan").performScrollTo().assertIsNotEnabled()

        // Gaining up to a higher goal weight is fine with another goal.
        composeRule.onNodeWithText("Build muscle").performScrollTo().performClick()

        composeRule.onNodeWithText(error, useUnmergedTree = true).assertDoesNotExist()
        composeRule.onNodeWithText("Start my plan").performScrollTo().assertIsEnabled()
    }

    @Test
    fun skip_finishesWithoutSavingAProfile() {
        showSetup()

        composeRule.onNodeWithText("Skip for now").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) { finished.get() }
        assertNull(repository.savedProfile)
        assertTrue(repository.setupDone)
    }

    @Test
    fun unitsAreAskedFirst_andFeetSwitchTheHeightBoxes() {
        composeRule.setContent {
            val viewModel = remember {
                GoalSetupViewModel(repository, weights, SavedStateHandle(), units = repository.units)
            }
            RepTrackTheme {
                GoalSetupRoute(onFinished = { finished.set(true) }, viewModel = viewModel)
            }
        }
        composeRule.onNodeWithTag("field_height").performScrollTo().performTextInput("178")

        composeRule.onNodeWithTag("units_picker").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("units_height_1").performScrollTo().performClick()
        composeRule.onNodeWithTag("units_weight_1").performScrollTo().performClick()

        composeRule.onNodeWithTag("field_height_feet").performScrollTo().assertTextContains("5")
        composeRule.onNodeWithTag("field_height_inches").performScrollTo().assertTextContains("10")
        composeRule.waitUntil(timeoutMillis = 5_000) {
            repository.savedUnits.weight == edu.bu.reptrack.domain.units.WeightUnit.LB
        }
        assertEquals(edu.bu.reptrack.domain.units.HeightUnit.FT_IN, repository.savedUnits.height)
    }

    private fun fillValidForm() {
        composeRule.onNodeWithTag("field_height").performScrollTo().performTextInput("178")
        composeRule.onNodeWithTag("field_weight").performScrollTo().performTextInput("82")
        composeRule.onNodeWithTag("field_goal_weight").performScrollTo().performTextInput("76")
        composeRule.onNodeWithTag("gender_female").performScrollTo().performClick()
    }

    @Test
    fun weeklyGoals_areOptional_andSaySoWithTheDefaults() {
        showSetup()
        fillValidForm()

        composeRule.onNodeWithTag("weekly_goals_note").performScrollTo()
            .assertTextContains("150 minutes", substring = true)
            .assertTextContains("10 km", substring = true)
        composeRule.onNodeWithText("Start my plan").performScrollTo().assertIsEnabled().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) { finished.get() }
        assertNull(repository.savedProfile?.weeklyMinutesGoal)
        assertNull(repository.savedProfile?.weeklyDistanceGoalM)
    }

    @Test
    fun typedWeeklyGoals_areSaved() {
        showSetup()
        fillValidForm()

        composeRule.onNodeWithTag("field_weekly_minutes").performScrollTo().performTextInput("200")
        composeRule.onNodeWithTag("field_weekly_distance").performScrollTo().performTextInput("12")
        composeRule.onNodeWithText("Start my plan").performScrollTo().performClick()

        composeRule.waitUntil(timeoutMillis = 5_000) { finished.get() }
        assertEquals(200, repository.savedProfile?.weeklyMinutesGoal)
        assertEquals(12_000.0, repository.savedProfile?.weeklyDistanceGoalM ?: 0.0, 0.01)
    }

    @Test
    fun aWeeklyGoalOutOfRange_showsError_andBlocksSave() {
        showSetup()
        fillValidForm()

        composeRule.onNodeWithTag("field_weekly_minutes").performScrollTo().performTextInput("5")

        composeRule.onNodeWithText("Enter 10 to 2000 minutes, or leave it empty", useUnmergedTree = true)
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("Start my plan").performScrollTo().assertIsNotEnabled()
    }
}
