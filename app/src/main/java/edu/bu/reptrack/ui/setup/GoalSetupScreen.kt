package edu.bu.reptrack.ui.setup

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.bu.reptrack.R
import edu.bu.reptrack.domain.profile.FieldError
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.Gender
import edu.bu.reptrack.domain.profile.StarterPlan
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.units.HeightUnit
import edu.bu.reptrack.domain.units.UnitPrefs
import edu.bu.reptrack.domain.units.Units
import edu.bu.reptrack.domain.workout.WeekRings
import edu.bu.reptrack.ui.units.bodyWeightErrorText
import edu.bu.reptrack.ui.units.heightErrorText
import edu.bu.reptrack.ui.units.weeklyDistanceErrorText
import edu.bu.reptrack.ui.units.weeklyMinutesErrorText
import edu.bu.reptrack.ui.components.labelRes
import edu.bu.reptrack.ui.theme.RepTrackTheme
import edu.bu.reptrack.ui.components.UnitsPicker
import edu.bu.reptrack.ui.components.readableWidth
import java.util.Locale

/**
 * Connects the setup screen to its ViewModel and calls [onFinished] once setup is saved or skipped.
 * With [editing] it is the screen to change the saved stats from Profile, not the first setup.
 */
@Composable
fun GoalSetupRoute(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
    editing: Boolean = false,
    viewModel: GoalSetupViewModel = viewModel(factory = GoalSetupViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(state.isDone) {
        if (state.isDone) onFinished()
    }

    GoalSetupScreen(
        state = state,
        onHeightChange = viewModel::onHeightChange,
        onHeightFeetChange = viewModel::onHeightFeetChange,
        onHeightInchesChange = viewModel::onHeightInchesChange,
        onWeightChange = viewModel::onWeightChange,
        onGoalWeightChange = viewModel::onGoalWeightChange,
        onGoalSelected = viewModel::onGoalSelected,
        onPlaceSelected = viewModel::onPlaceSelected,
        onGenderSelected = viewModel::onGenderSelected,
        onStart = viewModel::save,
        onSkip = viewModel::skip,
        modifier = modifier,
        onUnitsChange = viewModel::onUnitsChange,
        onWeeklyMinutesChange = viewModel::onWeeklyMinutesChange,
        onWeeklyDistanceChange = viewModel::onWeeklyDistanceChange,
        editing = editing,
    )
}

/** The setup form. Stateless: it only draws [state] and reports events. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GoalSetupScreen(
    state: GoalSetupUiState,
    onHeightChange: (String) -> Unit,
    onHeightFeetChange: (String) -> Unit,
    onHeightInchesChange: (String) -> Unit,
    onWeightChange: (String) -> Unit,
    onGoalWeightChange: (String) -> Unit,
    onGoalSelected: (FitnessGoal) -> Unit,
    onPlaceSelected: (TrainingPlace) -> Unit,
    onGenderSelected: (Gender) -> Unit,
    onStart: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
    /** The units picker: pounds or kg, feet or cm, miles or km. */
    onUnitsChange: (UnitPrefs) -> Unit = {},
    onWeeklyMinutesChange: (String) -> Unit = {},
    onWeeklyDistanceChange: (String) -> Unit = {},
    /** Opened from Profile to change the saved stats: a Save button, and no plan card or skip. */
    editing: Boolean = false,
) {
    val focusManager = LocalFocusManager.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .readableWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 32.dp)
            .testTag("screen_goal_setup"),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(if (editing) R.string.edit_stats_title else R.string.setup_title)
                    .uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(if (editing) R.string.edit_stats_subtitle else R.string.setup_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Units come first, so the stats below are typed in the units the user wants.
        SectionLabel(R.string.setup_units_label)
        UnitsPicker(units = state.units, onChange = onUnitsChange)

        SectionLabel(R.string.setup_gender_label)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            Gender.entries.forEachIndexed { index, gender ->
                SegmentedButton(
                    selected = state.gender == gender,
                    onClick = { onGenderSelected(gender) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = Gender.entries.size),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("gender_${gender.name.lowercase()}"),
                ) {
                    Text(stringResource(gender.labelRes()))
                }
            }
        }
        if (state.gender == null) {
            Text(
                text = stringResource(R.string.setup_gender_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("gender_note"),
            )
        }

        if (state.units.height == HeightUnit.CM) {
            NumberField(
                value = state.height,
                onValueChange = onHeightChange,
                label = R.string.setup_height,
                unit = stringResource(R.string.unit_cm),
                error = state.heightError,
                rangeError = heightErrorText(state.units.height),
                tag = "field_height",
                imeAction = ImeAction.Next,
                onImeAction = { focusManager.moveFocus(FocusDirection.Down) },
            )
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                NumberField(
                    value = state.heightFeet,
                    onValueChange = onHeightFeetChange,
                    label = R.string.setup_height_feet,
                    unit = stringResource(R.string.unit_ft),
                    error = state.heightFeetError,
                    rangeError = heightErrorText(state.units.height),
                    tag = "field_height_feet",
                    imeAction = ImeAction.Next,
                    onImeAction = { focusManager.moveFocus(FocusDirection.Right) },
                    modifier = Modifier.weight(1f),
                )
                NumberField(
                    value = state.heightInches,
                    onValueChange = onHeightInchesChange,
                    label = R.string.setup_height_inches,
                    unit = stringResource(R.string.unit_in),
                    error = state.heightInchesError,
                    rangeError = stringResource(R.string.error_inches_range),
                    tag = "field_height_inches",
                    imeAction = ImeAction.Next,
                    onImeAction = { focusManager.moveFocus(FocusDirection.Down) },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(
                value = state.weight,
                onValueChange = onWeightChange,
                label = R.string.setup_weight,
                unit = state.units.weight.label,
                error = state.weightError,
                rangeError = bodyWeightErrorText(state.units.weight),
                tag = "field_weight",
                imeAction = ImeAction.Next,
                onImeAction = { focusManager.moveFocus(FocusDirection.Right) },
                modifier = Modifier.weight(1f),
            )
            NumberField(
                value = state.goalWeight,
                onValueChange = onGoalWeightChange,
                label = R.string.setup_goal_weight,
                unit = state.units.weight.label,
                error = state.goalWeightError,
                rangeError = bodyWeightErrorText(state.units.weight),
                otherError = if (state.goalWeightConflict) stringResource(R.string.setup_goal_weight_lose_error) else null,
                tag = "field_goal_weight",
                imeAction = ImeAction.Done,
                onImeAction = { focusManager.clearFocus() },
                modifier = Modifier.weight(1f),
            )
        }

        SectionLabel(R.string.setup_goal_label)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FitnessGoal.entries.forEach { goal ->
                FilterChip(
                    selected = state.goal == goal,
                    onClick = { onGoalSelected(goal) },
                    label = { Text(stringResource(goal.labelRes())) },
                )
            }
        }

        SectionLabel(R.string.setup_place_label)
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            TrainingPlace.entries.forEachIndexed { index, place ->
                SegmentedButton(
                    selected = state.place == place,
                    onClick = { onPlaceSelected(place) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = TrainingPlace.entries.size),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(place.labelRes()))
                }
            }
        }

        // Optional. Left empty, the rings on the Workouts tab use the defaults.
        SectionLabel(R.string.setup_weekly_label)
        Text(
            text = stringResource(
                R.string.setup_weekly_note,
                WeekRings.MINUTES_GOAL.toString(),
                Units.goalDistanceText(WeekRings.DISTANCE_GOAL_M, state.units.distance),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("weekly_goals_note"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField(
                value = state.weeklyMinutes,
                onValueChange = onWeeklyMinutesChange,
                label = R.string.setup_weekly_minutes,
                unit = stringResource(R.string.unit_min),
                error = state.weeklyMinutesError,
                rangeError = weeklyMinutesErrorText(),
                tag = "field_weekly_minutes",
                imeAction = ImeAction.Next,
                onImeAction = { focusManager.moveFocus(FocusDirection.Right) },
                modifier = Modifier.weight(1f),
                keyboardType = KeyboardType.Number,
                placeholder = WeekRings.MINUTES_GOAL.toString(),
            )
            NumberField(
                value = state.weeklyDistance,
                onValueChange = onWeeklyDistanceChange,
                label = R.string.setup_weekly_distance,
                unit = state.units.distance.label,
                error = state.weeklyDistanceError,
                rangeError = weeklyDistanceErrorText(state.units.distance),
                tag = "field_weekly_distance",
                imeAction = ImeAction.Done,
                onImeAction = { focusManager.clearFocus() },
                modifier = Modifier.weight(1f),
                placeholder = Units.goalDistanceNumber(WeekRings.DISTANCE_GOAL_M, state.units.distance),
            )
        }

        if (!editing) {
            PlanCard(plan = state.plan)

            Text(
                text = stringResource(R.string.setup_private_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Button(
            onClick = onStart,
            enabled = state.canSave,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp),
        ) {
            Text(stringResource(if (editing) R.string.edit_stats_save else R.string.setup_start))
        }
        if (!editing) {
            TextButton(
                onClick = onSkip,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text(stringResource(R.string.setup_skip))
            }
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    onValueChange: (String) -> Unit,
    label: Int,
    unit: String,
    error: FieldError?,
    rangeError: String,
    tag: String,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Decimal,
    /** Shown while the box is empty, like the default a weekly goal falls back to. */
    placeholder: String? = null,
    /** A problem with a valid number, such as a goal weight that doesn't fit the goal. */
    otherError: String? = null,
) {
    val errorText = when (error) {
        FieldError.NOT_A_NUMBER -> stringResource(R.string.error_not_number)
        FieldError.OUT_OF_RANGE -> rangeError
        FieldError.EMPTY, null -> null
    } ?: otherError
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(stringResource(label)) },
        suffix = { Text(unit) },
        placeholder = if (placeholder != null) {
            { Text(placeholder) }
        } else {
            null
        },
        isError = errorText != null,
        supportingText = if (errorText != null) {
            { Text(errorText) }
        } else {
            null
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
        keyboardActions = KeyboardActions(onAny = { onImeAction() }),
        modifier = modifier
            .fillMaxWidth()
            .testTag(tag),
    )
}

@Composable
private fun SectionLabel(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun PlanCard(plan: StarterPlan, modifier: Modifier = Modifier) {
    // Lime, like today's workout on the Workouts tab: this is the plan the user is about to start.
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.setup_plan_label),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = stringResource(R.string.plan_summary, stringResource(plan.type.labelRes()), plan.daysPerWeek),
                style = MaterialTheme.typography.headlineSmall,
                // TalkBack reads the new plan when the goal or place changes.
                modifier = Modifier
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("plan_summary"),
            )
            Text(
                text = stringResource(R.string.setup_plan_reason),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun GoalSetupScreenPreview() {
    RepTrackTheme {
        GoalSetupScreen(
            state = GoalSetupUiState(height = "178", weight = "82", goalWeight = "76", canSave = true),
            onHeightChange = {},
            onHeightFeetChange = {},
            onHeightInchesChange = {},
            onWeightChange = {},
            onGoalWeightChange = {},
            onGoalSelected = {},
            onPlaceSelected = {},
            onGenderSelected = {},
            onStart = {},
            onSkip = {},
        )
    }
}
