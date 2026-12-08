package edu.bu.reptrack.ui.workouts

import android.text.format.DateUtils
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.bu.reptrack.R
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.StarterPlan
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.domain.profile.WeightGoalGap
import edu.bu.reptrack.domain.profile.weightGoalGap
import edu.bu.reptrack.ui.run.RunInProgress
import edu.bu.reptrack.ui.units.distanceLabel
import edu.bu.reptrack.ui.units.distanceNumber
import edu.bu.reptrack.ui.units.weightNumber
import edu.bu.reptrack.ui.units.weightText
import edu.bu.reptrack.domain.workout.PlanDay
import edu.bu.reptrack.domain.workout.StarterRoutines
import edu.bu.reptrack.domain.workout.SuggestedRoutine
import edu.bu.reptrack.domain.workout.UnfinishedWorkout
import edu.bu.reptrack.domain.workout.WeekActivity
import edu.bu.reptrack.domain.workout.WorkoutTemplate
import edu.bu.reptrack.ui.components.GoalRing
import edu.bu.reptrack.ui.components.IconTile
import edu.bu.reptrack.ui.components.Overline
import edu.bu.reptrack.ui.components.VoltCard
import edu.bu.reptrack.ui.components.labelRes
import edu.bu.reptrack.ui.components.readableWidth
import edu.bu.reptrack.ui.plan.RoutineNameDialog
import edu.bu.reptrack.ui.theme.RepTrackTheme
import edu.bu.reptrack.ui.theme.statStyle
import java.text.DateFormat
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

