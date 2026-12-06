package edu.bu.reptrack.wear

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.ScalingLazyListScope
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import kotlinx.coroutines.delay

/** Heart rate needs this permission: a health one from Wear OS 6 (API 36), BODY_SENSORS before. */
private val HEART_RATE_PERMISSION: String =
    if (Build.VERSION.SDK_INT >= 36) "android.permission.health.READ_HEART_RATE" else Manifest.permission.BODY_SENSORS

/** Asks for the heart rate permission once, and runs the sensor only while the app is on screen. */
@Composable
fun WatchApp(viewModel: WatchViewModel = viewModel()) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, HEART_RATE_PERMISSION) == PackageManager.PERMISSION_GRANTED)
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    LaunchedEffect(Unit) {
        if (!allowed) askPermission.launch(HEART_RATE_PERMISSION)
    }
    if (allowed) {
        LifecycleStartEffect(Unit) {
            viewModel.startHeartRate()
            onStopOrDispose { viewModel.stopHeartRate() }
        }
    }

    MaterialTheme {
        WatchScreen(
            state = state,
            onSkipRest = viewModel::skipRest,
            onAllowHeartRate = if (allowed) null else ({ askPermission.launch(HEART_RATE_PERMISSION) }),
            onFinishRun = viewModel::finishRun,
        )
    }
}

/**
 * The workout with its rest ring, or the walk or run, and heart rate, in a list that scrolls
 * with a swipe or the crown. Stateless.
 */
