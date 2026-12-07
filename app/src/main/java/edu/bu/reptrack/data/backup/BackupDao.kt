package edu.bu.reptrack.data.backup

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import edu.bu.reptrack.data.run.RunEntity
import edu.bu.reptrack.data.run.RunRouteEntity
import edu.bu.reptrack.data.run.RunWithRoute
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

    @Transaction
    @Query("SELECT * FROM runs ORDER BY started_at ASC")
    abstract suspend fun runsWithRoutes(): List<RunWithRoute>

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

    @Transaction
    open suspend fun restoreRun(run: RunEntity, polyline: String?): Boolean {
        if (countRunsStartedAt(run.startedAt) > 0) return false
        val id = insertRun(run.copy(id = 0))
        if (polyline != null) insertRoute(RunRouteEntity(runId = id, polyline = polyline))
        return true
    }

    @Transaction
    open suspend fun restoreWeight(weight: WeightEntity): Boolean {
        if (countWeightsLoggedAt(weight.loggedAt) > 0) return false
        insertWeight(weight.copy(id = 0))
        return true
    }

    // Deleting a workout or a run also deletes its sets or route (ON DELETE CASCADE).
    @Query("DELETE FROM workout_sessions")
    abstract suspend fun deleteWorkouts()

    @Query("DELETE FROM runs")
    abstract suspend fun deleteRuns()

    @Query("DELETE FROM weights")
    abstract suspend fun deleteWeights()

    @Query("DELETE FROM routine_exercises")
    abstract suspend fun deleteRoutineExercises()

    @Query("DELETE FROM training_days")
    abstract suspend fun deleteTrainingDays()

    @Query("DELETE FROM custom_routines")
    abstract suspend fun deleteCustomRoutines()

    @Query("DELETE FROM plan_schedule")
    abstract suspend fun deletePlanSchedule()

    @Query("DELETE FROM routine_targets")
    abstract suspend fun deleteRoutineTargets()

    /** Removes everything a person made: workouts, runs with their routes, weigh-ins and the plan. */
    @Transaction
    open suspend fun deleteAllUserData() {
        deleteWorkouts()
        deleteRuns()
        deleteWeights()
        deleteRoutineExercises()
        deleteTrainingDays()
        deleteCustomRoutines()
        deletePlanSchedule()
        deleteRoutineTargets()
    }
}