/** Connects the Workouts tab to its ViewModel. */
@Composable
fun WorkoutsRoute(
    onStartWorkout: (routineId: String) -> Unit,
    onResumeWorkout: (UnfinishedWorkout) -> Unit,
    onStartRun: () -> Unit,
    onSetUpPlan: () -> Unit,
    onOpenPlan: (place: TrainingPlace) -> Unit,
    onOpenRoutine: (routineId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WorkoutsViewModel = viewModel(factory = WorkoutsViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val runInProgress by viewModel.runInProgress.collectAsStateWithLifecycle()
    WorkoutsScreen(
        state = state,
        runInProgress = runInProgress,
        onPlaceSelected = viewModel::onPlaceSelected,
        onStartWorkout = onStartWorkout,
        onStartRun = onStartRun,
        onSetUpPlan = onSetUpPlan,
        onOpenPlan = { onOpenPlan(state.place) },
        onOpenRoutine = onOpenRoutine,
        onCreateRoutine = viewModel::createRoutine,
        onAddSuggested = viewModel::addSuggested,
        onCreatedRoutineOpened = viewModel::onCreatedRoutineOpened,
        onResumeWorkout = onResumeWorkout,
        onSaveUnfinished = viewModel::saveUnfinished,
        modifier = modifier,
    )
}

/**
 * Workouts tab: the streak, the goal and this week, then today's workout in a lime card,
 * the plan's other routines and a walk or run. Stateless.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutsScreen(
    state: WorkoutsUiState,
    onPlaceSelected: (TrainingPlace) -> Unit,
    onStartWorkout: (routineId: String) -> Unit,
    onStartRun: () -> Unit,
    onSetUpPlan: () -> Unit,
    modifier: Modifier = Modifier,
    /** Opens the week plan: training days and which routine goes on which day. */
    onOpenPlan: () -> Unit = {},
    /** Opens a routine to see and edit its exercises. */
    onOpenRoutine: (routineId: String) -> Unit = {},
    /** Makes an empty routine with this name on the user's own plan. */
    onCreateRoutine: (name: String) -> Unit = {},
    /** Adds one of the suggested routines, by id, to the user's own plan. */
    onAddSuggested: (id: String) -> Unit = {},
    /** The new routine was opened, so its id can be forgotten. */
    onCreatedRoutineOpened: () -> Unit = {},
    /** Picks up the workout that was left unfinished. */
    onResumeWorkout: (UnfinishedWorkout) -> Unit = {},
    /** Saves the workout that was left unfinished to history, as it was. */
    onSaveUnfinished: () -> Unit = {},
    /** The walk or run being recorded, if any. Its card goes back to it instead of starting one. */
    runInProgress: RunInProgress? = null,
) {
    var showNewRoutine by rememberSaveable { mutableStateOf(false) }
    var showSuggested by rememberSaveable { mutableStateOf(false) }
    // The suggested workout the user tapped, waiting for them to confirm. Kept on rotation.
    var confirmSuggestedId by rememberSaveable { mutableStateOf<String?>(null) }

    // A routine the user just made opens right away, so its exercises can be added.
    LaunchedEffect(state.createdRoutineId) {
        state.createdRoutineId?.let { id ->
            onOpenRoutine(id)
            onCreatedRoutineOpened()
        }
    }
    if (showNewRoutine) {
        RoutineNameDialog(
            title = stringResource(R.string.plan_new_routine),
            initial = "",
            confirmLabel = stringResource(R.string.plan_create),
            onConfirm = { name ->
                showNewRoutine = false
                onCreateRoutine(name)
            },
            onDismiss = { showNewRoutine = false },
        )
    }
    if (showSuggested) {
        SuggestedRoutinesDialog(
            routines = state.suggestedRoutines,
            onPick = { id ->
                showSuggested = false
                confirmSuggestedId = id
            },
            onDismiss = { showSuggested = false },
        )
    }
    state.suggestedRoutines.firstOrNull { it.id == confirmSuggestedId }?.let { routine ->
        AddSuggestedDialog(
            routine = routine,
            makesPlanOwn = !state.isCustomPlan,
            onConfirm = {
                confirmSuggestedId = null
                onAddSuggested(routine.id)
            },
            onBack = {
                confirmSuggestedId = null
                showSuggested = true
            },
            onDismiss = { confirmSuggestedId = null },
        )
    }
    if (state.isLoading) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("screen_workouts"),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator()
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .readableWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp)
            .testTag("screen_workouts"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Header(streakDays = state.streakDays, today = state.week.firstOrNull { it.isToday }?.date)

        // A workout left unfinished comes first: its sets are saved and waiting.
        state.unfinished?.let { unfinished ->
            UnfinishedCard(
                unfinished = unfinished,
                onResume = { onResumeWorkout(unfinished) },
                onSave = onSaveUnfinished,
            )
        }

        val profile = state.profile
        if (profile != null) {
            GoalCard(profile = profile, goalProgress = state.goalProgress)
        } else {
            SetUpPlanCard(onSetUpPlan = onSetUpPlan)
        }

        // This week's rings and its days, done or missed.
        if (state.week.isNotEmpty()) ThisWeekCard(rings = state.rings, week = state.week)

        // The user's own plan is the same at the gym and at home, so there is nothing to switch. Without a plan there is nothing to switch either.
        if (!state.isCustomPlan && profile != null) SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            TrainingPlace.entries.forEachIndexed { index, place ->
                SegmentedButton(
                    selected = state.place == place,
                    onClick = { onPlaceSelected(place) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = TrainingPlace.entries.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        activeBorderColor = MaterialTheme.colorScheme.primaryContainer,
                        inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    icon = {},
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(stringResource(place.labelRes()))
                }
            }
        }

        val next = state.nextRoutine
        if (profile != null && next != null) {
            TodayCard(
                planName = if (state.isCustomPlan) stringResource(R.string.plan_built_by_you) else stringResource(state.plan.type.labelRes()),
                daysPerWeek = state.trainingDays.size,
                routine = next,
                workoutsThisWeek = state.workoutsThisWeek,
                onStart = { onStartWorkout(next.id) },
                onOpen = { onOpenRoutine(next.id) },
            )
            WeekPlanCard(week = state.weekPlan, onOpen = onOpenPlan)
            if (state.otherRoutines.isNotEmpty()) {
                SectionLabel(R.string.workouts_routines_label)
                RoutineList(routines = state.otherRoutines, onStartWorkout = onStartWorkout, onOpenRoutine = onOpenRoutine)
            }
        } else {
            // With no plan there are no workouts to suggest: only what the user makes themselves shows.
            if (state.weekPlan.isNotEmpty()) WeekPlanCard(week = state.weekPlan, onOpen = onOpenPlan)
            if (state.routines.isNotEmpty()) {
                SectionLabel(R.string.workouts_routines_label)
                RoutineList(routines = state.routines, onStartWorkout = onStartWorkout, onOpenRoutine = onOpenRoutine)
            }
        }

        SectionLabel(R.string.workouts_build_label)
        if (state.saveFailed) {
            Text(
                text = stringResource(R.string.plan_save_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("workouts_save_failed"),
            )
        }
        // Making your own workout is the main way to build a plan, so it is the big button here.
        Button(
            onClick = { showNewRoutine = true },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp)
                .testTag("new_routine"),
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.workouts_new_routine_title), style = MaterialTheme.typography.titleMedium)
        }
        if (state.suggestedRoutines.isNotEmpty()) {
            TextButton(
                onClick = { showSuggested = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("suggested_routines"),
            ) {
                Text(stringResource(R.string.workouts_suggested_title))
            }
        }

        SectionLabel(R.string.workouts_cardio_label)
        RunRow(inProgress = runInProgress, onStart = onStartRun)
    }
}

