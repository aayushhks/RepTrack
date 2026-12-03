package edu.bu.reptrack.data.plan

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import edu.bu.reptrack.data.db.RepTrackDatabase
import java.time.DayOfWeek
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the real Room code for the plan against an in-memory database. */
@RunWith(AndroidJUnit4::class)
class RoomPlanRepositoryTest {

    private lateinit var database: RepTrackDatabase
    private lateinit var repository: RoomPlanRepository

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            RepTrackDatabase::class.java,
        ).allowMainThreadQueries().build()
        repository = RoomPlanRepository(database.planDao())
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun editedRoutine_comesBackInOrder_andSavingAgainReplacesIt() = runTest {
        repository.setRoutineExercises("upper", listOf("Pull-up", "Bench press", "Dips"))
        repository.setRoutineExercises("lower", listOf("Squat"))
        repository.setRoutineExercises("upper", listOf("Dips", "Pull-up"))

        val edits = repository.observeRoutineEdits().first()
        assertEquals(listOf("Dips", "Pull-up"), edits["upper"])
        assertEquals(listOf("Squat"), edits["lower"])
    }

    @Test
    fun reset_removesOnlyThatRoutine() = runTest {
        repository.setRoutineExercises("upper", listOf("Pull-up"))
        repository.setRoutineExercises("lower", listOf("Squat"))

        repository.resetRoutine("upper")

        assertEquals(setOf("lower"), repository.observeRoutineEdits().first().keys)
    }

    @Test
    fun trainingDays_roundTrip_andEmptyMeansDefault() = runTest {
        assertTrue(repository.observeTrainingDays().first().isEmpty())

        repository.setTrainingDays(setOf(DayOfWeek.SUNDAY, DayOfWeek.WEDNESDAY))
        assertEquals(setOf(DayOfWeek.WEDNESDAY, DayOfWeek.SUNDAY), repository.observeTrainingDays().first())

        repository.setTrainingDays(emptySet())
        assertTrue(repository.observeTrainingDays().first().isEmpty())
    }

    // ---- The user's own plan ----

    @Test
    fun ownPlan_startsWithItsRoutinesExercisesAndDays() = runTest {
        val ids = repository.startCustomPlan(
            routines = listOf(NewRoutine("Push", listOf("Bench press", "Dips")), NewRoutine("Legs")),
            schedule = mapOf(DayOfWeek.MONDAY to 0, DayOfWeek.WEDNESDAY to 1, DayOfWeek.FRIDAY to 0),
        )

        val plan = repository.observeCustomPlan().first()
        assertEquals(listOf("Push", "Legs"), plan.routines.map { it.name })
        assertEquals(listOf("Bench press", "Dips"), plan.routines[0].exercises)
        assertTrue(plan.routines[1].exercises.isEmpty())
        assertEquals(mapOf(DayOfWeek.MONDAY to ids[0], DayOfWeek.WEDNESDAY to ids[1], DayOfWeek.FRIDAY to ids[0]), plan.schedule)
    }

    @Test
    fun ownPlan_addRenameAndDelete() = runTest {
        val (push) = repository.startCustomPlan(listOf(NewRoutine("Push", listOf("Bench press"))), mapOf(DayOfWeek.MONDAY to 0))
        val pull = repository.addRoutine(NewRoutine("Pull", listOf("Pull-up")))
        repository.renameRoutine(pull, "Pull and core")

        var plan = repository.observeCustomPlan().first()
        assertEquals(listOf("Push", "Pull and core"), plan.routines.map { it.name })
        assertEquals(listOf("Pull-up"), plan.routines[1].exercises)

        repository.deleteRoutine(push, mapOf(DayOfWeek.MONDAY to pull))

        plan = repository.observeCustomPlan().first()
        assertEquals(listOf(pull), plan.routines.map { it.id })
        assertEquals(mapOf(DayOfWeek.MONDAY to pull), plan.schedule)
        assertTrue(push !in repository.observeRoutineEdits().first())
    }

    @Test
    fun ownPlan_clearing_keepsTheEditsToBuiltInRoutines() = runTest {
        repository.setRoutineExercises("upper", listOf("Pull-up"))
        repository.startCustomPlan(listOf(NewRoutine("Push", listOf("Bench press"))), mapOf(DayOfWeek.MONDAY to 0))

        repository.clearCustomPlan()

        val plan = repository.observeCustomPlan().first()
        assertTrue(plan.routines.isEmpty())
        assertTrue(plan.schedule.isEmpty())
        assertEquals(setOf("upper"), repository.observeRoutineEdits().first().keys)
    }

    @Test
    fun ownPlan_startingAgain_replacesTheOldOne() = runTest {
        repository.startCustomPlan(listOf(NewRoutine("Old", listOf("Squat"))), mapOf(DayOfWeek.MONDAY to 0))
        val (fresh) = repository.startCustomPlan(listOf(NewRoutine("New")), mapOf(DayOfWeek.TUESDAY to 0))

        val plan = repository.observeCustomPlan().first()
        assertEquals(listOf(fresh), plan.routines.map { it.id })
        assertEquals(mapOf(DayOfWeek.TUESDAY to fresh), plan.schedule)
        assertTrue(repository.observeRoutineEdits().first().isEmpty())
    }

    @Test
    fun ownPlan_schedule_canBeChanged() = runTest {
        val (push) = repository.startCustomPlan(listOf(NewRoutine("Push")), mapOf(DayOfWeek.MONDAY to 0))

        repository.setSchedule(mapOf(DayOfWeek.SATURDAY to push, DayOfWeek.SUNDAY to push))

        assertEquals(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY), repository.observeCustomPlan().first().schedule.keys)
    }

    @Test
    fun plannedWeight_isSaved_changed_andCleared() = runTest {
        repository.setTargetWeight("upper", "Bench press", 60f)
        repository.setTargetWeight("upper", "Row", 50f)
        repository.setTargetWeight("upper", "Bench press", 62.5f)

        assertEquals(mapOf("upper" to mapOf("Bench press" to 62.5f, "Row" to 50f)), repository.observeTargetWeights().first())

        repository.setTargetWeight("upper", "Row", null)

        assertEquals(mapOf("upper" to mapOf("Bench press" to 62.5f)), repository.observeTargetWeights().first())
    }

    @Test
    fun resetRoutine_dropsItsPlannedWeights_andKeepsOtherRoutines() = runTest {
        repository.setRoutineExercises("upper", listOf("Bench press"))
        repository.setTargetWeight("upper", "Bench press", 60f)
        repository.setTargetWeight("lower", "Squat", 80f)

        repository.resetRoutine("upper")

        assertEquals(mapOf("lower" to mapOf("Squat" to 80f)), repository.observeTargetWeights().first())
    }

    @Test
    fun ownPlan_keepsPlannedWeightsOfItsRoutines_untilTheRoutineIsDeleted() = runTest {
        val (push, legs) = repository.startCustomPlan(
            listOf(
                NewRoutine("Push", listOf("Bench press"), mapOf("Bench press" to 60f)),
                NewRoutine("Legs", listOf("Squat"), mapOf("Squat" to 80f)),
            ),
            mapOf(DayOfWeek.MONDAY to 0, DayOfWeek.TUESDAY to 1),
        )
        assertEquals(60f, repository.observeTargetWeights().first().getValue(push).getValue("Bench press"))

        repository.deleteRoutine(push, mapOf(DayOfWeek.TUESDAY to legs))

        assertEquals(setOf(legs), repository.observeTargetWeights().first().keys)
    }

    @Test
    fun backToTheSuggestedPlan_dropsTheOwnRoutinesWeights() = runTest {
        repository.startCustomPlan(listOf(NewRoutine("Push", listOf("Bench press"), mapOf("Bench press" to 60f))), mapOf(DayOfWeek.MONDAY to 0))
        repository.setTargetWeight("upper", "Bench press", 70f)

        repository.clearCustomPlan()

        // The weights of a built-in routine are the user's changes to it, so they stay.
        assertEquals(setOf("upper"), repository.observeTargetWeights().first().keys)
    }

    @Test
    fun startingFromTheSuggestedPlan_copiesTheWeights_andAddsTheNewRoutineLast() = runTest {
        repository.setTargetWeight("upper", "Bench press", 60f)
        val suggested = listOf(
            edu.bu.reptrack.domain.workout.WorkoutTemplate("upper", "Upper body", listOf("Bench press")),
            edu.bu.reptrack.domain.workout.WorkoutTemplate("lower", "Lower body", listOf("Squat")),
        )

        val ids = repository.startFromSuggested(suggested, setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), extra = NewRoutine("Arms"))

        assertEquals(3, ids.size)
        val plan = repository.observeCustomPlan().first()
        assertEquals(listOf("Upper body", "Lower body", "Arms"), plan.routines.map { it.name })
        assertEquals(mapOf(DayOfWeek.MONDAY to ids[0], DayOfWeek.THURSDAY to ids[1]), plan.schedule)
        assertEquals(60f, repository.observeTargetWeights().first().getValue(ids[0]).getValue("Bench press"))
    }
}
