package edu.bu.reptrack.ui.plan

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import edu.bu.reptrack.domain.exercise.Exercise
import edu.bu.reptrack.ui.theme.RepTrackTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compose UI tests for a routine and its exercise menu, drawn from a fixed state. */
@RunWith(AndroidJUnit4::class)
class RoutineScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    private var started = false
    private var added = false
    private var swapped: Int? = null
    private var removed: Int? = null
    private var movedDown: Int? = null
    private var reset = false
    private var howTo: String? = null
    private var weightEdited: Int? = null
    private var typedWeight: String? = null
    private var weightSaved = false
    private var deleted = false
    private var renamedTo: String? = null
    private val bench = Exercise(73, "Bench Press", "", "Chest", listOf("Chest", "Triceps"), listOf("Barbell"), null)

    private fun state(isEdited: Boolean = false, exercises: List<RoutineExerciseUi> = listOf(
        RoutineExerciseUi("Bench press", bench),
        RoutineExerciseUi("Barbell row", null),
    )) = RoutineUiState(isLoading = false, routineId = "upper", name = "Upper body", exercises = exercises, isEdited = isEdited)

    private fun show(state: RoutineUiState) {
        composeRule.setContent {
            RepTrackTheme {
                RoutineScreen(
                    state = state,
                    onBack = {},
                    onStart = { started = true },
                    onAdd = { added = true },
                    onSwap = { swapped = it },
                    onRemove = { removed = it },
                    onMoveUp = {},
                    onMoveDown = { movedDown = it },
                    onReset = { reset = true },
                    onHowTo = { howTo = it },
                    onEditWeight = { weightEdited = it },
                    onWeightInput = { typedWeight = it },
                    onSaveWeight = { weightSaved = true },
                    onDelete = { deleted = true },
                    onRename = { renamedTo = it },
                )
            }
        }
    }

    @Test
    fun plannedWeight_showsOnTheExercise_andTheMenuOpensItsDialog() {
        show(state(exercises = listOf(RoutineExerciseUi("Bench press", bench, targetKg = 62.5f), RoutineExerciseUi("Barbell row", null))))

        // The whole card is one button, so its texts are merged into it: look them up unmerged.
        composeRule.onNodeWithTag("routine_weight_1", useUnmergedTree = true).assertTextEquals("Planned weight: 62.5 kg")
        composeRule.onNodeWithTag("routine_weight_2", useUnmergedTree = true).assertTextEquals("No planned weight")

        composeRule.onNodeWithTag("routine_menu_2").performClick()
        composeRule.onNodeWithTag("routine_set_weight_2").performClick()

        assertEquals(1, weightEdited)
    }

    @Test
    fun ownWorkout_canBeRenamed() {
        show(state().copy(isOwn = true, canDelete = true))

        composeRule.onNodeWithTag("routine_menu").performClick()
        composeRule.onNodeWithTag("routine_rename").performClick()
        composeRule.onNodeWithTag("plan_name_input").performTextReplacement("Push day")
        composeRule.onNodeWithTag("plan_name_save").performClick()

        assertEquals("Push day", renamedTo)
    }

    @Test
    fun ownWorkout_canBeDeleted_afterConfirming() {
        show(state().copy(isOwn = true, canDelete = true))

        composeRule.onNodeWithTag("routine_menu").performClick()
        composeRule.onNodeWithTag("routine_delete").performClick()
        assertFalse(deleted)

        composeRule.onNodeWithTag("routine_delete_confirm").performClick()

        assertTrue(deleted)
    }

    @Test
    fun aBuiltInWorkout_hasNoDelete() {
        show(state())

        composeRule.onNodeWithTag("routine_menu").assertDoesNotExist()
    }

    @Test
    fun weightDialog_reportsTypingAndSave() {
        show(state().copy(editingWeight = WeightEditUi("Bench press", "60")))

        // Put the cursor after "60" first: a text field starts with the cursor at the front.
        composeRule.onNodeWithTag("routine_weight_input").performTextInputSelection(TextRange(2))
        composeRule.onNodeWithTag("routine_weight_input").performTextInput("5")
        composeRule.onNodeWithTag("routine_weight_save").performClick()

        assertEquals("605", typedWeight)
        assertTrue(weightSaved)
    }

    @Test
    fun showsTheExercises_withTheirCatalogDetails() {
        show(state())

        composeRule.onNodeWithTag("routine_name").assertTextEquals("UPPER BODY")
        composeRule.onNodeWithText("Chest, Triceps · Barbell").assertIsDisplayed()
        composeRule.onNodeWithText("Not in the exercise catalog").assertIsDisplayed()
    }

    @Test
    fun tappingAnExercise_opensHowToDoIt_evenWhenTheCatalogDoesNotHaveIt() {
        show(state())

        composeRule.onNodeWithTag("routine_exercise_1").performClick()
        assertEquals("Bench press", howTo)
        composeRule.onNodeWithTag("routine_exercise_2").performClick()
        assertEquals("Barbell row", howTo)
    }

    @Test
    fun menu_swapsMovesAndRemoves() {
        show(state())

        composeRule.onNodeWithTag("routine_menu_1").performClick()
        composeRule.onNodeWithTag("routine_swap_1").performClick()
        assertEquals(0, swapped)

        composeRule.onNodeWithTag("routine_menu_1").performClick()
        composeRule.onNodeWithTag("routine_down_1").performClick()
        assertEquals(0, movedDown)

        composeRule.onNodeWithTag("routine_menu_2").performClick()
        composeRule.onNodeWithTag("routine_remove_2").performClick()
        assertEquals(1, removed)
    }

    @Test
    fun theFirstExercise_cannotMoveUp_andTheLastOneCannotBeRemoved() {
        show(state(exercises = listOf(RoutineExerciseUi("Plank", null))))

        composeRule.onNodeWithTag("routine_menu_1").performClick()
        composeRule.onNodeWithTag("routine_up_1").assertIsNotEnabled()
        composeRule.onNodeWithTag("routine_remove_1").assertIsNotEnabled()
    }

    @Test
    fun startAddAndReset() {
        show(state(isEdited = true))

        composeRule.onNodeWithTag("routine_start").performClick()
        composeRule.onNodeWithTag("routine_add").performScrollTo().performClick()
        composeRule.onNodeWithTag("routine_reset").performScrollTo().performClick()

        assertTrue(started)
        assertTrue(added)
        assertTrue(reset)
    }

    @Test
    fun unchangedRoutine_hasNoReset() {
        show(state())
        composeRule.onNodeWithTag("routine_reset").assertDoesNotExist()
    }

    @Test
    fun emptyRoutine_saysSo_andCannotStart() {
        show(RoutineUiState(isLoading = false, routineId = "custom_1", name = "Push day", exercises = emptyList()))

        composeRule.onNodeWithTag("routine_empty").assertIsDisplayed()
        composeRule.onNodeWithTag("routine_start").assertIsNotEnabled()
        composeRule.onNodeWithTag("routine_add").performClick()
        assertTrue(added)
    }
}
