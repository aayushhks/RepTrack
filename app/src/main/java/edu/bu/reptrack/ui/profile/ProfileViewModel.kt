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
import kotlin.coroutines.cancellation.CancellationException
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
    /** Backing up before signing out, so the button waits. */
    val signingOut: Boolean = false,
    /** The backup before signing out did not go through: signing out now would lose what was not backed up. */
    val showNotBackedUpDialog: Boolean = false,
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
        val signingOut: Boolean = false,
        val showNotBackedUpDialog: Boolean = false,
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
            signingOut = local.signingOut,
            showNotBackedUpDialog = local.showNotBackedUpDialog,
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
     * Signs out. Everything is backed up to the account first, then cleared from the phone, so the
     * next person to sign in on it only sees their own data, and this account gets it back by signing
     * in again. If the backup does not go through, nothing is cleared and the user is asked first.
     */
    fun signOut() {
        if (local.value.signingOut) return
        local.update { it.copy(showSignOutDialog = false, signingOut = true, backupMessage = null) }
        viewModelScope.launch {
            // Offline, the cloud can wait forever for a connection, so the backup gets a time limit.
            val result = withTimeoutOrNull(SIGN_OUT_BACKUP_TIMEOUT_MS) { backupRepository.backUp() }
            if (result is BackupResult.Success) {
                finishSignOut()
            } else {
                local.update { it.copy(signingOut = false, showNotBackedUpDialog = true) }
            }
        }
    }

    /** Signs out even though the backup did not go through. What was not backed up is lost. */
    fun signOutWithoutBackup() {
        if (local.value.signingOut) return
        local.update { it.copy(showNotBackedUpDialog = false, signingOut = true) }
        viewModelScope.launch { finishSignOut() }
    }

    /** Stays signed in, with everything still on the phone, to try again later. */
    fun dismissNotBackedUp() {
        local.update { it.copy(showNotBackedUpDialog = false) }
    }

    // Signed out first, so no new backup starts for this account while the phone is being cleared.
    private suspend fun finishSignOut() {
        authRepository.signOut()
        try {
            backupRepository.clearPhone()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            // Signed out anyway. What is left on the phone belongs to no account, so the next sign-in
            // takes it over, the same as data from using the app without an account.
        }
        local.update { it.copy(signingOut = false, signedOut = true) }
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
        /** How long signing out waits for the backup before asking whether to sign out anyway. */
        private const val SIGN_OUT_BACKUP_TIMEOUT_MS = 20_000L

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
