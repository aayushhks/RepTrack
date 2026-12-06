package edu.bu.reptrack.wear

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchFormatTest {

    @Test
    fun clock() {
        assertEquals("0:00", WatchFormat.clock(0))
        assertEquals("4:07", WatchFormat.clock(247_000))
        assertEquals("1:02:45", WatchFormat.clock(3_765_000))
        assertEquals("0:00", WatchFormat.clock(-1_000))
    }

    @Test
    fun countdown_roundsUp_soTheLastSecondShows() {
        assertEquals("1:30", WatchFormat.countdown(90_000))
        assertEquals("0:01", WatchFormat.countdown(1))
        assertEquals("0:00", WatchFormat.countdown(0))
    }

    @Test
    fun weight_atMostOneDecimal() {
        assertEquals("60", WatchFormat.weight(60f))
        assertEquals("62.5", WatchFormat.weight(62.5f))
        assertEquals("132.3", WatchFormat.weight(132.27736f))
        assertEquals("0", WatchFormat.weight(0f))
    }

    @Test
    fun restFraction() {
        assertEquals(1f, WatchFormat.restFraction(90_000, 90_000), 0.001f)
        assertEquals(0.5f, WatchFormat.restFraction(45_000, 90_000), 0.001f)
        assertEquals(0f, WatchFormat.restFraction(-5, 90_000), 0.001f)
        assertEquals(0f, WatchFormat.restFraction(10, 0), 0.001f)
    }

    @Test
    fun distance_inKilometersOrMiles_twoDecimals() {
        assertEquals("2.45", WatchFormat.distance(2_450.0, miles = false))
        assertEquals("1.00", WatchFormat.distance(1_609.344, miles = true))
        assertEquals("0.00", WatchFormat.distance(-3.0, miles = false))
    }

    @Test
    fun pace_perKilometerOrMile_afterFiftyMeters() {
        // 2.45 km in 14:03 is 5:44 a kilometer.
        assertEquals("5:44", WatchFormat.pace(2_450.0, 843_000L, miles = false))
        // A mile in 8 minutes.
        assertEquals("8:00", WatchFormat.pace(1_609.344, 480_000L, miles = true))
        assertNull(WatchFormat.pace(40.0, 60_000L, miles = false))
        assertNull(WatchFormat.pace(500.0, 0L, miles = false))
    }
}
