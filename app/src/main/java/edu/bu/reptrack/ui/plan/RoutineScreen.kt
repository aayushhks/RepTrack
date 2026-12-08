package edu.bu.reptrack.ui.plan

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.bu.reptrack.R
import edu.bu.reptrack.domain.exercise.Exercise
import edu.bu.reptrack.domain.profile.formatKg
import edu.bu.reptrack.domain.units.Units
import edu.bu.reptrack.domain.units.WeightUnit
import edu.bu.reptrack.domain.workout.ShareExercise
import edu.bu.reptrack.domain.workout.ShareText
import edu.bu.reptrack.ui.components.Overline
import edu.bu.reptrack.ui.components.VoltCard
import edu.bu.reptrack.ui.components.readableWidth
import edu.bu.reptrack.ui.components.shareText
import edu.bu.reptrack.ui.theme.RepTrackTheme
import edu.bu.reptrack.ui.theme.statStyle
import edu.bu.reptrack.ui.units.LocalUnits
import edu.bu.reptrack.ui.units.liftWeightErrorText
import edu.bu.reptrack.ui.units.weightLabel
import edu.bu.reptrack.ui.units.weightText
import java.util.Locale

/** Connects the routine screen to its ViewModel. */
@Composable
fun RoutineRoute(
    onBack: () -> Unit,
    onStart: (routineId: String) -> Unit,
    onAdd: (routineId: String) -> Unit,
    onSwap: (routineId: String, index: Int) -> Unit,
    onHowTo: (exerciseName: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RoutineViewModel = viewModel(factory = RoutineViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state.deleted) {
        if (state.deleted) onBack()
    }
    RoutineScreen(
        state = state,
        onBack = onBack,
        onDelete = viewModel::delete,
        onRename = viewModel::rename,
        onStart = { onStart(viewModel.routineId) },
        onAdd = { onAdd(viewModel.routineId) },
        onSwap = { index -> onSwap(viewModel.routineId, index) },
        onRemove = viewModel::remove,
        onMoveUp = viewModel::moveUp,
        onMoveDown = viewModel::moveDown,
        onReorder = viewModel::reorder,
        onReset = viewModel::reset,
        onHowTo = onHowTo,
        onEditWeight = viewModel::editWeight,
        onWeightInput = viewModel::onWeightInput,
        onSaveWeight = viewModel::saveWeight,
        onDismissWeight = viewModel::dismissWeight,
        modifier = modifier,
    )
}

/**
 * One routine and its exercises, each with its muscles and equipment from the wger catalog. Tap
 * an exercise to see how to do it (photos and steps); the ⋮ menu swaps, moves or removes it.
 * Stateless.
 */
@Composable
fun RoutineScreen(
    state: RoutineUiState,
    onBack: () -> Unit,
    onStart: () -> Unit,
    onAdd: () -> Unit,
    onSwap: (index: Int) -> Unit,
    onRemove: (index: Int) -> Unit,
    onMoveUp: (index: Int) -> Unit,
    onMoveDown: (index: Int) -> Unit,
    onReset: () -> Unit,
    onHowTo: (exerciseName: String) -> Unit,
    modifier: Modifier = Modifier,
    /** The planned weight of the exercise at an index: opens its dialog. */
    onEditWeight: (index: Int) -> Unit = {},
    onWeightInput: (String) -> Unit = {},
    onSaveWeight: () -> Unit = {},
    onDismissWeight: () -> Unit = {},
    /** The user dragged the exercises into a new order: the names, in that order. */
    onReorder: (List<String>) -> Unit = {},
    /** The user confirmed deleting this routine. */
    onDelete: () -> Unit = {},
    /** The user typed a new name for this routine. */
    onRename: (String) -> Unit = {},
) {
    // Saveable, so the dialogs are still open after the phone is rotated.
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    if (renaming) {
        RoutineNameDialog(
            title = stringResource(R.string.plan_rename_title),
            initial = state.name,
            confirmLabel = stringResource(R.string.plan_save),
            onConfirm = { name ->
                renaming = false
                onRename(name)
            },
            onDismiss = { renaming = false },
        )
    }
    if (confirmDelete) {
        DeleteRoutineDialog(
            name = state.name,
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false },
        )
    }
    state.editingWeight?.let { editing ->
        WeightDialog(editing, onWeightInput, onSaveWeight, onDismissWeight)
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("screen_routine"),
    ) {
        Row(
            modifier = Modifier
                .readableWidth()
                .padding(start = 8.dp, end = 8.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("routine_back")) {
                Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.plan_back))
            }
            if (state.name.isNotEmpty()) {
                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        text = state.name.uppercase(Locale.getDefault()),
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier
                            .semantics { heading() }
                            .testTag("routine_name"),
                    )
                    val count = stringResource(R.string.workouts_exercise_count, state.exercises.size)
                    Text(
                        text = if (state.isEdited) stringResource(R.string.plan_routine_summary, count, stringResource(R.string.plan_edited)) else count,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.exercises.isNotEmpty()) {
                    val context = LocalContext.current
                    val unit = LocalUnits.current.weight
                    val chooser = stringResource(R.string.share_chooser)
                    IconButton(
                        onClick = { shareText(context, state.name, routineShareText(context, state, unit), chooser) },
                        modifier = Modifier.testTag("routine_share"),
                    ) {
                        Icon(painterResource(R.drawable.ic_share), contentDescription = stringResource(R.string.share_workout))
                    }
                }
                if (state.isOwn) {
                    RoutineMenu(
                        name = state.name,
                        canDelete = state.canDelete,
                        onRename = { renaming = true },
                        onDelete = { confirmDelete = true },
                    )
                }
            }
        }

        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.notFound -> Text(
                text = stringResource(R.string.routine_not_found),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .readableWidth()
                    .padding(20.dp)
                    .testTag("routine_not_found"),
            )
            else -> RoutineContent(state, onStart, onAdd, onSwap, onRemove, onMoveUp, onMoveDown, onReset, onHowTo, onEditWeight, onReorder)
        }
    }
}

