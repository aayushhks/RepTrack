package edu.bu.reptrack.domain.workout

import edu.bu.reptrack.domain.units.Units
import edu.bu.reptrack.domain.units.WeightUnit

/**
 * The weight planned for an exercise in a routine. The box is optional: empty means no planned
 * weight (bodyweight exercises have none). The text is in the unit the user picked; the result is
 * in kg. Plain Kotlin so it is easy to test.
 */
object TargetWeight {
    fun clean(text: String): String = SetInput.cleanWeight(text)

    /** True when the box has something in it that is not a valid weight. Empty is fine. */
    fun isBad(text: String, unit: WeightUnit = WeightUnit.KG): Boolean = SetInput.isWeightBad(text, unit)

    /** The weight in kg, or null when the box is empty or zero: nothing is planned. */
    fun parse(text: String, unit: WeightUnit = WeightUnit.KG): Float? {
        if (text.isBlank() || isBad(text, unit)) return null
        return Units.displayToKg(text.toFloat(), unit).takeIf { it > 0f }
    }
}
