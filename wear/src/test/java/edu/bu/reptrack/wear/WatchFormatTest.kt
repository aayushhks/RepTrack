package edu.bu.reptrack.wear

import org.junit.Assert.assertEquals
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
}
