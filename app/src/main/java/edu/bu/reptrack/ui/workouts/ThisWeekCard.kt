package edu.bu.reptrack.ui.workouts

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import edu.bu.reptrack.R
import edu.bu.reptrack.domain.units.DistanceUnit
import edu.bu.reptrack.domain.workout.DayActivity
import edu.bu.reptrack.domain.workout.DayKind
import edu.bu.reptrack.domain.workout.DayMark
import edu.bu.reptrack.domain.workout.WeekRings
import edu.bu.reptrack.ui.components.Overline
import edu.bu.reptrack.ui.components.VoltCard
import edu.bu.reptrack.ui.theme.Sky
import edu.bu.reptrack.ui.theme.SkyDeep
import edu.bu.reptrack.ui.theme.statStyle
import edu.bu.reptrack.ui.units.LocalUnits
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

/**
 * This week at a glance: three rings (workouts, active minutes, distance), each against its
 * goal, and Monday to Sunday with a check for a day something was done and a cross for a
 * planned day that went by empty.
 */
@Composable
fun ThisWeekCard(rings: WeekRings, week: List<DayActivity>, modifier: Modifier = Modifier) {
    val colors = ringColors()
    val distanceUnit = LocalUnits.current.distance
    val distance = shortDistance(rings.distanceM, distanceUnit)
    val distanceGoal = shortDistance(rings.distanceGoalM, distanceUnit)
    val unitLabel = stringResource(if (distanceUnit == DistanceUnit.MI) R.string.week_unit_mi else R.string.week_unit_km)
    val ringsSummary = stringResource(
        R.string.week_rings_summary,
        rings.workouts,
        rings.workoutsGoal,
        rings.activeMinutes,
        rings.minutesGoal,
        distance,
        distanceGoal,
        unitLabel,
    )

    VoltCard(modifier = modifier.testTag("this_week_card")) {
        Overline(
            stringResource(if (rings.allClosed) R.string.week_all_closed else R.string.week_label),
            color = if (rings.allClosed) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            ActivityRings(
                fractions = listOf(rings.workoutsFraction, rings.minutesFraction, rings.distanceFraction),
                colors = colors,
                modifier = Modifier
                    .size(104.dp)
                    .testTag("week_rings")
                    // One sentence for TalkBack instead of three drawings.
                    .clearAndSetSemantics { contentDescription = ringsSummary },
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LegendRow(
                    color = colors[0],
                    label = stringResource(R.string.week_ring_workouts),
                    value = stringResource(R.string.week_of, rings.workouts.toString(), rings.workoutsGoal.toString()),
                    tag = "ring_workouts",
                )
                LegendRow(
                    color = colors[1],
                    label = stringResource(R.string.week_ring_minutes),
                    value = stringResource(R.string.week_of, rings.activeMinutes.toString(), rings.minutesGoal.toString()),
                    tag = "ring_minutes",
                )
                LegendRow(
                    color = colors[2],
                    label = stringResource(R.string.week_ring_distance, unitLabel),
                    value = stringResource(R.string.week_of, distance, distanceGoal),
                    tag = "ring_distance",
                )
            }
        }
        if (week.isNotEmpty()) WeekStrip(week = week)
    }
}

/** Lime (or ink on light) for workouts, orange for minutes, blue for distance: three hues and three lightnesses. */
@Composable
private fun ringColors(): List<Color> {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.tertiary,
        if (dark) Sky else SkyDeep,
    )
}

/** Concentric rings, outermost first, each drawn over its own faint track. */
@Composable
private fun ActivityRings(
    fractions: List<Float>,
    colors: List<Color>,
    modifier: Modifier = Modifier,
    stroke: Dp = 11.dp,
    gap: Dp = 3.dp,
) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Canvas(modifier = modifier) {
        val strokePx = stroke.toPx()
        val stepPx = strokePx + gap.toPx()
        fractions.forEachIndexed { index, fraction ->
            val inset = strokePx / 2 + index * stepPx
            val ringSize = Size(size.width - 2 * inset, size.height - 2 * inset)
            if (ringSize.width <= 0f) return@forEachIndexed
            val topLeft = Offset(inset, inset)
            drawArc(track, 0f, 360f, useCenter = false, topLeft = topLeft, size = ringSize, style = Stroke(strokePx))
            if (fraction > 0f) {
                drawArc(
                    color = colors[index],
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = topLeft,
                    size = ringSize,
                    style = Stroke(strokePx, cap = StrokeCap.Round),
                )
            }
        }
    }
}

