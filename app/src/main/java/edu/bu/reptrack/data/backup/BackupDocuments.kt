package edu.bu.reptrack.data.backup

import edu.bu.reptrack.domain.backup.BackupPlan
import edu.bu.reptrack.domain.backup.BackupRoutine
import edu.bu.reptrack.domain.backup.BackupRun
import edu.bu.reptrack.domain.backup.BackupSet
import edu.bu.reptrack.domain.backup.BackupWeight
import edu.bu.reptrack.domain.backup.BackupWorkout
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.Gender
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile

/**
 * How backed up items look in Firestore: plain maps of strings, numbers and lists.
 * Reading is forgiving: a document that is missing a field is skipped, not a crash, so one bad
 * document never blocks a restore. Firestore gives whole numbers back as Long and decimals as Double.
 */
internal object BackupDocuments {
    const val WORKOUTS = "workouts"
    const val RUNS = "runs"
    const val WEIGHTS = "weights"
    const val PROFILE = "profile"
    const val PROFILE_ID = "main"
    const val PLAN = "plan"
    const val PLAN_ID = "main"

    fun plan(p: BackupPlan): Map<String, Any?> = mapOf(
        "routines" to p.routines.map { r ->
            mapOf(
                "id" to r.id,
                "name" to r.name,
                "exercises" to r.exercises,
                "targets" to r.targets.map { (exercise, kg) -> mapOf("exercise" to exercise, "kg" to kg.toDouble()) },
            )
        },
        "edits" to p.edits.map { (routineId, exercises) -> mapOf("routineId" to routineId, "exercises" to exercises) },
        "targets" to p.targets.flatMap { (routineId, byExercise) ->
            byExercise.map { (exercise, kg) -> mapOf("routineId" to routineId, "exercise" to exercise, "kg" to kg.toDouble()) }
        },
        "trainingDays" to p.trainingDays.sorted(),
        "schedule" to p.schedule.map { (day, routineId) -> mapOf("day" to day, "routineId" to routineId) },
    )

