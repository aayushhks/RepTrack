package edu.bu.reptrack.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.bu.reptrack.RepTrackApplication
import edu.bu.reptrack.data.auth.AuthRepository
import edu.bu.reptrack.data.auth.AuthUser
import edu.bu.reptrack.data.backup.BackupRepository
import edu.bu.reptrack.data.profile.ProfileRepository
import edu.bu.reptrack.data.workout.WorkoutRepository
import edu.bu.reptrack.domain.backup.BackupCounts
import edu.bu.reptrack.domain.backup.BackupResult
import edu.bu.reptrack.domain.backup.RestoreResult
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.domain.settings.ThemeMode
import edu.bu.reptrack.domain.units.UnitPrefs
import edu.bu.reptrack.domain.workout.startOfWeekMillis
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** One finished workout of this week, for the list on the Profile tab. */
data class WeekWorkout(val id: Long, val name: String, val finishedAt: Long)

/** Everything the Profile tab needs to draw itself. */
data class ProfileUiState(
    val isLoading: Boolean = true,
    /** Null when the user is using the app without an account. */
    val user: AuthUser? = null,
    /** Null when the user skipped goal setup. */
    val profile: UserProfile? = null,
    val workoutsThisWeek: Int = 0,
    /** This week's finished workouts, newest first. */
    val weekWorkouts: List<WeekWorkout> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.DARK,
    /** The units picked in settings. */
    val units: UnitPrefs = UnitPrefs(),
    val showSignOutDialog: Boolean = false,
    /** True when the last backup before signing out did not work, so the user is asked to confirm. */
    val showBackupFailedDialog: Boolean = false,
    /** True once sign-out finished, so the screen can go to sign in. */
    val signedOut: Boolean = false,
    /** When this account was last backed up from this phone, or null. */
    val lastBackupAt: Long? = null,
    /** True when the workouts on this phone came from a different account, so backup waits for a choice. */
    val backupOtherAccount: Boolean = false,
    /** True while a backup or a restore is running, so the buttons wait. */
    val backupBusy: Boolean = false,
    /** What the last backup or restore did, shown under the buttons. */
    val backupMessage: BackupMessage? = null,
)

/** The outcome of the last backup or restore, for the screen to turn into text. */
sealed interface BackupMessage {
    data class BackedUp(val counts: BackupCounts) : BackupMessage
    data class Restored(val added: BackupCounts) : BackupMessage
    data object NothingToRestore : BackupMessage
    data object Failed : BackupMessage
}

/**
 * Profile tab. Combines the account (Firebase), the saved stats (DataStore) and this week's
 * finished workouts (Room). All three are Flows, so the tab stays up to date by itself.
 */
