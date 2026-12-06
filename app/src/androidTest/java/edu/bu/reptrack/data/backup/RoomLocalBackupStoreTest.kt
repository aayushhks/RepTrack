package edu.bu.reptrack.data.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import edu.bu.reptrack.data.db.RepTrackDatabase
import edu.bu.reptrack.data.plan.NewRoutine
import edu.bu.reptrack.data.exercise.ExerciseEntity
import edu.bu.reptrack.data.plan.RoomPlanRepository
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
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.domain.run.RoutePoint
import edu.bu.reptrack.domain.run.PolylineCodec
import edu.bu.reptrack.fakes.FakePlanRepository
import edu.bu.reptrack.fakes.FakeProfileRepository
import java.time.DayOfWeek
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the real Room code that reads for a backup and fills in a restore, on an in-memory database. */
@RunWith(AndroidJUnit4::class)
class RoomLocalBackupStoreTest {

    private lateinit var database: RepTrackDatabase
    private lateinit var profiles: FakeProfileRepository
    private lateinit var plan: FakePlanRepository
    private lateinit var store: RoomLocalBackupStore

    private val stats = UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RepTrackDatabase::class.java,
        ).allowMainThreadQueries().build()
        profiles = FakeProfileRepository()
        plan = FakePlanRepository()
        store = RoomLocalBackupStore(database.backupDao(), profiles, plan)
    }

    @Test
    fun plan_isReadForBackup_withWeightsAndTheOwnRoutinesSeparateFromEdits() = runTest {
        plan.startCustomPlan(
            listOf(NewRoutine("Chest day", listOf("Bench press"), mapOf("Bench press" to 60f))),
            mapOf(DayOfWeek.MONDAY to 0),
        )
        plan.setRoutineExercises("upper", listOf("Dips"))
        plan.setTargetWeight("upper", "Dips", 10f)

        val read = store.read().plan

        assertEquals(listOf("Chest day"), read.routines.map { it.name })
        assertEquals(mapOf("Bench press" to 60f), read.routines.single().targets)
        assertEquals(mapOf("upper" to listOf("Dips")), read.edits)
        assertEquals(mapOf("upper" to mapOf("Dips" to 10f)), read.targets)
        assertEquals(mapOf(1 to read.routines.single().id), read.schedule)
    }

    @Test
    fun plan_isRestoredOnAPhoneWithNoPlan_keepingTheRoutineIds() = runTest {
        val saved = BackupPlan(
            routines = listOf(BackupRoutine("custom_x", "Chest day", listOf("Bench press"), mapOf("Bench press" to 60f))),
            edits = mapOf("upper" to listOf("Dips")),
            targets = mapOf("upper" to mapOf("Dips" to 10f)),
            trainingDays = setOf(2, 4),
            schedule = mapOf(2 to "custom_x"),
        )

        val added = store.merge(BackupSnapshot(plan = saved))

        assertEquals(true, added.plan)
        assertEquals(saved, store.read().plan.copy(trainingDays = saved.trainingDays))
        assertEquals(60f, plan.targets.value.getValue("custom_x").getValue("Bench press"))
    }

    @Test
    fun plan_isNotRestoredOverOneThePhoneAlreadyHas() = runTest {
        plan.setRoutineExercises("upper", listOf("Mine"))

        val added = store.merge(BackupSnapshot(plan = BackupPlan(edits = mapOf("upper" to listOf("Theirs")))))

        assertEquals(false, added.plan)
        assertEquals(listOf("Mine"), plan.edits.value.getValue("upper"))
    }

    @After
    fun tearDown() {
        database.close()
    }

    private val workout = BackupWorkout(
        routineId = "upper",
        name = "Upper body",
        startedAt = 1_000L,
        finishedAt = 2_000L,
        sets = listOf(BackupSet("Bench press", 1, 60f, 8, 1_100L), BackupSet("Bench press", 2, 60f, 7, 1_200L)),
    )
    private val cloudCopy = BackupSnapshot(
        workouts = listOf(workout),
        runs = listOf(BackupRun(3_000L, 4_000L, 5_000.0, 1_800_000L, 320)),
        weights = listOf(BackupWeight(5_000L, 81.5f)),
        profile = stats,
    )

    @Test
    fun merge_onAnEmptyPhone_restoresEverything_andReadReturnsIt() = runTest {
        val added = store.merge(cloudCopy)

        assertEquals(BackupCounts(workouts = 1, runs = 1, weights = 1, profile = true), added)
        assertEquals(cloudCopy, store.read())
        assertEquals(stats, profiles.savedProfile)
    }

    @Test
    fun merge_twice_doesNotMakeCopies() = runTest {
        store.merge(cloudCopy)

        val second = store.merge(cloudCopy)

        assertEquals(BackupCounts(), second)
        assertEquals(cloudCopy, store.read())
    }

    @Test
    fun merge_keepsTheProfileThatIsAlreadyOnThePhone() = runTest {
        val mine = stats.copy(weightKg = 90f)
        profiles.saveProfile(mine)

        val added = store.merge(cloudCopy)

        assertEquals(false, added.profile)
        assertEquals(mine, profiles.savedProfile)
    }

    @Test
    fun read_skipsAWorkoutThatIsStillInProgress() = runTest {
        val dao = database.backupDao()
        val open = dao.insertSession(WorkoutSessionEntity(routineId = null, name = "Open", startedAt = 9_000L, finishedAt = null))
        dao.insertSets(listOf(WorkoutSetEntity(0, open, "Squat", 1, 100f, 5, 9_100L)))

        assertEquals(emptyList<BackupWorkout>(), store.read().workouts)
        assertNull(store.read().profile)
    }

    @Test
    fun read_putsEachSetWithItsOwnWorkout() = runTest {
        val dao = database.backupDao()
        dao.restoreWorkout(
            WorkoutSessionEntity(routineId = null, name = "A", startedAt = 1L, finishedAt = 2L),
            listOf(WorkoutSetEntity(0, 0, "Squat", 1, 100f, 5, 1L)),
        )
        dao.restoreWorkout(
            WorkoutSessionEntity(routineId = null, name = "B", startedAt = 10L, finishedAt = 20L),
            listOf(WorkoutSetEntity(0, 0, "Row", 1, 50f, 10, 11L), WorkoutSetEntity(0, 0, "Row", 2, 50f, 9, 12L)),
        )
        dao.insertRun(RunEntity(0, 1L, 2L, 1.0, 1L, 1))
        dao.insertWeight(WeightEntity(0, 1L, 80f))

        val read = store.read()

        assertEquals(listOf("A" to 1, "B" to 2), read.workouts.map { it.name to it.sets.size })
        assertEquals(listOf("Squat"), read.workouts[0].sets.map { it.exerciseName })
    }

    // ---- Signing out clears the phone ----

    @Test
    fun clear_removesEverythingOfTheAccount_butKeepsTheExerciseCatalog() = runTest {
        val roomPlan = RoomPlanRepository(database.planDao())
        val roomStore = RoomLocalBackupStore(database.backupDao(), profiles, roomPlan)
        roomStore.merge(cloudCopy)
        roomPlan.startCustomPlan(listOf(NewRoutine("Chest day", listOf("Bench press"))), mapOf(DayOfWeek.MONDAY to 0))
        roomPlan.setRoutineExercises("upper", listOf("Dips"))
        roomPlan.setTargetWeight("upper", "Dips", 10f)
        roomPlan.setTrainingDays(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY))
        // A workout still going on is cleared too.
        val open = database.backupDao().insertSession(
            WorkoutSessionEntity(routineId = null, name = "Open", startedAt = 9_000L, finishedAt = null),
        )
        database.backupDao().insertSets(listOf(WorkoutSetEntity(0, open, "Squat", 1, 100f, 5, 9_100L)))
        database.exerciseDao().upsertAll(listOf(ExerciseEntity(1, "Squat", "", "Legs", "Quads", "Barbell", null)))

        roomStore.clear()

        val left = roomStore.read()
        assertTrue(left.workouts.isEmpty() && left.runs.isEmpty() && left.weights.isEmpty())
        assertTrue(left.plan.isEmpty)
        assertNull(profiles.savedProfile)
        assertFalse(profiles.setupDone)
        assertEquals(0, database.backupDao().countSessionsStartedAt(9_000L))
        assertEquals(1, database.exerciseDao().count())
    }

    // ---- Run routes are backed up, so maps come back after signing in again ----

    @Test
    fun aRunsRoute_isReadForBackup_andRestoredWithIt() = runTest {
        val route = PolylineCodec.encode(listOf(RoutePoint(42.35, -71.1), RoutePoint(42.351, -71.101)))
        val withRoute = cloudCopy.copy(runs = listOf(BackupRun(3_000L, 4_000L, 150.0, 60_000L, 12, route)))

        store.merge(withRoute)

        assertEquals(route, store.read().runs.single().route)
        assertEquals(route, database.backupDao().routes().single().polyline)
    }

    @Test
    fun aRunWithoutARoute_isRestoredWithoutOne() = runTest {
        store.merge(cloudCopy)

        assertNull(store.read().runs.single().route)
        assertTrue(database.backupDao().routes().isEmpty())
    }
}
