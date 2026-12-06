package edu.bu.reptrack.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import edu.bu.reptrack.R
import edu.bu.reptrack.domain.units.DistanceUnit
import edu.bu.reptrack.domain.units.HeightUnit
import edu.bu.reptrack.domain.units.UnitPrefs
import edu.bu.reptrack.domain.units.WeightUnit

/**
 * Weight, height and distance units side by side (they wrap on a narrow screen or a big font).
 * Used in Profile and in goal setup, so a new user picks their units before typing their stats.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun UnitsPicker(units: UnitPrefs, onChange: (UnitPrefs) -> Unit, modifier: Modifier = Modifier) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.testTag("units_picker"),
    ) {
        UnitRow(
            label = R.string.profile_units_weight,
            tag = "units_weight",
            options = listOf(
                WeightUnit.KG to R.string.profile_unit_kg,
                WeightUnit.LB to R.string.profile_unit_lb,
            ),
            selected = units.weight,
            onSelect = { onChange(units.copy(weight = it)) },
        )
        UnitRow(
            label = R.string.profile_units_height,
            tag = "units_height",
            options = listOf(
                HeightUnit.CM to R.string.profile_unit_cm,
                HeightUnit.FT_IN to R.string.profile_unit_ft_in,
            ),
            selected = units.height,
            onSelect = { onChange(units.copy(height = it)) },
        )
        UnitRow(
            label = R.string.profile_units_distance,
            tag = "units_distance",
            options = listOf(
                DistanceUnit.KM to R.string.profile_unit_km,
                DistanceUnit.MI to R.string.profile_unit_mi,
            ),
            selected = units.distance,
            onSelect = { onChange(units.copy(distance = it)) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> UnitRow(
    @StringRes label: Int,
    tag: String,
    options: List<Pair<T, Int>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow {
            options.forEachIndexed { index, (value, text) ->
                SegmentedButton(
                    selected = selected == value,
                    onClick = { onSelect(value) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        activeBorderColor = MaterialTheme.colorScheme.primaryContainer,
                        inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    icon = {},
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${tag}_${index}"),
                ) {
                    Text(stringResource(text))
                }
            }
        }
    }
}