class ProfileViewModel(
    private val profileRepository: ProfileRepository,
    private val authRepository: AuthRepository,
    workoutRepository: WorkoutRepository,
    private val backupRepository: BackupRepository,
    private val now: () -> Long = System::currentTimeMillis,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    private data class LocalState(
        val showSignOutDialog: Boolean = false,
        val showBackupFailedDialog: Boolean = false,
        val signedOut: Boolean = false,
        val backupBusy: Boolean = false,
        val backupMessage: BackupMessage? = null,
    )

    private val local = MutableStateFlow(LocalState())

    private data class Settings(
        val theme: ThemeMode,
        val units: UnitPrefs,
        val lastBackupAt: Long?,
        val otherAccount: Boolean,
    )

    private val settings = combine(
        profileRepository.themeMode,
        profileRepository.units,
        backupRepository.lastBackupAt,
        backupRepository.belongsToOtherAccount,
    ) { theme, units, lastBackup, otherAccount -> Settings(theme, units, lastBackup, otherAccount) }

    val uiState: StateFlow<ProfileUiState> = combine(
        authRepository.currentUser,
        profileRepository.profile,
        workoutRepository.observeHistory(),
        settings,
        local,
    ) { user, profile, history, (themeMode, units, lastBackupAt, otherAccount), local ->
        val weekStart = startOfWeekMillis(now(), zone)
        val thisWeek = history.filter { (it.session.finishedAt ?: 0L) >= weekStart }
        ProfileUiState(
            isLoading = false,
            user = user,
            profile = profile,
            workoutsThisWeek = thisWeek.size,
            weekWorkouts = thisWeek
                .map { WeekWorkout(it.session.id, it.session.name, it.session.finishedAt ?: it.session.startedAt) }
                .sortedByDescending { it.finishedAt },
            themeMode = themeMode,
            units = units,
            showSignOutDialog = local.showSignOutDialog,
            showBackupFailedDialog = local.showBackupFailedDialog,
            signedOut = local.signedOut,
            lastBackupAt = lastBackupAt,
            backupOtherAccount = otherAccount,
            backupBusy = local.backupBusy,
            backupMessage = local.backupMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ProfileUiState(),
    )

    /** Saved right away; the whole app switches colors at once. */
    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { profileRepository.setThemeMode(mode) }
    }

    /** Saved right away; every screen shows the new units at once. Stored values never change. */
    fun setUnits(units: UnitPrefs) {
        viewModelScope.launch { profileRepository.setUnits(units) }
    }

    /** Asks first, so a stray tap does not sign the user out. */
    fun requestSignOut() {
        local.update { it.copy(showSignOutDialog = true) }
    }

    fun dismissSignOut() {
        local.update { it.copy(showSignOutDialog = false) }
    }

    /**
     * Tries a last backup, so the newest changes are in the cloud, then signs out. It waits at most a few
     * seconds. When the backup did not work the user is asked first, because the changes made since the
     * last backup would be lost if a different account signs in on this phone.
     */
    fun signOut() {
        local.update { it.copy(showSignOutDialog = false) }
        viewModelScope.launch {
            val result = withTimeoutOrNull(SIGN_OUT_BACKUP_MS) { backupRepository.backUp() }
            if (result == null || result == BackupResult.Failed) {
                local.update { it.copy(showBackupFailedDialog = true) }
            } else {
                finishSignOut()
            }
        }
    }

    /** Signs out without waiting for a backup. Workouts and stats stay on the phone until a different account signs in. */
    fun signOutAnyway() {
        local.update { it.copy(showBackupFailedDialog = false) }
        viewModelScope.launch { finishSignOut() }
    }

    fun dismissBackupFailed() {
        local.update { it.copy(showBackupFailedDialog = false) }
    }

    private suspend fun finishSignOut() {
        authRepository.signOut()
        local.update { it.copy(signedOut = true) }
    }

    /** Uploads everything on the phone to the account. Ignored while another backup or restore runs. */
    fun backUp() {
        if (local.value.backupBusy) return
        local.update { it.copy(backupBusy = true, backupMessage = null) }
        viewModelScope.launch {
            val message = when (val result = backupRepository.backUp()) {
                is BackupResult.Success -> BackupMessage.BackedUp(result.counts)
                BackupResult.NotSignedIn, BackupResult.OtherAccount, BackupResult.Failed -> BackupMessage.Failed
            }
            local.update { it.copy(backupBusy = false, backupMessage = message) }
        }
    }

    /** Brings back what the account has and the phone is missing. Nothing on the phone is replaced. */
    fun restore() {
        if (local.value.backupBusy) return
        local.update { it.copy(backupBusy = true, backupMessage = null) }
        viewModelScope.launch {
            val message = when (val result = backupRepository.restore()) {
                is RestoreResult.Success -> BackupMessage.Restored(result.added)
                RestoreResult.NothingToRestore -> BackupMessage.NothingToRestore
                RestoreResult.NotSignedIn, RestoreResult.OtherAccount, RestoreResult.Failed -> BackupMessage.Failed
            }
            local.update { it.copy(backupBusy = false, backupMessage = message) }
        }
    }

    /**
     * The user's choice, when the workouts on the phone came from another account, to use them with the
     * account that is signed in now. Then backs up right away.
     */
    fun useDataWithThisAccount() {
        if (local.value.backupBusy) return
        viewModelScope.launch {
            backupRepository.useDataWithCurrentAccount()
            backUp()
        }
    }

    companion object {
        private const val SIGN_OUT_BACKUP_MS = 5_000L

        val Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as RepTrackApplication).container
                ProfileViewModel(
                    container.profileRepository,
                    container.authRepository,
                    container.workoutRepository,
                    container.backupRepository,
                )
            }
        }
    }
}
