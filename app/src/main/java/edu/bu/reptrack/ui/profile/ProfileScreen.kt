package edu.bu.reptrack.ui.profile

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import edu.bu.reptrack.R
import edu.bu.reptrack.data.auth.AuthUser
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.ui.units.heightText
import edu.bu.reptrack.ui.units.weightText
import edu.bu.reptrack.domain.settings.ThemeMode
import edu.bu.reptrack.domain.units.DistanceUnit
import edu.bu.reptrack.domain.units.HeightUnit
import edu.bu.reptrack.domain.units.UnitPrefs
import edu.bu.reptrack.domain.units.WeightUnit
import edu.bu.reptrack.ui.components.Overline
import edu.bu.reptrack.ui.components.readableWidth
import edu.bu.reptrack.ui.components.labelRes
import edu.bu.reptrack.ui.progress.formatWorkoutDate
import edu.bu.reptrack.ui.theme.RepTrackTheme
import edu.bu.reptrack.ui.theme.statStyle
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Connects the Profile tab to its ViewModel. [onSignedOut] runs after signing out. */
@Composable
fun ProfileRoute(
    onEditStats: () -> Unit,
    onSignIn: () -> Unit,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = viewModel(factory = ProfileViewModel.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(state.signedOut) {
        if (state.signedOut) onSignedOut()
    }

    ProfileScreen(
        state = state,
        onEditStats = onEditStats,
        onSignIn = onSignIn,
        onSignOut = viewModel::requestSignOut,
        onThemeChange = viewModel::setThemeMode,
        onUnitsChange = viewModel::setUnits,
        onBackUp = viewModel::backUp,
        onRestore = viewModel::restore,
        onUseDataWithAccount = viewModel::useDataWithThisAccount,
        onOpenAppSettings = { openAppSettings(context) },
        modifier = modifier,
    )

    if (state.showSignOutDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissSignOut,
            title = { Text(stringResource(R.string.profile_sign_out_title)) },
            text = { Text(stringResource(R.string.profile_sign_out_message)) },
            confirmButton = {
                TextButton(onClick = viewModel::signOut, modifier = Modifier.testTag("confirm_sign_out")) {
                    Text(stringResource(R.string.profile_sign_out), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissSignOut) {
                    Text(stringResource(R.string.session_cancel))
                }
            },
        )
    }

    if (state.showBackupFailedDialog) {
        AlertDialog(
            onDismissRequest = viewModel::dismissBackupFailed,
            title = { Text(stringResource(R.string.profile_sign_out_unsaved_title)) },
            text = { Text(stringResource(R.string.profile_sign_out_unsaved_message)) },
            confirmButton = {
                TextButton(onClick = viewModel::signOutAnyway, modifier = Modifier.testTag("sign_out_anyway")) {
                    Text(stringResource(R.string.profile_sign_out_anyway), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissBackupFailed) {
                    Text(stringResource(R.string.session_cancel))
                }
            },
        )
    }
}

/** Profile tab: who you are, your stats, this week, your account. Stateless. */
@Composable
fun ProfileScreen(
    state: ProfileUiState,
    onEditStats: () -> Unit,
    onSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    onBackUp: () -> Unit,
    onRestore: () -> Unit,
    onUseDataWithAccount: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** The user picked other units. Everything is stored in kg, cm and meters, so only what is shown changes. */
    onUnitsChange: (UnitPrefs) -> Unit = {},
) {
    if (state.isLoading) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .testTag("screen_profile"),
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
            .testTag("screen_profile"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Header(user = state.user)

        SectionLabel(R.string.profile_stats_label)
        StatsCard(profile = state.profile, onEditStats = onEditStats)

        SectionLabel(R.string.profile_week_label)
        WeekCard(workouts = state.weekWorkouts)

        SectionLabel(R.string.profile_appearance_label)
        ThemePicker(selected = state.themeMode, onSelect = onThemeChange)

        SectionLabel(R.string.profile_units_label)
        UnitsPicker(units = state.units, onChange = onUnitsChange)

        SectionLabel(R.string.profile_account_label)
        if (state.user != null) {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sign_out_button"),
            ) {
                Text(stringResource(R.string.profile_sign_out))
            }
        } else {
            Button(
                onClick = onSignIn,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sign_in_button"),
            ) {
                Text(stringResource(R.string.profile_sign_in))
            }
        }

        SectionLabel(R.string.profile_backup_label)
        BackupCard(
            state = state,
            onBackUp = onBackUp,
            onRestore = onRestore,
            onUseDataWithAccount = onUseDataWithAccount,
            onOpenAppSettings = onOpenAppSettings,
        )

        SectionLabel(R.string.profile_about_label)
        Text(
            text = stringResource(R.string.profile_about),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Backup status and the two buttons. Without an account there is nothing to back up to, so it only explains. */
@Composable
private fun BackupCard(
    state: ProfileUiState,
    onBackUp: () -> Unit,
    onRestore: () -> Unit,
    onUseDataWithAccount: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    QuietCard {
        if (state.user == null) {
            Text(
                text = stringResource(R.string.profile_backup_sign_in_note),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("backup_sign_in_note"),
            )
            return@QuietCard
        }
        if (state.backupOtherAccount) {
            Text(
                text = stringResource(R.string.profile_backup_other_account),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("backup_other_account_note"),
            )
            Text(
                text = stringResource(R.string.profile_backup_other_account_fresh),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = onUseDataWithAccount,
                enabled = !state.backupBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .testTag("use_data_button"),
            ) {
                Text(stringResource(R.string.profile_backup_use_data))
            }
            OutlinedButton(
                onClick = onOpenAppSettings,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_app_settings_button"),
            ) {
                Text(stringResource(R.string.profile_backup_open_settings))
            }
            return@QuietCard
        }
        Text(
            text = state.lastBackupAt?.let { stringResource(R.string.profile_backup_last, formatBackupTime(it)) }
                ?: stringResource(R.string.profile_backup_never),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag("backup_status"),
        )
        Text(
            text = stringResource(R.string.profile_backup_note),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = onBackUp,
            enabled = !state.backupBusy,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag("backup_now_button"),
        ) {
            Text(stringResource(if (state.backupBusy) R.string.profile_backup_working else R.string.profile_backup_now))
        }
        OutlinedButton(
            onClick = onRestore,
            enabled = !state.backupBusy,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("restore_button"),
        ) {
            Text(stringResource(R.string.profile_restore))
        }
        state.backupMessage?.let { message ->
            Text(
                text = backupMessageText(message),
                style = MaterialTheme.typography.bodyMedium,
                color = if (message == BackupMessage.Failed) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier
                    .padding(top = 4.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .testTag("backup_message"),
            )
        }
    }
}

@Composable
private fun backupMessageText(message: BackupMessage): String = when (message) {
    is BackupMessage.BackedUp -> {
        val base = stringResource(R.string.profile_backup_done, message.counts.workouts, message.counts.runs, message.counts.weights)
        if (message.counts.plan) base + " " + stringResource(R.string.profile_backup_plan_note) else base
    }
    is BackupMessage.Restored ->
        if (message.added.total == 0) {
            stringResource(R.string.profile_restore_up_to_date)
        } else {
            val base = stringResource(R.string.profile_restore_done, message.added.workouts, message.added.runs, message.added.weights)
            if (message.added.plan) base + " " + stringResource(R.string.profile_restore_plan_note) else base
        }
    BackupMessage.NothingToRestore -> stringResource(R.string.profile_restore_none)
    BackupMessage.Failed -> stringResource(R.string.profile_backup_failed)
}

/**
 * Opens RepTrack's page in the phone's settings. Android has no link straight to "Clear data",
 * but it is one tap away there, under Storage.
 */
private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        // A phone without a settings app has nothing to open.
    }
}

private fun formatBackupTime(millis: Long): String =
    DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .withLocale(Locale.getDefault())
        .format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

/** Weight, height and distance units side by side (they wrap on a narrow screen or a big font). Saved right away. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitsPicker(units: UnitPrefs, onChange: (UnitPrefs) -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag("units_picker"),
    ) {
        UnitRow(
            label = R.string.profile_units_weight,
            tag = "units_weight",
            options = listOf(
                WeightUnit.KG to R.string.profile_unit_kg,
                WeightUnit.LB to R.string.profile_unit_lb,
            ),
            selected = units.weight,
            onSelect = { onChange(units.copy(weight = it)) },
        )
        UnitRow(
            label = R.string.profile_units_height,
            tag = "units_height",
            options = listOf(
                HeightUnit.CM to R.string.profile_unit_cm,
                HeightUnit.FT_IN to R.string.profile_unit_ft_in,
            ),
            selected = units.height,
            onSelect = { onChange(units.copy(height = it)) },
        )
        UnitRow(
            label = R.string.profile_units_distance,
            tag = "units_distance",
            options = listOf(
                DistanceUnit.KM to R.string.profile_unit_km,
                DistanceUnit.MI to R.string.profile_unit_mi,
            ),
            selected = units.distance,
            onSelect = { onChange(units.copy(distance = it)) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> UnitRow(
    @StringRes label: Int,
    tag: String,
    options: List<Pair<T, Int>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SingleChoiceSegmentedButtonRow {
            options.forEachIndexed { index, (value, text) ->
                SegmentedButton(
                    selected = selected == value,
                    onClick = { onSelect(value) },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        activeBorderColor = MaterialTheme.colorScheme.primaryContainer,
                        inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    icon = {},
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${tag}_${index}"),
                ) {
                    Text(stringResource(text))
                }
            }
        }
    }
}

/** Dark, light, or follow the phone. Dark is the default look of the app. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ThemePicker(selected: ThemeMode, onSelect: (ThemeMode) -> Unit) {
    val options = listOf(
        ThemeMode.DARK to R.string.profile_theme_dark,
        ThemeMode.LIGHT to R.string.profile_theme_light,
        ThemeMode.SYSTEM to R.string.profile_theme_system,
    )
    SingleChoiceSegmentedButtonRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("theme_picker"),
    ) {
        options.forEachIndexed { index, (mode, label) ->
            SegmentedButton(
                selected = selected == mode,
                onClick = { onSelect(mode) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    inactiveContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                    inactiveContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    activeBorderColor = MaterialTheme.colorScheme.primaryContainer,
                    inactiveBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                icon = {},
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("theme_${mode.name.lowercase()}"),
            ) {
                Text(stringResource(label))
            }
        }
    }
}

/** Initial in a lime circle, then the email (or a note that there is no account). */
@Composable
private fun Header(user: AuthUser?) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(64.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = user?.email?.firstOrNull()?.uppercase() ?: "R",
                    style = statStyle(32.sp),
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = user?.email ?: stringResource(R.string.profile_no_account),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .semantics { heading() }
                    .testTag("profile_name"),
            )
            Text(
                text = stringResource(
                    if (user != null) R.string.profile_signed_in_note else R.string.profile_no_account_note,
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun StatsCard(profile: UserProfile?, onEditStats: () -> Unit) {
    QuietCard {
        if (profile == null) {
            Text(
                text = stringResource(R.string.profile_no_stats),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(onClick = onEditStats, modifier = Modifier.testTag("edit_stats")) {
                Text(stringResource(R.string.workouts_setup_button))
            }
            return@QuietCard
        }
        StatRow(R.string.setup_height, heightText(profile.heightCm))
        StatRow(R.string.setup_weight, weightText(profile.weightKg))
        StatRow(R.string.setup_goal_weight, weightText(profile.goalWeightKg))
        StatRow(R.string.profile_goal, stringResource(profile.goal.labelRes()))
        StatRow(R.string.workouts_place_label, stringResource(profile.place.labelRes()))
        profile.gender?.let { StatRow(R.string.setup_gender_label, stringResource(it.labelRes())) }
        FilledTonalButton(
            onClick = onEditStats,
            modifier = Modifier
                .align(Alignment.End)
                .testTag("edit_stats"),
        ) {
            Text(stringResource(R.string.profile_edit_stats))
        }
    }
}

@Composable
private fun StatRow(@StringRes label: Int, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = stringResource(label),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(text = value, style = MaterialTheme.typography.titleMedium)
    }
}

/** The number of workouts this week, then each one by name and date, newest first. */
@Composable
private fun WeekCard(workouts: List<WeekWorkout>) {
    QuietCard {
        WeekNumber(
            value = workouts.size.toString(),
            label = R.string.profile_week_workouts,
            modifier = Modifier.testTag("week_workouts"),
        )
        if (workouts.isEmpty()) {
            Text(
                text = stringResource(R.string.profile_week_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(top = 8.dp)
                    .testTag("week_none"),
            )
        }
        workouts.forEach { workout ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .testTag("week_workout_${workout.id}"),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(text = workout.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    text = formatWorkoutDate(workout.finishedAt),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WeekNumber(value: String, @StringRes label: Int, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = value, style = statStyle(32.sp))
        Overline(stringResource(label))
    }
}

/** Plain card one step above the background, the same style as the routine and history cards. */
@Composable
private fun QuietCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            content = content,
        )
    }
}

@Composable
private fun SectionLabel(@StringRes text: Int) {
    Overline(
        text = stringResource(text),
        modifier = Modifier
            .padding(top = 8.dp)
            .semantics { heading() },
    )
}

@Preview(showBackground = true, heightDp = 900)
@Composable
private fun ProfileScreenPreview() {
    RepTrackTheme {
        ProfileScreen(
            state = ProfileUiState(
                isLoading = false,
                user = AuthUser(uid = "1", email = "aayush@bu.edu"),
                profile = UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM),
                weekWorkouts = listOf(WeekWorkout(1, "Upper body", 1_794_398_400_000L), WeekWorkout(2, "Legs", 1_794_312_000_000L)),
            ),
            onEditStats = {},
            onSignIn = {},
            onSignOut = {},
            onThemeChange = {},
            onBackUp = {},
            onRestore = {},
            onUseDataWithAccount = {},
            onOpenAppSettings = {},
        )
    }
}