/** The ⋮ menu in the header of one of the user's own routines. */
@Composable
private fun RoutineMenu(name: String, canDelete: Boolean, onRename: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("routine_menu")) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.routine_more, name))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.plan_rename)) },
                onClick = {
                    open = false
                    onRename()
                },
                modifier = Modifier.testTag("routine_rename"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.plan_delete)) },
                onClick = {
                    open = false
                    onDelete()
                },
                enabled = canDelete,
                modifier = Modifier.testTag("routine_delete"),
            )
        }
    }
}

@Composable
private fun DeleteRoutineDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.plan_delete_title, name)) },
        text = { Text(stringResource(R.string.plan_delete_message)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("routine_delete_confirm")) {
                Text(stringResource(R.string.plan_delete), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.plan_cancel)) }
        },
    )
}

/** The words to send for a saved workout: its name, then every exercise with its planned weight if it has one. */
private fun routineShareText(context: android.content.Context, state: RoutineUiState, unit: WeightUnit): String =
    ShareText.workout(
        name = state.name,
        subtitle = null,
        exercises = state.exercises.map { exercise ->
            ShareExercise(
                name = exercise.name,
                details = listOfNotNull(exercise.targetKg?.let { Units.weightText(it, unit) }),
            )
        },
        footer = context.getString(R.string.share_footer),
    )

