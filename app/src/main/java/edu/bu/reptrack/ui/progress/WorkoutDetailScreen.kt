package edu.bu.reptrack.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.bu.reptrack.R
import edu.bu.reptrack.domain.profile.formatKg
import edu.bu.reptrack.domain.units.Units
import edu.bu.reptrack.domain.workout.LoggedSet
import edu.bu.reptrack.domain.workout.ShareExercise
import edu.bu.reptrack.domain.workout.ShareText
import edu.bu.reptrack.domain.workout.WorkoutSession
import edu.bu.reptrack.ui.components.ErrorCard
import edu.bu.reptrack.ui.components.VoltCard
import edu.bu.reptrack.ui.components.readableWidth
import edu.bu.reptrack.ui.components.shareText
import edu.bu.reptrack.ui.theme.RepTrackTheme
import edu.bu.reptrack.ui.units.LocalUnits
import edu.bu.reptrack.ui.units.weightLabel
import edu.bu.reptrack.ui.units.weightNumber

/** Connects the past workout screen to its ViewModel. */
@Composable
fun WorkoutDetailRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WorkoutDetailViewModel = viewModel(factory = WorkoutDetailViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    WorkoutDetailScreen(state = state, onBack = onBack, onRetry = viewModel::retry, modifier = modifier)
}

/** A finished workout: its name, date and totals, then every exercise with the sets that were done. Stateless. */
@Composable
fun WorkoutDetailScreen(
    state: WorkoutDetailUiState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag("screen_workout_detail"),
    ) {
        val session = state.session
        Row(
            modifier = Modifier
                .readableWidth()
                .padding(start = 8.dp, end = 20.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("workout_detail_back")) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.workout_detail_back),
                )
            }
            if (session != null) {
                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        text = session.name,
                        style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier
                            .semantics { heading() }
                            .testTag("workout_detail_title"),
                    )
                    Text(
                        text = "${formatWorkoutDate(session.finishedAt ?: session.startedAt)}  ·  ${durationText(session)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (state.exercises.isNotEmpty()) {
                    val context = LocalContext.current
                    val unit = LocalUnits.current.weight
                    val chooser = stringResource(R.string.share_chooser)
                    IconButton(
                        onClick = {
                            shareText(context, session.name, sessionShareText(context, session, state.exercises, unit), chooser)
                        },
                        modifier = Modifier.testTag("workout_detail_share"),
                    ) {
                        Icon(painterResource(R.drawable.ic_share), contentDescription = stringResource(R.string.share_workout))
                    }
                }
            }
        }

        when {
            state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.loadFailed -> ErrorCard(
                message = stringResource(R.string.workout_detail_load_failed),
                actionLabel = stringResource(R.string.error_try_again),
                onAction = onRetry,
                modifier = Modifier
                    .readableWidth()
                    .padding(20.dp)
                    .testTag("workout_detail_error"),
            )
            session == null || state.notFound -> Text(
                text = stringResource(R.string.workout_detail_not_found),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .readableWidth()
                    .padding(20.dp)
                    .testTag("workout_detail_not_found"),
            )
            else -> WorkoutDetailContent(state)
        }
    }
}

@Composable
private fun WorkoutDetailContent(state: WorkoutDetailUiState) {
    Column(
        modifier = Modifier
            .readableWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(
                R.string.history_stats,
                pluralStringResource(R.plurals.exercise_count, state.exercises.size, state.exercises.size),
                pluralStringResource(R.plurals.set_count, state.setCount, state.setCount),
            ),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("workout_detail_totals"),
        )
        if (state.exercises.isEmpty()) {
            Text(
                text = stringResource(R.string.workout_detail_no_sets),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("workout_detail_no_sets"),
            )
        }
        state.exercises.forEach { exercise ->
            VoltCard(modifier = Modifier.testTag("workout_detail_exercise_${exercise.name}")) {
                Text(
                    text = exercise.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() },
                )
                exercise.sets.forEach { set -> SetRow(set) }
            }
        }
    }
}

/** The words to send for a workout that was done: its name and date, then the sets of every exercise with their weights. */
private fun sessionShareText(
    context: android.content.Context,
    session: WorkoutSession,
    exercises: List<ExerciseSets>,
    unit: edu.bu.reptrack.domain.units.WeightUnit,
): String = ShareText.workout(
    name = session.name,
    subtitle = formatWorkoutDate(session.finishedAt ?: session.startedAt),
    exercises = exercises.map { exercise ->
        ShareExercise(
            name = exercise.name,
            details = exercise.sets.map { set ->
                if (set.weightKg == 0f) {
                    context.getString(R.string.session_set_bodyweight, set.reps)
                } else {
                    context.getString(R.string.session_set_value, Units.weightText(set.weightKg, unit), set.reps)
                }
            },
        )
    },
    footer = context.getString(R.string.share_footer),
)

@Composable
private fun SetRow(set: LoggedSet) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(R.string.session_set_label, set.setNumber),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = if (set.weightKg == 0f) {
                stringResource(R.string.session_set_bodyweight, set.reps)
            } else {
                stringResource(R.string.session_set_value, weightNumber(set.weightKg) + " " + weightLabel(), set.reps)
            },
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.testTag("workout_detail_set_${set.id}"),
        )
    }
}

@Preview(showBackground = true, heightDp = 800)
@Composable
private fun WorkoutDetailPreview() {
    val sets = listOf(
        LoggedSet(1, 1, "Bench press", 1, 60f, 10, 1),
        LoggedSet(2, 1, "Bench press", 2, 65f, 8, 2),
        LoggedSet(3, 1, "Push-up", 1, 0f, 15, 3),
    )
    RepTrackTheme {
        WorkoutDetailScreen(
            state = WorkoutDetailUiState(
                isLoading = false,
                session = WorkoutSession(1, "upper", "Upper body", 0, 3_000_000),
                exercises = groupSetsByExercise(sets),
            ),
            onBack = {},
            onRetry = {},
        )
    }
}
