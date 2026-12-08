package edu.bu.reptrack.ui.setup

import androidx.lifecycle.SavedStateHandle
import edu.bu.reptrack.domain.profile.FieldError
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.Gender
import edu.bu.reptrack.domain.profile.PlanType
import edu.bu.reptrack.domain.profile.StarterPlan
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.testing.FakeProfileRepository
import edu.bu.reptrack.testing.FakeWeightRepository
import edu.bu.reptrack.testing.MainDispatcherRule
import edu.bu.reptrack.domain.units.DistanceUnit
import edu.bu.reptrack.domain.units.HeightUnit
import edu.bu.reptrack.domain.units.UnitPrefs
import edu.bu.reptrack.domain.units.WeightUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GoalSetupViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeProfileRepository()
    private val weights = FakeWeightRepository()
    private var clock = 1_000L

    private fun newViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        GoalSetupViewModel(repository, weights, savedState, now = { clock })

    private fun GoalSetupViewModel.fillValidForm() {
        onHeightChange("178")
        onWeightChange("82")
        onGoalWeightChange("76")
        onGenderSelected(Gender.FEMALE)
    }

    @Test
    fun startsEmpty_withNoErrors_andCannotSave() = runTest {
        val state = newViewModel().uiState.value

        assertEquals("", state.height)
        assertNull(state.heightError)
        assertFalse(state.canSave)
        assertEquals(StarterPlan(PlanType.FULL_BODY, 3), state.plan)
    }

    @Test
    fun validForm_canSave() = runTest {
        val viewModel = newViewModel()

        viewModel.fillValidForm()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun losingWeight_withAHigherGoalWeight_showsAnError_andBlocksSave() = runTest {
        val viewModel = newViewModel()
        viewModel.onHeightChange("178")
        viewModel.onWeightChange("120")
        viewModel.onGoalWeightChange("160")
        viewModel.onGenderSelected(Gender.MALE)
        viewModel.onGoalSelected(FitnessGoal.LOSE_WEIGHT)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.goalWeightConflict)
        assertFalse(viewModel.uiState.value.canSave)

        // Building muscle takes a higher goal weight, so the same numbers can be saved.
        viewModel.onGoalSelected(FitnessGoal.BUILD_MUSCLE)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.goalWeightConflict)
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun outOfRangeHeight_showsError_andBlocksSave() = runTest {
        val viewModel = newViewModel()

        viewModel.fillValidForm()
        viewModel.onHeightChange("90")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(FieldError.OUT_OF_RANGE, state.heightError)
        assertFalse(state.canSave)
    }

    @Test
    fun typing_cleansTheNumber() = runTest {
        val viewModel = newViewModel()

        viewModel.onWeightChange("72,5 kg")
        advanceUntilIdle()

        assertEquals("72.5", viewModel.uiState.value.weight)
    }

    @Test
    fun changingGoalAndPlace_updatesSuggestedPlan() = runTest {
        val viewModel = newViewModel()

        viewModel.onGoalSelected(FitnessGoal.BUILD_MUSCLE)
        viewModel.onPlaceSelected(TrainingPlace.HOME)
        advanceUntilIdle()

        assertEquals(StarterPlan(PlanType.BODYWEIGHT_STRENGTH, 3), viewModel.uiState.value.plan)
    }

    @Test
    fun save_storesProfile_andFinishes() = runTest {
        val viewModel = newViewModel()
        viewModel.fillValidForm()

        viewModel.save()
        advanceUntilIdle()

        assertEquals(
            UserProfile(178f, 82f, 76f, FitnessGoal.LOSE_WEIGHT, TrainingPlace.GYM, Gender.FEMALE),
            repository.savedProfile,
        )
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun save_logsTheWeight_soTheChartStartsAtSetup() = runTest {
        val viewModel = newViewModel()
        viewModel.fillValidForm()

        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(82f), weights.saved.map { it.weightKg })
        assertEquals(1_000L, weights.saved.single().loggedAt)
    }

    @Test
    fun editingOnlyTheGoal_doesNotLogTheSameWeightAgain() = runTest {
        repository.saveProfile(UserProfile(178f, 82f, 76f, FitnessGoal.LOSE_WEIGHT, TrainingPlace.GYM, Gender.MALE))
        weights.addWeight(82f, loggedAt = 500L)
        val viewModel = newViewModel()
        advanceUntilIdle()

        viewModel.onGoalWeightChange("74")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(1, weights.saved.size)
        assertEquals(74f, repository.savedProfile!!.goalWeightKg)
    }

    @Test
    fun editingTheWeight_logsTheNewWeight() = runTest {
        repository.saveProfile(UserProfile(178f, 82f, 76f, FitnessGoal.LOSE_WEIGHT, TrainingPlace.GYM, Gender.MALE))
        weights.addWeight(82f, loggedAt = 500L)
        val viewModel = newViewModel()
        advanceUntilIdle()

        clock = 9_000L
        viewModel.onWeightChange("80.5")
        viewModel.save()
        advanceUntilIdle()

        assertEquals(listOf(82f, 80.5f), weights.saved.map { it.weightKg })
    }

    @Test
    fun save_withInvalidForm_doesNothing() = runTest {
        val viewModel = newViewModel()

        viewModel.save()
        advanceUntilIdle()

        assertNull(repository.savedProfile)
        assertFalse(repository.setupDone)
        assertFalse(viewModel.uiState.value.isDone)
        assertTrue(weights.saved.isEmpty())
    }

    @Test
    fun skip_finishesWithoutAProfile() = runTest {
        val viewModel = newViewModel()

        viewModel.skip()
        advanceUntilIdle()

        assertNull(repository.savedProfile)
        assertTrue(repository.setupDone)
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun typedValues_comeBackFromSavedState() = runTest {
        // Same keys the ViewModel writes, as if Android restored them after the app was killed.
        val restored = SavedStateHandle(mapOf("height" to "180", "goal" to "STAY_FIT"))

        val state = newViewModel(restored).uiState.value

        assertEquals("180", state.height)
        assertEquals(FitnessGoal.STAY_FIT, state.goal)
    }

    @Test
    fun savedProfile_opensTheFormFilledIn_forEditing() = runTest {
        repository.saveProfile(UserProfile(178f, 82.5f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.HOME, Gender.FEMALE))

        val state = newViewModel().uiState.value

        assertEquals("178", state.height)
        assertEquals("82.5", state.weight)
        assertEquals("76", state.goalWeight)
        assertEquals(FitnessGoal.BUILD_MUSCLE, state.goal)
        assertEquals(TrainingPlace.HOME, state.place)
        assertEquals(Gender.FEMALE, state.gender)
        assertTrue(state.canSave)
    }

    @Test
    fun aProfileSavedBeforeGenderWasAsked_mustPickOneToSave() = runTest {
        repository.saveProfile(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM))
        val viewModel = newViewModel()
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.gender)
        assertFalse(viewModel.uiState.value.canSave)

        viewModel.onGenderSelected(Gender.MALE)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun gender_isRequired_savedWithTheProfile_andChangeable() = runTest {
        val viewModel = newViewModel()
        viewModel.onHeightChange("178")
        viewModel.onWeightChange("82")
        viewModel.onGoalWeightChange("76")
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.canSave)

        viewModel.onGenderSelected(Gender.FEMALE)
        viewModel.onGenderSelected(Gender.MALE)
        viewModel.save()
        advanceUntilIdle()

        assertEquals(Gender.MALE, repository.savedProfile?.gender)
    }

    @Test
    fun valuesTypedBeforeRotation_areNotReplacedByTheSavedProfile() = runTest {
        repository.saveProfile(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM))

        val state = newViewModel(SavedStateHandle(mapOf("height" to "190"))).uiState.value

        assertEquals("190", state.height)
    }

    private fun imperialViewModel() =
        GoalSetupViewModel(
            repository,
            weights,
            SavedStateHandle(),
            now = { clock },
            units = flowOf(UnitPrefs(WeightUnit.LB, HeightUnit.FT_IN, DistanceUnit.MI)),
        )

    @Test
    fun inPoundsAndFeet_saveStoresKilogramsAndCentimeters() = runTest {
        val viewModel = imperialViewModel()
        viewModel.onHeightFeetChange("5")
        viewModel.onHeightInchesChange("10")
        viewModel.onWeightChange("180")
        viewModel.onGoalWeightChange("170")
        viewModel.onGenderSelected(Gender.MALE)
        advanceUntilIdle()

        viewModel.save()
        advanceUntilIdle()

        val saved = repository.savedProfile!!
        assertEquals(177.8f, saved.heightCm, 0.1f)
        assertEquals(81.6f, saved.weightKg, 0.1f)
        assertEquals(77.1f, saved.goalWeightKg, 0.1f)
    }

    @Test
    fun inFeetAndInches_elevenInchesIsTheMost() = runTest {
        val viewModel = imperialViewModel()
        viewModel.onHeightFeetChange("5")
        viewModel.onHeightInchesChange("12")
        advanceUntilIdle()

        assertEquals(FieldError.OUT_OF_RANGE, viewModel.uiState.value.heightInchesError)
    }

    @Test
    fun inPounds_aSavedProfileOpensInPounds() = runTest {
        repository.saveProfile(UserProfile(177.8f, 81.65f, 77.1f, FitnessGoal.STAY_FIT, TrainingPlace.GYM, Gender.MALE))

        val state = imperialViewModel().uiState.value

        assertEquals("180", state.weight)
        assertEquals("5", state.heightFeet)
        assertEquals("10", state.heightInches)
    }

    // ---- Picking units at setup ----

    private fun withSavedUnits() = GoalSetupViewModel(repository, weights, SavedStateHandle(), now = { clock }, units = repository.units)

    @Test
    fun pickingPoundsAndFeet_changesWhatIsTyped_andSavesTheChoice() = runTest {
        val viewModel = withSavedUnits()
        viewModel.fillValidForm()

        viewModel.onUnitsChange(UnitPrefs.US)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(UnitPrefs.US, state.units)
        assertEquals(UnitPrefs.US, repository.savedUnits)
        // 82 kg and 76 kg in pounds, and 178 cm in feet and inches.
        assertEquals("180.8", state.weight)
        assertEquals("167.6", state.goalWeight)
        assertEquals("5", state.heightFeet)
        assertEquals("10", state.heightInches)
        assertTrue(state.canSave)
    }

    @Test
    fun goingBackToMetric_changesThemBack() = runTest {
        val viewModel = withSavedUnits()
        viewModel.onUnitsChange(UnitPrefs.US)
        viewModel.onHeightFeetChange("5")
        viewModel.onHeightInchesChange("10")
        viewModel.onWeightChange("180")

        viewModel.onUnitsChange(UnitPrefs())
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("177.8", state.height)
        assertEquals("81.6", state.weight)
        assertEquals(UnitPrefs(), repository.savedUnits)
    }

    @Test
    fun emptyBoxes_stayEmpty_whenTheUnitsChange() = runTest {
        val viewModel = withSavedUnits()

        viewModel.onUnitsChange(UnitPrefs.US)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals("", state.weight)
        assertEquals("", state.heightFeet)
        assertFalse(state.canSave)
    }

    @Test
    fun savingInPounds_storesKilograms() = runTest {
        val viewModel = withSavedUnits()
        viewModel.onUnitsChange(UnitPrefs.US)
        viewModel.onHeightFeetChange("5")
        viewModel.onHeightInchesChange("10")
        viewModel.onWeightChange("180")
        viewModel.onGoalWeightChange("170")
        viewModel.onGenderSelected(Gender.MALE)

        viewModel.save()
        advanceUntilIdle()

        val saved = repository.savedProfile!!
        assertEquals(81.6f, saved.weightKg, 0.1f)
        assertEquals(177.8f, saved.heightCm, 0.1f)
    }

    // ---- Weekly goals ----

    @Test
    fun weeklyGoals_leftEmpty_areSavedAsNull_soTheDefaultsApply() = runTest {
        val viewModel = newViewModel()
        viewModel.fillValidForm()

        viewModel.save()
        advanceUntilIdle()

        val saved = repository.savedProfile!!
        assertNull(saved.weeklyMinutesGoal)
        assertNull(saved.weeklyDistanceGoalM)
    }

    @Test
    fun weeklyGoals_typed_areSaved_inMinutesAndMeters() = runTest {
        val viewModel = newViewModel()
        viewModel.fillValidForm()
        viewModel.onWeeklyMinutesChange("200")
        viewModel.onWeeklyDistanceChange("15")

        viewModel.save()
        advanceUntilIdle()

        val saved = repository.savedProfile!!
        assertEquals(200, saved.weeklyMinutesGoal)
        assertEquals(15_000.0, saved.weeklyDistanceGoalM!!, 0.01)
    }

    @Test
    fun weeklyDistance_inMiles_isSavedInMeters() = runTest {
        val viewModel = imperialViewModel()
        viewModel.onHeightFeetChange("5")
        viewModel.onHeightInchesChange("10")
        viewModel.onWeightChange("180")
        viewModel.onGoalWeightChange("170")
        viewModel.onGenderSelected(Gender.MALE)
        viewModel.onWeeklyDistanceChange("6.2")

        viewModel.save()
        advanceUntilIdle()

        assertEquals(9_977.9, repository.savedProfile!!.weeklyDistanceGoalM!!, 0.1)
    }

    @Test
    fun weeklyGoals_outOfRange_showErrors_andBlockSave() = runTest {
        val viewModel = newViewModel()
        viewModel.fillValidForm()
        viewModel.onWeeklyMinutesChange("5")
        viewModel.onWeeklyDistanceChange("0")
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(FieldError.OUT_OF_RANGE, state.weeklyMinutesError)
        assertEquals(FieldError.OUT_OF_RANGE, state.weeklyDistanceError)
        assertFalse(state.canSave)

        viewModel.onWeeklyMinutesChange("")
        viewModel.onWeeklyDistanceChange("")
        advanceUntilIdle()

        assertNull(viewModel.uiState.value.weeklyMinutesError)
        assertTrue(viewModel.uiState.value.canSave)
    }

    @Test
    fun weeklyMinutes_keepsWholeMinutesOnly() = runTest {
        val viewModel = newViewModel()

        viewModel.onWeeklyMinutesChange("1h50.5")
        advanceUntilIdle()

        assertEquals("1505", viewModel.uiState.value.weeklyMinutes)
    }

    @Test
    fun switchingToMiles_changesTheTypedDistance() = runTest {
        val viewModel = withSavedUnits()
        viewModel.onWeeklyDistanceChange("10")

        viewModel.onUnitsChange(UnitPrefs.US)
        advanceUntilIdle()

        assertEquals("6.2", viewModel.uiState.value.weeklyDistance)
    }

    @Test
    fun savedWeeklyGoals_openFilledIn_inTheUsersUnit() = runTest {
        repository.saveProfile(
            UserProfile(
                177.8f, 81.65f, 77.1f, FitnessGoal.STAY_FIT, TrainingPlace.GYM, Gender.MALE,
                weeklyMinutesGoal = 200, weeklyDistanceGoalM = 10_000.0,
            ),
        )

        val state = imperialViewModel().uiState.value

        assertEquals("200", state.weeklyMinutes)
        assertEquals("6.2", state.weeklyDistance)
    }

    @Test
    fun aProfileWithoutWeeklyGoals_opensWithThemEmpty() = runTest {
        repository.saveProfile(UserProfile(178f, 82f, 76f, FitnessGoal.STAY_FIT, TrainingPlace.GYM, Gender.MALE))

        val state = newViewModel().uiState.value

        assertEquals("", state.weeklyMinutes)
        assertEquals("", state.weeklyDistance)
        assertTrue(state.canSave)
    }
}
