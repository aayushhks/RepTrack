package edu.bu.reptrack.data.workout

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** One history row: a session plus its totals, worked out by the database. */
data class SessionSummaryRow(
    @Embedded val session: WorkoutSessionEntity,
    @ColumnInfo(name = "exercise_count") val exerciseCount: Int,
    @ColumnInfo(name = "set_count") val setCount: Int,
    @ColumnInfo(name = "total_volume_kg") val totalVolumeKg: Double,
)

/** One set of a finished workout, with when that workout finished: what "last time" is built from. */
data class FinishedSetRow(
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "finished_at") val finishedAt: Long,
    @ColumnInfo(name = "exercise_name") val exerciseName: String,
    @ColumnInfo(name = "set_number") val setNumber: Int,
    @ColumnInfo(name = "weight_kg") val weightKg: Float,
    val reps: Int,
)

/** A workout that was never finished, with how many sets it has and when the last one was logged. */
data class UnfinishedSessionRow(
    @Embedded val session: WorkoutSessionEntity,
    @ColumnInfo(name = "set_count") val setCount: Int,
    @ColumnInfo(name = "last_set_at") val lastSetAt: Long,
)

/**
 * Raw database access. It is an abstract class, not an interface, so the multi-step
 * operations can be @Transaction functions: they either fully happen or not at all.
 */
@Dao
abstract class WorkoutDao {

    // ---- Sessions ----

    @Insert
    abstract suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId")
    abstract fun observeSession(sessionId: Long): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE id = :sessionId")
    abstract suspend fun getSession(sessionId: Long): WorkoutSessionEntity?

    @Query("UPDATE workout_sessions SET finished_at = :finishedAt WHERE id = :sessionId")
    abstract suspend fun markFinished(sessionId: Long, finishedAt: Long)

    @Query("DELETE FROM workout_sessions WHERE id = :sessionId")
    abstract suspend fun deleteSession(sessionId: Long)

    @Query("SELECT * FROM workout_sessions WHERE finished_at IS NULL")
    abstract suspend fun unfinishedSessions(): List<WorkoutSessionEntity>

    /**
     * Unfinished sessions that have sets, the one with the latest set first. A session with no
     * sets is left out: there is nothing in it to pick up again.
     */
    @Query(
        "SELECT s.id, s.routine_id, s.name, s.started_at, s.finished_at, " +
            "COUNT(t.id) AS set_count, MAX(t.logged_at) AS last_set_at " +
            "FROM workout_sessions s " +
            "JOIN workout_sets t ON t.session_id = s.id " +
            "WHERE s.finished_at IS NULL " +
            "GROUP BY s.id " +
            "ORDER BY last_set_at DESC, s.id DESC",
    )
    abstract fun observeUnfinished(): Flow<List<UnfinishedSessionRow>>

    // ---- Sets ----

    @Insert
    abstract suspend fun insertSet(set: WorkoutSetEntity): Long

    @Query("SELECT * FROM workout_sets WHERE session_id = :sessionId ORDER BY logged_at ASC, id ASC")
    abstract fun observeSets(sessionId: Long): Flow<List<WorkoutSetEntity>>

    @Query("SELECT * FROM workout_sets WHERE id = :setId")
    abstract suspend fun getSet(setId: Long): WorkoutSetEntity?

    @Query("SELECT COUNT(*) FROM workout_sets WHERE session_id = :sessionId")
    abstract suspend fun countSetsInSession(sessionId: Long): Int

    @Query("SELECT MAX(logged_at) FROM workout_sets WHERE session_id = :sessionId")
    abstract suspend fun lastSetAt(sessionId: Long): Long?

    @Query("SELECT COUNT(*) FROM workout_sets WHERE session_id = :sessionId AND exercise_name = :exerciseName")
    abstract suspend fun countSetsOfExercise(sessionId: Long, exerciseName: String): Int

    @Query(
        "SELECT * FROM workout_sets WHERE session_id = :sessionId AND exercise_name = :exerciseName " +
            "ORDER BY set_number ASC, id ASC",
    )
    abstract suspend fun getSetsOfExercise(sessionId: Long, exerciseName: String): List<WorkoutSetEntity>

    @Query("UPDATE workout_sets SET weight_kg = :weightKg, reps = :reps WHERE id = :setId")
    abstract suspend fun updateSetValues(setId: Long, weightKg: Float, reps: Int)

