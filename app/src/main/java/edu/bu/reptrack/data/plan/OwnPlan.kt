package edu.bu.reptrack.data.plan

import edu.bu.reptrack.domain.workout.CustomPlan
import edu.bu.reptrack.domain.workout.WorkoutTemplate
import java.time.DayOfWeek
import kotlinx.coroutines.flow.first

/**
 * Makes the suggested plan the user's own: the same [routines] on the same [days], with the weights
 * planned for them. [extra] is a routine to add after them, on no day yet. Returns the new ids in
 * order, so the last one is [extra]'s when there is one.
 */
suspend fun PlanRepository.startFromSuggested(
    routines: List<WorkoutTemplate>,
    days: Set<DayOfWeek>,
    extra: NewRoutine? = null,
): List<String> {
    val planned = observeTargetWeights().first()
    val copies = routines.map { NewRoutine(it.name, it.exercises, planned[it.id].orEmpty()) }
    return startCustomPlan(copies + listOfNotNull(extra), CustomPlan.rotation(copies.size, days))
}

/**
 * Adds [routine] to the user's own plan and returns its id. On the suggested plan, the plan first
 * becomes the user's own, unchanged, so adding a routine never throws the suggested ones away.
 */
suspend fun PlanRepository.addToOwnPlan(
    routine: NewRoutine,
    isOwnPlan: Boolean,
    suggested: List<WorkoutTemplate>,
    days: Set<DayOfWeek>,
): String =
    if (isOwnPlan) addRoutine(routine) else startFromSuggested(suggested, days, extra = routine).last()