/** Extra routines to pick from. Picking one asks before it is added to the user's plan. */
@Composable
private fun SuggestedRoutinesDialog(routines: List<SuggestedRoutine>, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workouts_suggested_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.workouts_suggested_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                routines.forEach { routine ->
                    VoltCard(
                        contentPadding = 12.dp,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(role = Role.Button, onClick = { onPick(routine.id) })
                            .heightIn(min = 56.dp)
                            .testTag("suggested_${routine.id}"),
                    ) {
                        Text(routine.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = routine.exercises.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.session_cancel)) }
        },
    )
}

/**
 * Asks before a suggested workout is added, since adding it changes the user's workouts (and, on
 * the suggested plan, makes the plan their own). Back returns to the list.
 */
@Composable
private fun AddSuggestedDialog(
    routine: SuggestedRoutine,
    makesPlanOwn: Boolean,
    onConfirm: () -> Unit,
    onBack: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.workouts_suggested_confirm_title, routine.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = routine.exercises.joinToString(", "), style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = stringResource(R.string.workouts_suggested_confirm_message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (makesPlanOwn) {
                    Text(
                        text = stringResource(R.string.workouts_suggested_confirm_own_plan),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("suggested_confirm_add")) {
                Text(stringResource(R.string.workouts_suggested_add))
            }
        },
        dismissButton = {
            TextButton(onClick = onBack, modifier = Modifier.testTag("suggested_confirm_back")) {
                Text(stringResource(R.string.workouts_suggested_back))
            }
        },
    )
}

@Composable
private fun Header(streakDays: Int, today: LocalDate?) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Bottom,
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            if (today != null) {
                Text(
                    text = DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()).format(today),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.workouts_greeting).uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        if (streakDays > 0) {
            val streakText = pluralStringResource(R.plurals.streak_days, streakDays, streakDays)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    // The tag goes first: clearAndSetSemantics would also clear a tag set after it.
                    .testTag("streak")
                    .clearAndSetSemantics { contentDescription = streakText },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_flame),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(text = streakDays.toString(), style = statStyle(18.sp))
                    Text(
                        text = stringResource(R.string.workouts_streak_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** The goal ring, the weight from now to the goal, and this week's days. */
@Composable
private fun GoalCard(profile: UserProfile, goalProgress: Float?) {
    VoltCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val progress = goalProgress ?: 0f
            GoalRing(
                progress = progress,
                description = stringResource(R.string.workouts_goal_ring, (progress * 100).toInt()),
            )
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = stringResource(R.string.workouts_goal, stringResource(profile.goal.labelRes())),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(
                        R.string.workouts_weight_from_to,
                        weightNumber(profile.weightKg),
                        weightText(profile.goalWeightKg),
                    ),
                    style = statStyle(30.sp),
                )
                Text(
                    text = weightGapText(profile),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("weight_gap"),
                )
            }
        }
    }
}

