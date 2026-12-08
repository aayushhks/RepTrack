package edu.bu.reptrack.ui.run

import android.text.format.DateUtils
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import edu.bu.reptrack.R
import edu.bu.reptrack.ui.units.distanceLabel
import edu.bu.reptrack.ui.units.distanceNumber
import java.text.DateFormat

/**
 * A bar above the tabs while a walk or run records, like a music app's player, so the user can
 * look around the app during a run and get back to it with one tap. Orange like all cardio.
 * [aboveTabs] is false when there is no bottom bar under it, so it keeps clear of the
 * system's navigation bar itself.
 */
@Composable
fun RunInProgressBar(
    run: RunInProgress,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    aboveTabs: Boolean = true,
) {
    // Just the time if it started today, the date too if it started before.
    val started = DateUtils.formatSameDayTime(
        run.startedAt,
        System.currentTimeMillis(),
        DateFormat.MEDIUM,
        DateFormat.SHORT,
    ).toString()
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                onClickLabel = stringResource(R.string.workouts_run_open_description),
                role = Role.Button,
                onClick = onOpen,
            )
            .testTag("run_in_progress_bar"),
    ) {
        Row(
            modifier = Modifier
                .then(if (aboveTabs) Modifier else Modifier.navigationBarsPadding())
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(R.drawable.ic_run), contentDescription = null)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.workouts_run_active_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(
                        R.string.workouts_run_active_message,
                        distanceNumber(run.distanceM),
                        distanceLabel(),
                        started,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(
                text = stringResource(R.string.workouts_run_open),
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
