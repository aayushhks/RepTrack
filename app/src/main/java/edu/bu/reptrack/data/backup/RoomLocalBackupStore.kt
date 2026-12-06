package edu.bu.reptrack.data.backup

import edu.bu.reptrack.data.plan.NewRoutine
import edu.bu.reptrack.data.plan.PlanRepository
import edu.bu.reptrack.data.profile.ProfileRepository
import edu.bu.reptrack.data.run.RunEntity
import edu.bu.reptrack.data.weight.WeightEntity
import edu.bu.reptrack.data.workout.WorkoutSessionEntity
import edu.bu.reptrack.data.workout.WorkoutSetEntity
import edu.bu.reptrack.domain.backup.BackupCounts
import edu.bu.reptrack.domain.backup.BackupPlan
import edu.bu.reptrack.domain.backup.BackupRoutine
import edu.bu.reptrack.domain.backup.BackupRun
import edu.bu.reptrack.domain.backup.BackupSet
import edu.bu.reptrack.domain.backup.BackupSnapshot
import edu.bu.reptrack.domain.backup.BackupWeight
import edu.bu.reptrack.domain.backup.BackupWorkout
import java.time.DayOfWeek
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/** [LocalBackupStore] on top of Room (workouts, runs with their routes, weigh-ins), DataStore (the profile) and the plan. */
class RoomLocalBackupStore(
    private val dao: BackupDao,
    private val profileRepository: ProfileRepository,
    private val planRepository: PlanRepository,
) : LocalBackupStore {

    override suspend fun read(): BackupSnapshot {
        val setsBySession = dao.setsOfFinishedSessions().groupBy { it.sessionId }
        val routeByRun = dao.routes().associate { it.runId to it.polyline }
        return BackupSnapshot(
            workouts = dao.finishedSessions().mapNotNull { session ->
                val finishedAt = session.finishedAt ?: return@mapNotNull null
                BackupWorkout(
                    routineId = session.routineId,
                    name = session.name,
                    startedAt = session.startedAt,
                    finishedAt = finishedAt,
                    sets = setsBySession[session.id].orEmpty().map {
                        BackupSet(it.exerciseName, it.setNumber, it.weightKg, it.reps, it.loggedAt)
                    },
                )
            },
            runs = dao.runs().map {
                BackupRun(it.startedAt, it.finishedAt, it.distanceM, it.durationMs, it.calories, routeByRun[it.id])
            },
            weights = dao.weights().map { BackupWeight(it.loggedAt, it.weightKg) },
            profile = profileRepository.profile.first(),
            plan = readPlan(),
        )
    }

    override suspend fun clear() {
        dao.clearAccountData()
        profileRepository.clearProfile()
    }

    override suspend fun merge(snapshot: BackupSnapshot): BackupCounts {
        val workouts = snapshot.workouts.count { w ->
            dao.restoreWorkout(
                WorkoutSessionEntity(
                    routineId = w.routineId,
                    name = w.name,
                    startedAt = w.startedAt,
                    finishedAt = w.finishedAt,
                ),
                w.sets.map {
                    WorkoutSetEntity(
                        sessionId = 0,
                        exerciseName = it.exerciseName,
                        setNumber = it.setNumber,
                        weightKg = it.weightKg,
                        reps = it.reps,
                        loggedAt = it.loggedAt,
                    )
                },
            )
        }
        val runs = snapshot.runs.count {
            dao.restoreRun(RunEntity(0, it.startedAt, it.finishedAt, it.distanceM, it.durationMs, it.calories), it.route)
        }
        val weights = snapshot.weights.count { dao.restoreWeight(WeightEntity(0, it.loggedAt, it.weightKg)) }

        // The profile on the phone wins: a restore only fills it in when the phone has none.
        val restoredProfile = snapshot.profile != null && profileRepository.profile.first() == null
        if (restoredProfile) profileRepository.saveProfile(snapshot.profile!!)

        // Same for the plan: it is only restored on a phone whose plan was never touched.
        val restoredPlan = !snapshot.plan.isEmpty && readPlan().isEmpty
        if (restoredPlan) restorePlan(snapshot.plan)

        return BackupCounts(workouts, runs, weights, restoredProfile, restoredPlan)
    }

    override fun changes(): Flow<Unit> = combine(
        dao.observeFinishedSessionCount(),
        dao.observeRunCount(),
        dao.observeWeightCount(),
        profileRepository.profile.distinctUntilChanged(),
        combine(
            planRepository.observeCustomPlan(),
            planRepository.observeRoutineEdits(),
            planRepository.observeTargetWeights(),
            planRepository.observeTrainingDays(),
        ) { _, _, _, _ -> }.distinctUntilChanged(),
    ) { _, _, _, _, _ -> }

    private suspend fun readPlan(): BackupPlan {
        val custom = planRepository.observeCustomPlan().first()
        val edits = planRepository.observeRoutineEdits().first()
        val targets = planRepository.observeTargetWeights().first()
        val days = planRepository.observeTrainingDays().first()
        val customIds = custom.routines.map { it.id }.toSet()
        return BackupPlan(
            routines = custom.routines.map { BackupRoutine(it.id, it.name, it.exercises, targets[it.id].orEmpty()) },
            // The exercises of the user's own routines are saved with the routines, not as edits.
            edits = edits.filterKeys { it !in customIds },
            targets = targets.filterKeys { it !in customIds },
            trainingDays = days.map { it.value }.toSet(),
            schedule = custom.schedule.map { (day, id) -> day.value to id }.toMap(),
        )
    }

    private suspend fun restorePlan(plan: BackupPlan) {
        if (plan.routines.isNotEmpty()) {
            val position = plan.routines.withIndex().associate { (index, routine) -> routine.id to index }
            // The routines keep their ids, so the workouts done with them still match.
            planRepository.startCustomPlan(
                routines = plan.routines.map { NewRoutine(it.name, it.exercises, it.targets, it.id) },
                schedule = plan.schedule.mapNotNull { (day, id) -> position[id]?.let { DayOfWeek.of(day) to it } }.toMap(),
            )
        }
        plan.edits.forEach { (routineId, exercises) -> planRepository.setRoutineExercises(routineId, exercises) }
        plan.targets.forEach { (routineId, byExercise) ->
            byExercise.forEach { (exercise, kg) -> planRepository.setTargetWeight(routineId, exercise, kg) }
        }
        if (plan.trainingDays.isNotEmpty()) planRepository.setTrainingDays(plan.trainingDays.map(DayOfWeek::of).toSet())
    }
}
