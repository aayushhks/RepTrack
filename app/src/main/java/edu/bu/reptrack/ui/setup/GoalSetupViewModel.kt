package edu.bu.reptrack.ui.setup

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.bu.reptrack.RepTrackApplication
import edu.bu.reptrack.data.profile.ProfileRepository
import edu.bu.reptrack.data.weight.WeightRepository
import edu.bu.reptrack.domain.profile.FieldError
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.Gender
import edu.bu.reptrack.domain.profile.ProfileValidator
import edu.bu.reptrack.domain.profile.StarterPlan
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.domain.profile.formatKg
import edu.bu.reptrack.domain.units.DistanceUnit
import edu.bu.reptrack.domain.units.HeightUnit
import edu.bu.reptrack.domain.units.UnitPrefs
import edu.bu.reptrack.domain.units.Units
import edu.bu.reptrack.domain.units.WeightUnit
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the setup screen needs to draw itself. */
data class GoalSetupUiState(
    /** Height in cm. Used when the user's height unit is cm. */
    val height: String = "",
    /** Feet and inches. Used when the user's height unit is feet and inches. */
    val heightFeet: String = "",
    val heightInches: String = "",
    /** In the weight unit the user picked. */
    val weight: String = "",
    val goalWeight: String = "",
    val goal: FitnessGoal = FitnessGoal.LOSE_WEIGHT,
    val place: TrainingPlace = TrainingPlace.GYM,
    /** Null until the user picks one: it has to be picked to save. */
    val gender: Gender? = null,
    /** Active minutes a week. Empty means the default, 150. */
    val weeklyMinutes: String = "",
    /** Distance a week, in the user's distance unit. Empty means the default, about 10 km. */
    val weeklyDistance: String = "",
    val units: UnitPrefs = UnitPrefs(),
    val heightError: FieldError? = null,
    val heightFeetError: FieldError? = null,
    val heightInchesError: FieldError? = null,
    val weightError: FieldError? = null,
    val goalWeightError: FieldError? = null,
    /** The goal is to lose weight, but the goal weight is not below the current weight. */
    val goalWeightConflict: Boolean = false,
    val weeklyMinutesError: FieldError? = null,
    val weeklyDistanceError: FieldError? = null,
    val plan: StarterPlan = StarterPlan.suggest(FitnessGoal.LOSE_WEIGHT, TrainingPlace.GYM),
    val canSave: Boolean = false,
    val isDone: Boolean = false,
)

/**
 * Holds the setup form. Typed values live in [SavedStateHandle], so they survive
 * rotation and the app being killed in the background. If a profile is already saved,
 * the form opens filled in, so the same screen works for editing stats from Profile.
 * A new weight also goes into the weight log, so the chart on Progress starts at setup.
 *
 * The user types in the units picked in settings (kg or lb, cm or feet and inches); the profile
 * is always saved in kg and cm. A new user picks their units here, at the top of the form, and
 * they start as pounds, feet and miles.
 *
 * The weekly goals for active minutes and distance are optional. Left empty, the rings on the
 * Workouts tab use the defaults: 150 minutes, the WHO's weekly minimum, and about 10 km.
 */
