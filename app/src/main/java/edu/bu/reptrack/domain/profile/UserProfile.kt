package edu.bu.reptrack.domain.profile

/** What the user wants from training. Drives the starter plan. */
enum class FitnessGoal { LOSE_WEIGHT, BUILD_MUSCLE, STAY_FIT }

/** Where the user usually trains. */
enum class TrainingPlace { GYM, HOME }

/** Asked in setup and kept on the profile. Editable any time. */
enum class Gender { FEMALE, MALE }

/**
 * Body stats and goal from the setup screen. Metric units for now. [gender] is null for a profile
 * saved before the question was added, or restored from an older backup.
 */
data class UserProfile(
    val heightCm: Float,
    val weightKg: Float,
    val goalWeightKg: Float,
    val goal: FitnessGoal,
    val place: TrainingPlace,
    val gender: Gender? = null,
    /** Active minutes a week the user aims for. Null means the default, 150. */
    val weeklyMinutesGoal: Int? = null,
    /** Meters walked or run a week the user aims for. Null means the default, about 10 km. */
    val weeklyDistanceGoalM: Double? = null,
)
