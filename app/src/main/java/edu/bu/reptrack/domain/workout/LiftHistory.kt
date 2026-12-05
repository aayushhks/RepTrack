package edu.bu.reptrack.domain.workout

/** One set from an earlier workout: what was lifted, and how many times. */
data class PastSet(val weightKg: Float, val reps: Int)

/** A set from any finished workout, with when that workout finished. Input for [LiftHistory.from]. */
data class FinishedSet(
    val sessionId: Long,
    val finishedAt: Long,
    val setNumber: Int,
    val weightKg: Float,
    val reps: Int,
)

/**
 * What the user did for one exercise before this workout: the sets of the last workout that had
 * it, when that was, and their best set ever, as an estimated one-rep max. Null fields: never done.
 */
data class LiftHistory(
    val lastAt: Long? = null,
    val lastSets: List<PastSet> = emptyList(),
    val bestE1rmKg: Float? = null,
) {
    companion object {
        /** Builds the history from every finished set of one exercise, in any order. */
        fun from(sets: List<FinishedSet>): LiftHistory {
            if (sets.isEmpty()) return LiftHistory()
            val last = sets.maxWith(compareBy<FinishedSet> { it.finishedAt }.thenBy { it.sessionId })
            val lastSets = sets.filter { it.sessionId == last.sessionId }
                .sortedBy { it.setNumber }
                .map { PastSet(it.weightKg, it.reps) }
            val best = sets.filter { it.weightKg > 0f }.maxOfOrNull { Lifts.e1rm(it.weightKg, it.reps) }
            return LiftHistory(lastAt = last.finishedAt, lastSets = lastSets, bestE1rmKg = best)
        }
    }
}

/** Sums about lifts. Plain Kotlin so it is easy to test. */
object Lifts {

    /**
     * Estimated one-rep max with the Epley formula: weight × (1 + reps / 30). It lets a set of
     * 8 be compared with a set of 5, so "best" means strongest, not just heaviest.
     */
    fun e1rm(weightKg: Float, reps: Int): Float = when {
        reps <= 0 || weightKg <= 0f -> 0f
        reps == 1 -> weightKg
        else -> weightKg * (1f + reps / 30f)
    }

    /**
     * The sets of this workout that beat everything before them: the [bestBeforeKg] from earlier
     * workouts, then each other in order. Only weighted sets count, and nothing is a record the
     * first time an exercise is done, since there is nothing to beat.
     */
    fun recordSetIds(sets: List<LoggedSet>, bestBeforeKg: Float?): Set<Long> {
        var best = bestBeforeKg ?: return emptySet()
        val records = mutableSetOf<Long>()
        sets.sortedWith(compareBy({ it.loggedAt }, { it.id })).forEach { set ->
            val score = e1rm(set.weightKg, set.reps)
            if (score > best + EPSILON) {
                records += set.id
                best = score
            }
        }
        return records
    }

    /**
     * What the next set is likely to be: the same set of the last workout (set 3 for the third
     * set), or its last set when this workout has gone past it. Null when never done before.
     */
    fun nextFromLastTime(history: LiftHistory?, setsDone: Int): PastSet? {
        val last = history?.lastSets.orEmpty()
        return last.getOrNull(setsDone) ?: last.lastOrNull()
    }

    private const val EPSILON = 0.01f
}
