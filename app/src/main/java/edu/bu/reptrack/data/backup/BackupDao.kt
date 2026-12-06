package edu.bu.reptrack.data.backup

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import edu.bu.reptrack.data.run.RunEntity
import edu.bu.reptrack.data.run.RunRouteEntity
import edu.bu.reptrack.data.weight.WeightEntity
import edu.bu.reptrack.data.workout.WorkoutSessionEntity
import edu.bu.reptrack.data.workout.WorkoutSetEntity
import kotlinx.coroutines.flow.Flow

/**
 * Reads everything that is backed up in one go, and puts back what is missing.
 * A workout, run or weigh-in counts as already there when one with the same start (or log) time exists.
 */
@Dao
abstract class BackupDao {

    @Query("SELECT * FROM workout_sessions WHERE finished_at IS NOT NULL ORDER BY started_at ASC")
    abstract suspend fun finishedSessions(): List<WorkoutSessionEntity>

    @Query(
        "SELECT * FROM workout_sets WHERE session_id IN " +
            "(SELECT id FROM workout_sessions WHERE finished_at IS NOT NULL) " +
            "ORDER BY session_id ASC, logged_at ASC, id ASC",
    )
    abstract suspend fun setsOfFinishedSessions(): List<WorkoutSetEntity>

    @Query("SELECT * FROM runs ORDER BY started_at ASC")
    abstract suspend fun runs(): List<RunEntity>

    /** Every route, so a backup can put each run's map with it. */
    @Query("SELECT * FROM run_routes")
    abstract suspend fun routes(): List<RunRouteEntity>

    @Query("SELECT * FROM weights ORDER BY logged_at ASC, id ASC")
    abstract suspend fun weights(): List<WeightEntity>

    // Live counts: they change whenever a workout is finished, a run is saved or a weight is added or removed.
    @Query("SELECT COUNT(*) FROM workout_sessions WHERE finished_at IS NOT NULL")
    abstract fun observeFinishedSessionCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM runs")
    abstract fun observeRunCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM weights")
    abstract fun observeWeightCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM workout_sessions WHERE started_at = :startedAt")
    abstract suspend fun countSessionsStartedAt(startedAt: Long): Int

    @Query("SELECT COUNT(*) FROM runs WHERE started_at = :startedAt")
    abstract suspend fun countRunsStartedAt(startedAt: Long): Int

    @Query("SELECT COUNT(*) FROM weights WHERE logged_at = :loggedAt")
    abstract suspend fun countWeightsLoggedAt(loggedAt: Long): Int

    @Insert
    abstract suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Insert
    abstract suspend fun insertSets(sets: List<WorkoutSetEntity>)

    @Insert
    abstract suspend fun insertRun(run: RunEntity): Long

    @Insert
    abstract suspend fun insertRoute(route: RunRouteEntity)

    @Insert
    abstract suspend fun insertWeight(weight: WeightEntity): Long

    /** Saves the workout and its sets together, or nothing. Returns false when it was already there. */
    @Transaction
    open suspend fun restoreWorkout(session: WorkoutSessionEntity, sets: List<WorkoutSetEntity>): Boolean {
        if (countSessionsStartedAt(session.startedAt) > 0) return false
        val id = insertSession(session.copy(id = 0))
        insertSets(sets.map { it.copy(id = 0, sessionId = id) })
        return true
    }

    /** Saves the run and its route together, or nothing. [polyline] is null for a run with no route. */
    @Transaction
    open suspend fun restoreRun(run: RunEntity, polyline: String?): Boolean {
        if (countRunsStartedAt(run.startedAt) > 0) return false
        val id = insertRun(run.copy(id = 0))
        if (!polyline.isNullOrEmpty()) insertRoute(RunRouteEntity(runId = id, polyline = polyline))
        return true
    }

    @Transaction
    open suspend fun restoreWeight(weight: WeightEntity): Boolean {
        if (countWeightsLoggedAt(weight.loggedAt) > 0) return false
        insertWeight(weight.copy(id = 0))
        return true
    }

    // ---- Clearing the phone when its account signs out ----

    @Query("DELETE FROM workout_sets")
    abstract suspend fun deleteAllSets()

    @Query("DELETE FROM workout_sessions")
    abstract suspend fun deleteAllSessions()

    @Query("DELETE FROM run_routes")
    abstract suspend fun deleteAllRoutes()

    @Query("DELETE FROM runs")
    abstract suspend fun deleteAllRuns()

    @Query("DELETE FROM weights")
    abstract suspend fun deleteAllWeights()

    @Query("DELETE FROM routine_targets")
    abstract suspend fun deleteAllTargets()

    @Query("DELETE FROM plan_schedule")
    abstract suspend fun deleteSchedule()

    @Query("DELETE FROM routine_exercises")
    abstract suspend fun deleteAllRoutineEdits()

    @Query("DELETE FROM training_days")
    abstract suspend fun deleteTrainingDays()

    @Query("DELETE FROM custom_routines")
    abstract suspend fun deleteAllCustomRoutines()

    /**
     * Deletes everything that belongs to the account: workouts (finished or not), runs and their
     * routes, weigh-ins and the plan, all or nothing. The exercise catalog stays: it is the same for everyone.
     */
    @Transaction
    open suspend fun clearAccountData() {
        deleteAllSets()
        deleteAllSessions()
        deleteAllRoutes()
        deleteAllRuns()
        deleteAllWeights()
        deleteAllTargets()
        deleteSchedule()
        deleteAllRoutineEdits()
        deleteTrainingDays()
        deleteAllCustomRoutines()
    }
}
