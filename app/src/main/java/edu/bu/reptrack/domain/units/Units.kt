package edu.bu.reptrack.domain.units

import edu.bu.reptrack.domain.profile.formatKg
import java.util.Locale
import kotlin.math.roundToInt

enum class WeightUnit(val label: String) { KG("kg"), LB("lb") }

/** Centimeters, or feet and inches. */
enum class HeightUnit { CM, FT_IN }

enum class DistanceUnit(val label: String) { KM("km"), MI("mi") }

/** The units the user picked in settings. Everything is stored in kg, cm and meters; these only change what is shown and typed. */
data class UnitPrefs(
    val weight: WeightUnit = WeightUnit.KG,
    val height: HeightUnit = HeightUnit.CM,
    val distance: DistanceUnit = DistanceUnit.KM,
) {
    companion object {
        /** Pounds, feet and inches, miles: what the app starts with until the user picks. */
        val US = UnitPrefs(WeightUnit.LB, HeightUnit.FT_IN, DistanceUnit.MI)
    }
}

/** Feet and whole inches, for a height shown in feet. */
data class FeetInches(val feet: Int, val inches: Int)

/** Conversions and text for the units. Plain Kotlin so it is easy to test. */
object Units {
    private const val KG_PER_LB = 0.45359237f
    private const val CM_PER_INCH = 2.54f
    private const val METERS_PER_MILE = 1609.344
    private const val INCHES_PER_FOOT = 12

    // ---- Weight ----

    fun kgToDisplay(kg: Float, unit: WeightUnit): Float = if (unit == WeightUnit.LB) kg / KG_PER_LB else kg

    fun displayToKg(value: Float, unit: WeightUnit): Float = if (unit == WeightUnit.LB) value * KG_PER_LB else value

    /** The number only, one decimal at most: 82.5, or 181.9 in pounds. */
    fun weightNumber(kg: Float, unit: WeightUnit): String = formatKg(kgToDisplay(kg, unit))

    /** "82.5 kg" or "181.9 lb". */
    fun weightText(kg: Float, unit: WeightUnit): String = "${weightNumber(kg, unit)} ${unit.label}"

    // ---- Height ----

    fun cmToFeetInches(cm: Float): FeetInches {
        val totalInches = (cm / CM_PER_INCH).roundToInt()
        return FeetInches(totalInches / INCHES_PER_FOOT, totalInches % INCHES_PER_FOOT)
    }

    fun feetInchesToCm(feet: Float, inches: Float): Float = (feet * INCHES_PER_FOOT + inches) * CM_PER_INCH

    /** "178 cm" or 5′10″. */
    fun heightText(cm: Float, unit: HeightUnit): String = when (unit) {
        HeightUnit.CM -> "${formatKg(cm)} cm"
        HeightUnit.FT_IN -> cmToFeetInches(cm).let { "${it.feet}′${it.inches}″" }
    }

    // ---- Distance ----

    fun distanceNumber(meters: Double, unit: DistanceUnit): String {
        val value = if (unit == DistanceUnit.MI) meters / METERS_PER_MILE else meters / 1000.0
        return String.format(Locale.US, "%.2f", value)
    }

    fun metersToDisplay(meters: Double, unit: DistanceUnit): Double =
        if (unit == DistanceUnit.MI) meters / METERS_PER_MILE else meters / 1000.0

    fun displayToMeters(value: Double, unit: DistanceUnit): Double =
        if (unit == DistanceUnit.MI) value * METERS_PER_MILE else value * 1000.0

    /** One decimal at most, for a distance the user types: 6.2 in miles, or 10 in km. */
    fun goalDistanceNumber(meters: Double, unit: DistanceUnit): String = formatKg(metersToDisplay(meters, unit).toFloat())

    /** "6.2 mi" or "10 km". */
    fun goalDistanceText(meters: Double, unit: DistanceUnit): String = "${goalDistanceNumber(meters, unit)} ${unit.label}"

    /** Seconds per kilometer to seconds per mile, for a pace in miles. */
    fun paceSecondsPerUnit(secondsPerKm: Long, unit: DistanceUnit): Long =
        if (unit == DistanceUnit.MI) (secondsPerKm * METERS_PER_MILE / 1000.0).roundToInt().toLong() else secondsPerKm

    // ---- What may be typed ----

    /** The weight range the app accepts for body weight (30 to 300 kg), in the unit shown, rounded outward. */
    fun bodyWeightRange(unit: WeightUnit): ClosedFloatingPointRange<Float> =
        if (unit == WeightUnit.LB) 66f..661f else 30f..300f

    /** The weight range for a set or a planned weight (0 to 500 kg), in the unit shown, rounded outward. */
    fun liftWeightRange(unit: WeightUnit): ClosedFloatingPointRange<Float> =
        if (unit == WeightUnit.LB) 0f..1103f else 0f..500f

    /** A weekly distance goal: 1 to 500 km, or 1 to 300 miles. */
    fun weeklyDistanceRange(unit: DistanceUnit): ClosedFloatingPointRange<Float> =
        if (unit == DistanceUnit.MI) 1f..300f else 1f..500f

    /** A weekly active-minutes goal: from 10 minutes to about 33 hours. */
    val WEEKLY_MINUTES_RANGE: ClosedFloatingPointRange<Float> = 10f..2000f

    /** Height range in whole inches for the feet-and-inches input: about 100 to 250 cm. */
    val HEIGHT_INCHES_RANGE: IntRange = 39..98
}
