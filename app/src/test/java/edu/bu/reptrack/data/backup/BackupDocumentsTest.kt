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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import edu.bu.reptrack.domain.run.PolylineCodec
import edu.bu.reptrack.domain.run.RoutePoint
import org.junit.Test

class BackupDocumentsTest {

    @Test
    fun workout_roundTripsWithItsSets() {
        val workout = BackupWorkout(
            routineId = null,
            name = "Upper body",
            startedAt = 1_000L,
            finishedAt = 2_000L,
            sets = listOf(BackupSet("Bench press", 1, 62.5f, 8, 1_500L), BackupSet("Bench press", 2, 62.5f, 7, 1_600L)),
        )

        assertEquals(workout, BackupDocuments.toWorkout(BackupDocuments.workout(workout)))
    }

    @Test
    fun plan_roundTrips_withOddExerciseNames() {
        val plan = BackupPlan(
            routines = listOf(
                BackupRoutine("custom_a", "Chest day", listOf("Bench press", "T-bar row (wide)"), mapOf("Bench press" to 62.5f, "T-bar row (wide)" to 40f)),
                BackupRoutine("custom_b", "Empty", emptyList()),
            ),
            edits = mapOf("upper" to listOf("Dips", "Pull-up")),
            targets = mapOf("upper" to mapOf("Dips" to 10f)),
            trainingDays = setOf(1, 3, 5),
            schedule = mapOf(1 to "custom_a", 3 to "custom_b"),
        )

        assertEquals(plan, BackupDocuments.toPlan(BackupDocuments.plan(plan)))
    }

    @Test
    fun aBrokenPlanDocument_losesOnlyTheBrokenParts() {
        val plan = BackupDocuments.toPlan(
            mapOf(
                "routines" to listOf(mapOf("id" to "custom_a"), mapOf("id" to "custom_b", "name" to "Legs", "exercises" to listOf("Squat"))),
                "trainingDays" to listOf(0L, 2L, 9L),
                "schedule" to listOf(mapOf("day" to 2L), mapOf("day" to 3L, "routineId" to "custom_b")),
            ),
        )

        assertEquals(listOf("Legs"), plan.routines.map { it.name })
        assertEquals(setOf(2), plan.trainingDays)
        assertEquals(mapOf(3 to "custom_b"), plan.schedule)
    }

    @Test
    fun runAndWeightAndProfile_roundTrip() {
        val run = BackupRun(3_000L, 4_000L, 5_012.5, 1_800_000L, 320)
        val weight = BackupWeight(5_000L, 81.4f)
        val profile = UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.HOME, Gender.FEMALE)

        assertEquals(run, BackupDocuments.toRun(BackupDocuments.run(run)))
        assertEquals(weight, BackupDocuments.toWeight(BackupDocuments.weight(weight)))
        assertEquals(profile, BackupDocuments.toProfile(BackupDocuments.profile(profile)))
    }

    @Test
    fun aRun_keepsItsRoute() {
        val route = PolylineCodec.encode(listOf(RoutePoint(42.35, -71.1), RoutePoint(42.351, -71.101)))
        val run = BackupRun(3_000L, 4_000L, 150.0, 60_000L, 12, route)

        val back = BackupDocuments.toRun(BackupDocuments.run(run))

        assertEquals(run, back)
        assertEquals(2, PolylineCodec.decode(back!!.route!!).size)
    }

    @Test
    fun aRunFromAnOlderBackup_withoutARoute_stillRestores() {
        val doc = BackupDocuments.run(BackupRun(3_000L, 4_000L, 150.0, 60_000L, 12)) - "route"

        assertNull(BackupDocuments.toRun(doc)!!.route)
    }

    @Test
    fun aProfile_keepsItsWeeklyGoals() {
        val profile = UserProfile(
            178f, 82f, 76f, FitnessGoal.STAY_FIT, TrainingPlace.GYM, Gender.MALE,
            weeklyMinutesGoal = 200, weeklyDistanceGoalM = 12_000.0,
        )

        assertEquals(profile, BackupDocuments.toProfile(BackupDocuments.profile(profile)))
    }

    @Test
    fun aProfileFromAnOlderBackup_withoutWeeklyGoals_usesTheDefaults() {
        val doc = BackupDocuments.profile(UserProfile(178f, 82f, 76f, FitnessGoal.STAY_FIT, TrainingPlace.GYM)) -
            "weeklyMinutesGoal" - "weeklyDistanceGoalM"

        val back = BackupDocuments.toProfile(doc)!!
        assertNull(back.weeklyMinutesGoal)
        assertNull(back.weeklyDistanceGoalM)
    }

    @Test
    fun aProfileFromAnOlderBackup_withoutGender_stillRestores() {
        val doc = BackupDocuments.profile(UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)) - "gender"

        assertEquals(null, BackupDocuments.toProfile(doc)?.gender)
    }

    @Test
    fun readingIsForgiving_aboutNumberTypes() {
        // Firestore returns whole numbers as Long and decimals as Double, whatever was written.
        val weight = BackupDocuments.toWeight(mapOf("loggedAt" to 5_000, "weightKg" to 81))

        assertEquals(BackupWeight(5_000L, 81f), weight)
    }

    @Test
    fun aDocumentMissingAField_isSkippedNotACrash() {
        assertNull(BackupDocuments.toWorkout(mapOf("name" to "Upper body", "startedAt" to 1L)))
        assertNull(BackupDocuments.toRun(mapOf("startedAt" to 1L)))
        assertNull(BackupDocuments.toProfile(mapOf("heightCm" to 170.0, "goal" to "NOT_A_GOAL")))
    }

    @Test
    fun aBadSetInsideAWorkout_isDroppedAndTheRestIsKept() {
        val doc = BackupDocuments.workout(BackupWorkout(null, "Legs", 1L, 2L, listOf(BackupSet("Squat", 1, 100f, 5, 1L)))) +
            ("sets" to listOf(mapOf("exerciseName" to "Squat"), mapOf("exerciseName" to "Lunge", "setNumber" to 1L, "weightKg" to 20.0, "reps" to 10L, "loggedAt" to 3L)))

        val workout = BackupDocuments.toWorkout(doc)!!

        assertEquals(listOf("Lunge"), workout.sets.map { it.exerciseName })
    }
}
