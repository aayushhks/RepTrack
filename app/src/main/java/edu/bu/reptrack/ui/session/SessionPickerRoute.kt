package edu.bu.reptrack.ui.session

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.bu.reptrack.R
import edu.bu.reptrack.ui.plan.ExercisePickerScreen

/** Connects the exercise picker, opened from a workout, to its ViewModel. [onPicked] gets the chosen name. */
@Composable
fun SessionPickerRoute(
    onBack: () -> Unit,
    onPicked: (name: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SessionPickerViewModel = viewModel(factory = SessionPickerViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ExercisePickerScreen(
        state = state,
        onBack = onBack,
        onQueryChange = viewModel::onQueryChange,
        onPick = onPicked,
        title = stringResource(R.string.session_picker_title),
        modifier = modifier,
    )
}