@Composable
private fun weightGapText(profile: UserProfile): String =
    when (val gap = weightGoalGap(profile.weightKg, profile.goalWeightKg)) {
        is WeightGoalGap.ToLose -> stringResource(R.string.workouts_weight_to_lose, weightText(gap.kg))
        is WeightGoalGap.ToGain -> stringResource(R.string.workouts_weight_to_gain, weightText(gap.kg))
        WeightGoalGap.AtGoal -> stringResource(R.string.workouts_weight_at_goal)
    }

/**
 * A workout that was started but never finished, for example because the app was closed from
 * recent apps. Resume opens it with its sets; Save puts it in the history as it was.
 */
@Composable
private fun UnfinishedCard(unfinished: UnfinishedWorkout, onResume: () -> Unit, onSave: () -> Unit) {
    val name = unfinished.session.name
    // Just the time if it was today, the date if it was before.
    val lastSet = DateUtils.formatSameDayTime(
        unfinished.lastSetAt,
        System.currentTimeMillis(),
        DateFormat.MEDIUM,
        DateFormat.SHORT,
    ).toString()
    val resumeLabel = stringResource(R.string.workouts_resume_description, name)
    val saveLabel = stringResource(R.string.workouts_save_unfinished_description, name)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("unfinished_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Overline(stringResource(R.string.workouts_unfinished_label), color = MaterialTheme.colorScheme.primary)
            Text(
                text = name,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = pluralStringResource(R.plurals.workouts_unfinished_summary, unfinished.setCount, unfinished.setCount, lastSet),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("unfinished_summary"),
            )
            Text(
                text = stringResource(R.string.workouts_unfinished_message),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    onClick = onSave,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = saveLabel }
                        .testTag("save_unfinished"),
                ) {
                    Text(stringResource(R.string.workouts_save_unfinished), textAlign = TextAlign.Center)
                }
                Button(
                    onClick = onResume,
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .semantics { contentDescription = resumeLabel }
                        .testTag("resume_workout"),
                ) {
                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.workouts_resume), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

/** The one loud element on the tab: today's workout on a lime card, with Start. */
@Composable
private fun TodayCard(
    planName: String,
    daysPerWeek: Int,
    routine: WorkoutTemplate,
    workoutsThisWeek: Int,
    onStart: () -> Unit,
    onOpen: () -> Unit,
) {
    val onHero = MaterialTheme.colorScheme.onPrimaryContainer
    val startLabel = stringResource(R.string.workouts_start_routine, routine.name)
    val openLabel = stringResource(R.string.workouts_edit_routine_description, routine.name)
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("today_card"),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = onHero,
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Overline(stringResource(R.string.workouts_plan_label), color = onHero, modifier = Modifier.weight(1f))
                Text(
                    text = stringResource(R.string.workouts_week_progress, minOf(workoutsThisWeek, daysPerWeek), daysPerWeek),
                    style = MaterialTheme.typography.labelMedium,
                    color = onHero,
                )
            }
            Text(
                text = planName,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier
                    .semantics { heading() }
                    .testTag("plan_name"),
            )
            Text(
                text = stringResource(R.string.plan_days, daysPerWeek),
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.size(6.dp))
            Overline(stringResource(R.string.workouts_up_next), color = onHero)
            Text(
                text = routine.name.uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.displaySmall,
            )
            Text(
                text = routine.exercises.joinToString(separator = " · "),
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // See and edit the exercises. Ink on lime, like the Start button.
                TextButton(
                    onClick = onOpen,
                    colors = ButtonDefaults.textButtonColors(contentColor = onHero),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = openLabel }
                        .testTag("open_${routine.id}"),
                ) {
                    Text(
                        text = stringResource(R.string.workouts_exercise_count, routine.exercises.size),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, modifier = Modifier.size(18.dp))
                }
                // Ink pill with lime text: the one place the flipped colors are used.
                // A new routine of the user's own has no exercises yet: nothing to start.
                if (routine.exercises.isNotEmpty()) Button(
                    onClick = onStart,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = onHero,
                        contentColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                    modifier = Modifier
                        .heightIn(min = 52.dp)
                        .semantics { contentDescription = startLabel }
                        .testTag("start_${routine.id}"),
                ) {
                    Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.workouts_start), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun SetUpPlanCard(onSetUpPlan: () -> Unit) {
    val onHero = MaterialTheme.colorScheme.onPrimaryContainer
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = onHero,
    ) {
        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.workouts_setup_title).uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(text = stringResource(R.string.workouts_setup_message), style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = onSetUpPlan,
                colors = ButtonDefaults.buttonColors(
                    containerColor = onHero,
                    contentColor = MaterialTheme.colorScheme.primaryContainer,
                ),
                modifier = Modifier
                    .padding(top = 8.dp)
                    .heightIn(min = 48.dp),
            ) {
                Text(stringResource(R.string.workouts_setup_button))
            }
        }
    }
}

