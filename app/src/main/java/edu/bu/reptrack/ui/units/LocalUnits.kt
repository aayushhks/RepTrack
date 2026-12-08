package edu.bu.reptrack.ui.units

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import edu.bu.reptrack.R
import edu.bu.reptrack.domain.profile.formatKg
import edu.bu.reptrack.domain.run.RunFormat
import edu.bu.reptrack.domain.units.DistanceUnit
import edu.bu.reptrack.domain.units.HeightUnit
import edu.bu.reptrack.domain.units.UnitPrefs
import edu.bu.reptrack.domain.units.Units
import edu.bu.reptrack.domain.units.WeightUnit

/**
 * The units the user picked in settings, for every screen below the app root. Screens only
 * format with it; they never convert stored values. Metric until the app root provides the real choice.
 */
val LocalUnits = staticCompositionLocalOf { UnitPrefs() }

/** "82.5 kg" or "181.9 lb", from a weight stored in kg. */
@Composable
@ReadOnlyComposable
fun weightText(kg: Float): String = LocalUnits.current.let { Units.weightText(kg, it.weight) }

/** Just the number, for a weight stored in kg: 82.5, or 181.9 in pounds. */
@Composable
@ReadOnlyComposable
fun weightNumber(kg: Float): String = LocalUnits.current.let { Units.weightNumber(kg, it.weight) }

/** "kg" or "lb". */
@Composable
@ReadOnlyComposable
fun weightLabel(): String = LocalUnits.current.weight.label

/** "Enter a weight from 0 to 500 kg, or leave it empty for bodyweight", with the limit in the unit shown. */
@Composable
fun liftWeightErrorText(): String {
    val unit = LocalUnits.current.weight
    return stringResource(R.string.error_set_weight_range, formatKg(Units.liftWeightRange(unit).endInclusive), unit.label)
}

/** "Enter a weight between 30 and 300 kg", with the limits in the unit shown. */
@Composable
fun bodyWeightErrorText(unit: WeightUnit = LocalUnits.current.weight): String {
    val range = Units.bodyWeightRange(unit)
    return stringResource(R.string.error_weight_range, formatKg(range.start), formatKg(range.endInclusive), unit.label)
}

/** "Enter 1 to 300 mi, or leave it empty", for the weekly distance goal in the unit shown. */
@Composable
fun weeklyDistanceErrorText(unit: DistanceUnit = LocalUnits.current.distance): String {
    val range = Units.weeklyDistanceRange(unit)
    return stringResource(R.string.error_weekly_distance_range, formatKg(range.start), formatKg(range.endInclusive), unit.label)
}

/** "Enter 10 to 2000 minutes, or leave it empty". */
@Composable
fun weeklyMinutesErrorText(): String {
    val range = Units.WEEKLY_MINUTES_RANGE
    return stringResource(R.string.error_weekly_minutes_range, formatKg(range.start), formatKg(range.endInclusive))
}

/** "6.2 mi" or "10 km", from a distance goal stored in meters. */
@Composable
@ReadOnlyComposable
fun goalDistanceText(meters: Double): String = LocalUnits.current.let { Units.goalDistanceText(meters, it.distance) }

/** "Enter a height between 100 and 250 cm", or the same in feet and inches. */
@Composable
fun heightErrorText(unit: HeightUnit = LocalUnits.current.height): String {
    return if (unit == HeightUnit.CM) {
        stringResource(R.string.error_height_range, "100", "250")
    } else {
        val low = Units.cmToFeetInches(Units.feetInchesToCm(0f, Units.HEIGHT_INCHES_RANGE.first.toFloat()))
        val high = Units.cmToFeetInches(Units.feetInchesToCm(0f, Units.HEIGHT_INCHES_RANGE.last.toFloat()))
        stringResource(R.string.error_height_range_ftin, "${low.feet}′${low.inches}″", "${high.feet}′${high.inches}″")
    }
}

/** 5′10″ or "178 cm", from a height stored in cm. */
@Composable
@ReadOnlyComposable
fun heightText(cm: Float): String = LocalUnits.current.let { Units.heightText(cm, it.height) }

/** "5.02" in km or "3.12" in miles, from a distance in meters. */
@Composable
@ReadOnlyComposable
fun distanceNumber(meters: Double): String = LocalUnits.current.let { RunFormat.distance(meters, it.distance) }

/** "km" or "mi". */
@Composable
@ReadOnlyComposable
fun distanceLabel(): String = LocalUnits.current.distance.label

/** "5:12" per km or per mile, from a pace stored per km. */
@Composable
@ReadOnlyComposable
fun paceText(secondsPerKm: Long?): String = LocalUnits.current.let { RunFormat.pace(secondsPerKm, it.distance) }
