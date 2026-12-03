package edu.bu.reptrack.domain.units

import edu.bu.reptrack.domain.profile.formatKg
import edu.bu.reptrack.domain.run.RunFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitsTest {

    @Test
    fun pounds_convertBothWays_andShowOneDecimal() {
        assertEquals("181.9", Units.weightNumber(82.5f, WeightUnit.LB))
        assertEquals("82.5 kg", Units.weightText(82.5f, WeightUnit.KG))
        assertEquals("135 lb", Units.weightText(Units.displayToKg(135f, WeightUnit.LB), WeightUnit.LB))
    }

    @Test
    fun aWeightTypedInPounds_comesBackTheSame_afterSavingAsKg() {
        // Weights are stored in kg, so typing a plate weight must not drift when shown again.
        listOf(45f, 95f, 135f, 225f, 12.5f, 100.5f).forEach { pounds ->
            val kg = Units.displayToKg(pounds, WeightUnit.LB)

            assertEquals(formatKg(pounds), Units.weightNumber(kg, WeightUnit.LB))
        }
    }

    @Test
    fun height_inFeetAndInches() {
        assertEquals(FeetInches(5, 10), Units.cmToFeetInches(178f))
        assertEquals(FeetInches(6, 0), Units.cmToFeetInches(182.9f))
        assertEquals("5′10″", Units.heightText(178f, HeightUnit.FT_IN))
        assertEquals("178 cm", Units.heightText(178f, HeightUnit.CM))
        assertEquals(177.8f, Units.feetInchesToCm(5f, 10f), 0.01f)
    }

    @Test
    fun distance_andPace_inMiles() {
        assertEquals("5.02", Units.distanceNumber(5_020.0, DistanceUnit.KM))
        assertEquals("3.12", Units.distanceNumber(5_020.0, DistanceUnit.MI))
        // 5:00 per km is about 8:03 per mile.
        assertEquals("8:03", RunFormat.pace(300L, DistanceUnit.MI))
        assertEquals("5:00", RunFormat.pace(300L, DistanceUnit.KM))
        assertEquals("--:--", RunFormat.pace(null, DistanceUnit.MI))
    }

    @Test
    fun theRanges_matchTheMetricOnes_inPounds() {
        assertEquals(30f..300f, Units.bodyWeightRange(WeightUnit.KG))
        // 30 kg is 66.1 lb and 300 kg is 661.4 lb: the range is rounded outward.
        assertEquals(66f..661f, Units.bodyWeightRange(WeightUnit.LB))
    }
}