@Composable
private fun RoutineContent(
    state: RoutineUiState,
    onStart: () -> Unit,
    onAdd: () -> Unit,
    onSwap: (index: Int) -> Unit,
    onRemove: (index: Int) -> Unit,
    onMoveUp: (index: Int) -> Unit,
    onMoveDown: (index: Int) -> Unit,
    onReset: () -> Unit,
    onHowTo: (exerciseName: String) -> Unit,
    onEditWeight: (index: Int) -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    Column(
        modifier = Modifier
            .readableWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Button(
            onClick = onStart,
            enabled = state.canStart,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag("routine_start"),
        ) {
            Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.routine_start), style = MaterialTheme.typography.titleMedium)
        }
        if (state.saveFailed) {
            Text(
                text = stringResource(R.string.plan_save_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("routine_save_failed"),
            )
        }
        Overline(
            stringResource(R.string.routine_exercises),
            modifier = Modifier
                .padding(top = 8.dp)
                .semantics { heading() },
        )
        if (state.catalogEmpty) {
            Text(
                text = stringResource(R.string.routine_catalog_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("routine_catalog_empty"),
            )
        }
        if (state.exercises.isEmpty()) {
            Text(
                text = stringResource(R.string.routine_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("routine_empty"),
            )
        }
        if (state.exercises.size > 1) {
            Text(
                text = stringResource(R.string.routine_reorder_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("routine_reorder_hint"),
            )
        }
        ExerciseList(
            state = state,
            onOpen = { name -> onHowTo(name) },
            onSwap = onSwap,
            onEditWeight = onEditWeight,
            onMoveUp = onMoveUp,
            onMoveDown = onMoveDown,
            onRemove = onRemove,
            onReorder = onReorder,
        )
        OutlinedButton(
            onClick = onAdd,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("routine_add"),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(stringResource(R.string.routine_add))
        }
        if (state.isEdited) {
            TextButton(onClick = onReset, modifier = Modifier.testTag("routine_reset")) {
                Text(stringResource(R.string.routine_reset))
            }
        }
        if (state.exercises.any { it.match != null }) {
            Text(
                text = stringResource(R.string.routine_credit),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The exercises in order. Hold one until it buzzes, then slide it up or down: it gets an outline
 * and the others make room. Letting go saves the new order. The ⋮ menu still moves an exercise
 * a place at a time, for anyone who can not drag.
 */
@Composable
private fun ExerciseList(
    state: RoutineUiState,
    onOpen: (name: String) -> Unit,
    onSwap: (index: Int) -> Unit,
    onEditWeight: (index: Int) -> Unit,
    onMoveUp: (index: Int) -> Unit,
    onMoveDown: (index: Int) -> Unit,
    onRemove: (index: Int) -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    // The order shown while dragging. It starts from the saved order again whenever that changes, or a save fails.
    val order = remember(state.exercises, state.saveFailed) { mutableStateOf(state.exercises) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableMapOf<String, Int>() }
    val gap = with(LocalDensity.current) { LIST_GAP.toPx() }
    val haptic = LocalHapticFeedback.current
    val outline = MaterialTheme.colorScheme.primary

    fun finishDrag() {
        val names = order.value.map { it.name }
        dragged = null
        dragOffset = 0f
        if (names != state.exercises.map { it.name }) onReorder(names)
    }

    Column(verticalArrangement = Arrangement.spacedBy(LIST_GAP)) {
        order.value.forEachIndexed { index, exercise ->
            key(exercise.name) {
                val isDragged = dragged == exercise.name
                ExerciseRow(
                    number = index + 1,
                    exercise = exercise,
                    canMoveUp = index > 0,
                    canMoveDown = index < order.value.lastIndex,
                    canRemove = state.canRemove,
                    onOpen = { onOpen(exercise.name) },
                    onSwap = { onSwap(index) },
                    onEditWeight = { onEditWeight(index) },
                    onMoveUp = { onMoveUp(index) },
                    onMoveDown = { onMoveDown(index) },
                    onRemove = { onRemove(index) },
                    modifier = Modifier
                        .onSizeChanged { heights[exercise.name] = it.height }
                        .zIndex(if (isDragged) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragged) dragOffset else 0f
                            scaleX = if (isDragged) 1.02f else 1f
                            scaleY = if (isDragged) 1.02f else 1f
                        }
                        .then(if (isDragged) Modifier.border(2.dp, outline, MaterialTheme.shapes.medium) else Modifier)
                        .pointerInput(exercise.name, state.exercises, state.saveFailed) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragged = exercise.name
                                    dragOffset = 0f
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragOffset += amount.y
                                    // Each time the row passes the middle of its neighbor, they trade places.
                                    while (true) {
                                        val list = order.value
                                        val at = list.indexOfFirst { it.name == exercise.name }
                                        val neighbor = when {
                                            dragOffset > 0 -> list.getOrNull(at + 1)
                                            dragOffset < 0 -> list.getOrNull(at - 1)
                                            else -> null
                                        } ?: break
                                        val step = (heights[neighbor.name] ?: 0) + gap
                                        if (step <= gap || kotlin.math.abs(dragOffset) <= step / 2) break
                                        val to = if (dragOffset > 0) at + 1 else at - 1
                                        order.value = list.toMutableList().apply { add(to, removeAt(at)) }
                                        dragOffset += if (dragOffset > 0) -step else step
                                    }
                                },
                                onDragEnd = { finishDrag() },
                                onDragCancel = { finishDrag() },
                            )
                        },
                )
            }
        }
    }
}

private val LIST_GAP = 10.dp

/** One exercise: its number, name, muscles and equipment, and a ⋮ menu. */
@Composable
private fun ExerciseRow(
    number: Int,
    exercise: RoutineExerciseUi,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canRemove: Boolean,
    onOpen: () -> Unit,
    onSwap: () -> Unit,
    onEditWeight: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    VoltCard(
        contentPadding = 12.dp,
        modifier = modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = stringResource(R.string.routine_open_how_to), role = Role.Button, onClick = onOpen)
            .testTag("routine_exercise_$number"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(
                modifier = Modifier.size(40.dp),
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(text = number.toString(), style = statStyle(22.sp))
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(exercise.name, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = exercise.match?.let { matchDetail(it) } ?: stringResource(R.string.routine_not_in_catalog),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = exercise.targetKg?.let { stringResource(R.string.routine_target_weight, weightText(it)) }
                        ?: stringResource(R.string.routine_no_target_weight),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (exercise.targetKg != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("routine_weight_$number"),
                )
            }
            ExerciseMenu(
                name = exercise.name,
                number = number,
                canMoveUp = canMoveUp,
                canMoveDown = canMoveDown,
                canRemove = canRemove,
                onSwap = onSwap,
                onEditWeight = onEditWeight,
                onMoveUp = onMoveUp,
                onMoveDown = onMoveDown,
                onRemove = onRemove,
            )
        }
    }
}

/** "Chest, Triceps · Barbell", or "Bodyweight" when it needs no equipment. */
@Composable
private fun matchDetail(exercise: Exercise): String {
    val equipment = exercise.equipment.joinToString(", ").ifEmpty { stringResource(R.string.exercises_bodyweight) }
    val muscles = exercise.muscles.take(2).joinToString(", ").ifEmpty { exercise.category }
    return listOf(muscles, equipment).filter { it.isNotBlank() }.joinToString(" · ")
}

@Composable
private fun ExerciseMenu(
    name: String,
    number: Int,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    canRemove: Boolean,
    onSwap: () -> Unit,
    onEditWeight: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("routine_menu_$number")) {
            Icon(painterResource(R.drawable.ic_more_vert), contentDescription = stringResource(R.string.routine_more, name))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.routine_swap)) },
                onClick = { open = false; onSwap() },
                modifier = Modifier.testTag("routine_swap_$number"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.routine_set_weight)) },
                onClick = { open = false; onEditWeight() },
                modifier = Modifier.testTag("routine_set_weight_$number"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.routine_move_up)) },
                onClick = { open = false; onMoveUp() },
                enabled = canMoveUp,
                modifier = Modifier.testTag("routine_up_$number"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.routine_move_down)) },
                onClick = { open = false; onMoveDown() },
                enabled = canMoveDown,
                modifier = Modifier.testTag("routine_down_$number"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.routine_remove)) },
                onClick = { open = false; onRemove() },
                enabled = canRemove,
                modifier = Modifier.testTag("routine_remove_$number"),
            )
        }
    }
}

