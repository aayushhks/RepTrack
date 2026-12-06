package edu.bu.reptrack.ui.run

import edu.bu.reptrack.data.run.ActiveRun
import edu.bu.reptrack.domain.run.RunProgress
import edu.bu.reptrack.domain.run.RunMath
import edu.bu.reptrack.domain.units.DistanceUnit
import edu.bu.reptrack.testing.pointNorth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchRunsTest {

    /** A run of [meters] in 10 m steps, 3 seconds apart, from 0 ms. */
    private fun ran(meters: Int): ActiveRun {
        var progress = RunProgress()
        for (i in 0..meters / 10) progress = progress.add(pointNorth(i * 10.0, i * 3_000L))
        return ActiveRun(startedAt = 0L, progress = progress)
    }

    @Test
    fun theDistance_isRoundedDownToTenMeters() {
        val run = ran(130).let { it.copy(progress = it.progress.copy(distanceM = 137.9)) }

        assertEquals(130.0, watchRunOf(run, now = 60_000L, weightKg = 70f, unit = DistanceUnit.KM).distanceM, 0.001)
    }

    @Test
    fun calories_useTheWholeDistance_andTheTime() {
        val run = ran(200)

        val shown = watchRunOf(run, now = 60_000L, weightKg = 80f, unit = DistanceUnit.KM)

        assertEquals(RunMath.caloriesKcal(80f, run.progress.distanceM, 60_000L), shown.calories)
    }

    @Test
    fun noFixYet_isWaitingForGps_andCannotFinish() {
        val shown = watchRunOf(ActiveRun(startedAt = 0L), now = 5_000L, weightKg = 70f, unit = DistanceUnit.KM)

        assertTrue(shown.waitingForGps)
        assertFalse(shown.gpsLost)
        assertFalse(shown.canFinish)
    }

    @Test
    fun lostGps_saysSo_insteadOfWaiting() {
        val shown = watchRunOf(ActiveRun(startedAt = 0L, locationFailed = true), now = 5_000L, weightKg = 70f, unit = DistanceUnit.KM)

        assertTrue(shown.gpsLost)
        assertFalse(shown.waitingForGps)
    }

    @Test
    fun tenMeters_isEnoughToFinish_likeOnThePhone() {
        assertTrue(watchRunOf(ran(10), now = 3_000L, weightKg = 70f, unit = DistanceUnit.KM).canFinish)
    }

    @Test
    fun miles_areShownInMiles() {
        assertTrue(watchRunOf(ran(10), now = 3_000L, weightKg = 70f, unit = DistanceUnit.MI).miles)
    }
}
