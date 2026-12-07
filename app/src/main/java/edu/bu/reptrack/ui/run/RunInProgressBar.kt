package edu.bu.reptrack.ui.run

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import edu.bu.reptrack.R
import edu.bu.reptrack.domain.run.RunFormat
import edu.bu.reptrack.ui.theme.RepTrackTheme
import edu.bu.reptrack.ui.units.distanceLabel
import edu.bu.reptrack.ui.units.distanceNumber

/**
 * A bar shown over the rest of the app while a run is going, with the time and distance so far.
 * Tapping it goes back to the run screen. [insets] adds room for the system navigation bar when
 * nothing else sits under it.
 */
@Composable
fun RunInProgressBar(
    state: RunUiState,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
    insets: Boolean = false,
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .testTag("run_in_progress"),
    ) {
        Row(
            modifier = Modifier
                .then(if (insets) Modifier.navigationBarsPadding() else Modifier)
                .clickable(onClickLabel = stringResource(R.string.run_bar_open), role = Role.Button, onClick = onOpen)
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(R.drawable.ic_run), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(
                text = stringResource(R.string.run_notification_title),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = stringResource(
                    R.string.run_bar_stats,
                    RunFormat.duration(state.elapsedMs),
                    distanceNumber(state.distanceM),
                    distanceLabel(),
                ),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.testTag("run_bar_stats"),
            )
            Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, modifier = Modifier.size(20.dp))
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun RunInProgressBarPreview() {
    RepTrackTheme {
        RunInProgressBar(state = RunUiState(isRunning = true, elapsedMs = 754_000, distanceM = 2_410.0), onOpen = {})
    }
}
