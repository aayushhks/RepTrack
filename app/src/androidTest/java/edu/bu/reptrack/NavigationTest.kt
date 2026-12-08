package edu.bu.reptrack

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.navigation.NavHostController
import androidx.navigation.compose.rememberNavController
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import edu.bu.reptrack.ui.RepTrackNavHost
import edu.bu.reptrack.ui.navigation.Routes
import edu.bu.reptrack.ui.navigation.TopLevelDestination
import edu.bu.reptrack.ui.run.RunInProgress
import edu.bu.reptrack.ui.theme.RepTrackTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Compose UI tests for navigation. We start the nav host directly with a fixed start
 * screen, so the result does not depend on what is saved on the test device.
 */
@RunWith(AndroidJUnit4::class)
class NavigationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun opensOnWorkouts_andTabsSwitchScreens() {
        composeRule.setContent {
            RepTrackTheme { RepTrackNavHost(startRoute = TopLevelDestination.START.route) }
        }

        composeRule.onNodeWithTag("screen_workouts").assertIsDisplayed()

        composeRule.onNodeWithText("Progress").performClick()
        composeRule.onNodeWithTag("screen_progress").assertIsDisplayed()

        composeRule.onNodeWithText("Exercises").performClick()
        composeRule.onNodeWithTag("screen_exercises").assertIsDisplayed()
    }

    @Test
    fun goalSetup_hidesTheBottomBar() {
        composeRule.setContent {
            RepTrackTheme { RepTrackNavHost(startRoute = Routes.GOAL_SETUP) }
        }

        composeRule.onNodeWithTag("screen_goal_setup").assertIsDisplayed()
        composeRule.onNodeWithText("Progress").assertDoesNotExist()
    }

    @Test
    fun aWorkout_opensFullScreen_andBackReturnsHome() {
        lateinit var navController: NavHostController
        composeRule.setContent {
            navController = rememberNavController()
            RepTrackTheme {
                RepTrackNavHost(startRoute = TopLevelDestination.START.route, navController = navController)
            }
        }
        composeRule.onNodeWithTag("screen_workouts").assertIsDisplayed()

        // Opened the way every Start button opens one. Which Start buttons show depends on the
        // plan saved on the test phone, so this test does not tap one: WorkoutsScreenTest does.
        composeRule.runOnIdle { navController.navigate(Routes.workoutSession(Routes.FREE_WORKOUT)) }

        composeRule.onNodeWithTag("screen_workout_session").assertIsDisplayed()
        // A workout takes the whole screen, so the bottom bar is hidden.
        composeRule.onNodeWithText("Progress").assertDoesNotExist()

        // No sets were logged, so Back leaves straight away without asking.
        Espresso.pressBack()
        composeRule.onNodeWithTag("screen_workouts").assertIsDisplayed()
    }

    @Test
    fun backFromAnotherTab_goesToWorkoutsHome() {
        composeRule.setContent {
            RepTrackTheme { RepTrackNavHost(startRoute = TopLevelDestination.START.route) }
        }

        composeRule.onNodeWithText("Progress").performClick()
        composeRule.onNodeWithTag("screen_progress").assertIsDisplayed()

        Espresso.pressBack()
        composeRule.onNodeWithTag("screen_workouts").assertIsDisplayed()
    }

    @Test
    fun backAfterSeveralTabs_stillGoesToWorkoutsHome_notThePreviousTab() {
        composeRule.setContent {
            RepTrackTheme { RepTrackNavHost(startRoute = TopLevelDestination.START.route) }
        }

        composeRule.onNodeWithText("Exercises").performClick()
        composeRule.onNodeWithText("Progress").performClick()
        composeRule.onNodeWithTag("screen_progress").assertIsDisplayed()

        // Not like a browser: Back skips the Exercises tab and goes home.
        Espresso.pressBack()
        composeRule.onNodeWithTag("screen_workouts").assertIsDisplayed()
        composeRule.onNodeWithTag("screen_exercises").assertDoesNotExist()
    }

    @Test
    fun profileTab_opens_andBackGoesToWorkoutsHome() {
        composeRule.setContent {
            RepTrackTheme { RepTrackNavHost(startRoute = TopLevelDestination.START.route) }
        }

        composeRule.onNodeWithText("Profile").performClick()
        composeRule.onNodeWithTag("screen_profile").assertIsDisplayed()

        Espresso.pressBack()
        composeRule.onNodeWithTag("screen_workouts").assertIsDisplayed()
    }

    @Test
    fun startingARun_opensFullScreen_andBackReturnsHome() {
        composeRule.setContent {
            RepTrackTheme { RepTrackNavHost(startRoute = TopLevelDestination.START.route) }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("start_run").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("start_run").performScrollTo().performClick()

        composeRule.onNodeWithTag("screen_run").assertIsDisplayed()
        composeRule.onNodeWithText("Progress").assertDoesNotExist()

        // Back only leaves the run screen. With no run, there is nothing to keep going.
        Espresso.pressBack()
        composeRule.onNodeWithTag("screen_workouts").assertIsDisplayed()
    }

    @Test
    fun aRunInProgress_showsABarOnEveryTab_thatGoesBackToTheRun() {
        composeRule.setContent {
            RepTrackTheme {
                RepTrackNavHost(
                    startRoute = TopLevelDestination.START.route,
                    runInProgress = RunInProgress(startedAt = System.currentTimeMillis(), distanceM = 1_240.0),
                )
            }
        }

        composeRule.onNodeWithTag("run_in_progress_bar").assertIsDisplayed()
        // The rest of the app can be used during the run.
        composeRule.onNodeWithText("Progress").performClick()
        composeRule.onNodeWithTag("screen_progress").assertIsDisplayed()
        composeRule.onNodeWithTag("run_in_progress_bar").assertIsDisplayed().performClick()

        composeRule.onNodeWithTag("screen_run").assertIsDisplayed()
        // The run screen is full screen: no tabs and no bar on it.
        composeRule.onNodeWithTag("run_in_progress_bar").assertDoesNotExist()

        Espresso.pressBack()
        composeRule.onNodeWithTag("screen_progress").assertIsDisplayed()
    }

    @Test
    fun withNoRun_thereIsNoBar() {
        composeRule.setContent {
            RepTrackTheme { RepTrackNavHost(startRoute = TopLevelDestination.START.route) }
        }

        composeRule.onNodeWithTag("screen_workouts").assertIsDisplayed()
        composeRule.onNodeWithTag("run_in_progress_bar").assertDoesNotExist()
    }
}
