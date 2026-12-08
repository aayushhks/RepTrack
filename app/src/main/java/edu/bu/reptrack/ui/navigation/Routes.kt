package edu.bu.reptrack.ui.navigation

import java.net.URLEncoder

/** Routes that are not bottom-bar tabs. */
object Routes {
    const val SIGN_IN = "sign_in"
    const val GOAL_SETUP = "goal_setup"

    /** The same form as [GOAL_SETUP], opened from Profile with the saved stats filled in. */
    const val EDIT_STATS = "edit_stats"

    // Screens inside the Workouts tab. The tab itself is a nested graph, so it keeps
    // its own back stack: Workouts home, then a workout session on top.
    const val WORKOUTS_HOME = "workouts_home"
    const val ARG_ROUTINE_ID = "routineId"

    /**
     * A workout. [ARG_RESUME_ID] and [ARG_STARTED_AT] are set only to pick up a workout that was
     * left unfinished: its saved session and when it began, so the timer carries on from there.
     */
    const val ARG_RESUME_ID = "resumeId"
    const val ARG_STARTED_AT = "startedAt"
    const val WORKOUT_SESSION =
        "workout_session/{$ARG_ROUTINE_ID}?$ARG_RESUME_ID={$ARG_RESUME_ID}&$ARG_STARTED_AT={$ARG_STARTED_AT}"

    fun workoutSession(routineId: String) = "workout_session/$routineId"

    /** Picks up an unfinished workout. A free workout has no routine, so it opens as [FREE_WORKOUT]. */
    fun resumeWorkout(routineId: String?, sessionId: Long, startedAt: Long) =
        "workout_session/${routineId ?: FREE_WORKOUT}?$ARG_RESUME_ID=$sessionId&$ARG_STARTED_AT=$startedAt"

    /** The id of a workout that starts with no exercises: the user adds them as they go. */
    const val FREE_WORKOUT = "free"

    /** The exercise picker opened from inside a workout. It hands the pick back through [KEY_PICKED_EXERCISE]. */
    const val SESSION_PICK = "session_pick"
    const val KEY_PICKED_EXERCISE = "picked_exercise"

    /** The walk or run screen, also inside the Workouts tab. */
    const val RUN = "run"

    // The week plan and routines, also inside the Workouts tab: the week, a routine with its
    // exercises, the catalog to add or swap one, and one exercise's catalog page.
    const val ARG_PLACE = "place"
    const val WEEK_PLAN = "week_plan/{$ARG_PLACE}"
    const val ROUTINE = "routine/{$ARG_ROUTINE_ID}"
    const val ARG_REPLACE_INDEX = "replace"
    const val ROUTINE_PICK = "routine_pick/{$ARG_ROUTINE_ID}?$ARG_REPLACE_INDEX={$ARG_REPLACE_INDEX}"

    fun weekPlan(place: String) = "week_plan/$place"

    fun routine(routineId: String) = "routine/$routineId"

    /** [replaceIndex] is the exercise to swap, or -1 to add a new one. */
    fun routinePick(routineId: String, replaceIndex: Int = -1) = "routine_pick/$routineId?$ARG_REPLACE_INDEX=$replaceIndex"

    // Screens inside the Progress tab, also a nested graph: the history, then a saved run on
    // its map, then the picture to share it as a story.
    const val PROGRESS_HOME = "progress_home"
    const val ARG_RUN_ID = "runId"
    const val RUN_DETAIL = "run_detail/{$ARG_RUN_ID}"
    const val RUN_STORY = "run_story/{$ARG_RUN_ID}"

    // A finished workout from the history, in the same graph: what was done, exercise by exercise.
    const val ARG_WORKOUT_ID = "workoutId"
    const val WORKOUT_DETAIL = "workout_detail/{$ARG_WORKOUT_ID}"

    fun workoutDetail(workoutId: Long) = "workout_detail/$workoutId"

    fun runDetail(runId: Long) = "run_detail/$runId"

    fun runStory(runId: Long) = "run_story/$runId"

    // Screens inside the Exercises tab, also a nested graph: the list, then one exercise on top.
    const val EXERCISES_HOME = "exercises_home"
    const val ARG_EXERCISE_ID = "exerciseId"
    const val EXERCISE_DETAIL = "exercise_detail/{$ARG_EXERCISE_ID}"

    fun exerciseDetail(exerciseId: Int) = "exercise_detail/$exerciseId"

    /** How to do an exercise, by its name: photos and steps. Opened from a routine or a workout. */
    const val ARG_EXERCISE_NAME = "exerciseName"
    const val HOW_TO = "how_to/{$ARG_EXERCISE_NAME}"

    /** Names can hold spaces and slashes, so they are encoded; Navigation decodes them again. */
    fun howTo(exerciseName: String) = "how_to/" + encode(exerciseName)

    /**
     * The catalog, to swap an exercise during a workout. [ARG_ORIGINAL] is the routine's own
     * exercise in that place, which differs when it was already swapped earlier in the workout.
     * The picked exercise goes back to the workout under [RESULT_SWAP], as a list of two names:
     * the one swapped out, then the new one.
     */
    const val ARG_ORIGINAL = "original"
    const val SWAP_PICK = "swap_pick/{$ARG_ROUTINE_ID}/{$ARG_EXERCISE_NAME}?$ARG_ORIGINAL={$ARG_ORIGINAL}"
    const val RESULT_SWAP = "swap_result"

    fun swapPick(routineId: String, exerciseName: String, original: String = exerciseName) =
        "swap_pick/$routineId/" + encode(exerciseName) + "?$ARG_ORIGINAL=" + encode(original)

    private fun encode(name: String) = URLEncoder.encode(name, "UTF-8").replace("+", "%20")
}
