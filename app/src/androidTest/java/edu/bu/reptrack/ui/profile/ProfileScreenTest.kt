package edu.bu.reptrack.ui.profile

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import edu.bu.reptrack.data.auth.AuthUser
import edu.bu.reptrack.domain.backup.BackupCounts
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.domain.settings.ThemeMode
import edu.bu.reptrack.ui.theme.RepTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compose UI tests for the Profile tab, drawn from a fixed state. */
@RunWith(AndroidJUnit4::class)
class ProfileScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var editClicked = false
    private var signInClicked = false
    private var signOutClicked = false
    private var chosenTheme: ThemeMode? = null
    private var backUpClicked = false
    private var restoreClicked = false
    private var useDataClicked = false
    private var settingsClicked = false

    private val stats = UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)

    private fun show(state: ProfileUiState) {
        composeRule.setContent {
            RepTrackTheme {
                ProfileScreen(
                    state = state,
                    onEditStats = { editClicked = true },
                    onSignIn = { signInClicked = true },
                    onSignOut = { signOutClicked = true },
                    onThemeChange = { chosenTheme = it },
                    onBackUp = { backUpClicked = true },
                    onRestore = { restoreClicked = true },
                    onUseDataWithAccount = { useDataClicked = true },
                    onOpenAppSettings = { settingsClicked = true },
                )
            }
        }
    }

    @Test
    fun backup_dataFromAnotherAccount_asksInsteadOfBackingUp() {
        show(ProfileUiState(isLoading = false, user = AuthUser("u1", "aayush@bu.edu"), backupOtherAccount = true))

        composeRule.onNodeWithTag("backup_other_account_note").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup_now_button").assertDoesNotExist()
        composeRule.onNodeWithTag("restore_button").assertDoesNotExist()
        composeRule.onNodeWithTag("use_data_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("open_app_settings_button").performScrollTo().performClick()

        assertTrue(useDataClicked)
        assertTrue(settingsClicked)
    }

    @Test
    fun backup_signedIn_showsStatusAndReportsTaps() {
        show(ProfileUiState(isLoading = false, user = AuthUser("u1", "aayush@bu.edu")))

        composeRule.onNodeWithTag("backup_status").performScrollTo().assertTextEquals("Not backed up yet")
        composeRule.onNodeWithTag("backup_now_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("restore_button").performScrollTo().performClick()

        assertTrue(backUpClicked)
        assertTrue(restoreClicked)
    }

    @Test
    fun backup_whileBusy_disablesBothButtons() {
        show(ProfileUiState(isLoading = false, user = AuthUser("u1", "aayush@bu.edu"), backupBusy = true))

        composeRule.onNodeWithTag("backup_now_button").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("restore_button").performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun backup_showsTheResultMessage() {
        show(
            ProfileUiState(
                isLoading = false,
                user = AuthUser("u1", "aayush@bu.edu"),
                backupMessage = BackupMessage.Restored(BackupCounts(workouts = 4, runs = 2, weights = 9)),
            ),
        )

        composeRule.onNodeWithTag("backup_message").performScrollTo()
            .assertTextEquals("Restored 4 workouts, 2 runs and 9 weigh-ins.")
    }

    @Test
    fun backup_withoutAnAccount_onlyAsksToSignIn() {
        show(ProfileUiState(isLoading = false, user = null))

        composeRule.onNodeWithTag("backup_sign_in_note").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("backup_now_button").assertDoesNotExist()
    }

    @Test
    fun signedIn_showsEmailStatsAndThisWeek() {
        show(
            ProfileUiState(
                isLoading = false,
                user = AuthUser("u1", "aayush@bu.edu"),
                profile = stats,
                weekWorkouts = listOf(
                    WeekWorkout(1, "Upper body", 1_794_398_400_000L),
                    WeekWorkout(2, "Legs", 1_794_312_000_000L),
                ),
            ),
        )

        composeRule.onNodeWithTag("profile_name").assertTextEquals("aayush@bu.edu")
        composeRule.onNodeWithText("178 cm").assertIsDisplayed()
        composeRule.onNodeWithText("Build muscle").assertIsDisplayed()
        composeRule.onNodeWithTag("week_workouts").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Upper body").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Legs").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun stats_showTheWeeklyGoals_orTheDefaultsWhenLeftEmpty() {
        show(ProfileUiState(isLoading = false, user = AuthUser("u1", "aayush@bu.edu"), profile = stats))

        composeRule.onNodeWithText("150 min").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("10 km").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun stats_showTheUsersOwnWeeklyGoals() {
        val withGoals = stats.copy(weeklyMinutesGoal = 200, weeklyDistanceGoalM = 12_500.0)
        show(ProfileUiState(isLoading = false, user = AuthUser("u1", "aayush@bu.edu"), profile = withGoals))

        composeRule.onNodeWithText("200 min").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("12.5 km").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun thisWeek_withNoWorkouts_saysSo() {
        show(ProfileUiState(isLoading = false, user = AuthUser("u1", "aayush@bu.edu"), profile = stats))

        composeRule.onNodeWithTag("week_none").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun editStats_and_signOut_reportTaps() {
        show(ProfileUiState(isLoading = false, user = AuthUser("u1", "aayush@bu.edu"), profile = stats))

        composeRule.onNodeWithTag("edit_stats").performScrollTo().performClick()
        composeRule.onNodeWithTag("sign_out_button").performScrollTo().performClick()

        assertTrue(editClicked)
        assertTrue(signOutClicked)
    }

    @Test
    fun whileBackingUpToSignOut_theButtonSaysSo_andWaits() {
        show(ProfileUiState(isLoading = false, user = AuthUser("u1", "aayush@bu.edu"), profile = stats, signingOut = true))

        composeRule.onNodeWithTag("sign_out_button")
            .performScrollTo()
            .assertIsNotEnabled()
            .assertTextEquals("Backing up, then signing out…")
    }

    @Test
    fun withoutAnAccount_offersSignIn() {
        show(ProfileUiState(isLoading = false, user = null, profile = stats))

        composeRule.onNodeWithText("Using without an account").assertIsDisplayed()
        composeRule.onNodeWithTag("sign_in_button").performScrollTo().performClick()

        assertTrue(signInClicked)
    }

    @Test
    fun withoutStats_offersSetUp() {
        show(ProfileUiState(isLoading = false, user = null, profile = null))

        composeRule.onNodeWithText("Set up your plan").performScrollTo().performClick()

        assertTrue(editClicked)
    }

    @Test
    fun themePicker_reportsTheChoice() {
        show(ProfileUiState(isLoading = false, user = null, profile = stats))

        composeRule.onNodeWithTag("theme_light").performScrollTo().performClick()

        assertEquals(ThemeMode.LIGHT, chosenTheme)
    }
}
