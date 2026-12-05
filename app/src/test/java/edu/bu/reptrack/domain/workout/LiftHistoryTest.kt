package edu.bu.reptrack.domain.workout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiftHistoryTest {

    private fun finished(session: Long, at: Long, number: Int, kg: Float, reps: Int) = FinishedSet(session, at, number, kg, reps)

    private fun logged(id: Long, kg: Float, reps: Int) = LoggedSet(id, 9, "Bench press", id.toInt(), kg, reps, loggedAt = id)

    @Test
    fun from_takesTheLatestWorkout_inSetOrder_andTheBestSetEver() {
        val history = LiftHistory.from(
            listOf(
                finished(1, at = 100, number = 1, kg = 80f, reps = 5),
                finished(2, at = 200, number = 2, kg = 60f, reps = 8),
                finished(2, at = 200, number = 1, kg = 62.5f, reps = 8),
            ),
        )

        assertEquals(200L, history.lastAt)
        assertEquals(listOf(PastSet(62.5f, 8), PastSet(60f, 8)), history.lastSets)
        // 80 × 5 is about 93.3 kg; 62.5 × 8 is about 79.2 kg.
        assertEquals(Lifts.e1rm(80f, 5), history.bestE1rmKg!!, 0.001f)
    }

    @Test
    fun from_nothing_isNeverDone() {
        val history = LiftHistory.from(emptyList())

        assertNull(history.lastAt)
        assertTrue(history.lastSets.isEmpty())
        assertNull(history.bestE1rmKg)
    }

    @Test
    fun from_bodyweightOnly_hasNoBest() {
        val history = LiftHistory.from(listOf(finished(1, 100, 1, 0f, 15)))

        assertEquals(listOf(PastSet(0f, 15)), history.lastSets)
        assertNull(history.bestE1rmKg)
    }

    @Test
    fun e1rm_epley() {
        assertEquals(100f, Lifts.e1rm(100f, 1), 0.001f)
        assertEquals(116.667f, Lifts.e1rm(100f, 5), 0.01f)
        assertEquals(0f, Lifts.e1rm(0f, 10), 0.001f)
        assertEquals(0f, Lifts.e1rm(60f, 0), 0.001f)
    }

    @Test
    fun records_beatTheBestBefore_andEachOther() {
        val sets = listOf(logged(1, 60f, 8), logged(2, 70f, 6), logged(3, 70f, 6), logged(4, 75f, 5))

        // Best before: 70 × 5 (about 81.7). 60 × 8 is 76, 70 × 6 is 84, the same again ties, 75 × 5 is 87.5.
        assertEquals(setOf(2L, 4L), Lifts.recordSetIds(sets, Lifts.e1rm(70f, 5)))
    }

    @Test
    fun records_needSomethingToBeat() {
        assertTrue(Lifts.recordSetIds(listOf(logged(1, 100f, 5)), bestBeforeKg = null).isEmpty())
        assertTrue(Lifts.recordSetIds(listOf(logged(1, 0f, 30)), bestBeforeKg = 50f).isEmpty())
    }

    @Test
    fun next_isTheSameSetAsLastTime_thenItsLastSet() {
        val history = LiftHistory(lastAt = 1, lastSets = listOf(PastSet(60f, 8), PastSet(55f, 10)))

        assertEquals(PastSet(60f, 8), Lifts.nextFromLastTime(history, setsDone = 0))
        assertEquals(PastSet(55f, 10), Lifts.nextFromLastTime(history, setsDone = 1))
        assertEquals(PastSet(55f, 10), Lifts.nextFromLastTime(history, setsDone = 4))
        assertNull(Lifts.nextFromLastTime(null, 0))
        assertNull(Lifts.nextFromLastTime(LiftHistory(), 0))
    }
}