/** The weight planned for one exercise. An empty box clears it. */
@Composable
private fun WeightDialog(
    editing: WeightEditUi,
    onInput: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.routine_weight_title, editing.exercise)) },
        text = {
            OutlinedTextField(
                value = editing.input,
                onValueChange = onInput,
                label = { Text(stringResource(R.string.picker_weight_label, weightLabel())) },
                supportingText = {
                    Text(if (editing.error) liftWeightErrorText() else stringResource(R.string.routine_weight_hint))
                },
                isError = editing.error,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.testTag("routine_weight_input"),
            )
        },
        confirmButton = {
            TextButton(onClick = onSave, modifier = Modifier.testTag("routine_weight_save")) {
                Text(stringResource(R.string.routine_weight_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.session_cancel)) }
        },
    )
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun RoutineScreenPreview() {
    val bench = Exercise(73, "Bench Press", "", "Chest", listOf("Chest", "Triceps"), listOf("Barbell"), null)
    RepTrackTheme {
        RoutineScreen(
            state = RoutineUiState(
                isLoading = false,
                routineId = "upper",
                name = "Upper body",
                exercises = listOf(RoutineExerciseUi("Bench press", bench), RoutineExerciseUi("Barbell row", null)),
                isEdited = true,
            ),
            onBack = {},
            onStart = {},
            onAdd = {},
            onSwap = {},
            onRemove = {},
            onMoveUp = {},
            onMoveDown = {},
            onReset = {},
            onHowTo = {},
        )
    }
}
