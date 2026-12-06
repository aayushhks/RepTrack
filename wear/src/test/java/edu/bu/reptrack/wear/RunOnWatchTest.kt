package edu.bu.reptrack.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunOnWatchTest {

    private val fromPhone = mapOf<String, Any?>(
        WatchPaths.KEY_ELAPSED_MS to 840_000L,
        WatchPaths.KEY_DISTANCE_M to 2_450.0,
        WatchPaths.KEY_CALORIES to 180,
        WatchPaths.KEY_MILES to false,
        WatchPaths.KEY_WAITING_FOR_GPS to false,
        WatchPaths.KEY_GPS_LOST to false,
        WatchPaths.KEY_CAN_FINISH to true,
    )

    @Test
    fun readsTheRun_withTheStartInWatchTime() {
        val run = RunOnWatch.fromMap(fromPhone, receivedAt = 1_000_000L, phoneNodeId = "phone")!!

        assertEquals(160_000L, run.startedAt)
        assertEquals(2_450.0, run.distanceM, 0.001)
        assertEquals(180, run.calories)
        assertFalse(run.miles)
        assertTrue(run.canFinish)
        assertEquals("phone", run.phoneNodeId)
    }

    @Test
    fun withoutATime_itIsNotARun() {
        assertNull(RunOnWatch.fromMap(fromPhone - WatchPaths.KEY_ELAPSED_MS, receivedAt = 0L, phoneNodeId = null))
    }

    @Test
    fun missingValues_fallBackToSafeOnes() {
        val run = RunOnWatch.fromMap(mapOf(WatchPaths.KEY_ELAPSED_MS to 5_000L), receivedAt = 10_000L, phoneNodeId = null)!!

        assertEquals(0.0, run.distanceM, 0.001)
        assertEquals(0, run.calories)
        assertFalse(run.canFinish)
        assertFalse(run.gpsLost)
    }
}