class GoalSetupViewModel(
    private val repository: ProfileRepository,
    private val weights: WeightRepository,
    private val savedState: SavedStateHandle,
    private val now: () -> Long = System::currentTimeMillis,
    private val units: Flow<UnitPrefs> = flowOf(UnitPrefs()),
) : ViewModel() {

    private val savedUnits: StateFlow<UnitPrefs> = units.stateIn(viewModelScope, SharingStarted.Eagerly, UnitPrefs.US)

    /** Units picked on this screen. They show at once, while they are being saved. */
    private val chosenUnits = MutableStateFlow<UnitPrefs?>(null)

    private val unitPrefs: StateFlow<UnitPrefs> = combine(savedUnits, chosenUnits) { saved, chosen -> chosen ?: saved }
        .stateIn(viewModelScope, SharingStarted.Eagerly, savedUnits.value)

    private val height = savedState.getStateFlow(KEY_HEIGHT, "")
    private val feet = savedState.getStateFlow(KEY_FEET, "")
    private val inches = savedState.getStateFlow(KEY_INCHES, "")
    private val weight = savedState.getStateFlow(KEY_WEIGHT, "")
    private val goalWeight = savedState.getStateFlow(KEY_GOAL_WEIGHT, "")
    private val goal = savedState.getStateFlow(KEY_GOAL, FitnessGoal.LOSE_WEIGHT.name)
    private val place = savedState.getStateFlow(KEY_PLACE, TrainingPlace.GYM.name)
    private val gender = savedState.getStateFlow<String?>(KEY_GENDER, null)
    private val weeklyMinutes = savedState.getStateFlow(KEY_WEEKLY_MINUTES, "")
    private val weeklyDistance = savedState.getStateFlow(KEY_WEEKLY_DISTANCE, "")
    private val done = MutableStateFlow(false)

    init {
        // Only on a fresh open. After rotation or the app being killed, keep what was typed.
        if (formIsEmpty()) {
            viewModelScope.launch {
                val saved = repository.profile.first() ?: return@launch
                val prefs = units.first()
                // The user may have started typing while the profile loaded. Do not overwrite that.
                if (!formIsEmpty()) return@launch
                val feetInches = Units.cmToFeetInches(saved.heightCm)
                savedState[KEY_HEIGHT] = formatKg(saved.heightCm)
                savedState[KEY_FEET] = feetInches.feet.toString()
                savedState[KEY_INCHES] = feetInches.inches.toString()
                savedState[KEY_WEIGHT] = Units.weightNumber(saved.weightKg, prefs.weight)
                savedState[KEY_GOAL_WEIGHT] = Units.weightNumber(saved.goalWeightKg, prefs.weight)
                savedState[KEY_GOAL] = saved.goal.name
                savedState[KEY_PLACE] = saved.place.name
                savedState[KEY_GENDER] = saved.gender?.name
                // Goals left empty before stay empty, so they keep following the defaults.
                savedState[KEY_WEEKLY_MINUTES] = saved.weeklyMinutesGoal?.toString().orEmpty()
                savedState[KEY_WEEKLY_DISTANCE] = saved.weeklyDistanceGoalM?.let { Units.goalDistanceNumber(it, prefs.distance) }.orEmpty()
            }
        }
    }

    private fun formIsEmpty() =
        height.value.isEmpty() && feet.value.isEmpty() && inches.value.isEmpty() && weight.value.isEmpty() && goalWeight.value.isEmpty()

    private val form = combine(
        combine(height, feet, inches) { h, f, i -> Triple(h, f, i) },
        combine(weight, goalWeight) { w, g -> w to g },
        combine(goal, place, gender) { goalName, placeName, genderName -> Triple(goalName, placeName, genderName) },
        combine(weeklyMinutes, weeklyDistance) { minutes, distance -> minutes to distance },
        unitPrefs,
    ) { (h, f, i), (w, g), (goalName, placeName, genderName), (minutes, distance), prefs ->
        FormValues(
            h, f, i, w, g,
            FitnessGoal.valueOf(goalName), TrainingPlace.valueOf(placeName), genderOf(genderName),
            minutes, distance, prefs,
        )
    }

    val uiState: StateFlow<GoalSetupUiState> = combine(form, done) { values, isDone ->
        values.toUiState(isDone)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = currentValues().toUiState(isDone = false),
    )

    fun onHeightChange(text: String) {
        savedState[KEY_HEIGHT] = ProfileValidator.cleanNumber(text)
    }

    fun onHeightFeetChange(text: String) {
        savedState[KEY_FEET] = text.filter { it.isDigit() }.take(1)
    }

    fun onHeightInchesChange(text: String) {
        savedState[KEY_INCHES] = text.filter { it.isDigit() }.take(2)
    }

    fun onWeightChange(text: String) {
        savedState[KEY_WEIGHT] = ProfileValidator.cleanNumber(text)
    }

    fun onGoalWeightChange(text: String) {
        savedState[KEY_GOAL_WEIGHT] = ProfileValidator.cleanNumber(text)
    }

    /** Whole minutes only. */
    fun onWeeklyMinutesChange(text: String) {
        savedState[KEY_WEEKLY_MINUTES] = text.filter { it.isDigit() }.take(4)
    }

    fun onWeeklyDistanceChange(text: String) {
        savedState[KEY_WEEKLY_DISTANCE] = ProfileValidator.cleanNumber(text)
    }

    /**
     * The units picker at the top. What is already typed is changed to the new units, so 80 kg
     * becomes 176.4 lb instead of 80 lb. The choice is saved for the whole app.
     */
    fun onUnitsChange(new: UnitPrefs) {
        val old = unitPrefs.value
        if (new == old) return
        if (new.weight != old.weight) {
            savedState[KEY_WEIGHT] = convertWeight(weight.value, old.weight, new.weight)
            savedState[KEY_GOAL_WEIGHT] = convertWeight(goalWeight.value, old.weight, new.weight)
        }
        if (new.height != old.height) convertHeight(to = new.height)
        if (new.distance != old.distance) {
            savedState[KEY_WEEKLY_DISTANCE] = convertDistance(weeklyDistance.value, old.distance, new.distance)
        }
        chosenUnits.value = new
        viewModelScope.launch { repository.setUnits(new) }
    }

    /** [text] in [to] instead of [from]. Left as it is when it is not a number yet. */
    private fun convertWeight(text: String, from: WeightUnit, to: WeightUnit): String {
        val value = text.trim().toFloatOrNull() ?: return text
        return Units.weightNumber(Units.displayToKg(value, from), to)
    }

    /** [text] in [to] instead of [from]. Left as it is when it is not a number yet. */
    private fun convertDistance(text: String, from: DistanceUnit, to: DistanceUnit): String {
        val value = text.trim().toDoubleOrNull() ?: return text
        return Units.goalDistanceNumber(Units.displayToMeters(value, from), to)
    }

    /** Fills the height boxes of [to] from the ones being left. Nothing happens while they are empty. */
    private fun convertHeight(to: HeightUnit) {
        if (to == HeightUnit.FT_IN) {
            val cm = height.value.trim().toFloatOrNull() ?: return
            val feetInches = Units.cmToFeetInches(cm)
            savedState[KEY_FEET] = feetInches.feet.toString()
            savedState[KEY_INCHES] = feetInches.inches.toString()
        } else {
            val ft = feet.value.toIntOrNull() ?: return
            val inch = inches.value.toIntOrNull() ?: 0
            savedState[KEY_HEIGHT] = formatKg(Units.feetInchesToCm(ft.toFloat(), inch.toFloat()))
        }
    }

    fun onGoalSelected(goal: FitnessGoal) {
        savedState[KEY_GOAL] = goal.name
    }

    fun onPlaceSelected(place: TrainingPlace) {
        savedState[KEY_PLACE] = place.name
    }

    fun onGenderSelected(gender: Gender) {
        savedState[KEY_GENDER] = gender.name
    }

    /** Saves the profile if the form is valid, then marks setup as done. */
    fun save() {
        val profile = currentValues().toProfile() ?: return
        viewModelScope.launch {
            repository.saveProfile(profile)
            // Editing only the height or the goal should not add the same weight to the log again.
            val latest = weights.latestWeight()
            if (latest == null || abs(latest.weightKg - profile.weightKg) >= SAME_WEIGHT_KG) {
                weights.addWeight(profile.weightKg, now())
            }
            done.value = true
        }
    }

    /** Skips setup for now. The user can still use the app. */
    fun skip() {
        viewModelScope.launch {
            repository.skipSetup()
            done.value = true
        }
    }

    private fun currentValues() = FormValues(
        height.value,
        feet.value,
        inches.value,
        weight.value,
        goalWeight.value,
        FitnessGoal.valueOf(goal.value),
        TrainingPlace.valueOf(place.value),
        genderOf(gender.value),
        weeklyMinutes.value,
        weeklyDistance.value,
        unitPrefs.value,
    )

    private data class FormValues(
        val height: String,
        val feet: String,
        val inches: String,
        val weight: String,
        val goalWeight: String,
        val goal: FitnessGoal,
        val place: TrainingPlace,
        val gender: Gender?,
        val weeklyMinutes: String,
        val weeklyDistance: String,
        val units: UnitPrefs,
    ) {
        private val weightRange get() = Units.bodyWeightRange(units.weight)
        private val distanceRange get() = Units.weeklyDistanceRange(units.distance)

        /** The weekly goals may be left empty. Anything typed has to be a number in range. */
        private fun optionalError(text: String, range: ClosedFloatingPointRange<Float>) =
            if (text.isBlank()) null else ProfileValidator.check(text, range)

        /** The height in cm from whichever unit the user types in, or null while it is not valid. */
        private fun heightCm(): Float? {
            if (units.height == HeightUnit.CM) {
                if (ProfileValidator.check(height, ProfileValidator.HEIGHT_CM_RANGE) != null) return null
                return height.trim().toFloat()
            }
            val total = totalInches() ?: return null
            return Units.feetInchesToCm(0f, total.toFloat())
        }

        /** Feet and inches as whole inches, or null if either is missing or wrong. An empty inches box means 0. */
        private fun totalInches(): Int? {
            val ft = feet.toIntOrNull() ?: return null
            val inch = if (inches.isEmpty()) 0 else inches.toIntOrNull() ?: return null
            if (inch !in 0..11) return null
            val total = ft * 12 + inch
            return total.takeIf { it in Units.HEIGHT_INCHES_RANGE }
        }

        /** The profile in kg and cm, or null while something is missing or wrong. */
        fun toProfile(): UserProfile? {
            val cm = heightCm() ?: return null
            if (ProfileValidator.check(weight, weightRange) != null) return null
            if (ProfileValidator.check(goalWeight, weightRange) != null) return null
            if (!ProfileValidator.goalWeightFits(goal, weight.trim().toFloat(), goalWeight.trim().toFloat())) return null
            val gender = gender ?: return null
            if (optionalError(weeklyMinutes, Units.WEEKLY_MINUTES_RANGE) != null) return null
            if (optionalError(weeklyDistance, distanceRange) != null) return null
            return UserProfile(
                heightCm = cm,
                weightKg = Units.displayToKg(weight.trim().toFloat(), units.weight),
                goalWeightKg = Units.displayToKg(goalWeight.trim().toFloat(), units.weight),
                goal = goal,
                place = place,
                gender = gender,
                // Empty goals are saved as null, so the rings use the defaults.
                weeklyMinutesGoal = weeklyMinutes.trim().toIntOrNull(),
                weeklyDistanceGoalM = weeklyDistance.trim().toDoubleOrNull()?.let { Units.displayToMeters(it, units.distance) },
            )
        }

        fun toUiState(isDone: Boolean): GoalSetupUiState {
            // Only show an error once the user has typed something in that field.
            fun errorFor(text: String, range: ClosedFloatingPointRange<Float>) =
                if (text.isEmpty()) null else ProfileValidator.check(text, range)

            val inchesValid = inches.isEmpty() || inches.toIntOrNull() in 0..11
            val feetError = when {
                units.height == HeightUnit.CM || feet.isEmpty() -> null
                feet.toIntOrNull() == null -> FieldError.NOT_A_NUMBER
                inchesValid && totalInches() == null -> FieldError.OUT_OF_RANGE
                else -> null
            }
            val inchesError = when {
                units.height == HeightUnit.CM || inches.isEmpty() -> null
                inchesValid -> null
                else -> FieldError.OUT_OF_RANGE
            }

            // Both weights are valid, but they point the wrong way for a goal to lose weight.
            val weightValue = weight.trim().toFloatOrNull()?.takeIf { ProfileValidator.check(weight, weightRange) == null }
            val goalWeightValue = goalWeight.trim().toFloatOrNull()?.takeIf { ProfileValidator.check(goalWeight, weightRange) == null }
            val goalWeightConflict = weightValue != null && goalWeightValue != null &&
                !ProfileValidator.goalWeightFits(goal, weightValue, goalWeightValue)

            return GoalSetupUiState(
                height = height,
                heightFeet = feet,
                heightInches = inches,
                weight = weight,
                goalWeight = goalWeight,
                goal = goal,
                place = place,
                gender = gender,
                weeklyMinutes = weeklyMinutes,
                weeklyDistance = weeklyDistance,
                units = units,
                heightError = if (units.height == HeightUnit.CM) errorFor(height, ProfileValidator.HEIGHT_CM_RANGE) else null,
                heightFeetError = feetError,
                heightInchesError = inchesError,
                weightError = errorFor(weight, weightRange),
                goalWeightError = errorFor(goalWeight, weightRange),
                goalWeightConflict = goalWeightConflict,
                weeklyMinutesError = optionalError(weeklyMinutes, Units.WEEKLY_MINUTES_RANGE),
                weeklyDistanceError = optionalError(weeklyDistance, distanceRange),
                plan = StarterPlan.suggest(goal, place),
                canSave = toProfile() != null,
                isDone = isDone,
            )
        }
    }

    companion object {
        private const val KEY_HEIGHT = "height"
        private const val KEY_FEET = "height_feet"
        private const val KEY_INCHES = "height_inches"
        private const val KEY_WEIGHT = "weight"
        private const val KEY_GOAL_WEIGHT = "goal_weight"
        private const val KEY_GOAL = "goal"
        private const val KEY_PLACE = "place"
        private const val KEY_GENDER = "gender"
        private const val KEY_WEEKLY_MINUTES = "weekly_minutes"
        private const val KEY_WEEKLY_DISTANCE = "weekly_distance"

        private fun genderOf(name: String?): Gender? = Gender.entries.firstOrNull { it.name == name }

        /** The form shows one decimal, so anything closer than this is the same weight. */
        private const val SAME_WEIGHT_KG = 0.05f

        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as RepTrackApplication
                GoalSetupViewModel(
                    repository = app.container.profileRepository,
                    weights = app.container.weightRepository,
                    savedState = createSavedStateHandle(),
                    units = app.container.profileRepository.units,
                )
            }
        }
    }
}