    fun toPlan(d: Map<String, Any?>): BackupPlan {
        val routines = d.maps("routines").mapNotNull { r ->
            BackupRoutine(
                id = r["id"] as? String ?: return@mapNotNull null,
                name = r["name"] as? String ?: return@mapNotNull null,
                exercises = r.strings("exercises"),
                targets = r.maps("targets").mapNotNull { t ->
                    (t["exercise"] as? String ?: return@mapNotNull null) to ((t["kg"] as? Number)?.toFloat() ?: return@mapNotNull null)
                }.toMap(),
            )
        }
        val edits = d.maps("edits").mapNotNull { e ->
            (e["routineId"] as? String ?: return@mapNotNull null) to e.strings("exercises")
        }.toMap()
        val targets = d.maps("targets")
            .mapNotNull { t ->
                val routineId = t["routineId"] as? String ?: return@mapNotNull null
                val exercise = t["exercise"] as? String ?: return@mapNotNull null
                val kg = (t["kg"] as? Number)?.toFloat() ?: return@mapNotNull null
                Triple(routineId, exercise, kg)
            }
            .groupBy({ it.first }, { it.second to it.third })
            .mapValues { (_, pairs) -> pairs.toMap() }
        val days = (d["trainingDays"] as? List<*>).orEmpty().mapNotNull { (it as? Number)?.toInt() }.filter { it in 1..7 }.toSet()
        val schedule = d.maps("schedule").mapNotNull { s ->
            val day = (s["day"] as? Number)?.toInt()?.takeIf { it in 1..7 } ?: return@mapNotNull null
            day to (s["routineId"] as? String ?: return@mapNotNull null)
        }.toMap()
        return BackupPlan(routines, edits, targets, days, schedule)
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.maps(key: String): List<Map<String, Any?>> =
        (this[key] as? List<*>).orEmpty().mapNotNull { it as? Map<String, Any?> }

    private fun Map<String, Any?>.strings(key: String): List<String> =
        (this[key] as? List<*>).orEmpty().mapNotNull { it as? String }

    fun workoutId(workout: BackupWorkout) = workout.startedAt.toString()

    fun runId(run: BackupRun) = run.startedAt.toString()

    fun weightId(weight: BackupWeight) = weight.loggedAt.toString()

    fun workout(w: BackupWorkout): Map<String, Any?> = mapOf(
        "routineId" to w.routineId,
        "name" to w.name,
        "startedAt" to w.startedAt,
        "finishedAt" to w.finishedAt,
        "sets" to w.sets.map {
            mapOf(
                "exerciseName" to it.exerciseName,
                "setNumber" to it.setNumber,
                "weightKg" to it.weightKg.toDouble(),
                "reps" to it.reps,
                "loggedAt" to it.loggedAt,
            )
        },
    )

    fun run(r: BackupRun): Map<String, Any?> = mapOf(
        "startedAt" to r.startedAt,
        "finishedAt" to r.finishedAt,
        "distanceM" to r.distanceM,
        "durationMs" to r.durationMs,
        "calories" to r.calories,
        // A few kilobytes even for a long run: the polyline is the compact form the phone keeps too.
        "route" to r.route,
    )

    fun weight(w: BackupWeight): Map<String, Any?> = mapOf("loggedAt" to w.loggedAt, "weightKg" to w.weightKg.toDouble())

    fun profile(p: UserProfile): Map<String, Any?> = mapOf(
        "heightCm" to p.heightCm.toDouble(),
        "weightKg" to p.weightKg.toDouble(),
        "goalWeightKg" to p.goalWeightKg.toDouble(),
        "goal" to p.goal.name,
        "place" to p.place.name,
        "gender" to p.gender?.name,
        "weeklyMinutesGoal" to p.weeklyMinutesGoal,
        "weeklyDistanceGoalM" to p.weeklyDistanceGoalM,
    )

    fun toWorkout(d: Map<String, Any?>): BackupWorkout? {
        val startedAt = d.long("startedAt") ?: return null
        val finishedAt = d.long("finishedAt") ?: return null
        val name = d["name"] as? String ?: return null
        val rawSets = d["sets"] as? List<*> ?: emptyList<Any?>()
        val sets = rawSets.mapNotNull { raw ->
            @Suppress("UNCHECKED_CAST")
            val s = raw as? Map<String, Any?> ?: return@mapNotNull null
            BackupSet(
                exerciseName = s["exerciseName"] as? String ?: return@mapNotNull null,
                setNumber = s.long("setNumber")?.toInt() ?: return@mapNotNull null,
                weightKg = s.double("weightKg")?.toFloat() ?: return@mapNotNull null,
                reps = s.long("reps")?.toInt() ?: return@mapNotNull null,
                loggedAt = s.long("loggedAt") ?: return@mapNotNull null,
            )
        }
        return BackupWorkout(d["routineId"] as? String, name, startedAt, finishedAt, sets)
    }

    fun toRun(d: Map<String, Any?>): BackupRun? {
        return BackupRun(
            startedAt = d.long("startedAt") ?: return null,
            finishedAt = d.long("finishedAt") ?: return null,
            distanceM = d.double("distanceM") ?: return null,
            durationMs = d.long("durationMs") ?: return null,
            calories = d.long("calories")?.toInt() ?: return null,
            // Older backups have no route: the run comes back without its map.
            route = (d["route"] as? String)?.takeIf { it.isNotEmpty() },
        )
    }

    fun toWeight(d: Map<String, Any?>): BackupWeight? {
        return BackupWeight(
            loggedAt = d.long("loggedAt") ?: return null,
            weightKg = d.double("weightKg")?.toFloat() ?: return null,
        )
    }

    fun toProfile(d: Map<String, Any?>): UserProfile? {
        return UserProfile(
            heightCm = d.double("heightCm")?.toFloat() ?: return null,
            weightKg = d.double("weightKg")?.toFloat() ?: return null,
            goalWeightKg = d.double("goalWeightKg")?.toFloat() ?: return null,
            goal = enumOrNull<FitnessGoal>(d["goal"]) ?: return null,
            place = enumOrNull<TrainingPlace>(d["place"]) ?: return null,
            // Older backups have no gender.
            gender = enumOrNull<Gender>(d["gender"]),
            // Older backups have no weekly goals: the defaults apply.
            weeklyMinutesGoal = d.long("weeklyMinutesGoal")?.toInt(),
            weeklyDistanceGoalM = d.double("weeklyDistanceGoalM"),
        )
    }

    private fun Map<String, Any?>.long(key: String): Long? = (this[key] as? Number)?.toLong()

    private fun Map<String, Any?>.double(key: String): Double? = (this[key] as? Number)?.toDouble()

    private inline fun <reified E : Enum<E>> enumOrNull(value: Any?): E? =
        enumValues<E>().firstOrNull { it.name == value }
}
