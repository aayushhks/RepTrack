package edu.bu.reptrack.ui.run

import edu.bu.reptrack.data.run.RunRecorder
import edu.bu.reptrack.domain.units.DistanceUnit
import edu.bu.reptrack.testing.FakeLocationTracker
import edu.bu.reptrack.testing.FakeRunRepository
import edu.bu.reptrack.testing.FakeWatchSync
import edu.bu.reptrack.testing.pointNorth
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The run going on now, with no run screen open: the user left it to look at the rest of the
 * app. Saving and the watch still have to work.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RunSessionTest {

    private var clock = 100_000L
    private val tracker = FakeLocationTracker()
    private val runs = FakeRunRepository()
    private val watch = FakeWatchSync()
    private lateinit var recorder: RunRecorder

    private fun TestScope.newSession(): RunSession {
        val appScope = backgroundScope + UnconfinedTestDispatcher(testScheduler)
        recorder = RunRecorder(tracker, appScope) { clock }
        return RunSession(recorder, runs, watch, flowOf(80f), flowOf(DistanceUnit.KM), appScope) { clock }
    }

    /** Sends fixes 10 m apart, 3 seconds apart, starting at the current clock. */
    private fun runMeters(meters: Int) {
        for (i in 0..meters / 10) {
            tracker.send(pointNorth(i * 10.0, clock + i * 3_000L))
        }
    }

    @Test
    fun withTheRunScreenClosed_theWatchStillShowsTheRun() = runTest {
        newSession()
        recorder.start()
        runMeters(100)

        assertEquals(100.0, watch.latestRun!!.distanceM, 0.5)
    }

    @Test
    fun withTheRunScreenClosed_finishOnTheWatchStillSaves() = runTest {
        val session = newSession()
        val savedIds = mutableListOf<Long>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { session.saved.collect { savedIds += it } }
        recorder.start()
        runMeters(200)
        clock += 60_000

        watch.tapFinishRun()

        val saved = runs.saved.single()
        assertEquals(200.0, saved.distanceM, 0.5)
        assertEquals(60_000L, saved.durationMs)
        assertTrue(saved.calories > 0)
        assertEquals(listOf(saved.id), savedIds)
        assertNull(recorder.active.value)
        assertNull(watch.latestRun)
        assertFalse(session.isSaving.value)
    }

    @Test
    fun finish_beforeTenMeters_doesNothing() = runTest {
        val session = newSession()
        recorder.start()

        session.finish()

        assertTrue(runs.saved.isEmpty())
        assertNotNull(recorder.active.value)
    }

    @Test
    fun aFailedSave_keepsRecording_andSaysSo() = runTest {
        val session = newSession()
        recorder.start()
        runMeters(200)
        runs.failSaves = true

        session.finish()

        assertTrue(session.saveFailed.value)
        assertFalse(session.isSaving.value)
        assertNotNull(recorder.active.value)
        assertTrue(tracker.isListening)
    }

    @Test
    fun discard_stopsWithoutSaving_andClearsTheWatch() = runTest {
        val session = newSession()
        recorder.start()
        runMeters(50)

        session.discard()

        assertTrue(runs.saved.isEmpty())
        assertNull(recorder.active.value)
        assertNull(watch.latestRun)
    }
}
