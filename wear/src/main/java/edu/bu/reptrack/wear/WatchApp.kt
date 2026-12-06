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
        )
    }
}

/** The workout, its rest ring and heart rate, in a list that scrolls with a swipe or the crown. Stateless. */
@Composable
fun WatchScreen(state: WatchUiState, onSkipRest: () -> Unit, onAllowHeartRate: (() -> Unit)?) {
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
            if (workout == null) {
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
