package edu.bu.reptrack.ui.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.bu.reptrack.R
import edu.bu.reptrack.domain.exercise.Exercise
import edu.bu.reptrack.domain.exercise.SwapSuggestion
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.ui.components.IconTile
import edu.bu.reptrack.ui.components.Overline
import edu.bu.reptrack.ui.components.VoltCard
import edu.bu.reptrack.ui.components.readableWidth
import edu.bu.reptrack.ui.units.liftWeightErrorText
import edu.bu.reptrack.ui.units.weightLabel

/**
 * Connects the exercise picker to its ViewModel, and closes it once the change is saved. During a
 * workout, [onSwapped] hands the swap back to the workout first.
 */
@Composable
fun ExercisePickerRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onSwapped: (from: String, to: String) -> Unit = { _, _ -> },
    viewModel: ExercisePickerViewModel = viewModel(factory = ExercisePickerViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.done) {
        if (state.done) {
            state.swapped?.let { (from, to) -> onSwapped(from, to) }
            onBack()
        }
    }
    ExercisePickerScreen(
        state = state,
        onBack = onBack,
        onQueryChange = viewModel::onQueryChange,
        onPick = viewModel::pick,
        // During a workout the weight is typed in the workout itself, so there is no weight box here.
        onWeightChange = if (state.fromWorkout) null else viewModel::onWeightChange,
        onKeepChange = viewModel::onKeepChange,
        modifier = modifier,
    )
}

/**
 * Picks an exercise from the wger catalog: to add to the routine, or to swap one out. When
 * swapping, suggestions come first, each with the muscles and equipment that make it a fit.
 * During a workout, "Keep for next time" changes the routine too. A typed name the catalog does
 * not have can be added as the user's own. Stateless.
 */
@Composable
fun ExercisePickerScreen(
    state: ExercisePickerUiState,
    onBack: () -> Unit,
    onQueryChange: (String) -> Unit,
    onPick: (name: String) -> Unit,
    modifier: Modifier = Modifier,
    /** Edits the weight planned for the picked exercise. Null: the screen has no weight box. */
    onWeightChange: ((String) -> Unit)? = null,
    /** Replaces the title, for a picker that is not about a routine. */
    title: String? = null,
    onKeepChange: (Boolean) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .readableWidth()
            .testTag("screen_exercise_picker"),
    ) {
        Row(
            modifier = Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("picker_back")) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.plan_back))
            }
            val replacing = state.replacing
            Text(
                text = title ?: if (replacing != null) {
                    stringResource(R.string.picker_swap_title, replacing)
                } else {
                    stringResource(R.string.picker_add_title, state.routineName)
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .padding(start = 4.dp)
                    .semantics { heading() }
                    .testTag("picker_title"),
            )
        }
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            label = { Text(stringResource(R.string.exercises_search)) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("picker_search"),
        )
        if (onWeightChange != null) {
            OutlinedTextField(
                value = state.weightInput,
                onValueChange = onWeightChange,
                label = { Text(stringResource(R.string.picker_weight_label, weightLabel())) },
                supportingText = {
                    Text(if (state.weightError) liftWeightErrorText() else stringResource(R.string.picker_weight_hint))
                },
                isError = state.weightError,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .testTag("picker_weight"),
            )
        }
        if (state.canKeep) {
            KeepRow(keep = state.keep, routineName = state.routineName, onKeepChange = onKeepChange)
        }
        if (state.saveFailed) {
            Text(
                text = stringResource(R.string.plan_save_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("picker_save_failed"),
            )
        }
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.customName?.let { name ->
                item(key = "custom") {
                    PickRow(
                        title = stringResource(R.string.picker_custom, name),
                        subtitle = null,
                        onClick = { onPick(name) },
                        tag = "picker_custom",
                    )
                }
            }
            if (state.catalogEmpty) {
                item(key = "empty") {
                    Text(
                        text = stringResource(R.string.picker_catalog_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("picker_catalog_empty"),
                    )
                }
            }
            if (state.suggestions.isNotEmpty()) {
                item(key = "suggested_header") {
                    Header(
                        when (state.place) {
                            TrainingPlace.GYM -> R.string.picker_suggested_gym
                            TrainingPlace.HOME -> R.string.picker_suggested_home
                        },
                    )
                }
                itemsIndexed(state.suggestions, key = { _, suggestion -> "suggested_${suggestion.name}" }) { index, suggestion ->
                    SuggestionRow(suggestion = suggestion, index = index, onPick = onPick)
                }
            }
            if (state.results.isNotEmpty()) {
                item(key = "all_header") { Header(R.string.picker_all) }
                items(state.results, key = { "all_${it.id}" }) { exercise ->
                    ExercisePickRow(exercise = exercise, onPick = onPick)
                }
            }
        }
    }
}

@Composable
private fun Header(text: Int) {
    Overline(
        text = stringResource(text),
        modifier = Modifier
            .padding(top = 8.dp)
            .semantics { heading() },
    )
}

/** Ticked: the swap changes the routine as well, not just this workout. */
@Composable
private fun KeepRow(keep: Boolean, routineName: String, onKeepChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .heightIn(min = 48.dp)
            .toggleable(value = keep, role = Role.Checkbox, onValueChange = onKeepChange)
            .padding(horizontal = 12.dp)
            .testTag("picker_keep"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // The whole row is the checkbox, so the box itself does not take taps.
        Checkbox(checked = keep, onCheckedChange = null)
        Column(modifier = Modifier.weight(1f)) {
            Text(stringResource(R.string.picker_keep), style = MaterialTheme.typography.bodyLarge)
            Text(
                text = if (keep) {
                    stringResource(R.string.picker_keep_on, routineName)
                } else {
                    stringResource(R.string.picker_keep_off)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A suggestion, with why it fits: "Chest, Triceps · Dumbbell", or "Bodyweight" for no equipment. */
@Composable
private fun SuggestionRow(suggestion: SwapSuggestion, index: Int, onPick: (String) -> Unit) {
    val equipment = suggestion.equipment.joinToString(", ").ifEmpty { stringResource(R.string.exercises_bodyweight) }
    val muscles = suggestion.muscles.take(2).joinToString(", ")
    PickRow(
        title = suggestion.name,
        subtitle = listOf(muscles, equipment).filter { it.isNotBlank() }.joinToString(" · "),
        onClick = { onPick(suggestion.name) },
        tag = "picker_suggestion_$index",
    )
}

@Composable
private fun ExercisePickRow(exercise: Exercise, onPick: (String) -> Unit) {
    val equipment = exercise.equipment.joinToString(", ").ifEmpty { stringResource(R.string.exercises_bodyweight) }
    val muscles = exercise.muscles.take(2).joinToString(", ").ifEmpty { exercise.category }
    PickRow(
        title = exercise.name,
        subtitle = listOf(muscles, equipment).filter { it.isNotBlank() }.joinToString(" · "),
        onClick = { onPick(exercise.name) },
        tag = "picker_exercise_${exercise.id}",
    )
}

@Composable
private fun PickRow(title: String, subtitle: String?, onClick: () -> Unit, tag: String) {
    VoltCard(
        contentPadding = 12.dp,
        modifier = Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .testTag(tag),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconTile(
                icon = R.drawable.ic_add,
                tint = MaterialTheme.colorScheme.primary,
                container = MaterialTheme.colorScheme.surfaceContainerHigh,
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