    @Query("UPDATE workout_sets SET set_number = :setNumber WHERE id = :setId")
    abstract suspend fun updateSetNumber(setId: Long, setNumber: Int)

    @Query("DELETE FROM workout_sets WHERE id = :setId")
    abstract suspend fun deleteSetRow(setId: Long)

    // ---- History ----

    /**
     * Finished sessions, newest first, with totals. LEFT JOIN so a session is never lost,
     * COALESCE so a session with no sets would show 0 instead of null.
     */
    @Query(
        "SELECT s.id, s.routine_id, s.name, s.started_at, s.finished_at, " +
            "COUNT(DISTINCT t.exercise_name) AS exercise_count, " +
            "COUNT(t.id) AS set_count, " +
            "COALESCE(SUM(t.weight_kg * t.reps), 0.0) AS total_volume_kg " +
            "FROM workout_sessions s " +
            "LEFT JOIN workout_sets t ON t.session_id = s.id " +
            "WHERE s.finished_at IS NOT NULL " +
            "GROUP BY s.id " +
            "ORDER BY s.finished_at DESC, s.id DESC",
    )
    abstract fun observeHistory(): Flow<List<SessionSummaryRow>>

    /** Every set of these exercises in finished workouts. [lowerNames] are lowercase, so case is ignored. */
    @Query(
        "SELECT t.session_id, s.finished_at, t.exercise_name, t.set_number, t.weight_kg, t.reps " +
            "FROM workout_sets t " +
            "JOIN workout_sessions s ON s.id = t.session_id " +
            "WHERE s.finished_at IS NOT NULL AND LOWER(t.exercise_name) IN (:lowerNames)",
    )
    abstract suspend fun finishedSetsOf(lowerNames: List<String>): List<FinishedSetRow>

    // ---- Multi-step operations (each runs as one transaction) ----

    /** setNumber = 1 + how many sets of the same exercise are already in the session. */
    @Transaction
    open suspend fun addSet(
        sessionId: Long,
        exerciseName: String,
        weightKg: Float,
        reps: Int,
        loggedAt: Long,
    ): Long {
        val setNumber = countSetsOfExercise(sessionId, exerciseName) + 1
        return insertSet(
            WorkoutSetEntity(
                sessionId = sessionId,
                exerciseName = exerciseName,
                setNumber = setNumber,
                weightKg = weightKg,
                reps = reps,
                loggedAt = loggedAt,
            ),
        )
    }

    /** Deletes the set, then renumbers the rest of that exercise in that session as 1, 2, 3. */
    @Transaction
    open suspend fun deleteSetAndRenumber(setId: Long) {
        val set = getSet(setId) ?: return
        deleteSetRow(setId)
        getSetsOfExercise(set.sessionId, set.exerciseName).forEachIndexed { index, remaining ->
            val expected = index + 1
            if (remaining.setNumber != expected) updateSetNumber(remaining.id, expected)
        }
    }

    /**
     * Starts a new session. Any workout left unfinished is saved to history first, ending at its
     * last set, so its sets are never lost and at most one workout is ever unfinished.
     */
    @Transaction
    open suspend fun startSession(session: WorkoutSessionEntity): Long {
        unfinishedSessions().forEach { saveAsItWas(it.id) }
        return insertSession(session)
    }

    /**
     * Saves an unfinished session to history as it was: it ends when its last set was logged.
     * A session with no sets is deleted instead. A finished session is left as it is.
     */
    @Transaction
    open suspend fun saveAsItWas(sessionId: Long) {
        val session = getSession(sessionId) ?: return
        if (session.finishedAt != null) return
        val lastSetAt = lastSetAt(sessionId)
        if (lastSetAt == null) {
            deleteSession(sessionId)
        } else {
            markFinished(sessionId, maxOf(lastSetAt, session.startedAt))
        }
    }

    /**
     * Finishes the session. A session with no sets is deleted instead, so empty workouts never
     * reach history. A session that is already finished keeps its original finish time.
     */
    @Transaction
    open suspend fun finishOrDiscard(sessionId: Long, finishedAt: Long) {
        val session = getSession(sessionId) ?: return
        if (session.finishedAt != null) return
        if (countSetsInSession(sessionId) == 0) {
            deleteSession(sessionId)
        } else {
            markFinished(sessionId, finishedAt)
        }
    }
}
