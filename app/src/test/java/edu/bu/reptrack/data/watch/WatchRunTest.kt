package edu.bu.reptrack.data.watch

import org.junit.Assert.assertEquals
import org.junit.Test

class WatchRunTest {

    @Test
    fun toMap_sendsHowLongAgoItStarted_andTheNumbers() {
        val run = WatchRun(
            startedAt = 1_000L,
            distanceM = 2_450.0,
            calories = 180,
            miles = true,
            waitingForGps = false,
            gpsLost = true,
            canFinish = true,
        )

        val map = run.toMap(now = 61_000L)

        assertEquals(60_000L, map[WatchPaths.KEY_ELAPSED_MS])
        assertEquals(2_450.0, map[WatchPaths.KEY_DISTANCE_M])
        assertEquals(180, map[WatchPaths.KEY_CALORIES])
        assertEquals(true, map[WatchPaths.KEY_MILES])
        assertEquals(false, map[WatchPaths.KEY_WAITING_FOR_GPS])
        assertEquals(true, map[WatchPaths.KEY_GPS_LOST])
        assertEquals(true, map[WatchPaths.KEY_CAN_FINISH])
    }

    @Test
    fun aClockBehindTheStart_neverSendsANegativeTime() {
        val run = WatchRun(5_000L, 0.0, 0, miles = false, waitingForGps = true, gpsLost = false, canFinish = false)

        assertEquals(0L, run.toMap(now = 4_000L)[WatchPaths.KEY_ELAPSED_MS])
    }
}