/** Only this many routines show at first, so a long list does not push everything else off the screen. */
private const val ROUTINES_SHOWN = 5

/** The routines, with Show all and Show less when there are more than [ROUTINES_SHOWN]. */
@Composable
private fun RoutineList(
    routines: List<WorkoutTemplate>,
    onStartWorkout: (routineId: String) -> Unit,
    onOpenRoutine: (routineId: String) -> Unit,
) {
    var showAll by rememberSaveable { mutableStateOf(false) }
    val shown = if (showAll) routines else routines.take(ROUTINES_SHOWN)
    shown.forEach { routine ->
        RoutineRow(routine = routine, onStart = { onStartWorkout(routine.id) }, onOpen = { onOpenRoutine(routine.id) })
    }
    if (routines.size > ROUTINES_SHOWN) {
        TextButton(
            onClick = { showAll = !showAll },
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .testTag("routines_toggle"),
        ) {
            Text(
                if (showAll) {
                    stringResource(R.string.workouts_show_less)
                } else {
                    stringResource(R.string.workouts_show_all, routines.size)
                },
            )
        }
    }
}

/** One routine: a dumbbell tile, its name and size, and Start. Tap the card to see its exercises. */
@Composable
private fun RoutineRow(routine: WorkoutTemplate, onStart: () -> Unit, onOpen: () -> Unit) {
    val startLabel = stringResource(R.string.workouts_start_routine, routine.name)
    val count = stringResource(R.string.workouts_exercise_count, routine.exercises.size)
    ListRow(
        icon = R.drawable.ic_tab_workouts,
        iconTint = MaterialTheme.colorScheme.primary,
        iconContainer = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = routine.name,
        subtitle = if (routine.isEdited) stringResource(R.string.plan_routine_summary, count, stringResource(R.string.plan_edited)) else count,
        startLabel = startLabel,
        startTag = "start_${routine.id}",
        // A new routine of the user's own has no exercises yet: nothing to start.
        onStart = onStart.takeIf { routine.exercises.isNotEmpty() },
        onOpen = onOpen,
        openTag = "open_${routine.id}",
    )
}

/**
 * The plan's training days only, "Mon Full body A  ·  Thu Full body B". A workout on a day off
 * shows in the day strip, not here, so this row lists the same days the workouts ring counts.
 */
internal fun weekPlanSummary(week: List<PlanDay>, locale: Locale): String =
    week
        .filter { it.isTrainingDay }
        .joinToString("  ·  ") { day ->
            val name = day.date.dayOfWeek.getDisplayName(DateTextStyle.SHORT, locale)
            day.routineName?.let { "$name $it" } ?: name
        }

/**
 * The week at a glance, "Mon Full body A · Thu Full body B", with a way into the week plan to
 * change the days and edit the routines.
 */
@Composable
private fun WeekPlanCard(week: List<PlanDay>, onOpen: () -> Unit) {
    val summary = weekPlanSummary(week, Locale.getDefault())
    ListRow(
        icon = R.drawable.ic_calendar,
        iconTint = MaterialTheme.colorScheme.primary,
        iconContainer = MaterialTheme.colorScheme.surfaceContainerHigh,
        title = stringResource(R.string.workouts_week_plan),
        subtitle = summary.ifEmpty { stringResource(R.string.workouts_week_plan_edit) },
        startLabel = null,
        startTag = null,
        onStart = null,
        onOpen = onOpen,
        openTag = "week_plan_card",
        openLabel = stringResource(R.string.workouts_open_week_plan),
    )
}

