package edu.bu.reptrack.ui.plan

import androidx.lifecycle.SavedStateHandle
import edu.bu.reptrack.data.plan.NewRoutine
import edu.bu.reptrack.domain.exercise.Exercise
import edu.bu.reptrack.testing.FakeExerciseRepository
import edu.bu.reptrack.testing.FakePlanRepository
import edu.bu.reptrack.testing.MainDispatcherRule
import edu.bu.reptrack.ui.navigation.Routes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class RoutineViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val plan = FakePlanRepository()
    private val bench = Exercise(73, "Bench Press", "", "Chest", listOf("Chest", "Triceps"), listOf("Barbell"), null)
    private val catalog = FakeExerciseRepository(saved = listOf(bench))

    // Upper: Bench press, Barbell row, Overhead press, Lat pulldown, Biceps curl.
    private fun TestScope.open(routineId: String = "upper"): RoutineViewModel {
        val viewModel = RoutineViewModel(plan, catalog, SavedStateHandle(mapOf(Routes.ARG_ROUTINE_ID to routineId)))
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    @Test
    fun builtInRoutine_withCatalogMatches() = runTest {
        val state = open().uiState.value

        assertEquals("Upper body", state.name)
        assertEquals("Bench press", state.exercises.first().name)
        assertEquals(73, state.exercises.first().match?.id)
        assertNull(state.exercises[1].match)
        assertFalse(state.isEdited)
        assertFalse(state.catalogEmpty)
    }

    @Test
    fun builtInRoutine_cannotBeDeleted() = runTest {
        val viewModel = open()

        viewModel.delete()

        assertFalse(viewModel.uiState.value.canDelete)
        assertFalse(viewModel.uiState.value.deleted)
    }

    @Test
    fun ownRoutine_canBeDeleted_whenThePlanHasAnother() = runTest {
        val ids = plan.startCustomPlan(listOf(NewRoutine("Push", listOf("Bench press")), NewRoutine("Pull", listOf("Barbell row"))), emptyMap())
        val viewModel = open(ids[0])

        assertTrue(viewModel.uiState.value.canDelete)
        viewModel.delete()

        assertTrue(viewModel.uiState.value.deleted)
        assertEquals(listOf(ids[1]), plan.ownRoutines.value.map { it.first })
    }

    @Test
    fun ownRoutine_canBeRenamed_evenWhenItIsTheLastOne() = runTest {
        val ids = plan.startCustomPlan(listOf(NewRoutine("Push", listOf("Bench press"))), emptyMap())
        val viewModel = open(ids[0])

        viewModel.rename("  Push day ")

        assertTrue(viewModel.uiState.value.isOwn)
        assertEquals("Push day", viewModel.uiState.value.name)
    }

    @Test
    fun builtInRoutine_cannotBeRenamed() = runTest {
        val viewModel = open()

        viewModel.rename("Mine")

        assertFalse(viewModel.uiState.value.isOwn)
        assertEquals("Upper body", viewModel.uiState.value.name)
    }

    @Test
    fun theLastOwnRoutine_cannotBeDeleted() = runTest {
        val ids = plan.startCustomPlan(listOf(NewRoutine("Push", listOf("Bench press"))), emptyMap())
        val viewModel = open(ids[0])

        viewModel.delete()

        assertFalse(viewModel.uiState.value.canDelete)
        assertFalse(viewModel.uiState.value.deleted)
    }

    @Test
    fun remove_saves_andKeepsTheOthersInOrder() = runTest {
        val viewModel = open()

        viewModel.remove(1)

        assertEquals(listOf("Bench press", "Overhead press", "Lat pulldown", "Biceps curl"), plan.edits.value["upper"])
        assertTrue(viewModel.uiState.value.isEdited)
    }

    @Test
    fun reorder_savesTheDraggedOrder_butIgnoresAListWithOtherExercises() = runTest {
        val viewModel = open()

        viewModel.reorder(listOf("Biceps curl", "Bench press", "Barbell row", "Overhead press", "Lat pulldown"))
        assertEquals(
            listOf("Biceps curl", "Bench press", "Barbell row", "Overhead press", "Lat pulldown"),
            plan.edits.value["upper"],
        )

        viewModel.reorder(listOf("Squat"))
        assertEquals("Biceps curl", viewModel.uiState.value.exercises.first().name)
        assertEquals(5, viewModel.uiState.value.exercises.size)
    }

    @Test
    fun moveUpAndDown() = runTest {
        val viewModel = open()

        viewModel.moveDown(0)
        assertEquals("Barbell row", viewModel.uiState.value.exercises[0].name)
        viewModel.moveUp(1)
        assertEquals("Bench press", viewModel.uiState.value.exercises[0].name)
        // Back in the built-in order: not edited any more.
        assertFalse(viewModel.uiState.value.isEdited)
    }

    @Test
    fun reset_bringsBackTheBuiltInList() = runTest {
        plan.edits.value = mapOf("upper" to listOf("Pull-up"))
        val viewModel = open()
        assertTrue(viewModel.uiState.value.isEdited)

        viewModel.reset()

        assertEquals(5, viewModel.uiState.value.exercises.size)
        assertFalse(viewModel.uiState.value.isEdited)
    }

    @Test
    fun theLastExercise_cannotBeRemoved() = runTest {
        plan.edits.value = mapOf("upper" to listOf("Pull-up"))
        val viewModel = open()

        assertFalse(viewModel.uiState.value.canRemove)
        viewModel.remove(0)
        assertEquals(listOf("Pull-up"), plan.edits.value["upper"])
    }

    @Test
    fun saveFailure_isShown() = runTest {
        val viewModel = open()
        plan.failWrites = true

        viewModel.remove(0)

        assertTrue(viewModel.uiState.value.saveFailed)
    }

    @Test
    fun unknownRoutine_saysSo() = runTest {
        assertTrue(open(routineId = "nope").uiState.value.notFound)
    }

    @Test
    fun ownRoutine_showsItsExercises_andSavesChanges() = runTest {
        plan.ownRoutines.value = listOf("custom_1" to "Push day")
        plan.edits.value = mapOf("custom_1" to listOf("Bench press", "Dips"))
        val viewModel = open("custom_1")

        assertEquals("Push day", viewModel.uiState.value.name)
        assertEquals(73, viewModel.uiState.value.exercises.first().match?.id)
        assertFalse(viewModel.uiState.value.isEdited)

        viewModel.moveDown(0)
        assertEquals(listOf("Dips", "Bench press"), plan.edits.value["custom_1"])
    }

    @Test
    fun newOwnRoutine_isEmpty_andCannotStartYet() = runTest {
        plan.ownRoutines.value = listOf("custom_1" to "Legs")
        val state = open("custom_1").uiState.value

        assertFalse(state.notFound)
        assertTrue(state.exercises.isEmpty())
        assertFalse(state.canStart)
    }

    @Test
    fun plannedWeights_showOnTheirExercises() = runTest {
        plan.targets.value = mapOf("upper" to mapOf("Bench press" to 60f))

        val exercises = open().uiState.value.exercises

        assertEquals(60f, exercises.first().targetKg)
        assertNull(exercises[1].targetKg)
    }

    @Test
    fun editingAWeight_opensWithTheCurrentOne_andSaves() = runTest {
        plan.targets.value = mapOf("upper" to mapOf("Bench press" to 60f))
        val viewModel = open()

        viewModel.editWeight(0)
        assertEquals("60", viewModel.uiState.value.editingWeight?.input)

        viewModel.onWeightInput("62.5")
        viewModel.saveWeight()

        assertNull(viewModel.uiState.value.editingWeight)
        assertEquals(62.5f, plan.targets.value.getValue("upper").getValue("Bench press"))
    }

    @Test
    fun anEmptyWeight_clearsThePlannedOne() = runTest {
        plan.targets.value = mapOf("upper" to mapOf("Bench press" to 60f))
        val viewModel = open()

        viewModel.editWeight(0)
        viewModel.onWeightInput("")
        viewModel.saveWeight()

        assertNull(plan.targets.value["upper"])
    }

    @Test
    fun aWeightThatIsNotValid_keepsTheDialogOpenWithAnError() = runTest {
        val viewModel = open()

        viewModel.editWeight(0)
        viewModel.onWeightInput("900")
        viewModel.saveWeight()

        assertEquals(true, viewModel.uiState.value.editingWeight?.error)
        assertTrue(plan.targets.value.isEmpty())
    }

    @Test
    fun reset_dropsThePlannedWeightsToo() = runTest {
        plan.edits.value = mapOf("upper" to listOf("Bench press"))
        plan.targets.value = mapOf("upper" to mapOf("Bench press" to 60f))

        open().reset()

        assertTrue(plan.targets.value.isEmpty())
    }
}
