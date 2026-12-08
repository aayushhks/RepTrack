package edu.bu.reptrack.domain.backup

import edu.bu.reptrack.domain.profile.UserProfile

/** One logged set inside a backed up workout. */
data class BackupSet(
    val exerciseName: String,
    val setNumber: Int,
    val weightKg: Float,
    val reps: Int,
    val loggedAt: Long,
)

/** A finished workout with its sets. [startedAt] identifies it, so a restore never adds it twice. */
data class BackupWorkout(
    val routineId: String?,
    val name: String,
    val startedAt: Long,
    val finishedAt: Long,
    val sets: List<BackupSet>,
)

/** Totals of a finished run. The route is not backed up: routes never leave the phone. */
data class BackupRun(
    val startedAt: Long,
    val finishedAt: Long,
    val distanceM: Double,
    val durationMs: Long,
    val calories: Int,
    /** The path on the map, as an encoded polyline. Null for a run with no route, or from an older backup. */
    val route: String? = null,
)

data class BackupWeight(val loggedAt: Long, val weightKg: Float)

/** One of the user's own routines, with the weight planned for each of its exercises. */
data class BackupRoutine(
    val id: String,
    val name: String,
    val exercises: List<String>,
    val targets: Map<String, Float> = emptyMap(),
)

/**
 * The user's plan: their own routines in order, changes to the built-in routines, the weights
 * planned for them, the days they train, and which routine is on which day (1 = Monday to 7 = Sunday).
 */
data class BackupPlan(
    val routines: List<BackupRoutine> = emptyList(),
    /** Exercise lists the user changed on built-in routines, by routine id. */
    val edits: Map<String, List<String>> = emptyMap(),
    /** Planned weights of built-in routines: routine id, then exercise name. */
    val targets: Map<String, Map<String, Float>> = emptyMap(),
    val trainingDays: Set<Int> = emptySet(),
    val schedule: Map<Int, String> = emptyMap(),
) {
    val isEmpty: Boolean
        get() = routines.isEmpty() && edits.isEmpty() && targets.isEmpty() && trainingDays.isEmpty() && schedule.isEmpty()
}

/** Everything that is backed up, in a form that does not depend on Room or Firestore. */
data class BackupSnapshot(
    val workouts: List<BackupWorkout> = emptyList(),
    val runs: List<BackupRun> = emptyList(),
    val weights: List<BackupWeight> = emptyList(),
    val profile: UserProfile? = null,
    val plan: BackupPlan = BackupPlan(),
) {
    val isEmpty: Boolean
        get() = workouts.isEmpty() && runs.isEmpty() && weights.isEmpty() && profile == null && plan.isEmpty
}

/** How many items of each kind a backup or a restore touched. */
data class BackupCounts(
    val workouts: Int = 0,
    val runs: Int = 0,
    val weights: Int = 0,
    val profile: Boolean = false,
    val plan: Boolean = false,
) {
    val total: Int get() = workouts + runs + weights + (if (profile) 1 else 0) + (if (plan) 1 else 0)
}

fun BackupSnapshot.counts() = BackupCounts(workouts.size, runs.size, weights.size, profile != null, !plan.isEmpty)

sealed interface BackupResult {
    data class Success(val counts: BackupCounts) : BackupResult
    data object NotSignedIn : BackupResult

    /** The data on the phone belongs to a different account, so nothing was uploaded. */
    data object OtherAccount : BackupResult
    data object Failed : BackupResult
}

sealed interface RestoreResult {
    /** [added] is what was missing on the phone and got restored. */
    data class Success(val added: BackupCounts) : RestoreResult

    /** The account has no backup yet. */
    data object NothingToRestore : RestoreResult
    data object NotSignedIn : RestoreResult

    /** The data on the phone belongs to a different account, so nothing was restored. */
    data object OtherAccount : RestoreResult
    data object Failed : RestoreResult
}
