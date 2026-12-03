package edu.bu.reptrack.domain.workout

import edu.bu.reptrack.domain.profile.PlanType

/** An extra workout the user can add to their own. Exercises are plain names, like the built-in workouts. */
data class SuggestedRoutine(
    val id: String,
    val name: String,
    val exercises: List<String>,
)

/**
 * Workouts to pick from, beyond the two each starter plan comes with. Each plan has its own ideas,
 * so they fit what the person chose: a muscle-building gym plan gets push, pull and legs, a home plan
 * gets bodyweight ones. They are only names: the workout screen looks each one up in the exercise
 * catalog the phone has (see CatalogMatch), so it does not matter which exercises a phone has saved.
 * A name the catalog does not have still works, it just shows without muscles and a page.
 */
object SuggestedRoutines {

    private val byPlan: Map<PlanType, List<SuggestedRoutine>> = mapOf(
        PlanType.UPPER_LOWER to listOf(
            SuggestedRoutine("push", "Push", listOf("Bench press", "Overhead press", "Incline dumbbell press", "Lateral raise", "Triceps pushdown")),
            SuggestedRoutine("pull", "Pull", listOf("Barbell row", "Lat pulldown", "Seated cable row", "Face pull", "Biceps curl")),
            SuggestedRoutine("legs", "Legs", listOf("Squat", "Romanian deadlift", "Leg press", "Leg curl", "Calf raise")),
            SuggestedRoutine("arms_shoulders", "Arms and shoulders", listOf("Overhead press", "Lateral raise", "Biceps curl", "Triceps pushdown", "Hammer curl")),
            SuggestedRoutine("core", "Core", listOf("Plank", "Hanging leg raise", "Cable crunch", "Russian twist")),
        ),
        PlanType.FULL_BODY to listOf(
            SuggestedRoutine("full_body_c", "Full body C", listOf("Goblet squat", "Dumbbell bench press", "Seated cable row", "Overhead press", "Plank")),
            SuggestedRoutine("gym_circuit", "Gym circuit", listOf("Kettlebell swing", "Goblet squat", "Push-up", "Dumbbell row", "Mountain climber")),
            SuggestedRoutine("legs_core", "Legs and core", listOf("Leg press", "Romanian deadlift", "Walking lunge", "Calf raise", "Plank")),
            SuggestedRoutine("upper_light", "Upper body", listOf("Dumbbell bench press", "Lat pulldown", "Lateral raise", "Biceps curl", "Triceps pushdown")),
        ),
        PlanType.BODYWEIGHT_STRENGTH to listOf(
            SuggestedRoutine("home_push", "Push at home", listOf("Push-up", "Pike push-up", "Chair dip", "Plank")),
            SuggestedRoutine("home_legs", "Legs at home", listOf("Bodyweight squat", "Reverse lunge", "Glute bridge", "Calf raise")),
            SuggestedRoutine("home_pull", "Pull at home", listOf("Table row", "Superman", "Single-leg glute bridge", "Side plank")),
            SuggestedRoutine("home_core", "Core at home", listOf("Plank", "Mountain climber", "Hollow hold", "Side plank", "Superman")),
        ),
        PlanType.BODYWEIGHT_FULL_BODY to listOf(
            SuggestedRoutine("home_full", "Full body at home", listOf("Push-up", "Bodyweight squat", "Table row", "Glute bridge", "Plank")),
            SuggestedRoutine("home_cardio", "Home cardio circuit", listOf("Jumping jack", "High knees", "Bodyweight squat", "Burpee", "Mountain climber")),
            SuggestedRoutine("home_legs", "Legs at home", listOf("Bodyweight squat", "Reverse lunge", "Glute bridge", "Calf raise")),
            SuggestedRoutine("home_core", "Core at home", listOf("Plank", "Mountain climber", "Hollow hold", "Side plank", "Superman")),
        ),
    )

    /** The ideas that fit a plan. */
    fun forPlan(type: PlanType): List<SuggestedRoutine> = byPlan.getValue(type)

    fun find(id: String): SuggestedRoutine? = byPlan.values.flatten().firstOrNull { it.id == id }
}