/** A dot in the ring's color, its name and "2 of 4". Read as one line. */
@Composable
private fun LegendRow(color: Color, label: String, value: String, tag: String) {
    Row(
        modifier = Modifier
            .testTag(tag)
            .clearAndSetSemantics { contentDescription = "$label: $value" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(modifier = Modifier.size(10.dp)) {
            Canvas(Modifier.size(10.dp)) { drawCircle(color) }
        }
        Column {
            Text(text = value, style = statStyle(18.sp), color = MaterialTheme.colorScheme.onSurface)
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Monday to Sunday. A check on a day with a workout (lime) or a walk or run (orange), a cross
 * on a planned day that went by empty, a ring on today's planned day, a thin ring on planned
 * days ahead, and a plain dot on rest days. The marks, not only the colors, tell them apart,
 * and TalkBack reads one summary sentence.
 */
@Composable
private fun WeekStrip(week: List<DayActivity>) {
    val workouts = week.count { it.kind == DayKind.WORKOUT }
    val runs = week.count { it.kind == DayKind.RUN }
    val missed = week.count { it.mark == DayMark.MISSED }
    val done = stringResource(
        R.string.workouts_week_summary,
        pluralStringResource(R.plurals.workout_count, workouts, workouts),
        pluralStringResource(R.plurals.run_count, runs, runs),
    )
    val summary = if (missed > 0) {
        stringResource(R.string.week_summary_with_missed, done, pluralStringResource(R.plurals.week_missed, missed, missed))
    } else {
        done
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("week_strip")
            .clearAndSetSemantics { contentDescription = summary },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        week.forEach { day -> DayCell(day, Modifier.weight(1f)) }
    }
}

@Composable
private fun DayCell(day: DayActivity, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = modifier.testTag("day_${day.date.dayOfWeek.name.lowercase()}_${day.mark.name.lowercase()}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = day.date.dayOfWeek.getDisplayName(DateTextStyle.NARROW, Locale.getDefault()),
            style = MaterialTheme.typography.labelSmall,
            color = if (day.isToday) scheme.onSurface else scheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        when (day.mark) {
            DayMark.DONE -> {
                val run = day.kind == DayKind.RUN
                MarkCircle(
                    fill = if (run) scheme.tertiary else scheme.primaryContainer,
                    icon = R.drawable.ic_check,
                    iconTint = if (run) scheme.onTertiary else scheme.onPrimaryContainer,
                )
            }
            DayMark.MISSED -> MarkCircle(
                fill = scheme.surfaceContainerHigh,
                border = BorderStroke(1.5.dp, scheme.error),
                icon = R.drawable.ic_close,
                iconTint = scheme.error,
            )
            DayMark.DUE -> MarkCircle(fill = scheme.surfaceContainerHigh, border = BorderStroke(2.dp, scheme.primary))
            DayMark.PLANNED -> MarkCircle(fill = scheme.surfaceContainerHigh, border = BorderStroke(1.dp, scheme.outline))
            DayMark.REST -> MarkCircle(
                fill = scheme.surfaceContainerHigh,
                border = if (day.isToday) BorderStroke(2.dp, scheme.primary) else null,
                size = if (day.isToday) 28.dp else 12.dp,
            )
        }
    }
}

@Composable
private fun MarkCircle(
    fill: Color,
    border: BorderStroke? = null,
    icon: Int? = null,
    iconTint: Color = Color.Unspecified,
    size: Dp = 28.dp,
) {
    // Rest days are a small dot, centered in the same 28 dp as the others so the row lines up.
    Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
        Surface(modifier = Modifier.size(size), shape = CircleShape, color = fill, border = border) {
            if (icon != null) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(icon), contentDescription = null, tint = iconTint, modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

/** "4.2": km or miles with one decimal, for the rings. */
private fun shortDistance(meters: Double, unit: DistanceUnit): String {
    val value = if (unit == DistanceUnit.MI) meters / METERS_PER_MILE else meters / 1000.0
    return String.format(Locale.getDefault(), "%.1f", value)
}

private const val METERS_PER_MILE = 1609.344