@Composable
fun WatchScreen(
    state: WatchUiState,
    onSkipRest: () -> Unit,
    onAllowHeartRate: (() -> Unit)?,
    onFinishRun: () -> Unit = {},
) {
    val listState = rememberScalingLazyListState()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        ScalingLazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val workout = state.workout
            val run = state.run
            if (run != null) {
                runItems(run, onFinishRun)
            } else if (workout == null) {
                item { Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleMedium) }
                item {
                    Text(
                        text = stringResource(R.string.no_workout),
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            } else {
                item {
                    Text(
                        text = workout.routineName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                item {
                    Text(
                        text = workout.exercise.ifEmpty { stringResource(R.string.no_exercise) },
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center,
                    )
                }
                item { LastSet(workout) }
                val restEndsAt = workout.restEndsAt
                if (restEndsAt != null) {
                    item { RestRing(endsAt = restEndsAt, totalMs = workout.restTotalMs) }
                    item {
                        Button(onClick = onSkipRest, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(R.string.skip_rest))
                        }
                    }
                }
                workout.upNext?.let { next ->
                    item {
                        Text(
                            text = stringResource(R.string.up_next, next),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
                item { Totals(workout) }
            }
            item { HeartRate(bpm = state.heartRate, onAllow = onAllowHeartRate) }
        }
        TimeText()
    }
}

/** A walk or run: the distance big, then the time, pace and calories, and Finish once it can be saved. */
private fun ScalingLazyListScope.runItems(run: RunOnWatch, onFinish: () -> Unit) {
    item {
        Text(
            text = stringResource(R.string.run_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    item { RunDistance(run) }
    item { RunTimeAndPace(run) }
    if (run.waitingForGps || run.gpsLost) {
        item {
            Text(
                text = stringResource(if (run.gpsLost) R.string.run_gps_lost else R.string.run_waiting_for_gps),
                style = MaterialTheme.typography.bodySmall,
                color = if (run.gpsLost) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                // TalkBack says when GPS is found or lost.
                modifier = Modifier
                    .padding(horizontal = 12.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
    }
    if (run.canFinish) {
        item { FinishRunButton(onFinish) }
    }
}

/** "2.45 km", big, read as "2.45 kilometers". */
@Composable
private fun RunDistance(run: RunOnWatch) {
    val number = WatchFormat.distance(run.distanceM, run.miles)
    val unit = stringResource(if (run.miles) R.string.unit_mi else R.string.unit_km)
    val spoken = stringResource(if (run.miles) R.string.run_distance_spoken_mi else R.string.run_distance_spoken_km, number)
    Text(
        text = "$number $unit",
        style = MaterialTheme.typography.displaySmall,
        modifier = Modifier.semantics { contentDescription = spoken },
    )
}

/** "14:03", then "5:44 /km · 180 kcal". The time and pace count on the watch between updates. */
@Composable
private fun RunTimeAndPace(run: RunOnWatch) {
    val elapsedMs by produceState(System.currentTimeMillis() - run.startedAt, run.startedAt) {
        while (true) {
            value = System.currentTimeMillis() - run.startedAt
            delay(1_000L)
        }
    }
    val unit = stringResource(if (run.miles) R.string.unit_mi else R.string.unit_km)
    val pace = WatchFormat.pace(run.distanceM, elapsedMs, run.miles)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = WatchFormat.clock(elapsedMs), style = MaterialTheme.typography.titleLarge)
        Text(
            text = if (pace != null) {
                stringResource(R.string.run_pace_and_calories, pace, unit, run.calories)
            } else {
                stringResource(R.string.run_calories, run.calories)
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Finish asks for a second tap, since a wrist brushes the screen easily. It goes back to
 * Finish if the second tap does not come within a few seconds.
 */
@Composable
private fun FinishRunButton(onFinish: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    LaunchedEffect(armed) {
        if (armed) {
            delay(FINISH_CONFIRM_MS)
            armed = false
        }
    }
    Button(
        onClick = {
            if (armed) {
                armed = false
                onFinish()
            } else {
                armed = true
            }
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = stringResource(if (armed) R.string.finish_run_confirm else R.string.finish_run),
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** How long Finish waits for the second tap. */
private const val FINISH_CONFIRM_MS = 3_000L

/** "Set 3 done · 60 kg × 8", or "No sets yet". */
@Composable
private fun LastSet(workout: WorkoutOnWatch) {
    val weight = workout.lastWeight
    val reps = workout.lastReps
    val text = if (weight == null || reps == null || workout.exerciseSets == 0) {
        stringResource(R.string.no_sets_yet)
    } else {
        val value = if (weight == 0f) {
            stringResource(R.string.set_bodyweight, reps)
        } else {
            stringResource(R.string.set_value, WatchFormat.weight(weight), workout.unitLabel, reps)
        }
        stringResource(R.string.sets_done, workout.exerciseSets) + " · " + value
    }
    Text(text = text, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}

/**
 * A ring that empties as the rest runs out, with the time left in the middle. It counts on the
 * watch from the end time, and buzzes once when the rest is over.
 */
@Composable
private fun RestRing(endsAt: Long, totalMs: Long) {
    val leftMs by produceState((endsAt - System.currentTimeMillis()).coerceAtLeast(0L), endsAt) {
        while (value > 0L) {
            delay(minOf(250L, value))
            value = (endsAt - System.currentTimeMillis()).coerceAtLeast(0L)
        }
    }
    val isOver = leftMs == 0L
    val context = LocalContext.current
    LaunchedEffect(isOver) {
        if (isOver) {
            context.getSystemService(Vibrator::class.java)
                ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 250, 120, 250), -1))
        }
    }
    val track = MaterialTheme.colorScheme.surfaceContainer
    val progress = MaterialTheme.colorScheme.primary
    val fraction = WatchFormat.restFraction(leftMs, totalMs)
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(96.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 8.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(progress, -90f, 360f * fraction, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (isOver) stringResource(R.string.rest_over) else stringResource(R.string.rest),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                // TalkBack says when the rest is over.
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(text = WatchFormat.countdown(leftMs), style = MaterialTheme.typography.titleLarge)
        }
    }
}

/** "12:07 · 5 sets": how long the workout has run, counting on the watch. */
@Composable
private fun Totals(workout: WorkoutOnWatch) {
    val elapsedMs by produceState(System.currentTimeMillis() - workout.startedAt, workout.startedAt) {
        while (true) {
            value = System.currentTimeMillis() - workout.startedAt
            delay(1_000L)
        }
    }
    Text(
        text = pluralStringResource(R.plurals.workout_totals, workout.totalSets, WatchFormat.clock(elapsedMs), workout.totalSets),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** "♥ 128 bpm" from the sensor, or a button to allow it. */
@Composable
private fun HeartRate(bpm: Int?, onAllow: (() -> Unit)?) {
    if (onAllow != null) {
        Button(onClick = onAllow, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.heart_rate_permission))
        }
        return
    }
    val spoken = if (bpm != null) stringResource(R.string.heart_rate_spoken, bpm) else stringResource(R.string.heart_rate_none_spoken)
    Text(
        text = "♥ " + if (bpm != null) stringResource(R.string.heart_rate, bpm) else stringResource(R.string.heart_rate_none),
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { contentDescription = spoken },
    )
}