/**
 * A GPS walk or run, in orange like all cardio. While one is recording ([inProgress]), the card
 * says so, with the distance so far, and its button opens that run instead of starting a new one.
 */
@Composable
private fun RunRow(inProgress: RunInProgress?, onStart: () -> Unit) {
    if (inProgress == null) {
        ListRow(
            icon = R.drawable.ic_run,
            iconTint = MaterialTheme.colorScheme.tertiary,
            iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
            title = stringResource(R.string.workouts_run_title),
            subtitle = stringResource(R.string.workouts_run_message),
            startLabel = stringResource(R.string.workouts_run_start),
            startTag = "start_run",
            onStart = onStart,
        )
        return
    }
    // Just the time if it started today, the date too if it started before.
    val started = DateUtils.formatSameDayTime(
        inProgress.startedAt,
        System.currentTimeMillis(),
        DateFormat.MEDIUM,
        DateFormat.SHORT,
    ).toString()
    ListRow(
        icon = R.drawable.ic_run,
        iconTint = MaterialTheme.colorScheme.tertiary,
        iconContainer = MaterialTheme.colorScheme.tertiaryContainer,
        title = stringResource(R.string.workouts_run_active_title),
        subtitle = stringResource(
            R.string.workouts_run_active_message,
            distanceNumber(inProgress.distanceM),
            distanceLabel(),
            started,
        ),
        startLabel = stringResource(R.string.workouts_run_open_description),
        startTag = "open_run",
        onStart = onStart,
        buttonText = stringResource(R.string.workouts_run_open),
    )
}

/**
 * A card with a tile, a title and a line under it, and a Start button when [onStart] is given.
 * With [onOpen] the whole card is tappable too; Start stays its own button.
 */
@Composable
private fun ListRow(
    icon: Int,
    iconTint: Color,
    iconContainer: Color,
    title: String,
    subtitle: String,
    startLabel: String?,
    startTag: String?,
    onStart: (() -> Unit)?,
    onOpen: (() -> Unit)? = null,
    openTag: String? = null,
    openLabel: String = stringResource(R.string.workouts_open_routine),
    buttonText: String = stringResource(R.string.workouts_start),
) {
    val open = if (onOpen == null) {
        Modifier
    } else {
        Modifier
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
            .then(if (openTag != null) Modifier.testTag(openTag) else Modifier)
    }
    VoltCard(contentPadding = 14.dp, modifier = open) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconTile(icon = icon, tint = iconTint, container = iconContainer)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = title, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (onStart != null) {
                FilledTonalButton(
                    onClick = onStart,
                    // TalkBack says "Start Upper body" instead of just "Start".
                    modifier = Modifier
                        .semantics { if (startLabel != null) contentDescription = startLabel }
                        .then(if (startTag != null) Modifier.testTag(startTag) else Modifier),
                ) {
                    Text(buttonText)
                }
            } else {
                Icon(
                    painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(@StringRes text: Int) {
    Overline(
        text = stringResource(text),
        modifier = Modifier
            .padding(top = 4.dp)
            .semantics { heading() },
    )
}

@Preview(showBackground = true, heightDp = 1100)
@Composable
private fun WorkoutsScreenPreview() {
    val plan = StarterPlan.suggest(FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)
    val routines = StarterRoutines.forPlan(plan.type)
    val now = LocalDate.parse("2026-11-18").atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    val day = 24 * 60 * 60_000L
    RepTrackTheme {
        WorkoutsScreen(
            state = WorkoutsUiState(
                isLoading = false,
                profile = UserProfile(178f, 82.4f, 78f, FitnessGoal.LOSE_WEIGHT, TrainingPlace.GYM),
                place = TrainingPlace.GYM,
                plan = plan,
                routines = routines,
                nextRoutine = routines.last(),
                week = WeekActivity.thisWeek(listOf(now - 2 * day), listOf(now - day), now, ZoneOffset.UTC),
                streakDays = 2,
                workoutsThisWeek = 1,
                goalProgress = 0.33f,
            ),
            onPlaceSelected = {},
            onStartWorkout = {},
            onStartRun = {},
            onSetUpPlan = {},
        )
    }
}
