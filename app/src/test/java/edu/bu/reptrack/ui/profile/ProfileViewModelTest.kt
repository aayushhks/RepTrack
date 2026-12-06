package edu.bu.reptrack.ui.profile

import edu.bu.reptrack.data.auth.AuthUser
import edu.bu.reptrack.domain.backup.BackupCounts
import edu.bu.reptrack.domain.backup.BackupResult
import edu.bu.reptrack.domain.backup.RestoreResult
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.domain.settings.ThemeMode
import edu.bu.reptrack.domain.units.DistanceUnit
import edu.bu.reptrack.domain.units.HeightUnit
import edu.bu.reptrack.domain.units.UnitPrefs
import edu.bu.reptrack.domain.units.WeightUnit
import edu.bu.reptrack.testing.FakeAuthRepository
import edu.bu.reptrack.testing.FakeBackupRepository
import edu.bu.reptrack.testing.FakeProfileRepository
import edu.bu.reptrack.testing.FakeWorkoutRepository
import edu.bu.reptrack.testing.MainDispatcherRule
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    // Times in UTC. Monday Nov 9, 2026 is the start of the test week.
    private val sundayBefore = 1_794_168_000_000L // Sun Nov 8, 20:00
    private val tuesday = 1_794_304_800_000L // Tue Nov 10, 10:00
    private val wednesday = 1_794_398_400_000L // Wed Nov 11, 12:00

    private var clock = wednesday
    private val profiles = FakeProfileRepository()
    private val workouts = FakeWorkoutRepository(now = { clock })
    private val stats = UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)
    private val backups = FakeBackupRepository()

    private fun newViewModel(auth: FakeAuthRepository) =
        ProfileViewModel(profiles, auth, workouts, backups, now = { clock }, zone = ZoneOffset.UTC)

    // uiState only updates while someone collects it, like the screen does.
    private fun TestScope.startCollecting(viewModel: ProfileViewModel) {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
    }

    private suspend fun finishWorkout(at: Long, weightKg: Float, reps: Int) {
        clock = at
        val id = workouts.startSession("upper", "Upper body")
        workouts.addSet(id, "Bench press", weightKg, reps)
        workouts.finishSession(id)
    }

    @Test
    fun signedIn_showsEmailAndStats() = runTest {
        profiles.saveProfile(stats)
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u1", "aayush@bu.edu")))
        startCollecting(viewModel)

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertEquals("aayush@bu.edu", state.user?.email)
        assertEquals(stats, state.profile)
    }

    @Test
    fun withoutAnAccount_userIsNull() = runTest {
        val viewModel = newViewModel(FakeAuthRepository(initialUser = null))
        startCollecting(viewModel)

        assertNull(viewModel.uiState.value.user)
    }

    @Test
    fun thisWeek_countsOnlyWorkoutsFinishedSinceMonday() = runTest {
        finishWorkout(at = sundayBefore, weightKg = 100f, reps = 10)
        finishWorkout(at = tuesday, weightKg = 60f, reps = 10)
        finishWorkout(at = tuesday, weightKg = 50f, reps = 10)
        clock = wednesday

        val viewModel = newViewModel(FakeAuthRepository())
        startCollecting(viewModel)

        assertEquals(2, viewModel.uiState.value.workoutsThisWeek)
        assertEquals(2, viewModel.uiState.value.weekWorkouts.size)
        assertTrue(viewModel.uiState.value.weekWorkouts.all { it.name == "Upper body" && it.finishedAt >= tuesday })
    }

    @Test
    fun thisWeek_listsNewestFirst_withNameAndDate() = runTest {
        finishWorkout(at = tuesday, weightKg = 60f, reps = 10)
        finishWorkout(at = wednesday, weightKg = 50f, reps = 10)
        clock = wednesday

        val viewModel = newViewModel(FakeAuthRepository())
        startCollecting(viewModel)

        assertEquals(listOf(wednesday, tuesday), viewModel.uiState.value.weekWorkouts.map { it.finishedAt })
    }

    @Test
    fun signOut_asksFirst_thenSignsOut() = runTest {
        val auth = FakeAuthRepository(AuthUser("u1", "aayush@bu.edu"))
        val viewModel = newViewModel(auth)
        startCollecting(viewModel)

        viewModel.requestSignOut()
        assertTrue(viewModel.uiState.value.showSignOutDialog)

        viewModel.signOut()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.showSignOutDialog)
        assertTrue(state.signedOut)
        assertNull(state.user)
    }

    // ---- Signing out leaves the phone for the next account ----

    @Test
    fun signingOut_backsUpFirst_thenClearsThePhone() = runTest {
        val auth = FakeAuthRepository(AuthUser("u1", "aayush@bu.edu"))
        val viewModel = newViewModel(auth)
        startCollecting(viewModel)

        viewModel.signOut()
        advanceUntilIdle()

        assertEquals(1, backups.backUpCalls)
        assertEquals(1, backups.clearCalls)
        assertTrue(viewModel.uiState.value.signedOut)
    }

    @Test
    fun whileBackingUp_theButtonWaits_andNothingIsClearedYet() = runTest {
        val gate = CompletableDeferred<Unit>()
        backups.gate = gate
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u1", "aayush@bu.edu")))
        startCollecting(viewModel)

        viewModel.signOut()

        assertTrue(viewModel.uiState.value.signingOut)
        assertEquals(0, backups.clearCalls)
        // A second tap does not start a second backup.
        viewModel.signOut()
        assertEquals(1, backups.backUpCalls)

        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.signingOut)
        assertTrue(viewModel.uiState.value.signedOut)
    }

    @Test
    fun aBackupThatFails_keepsYouSignedIn_withEverythingStillThere_andAsks() = runTest {
        backups.nextBackup = BackupResult.Failed
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u1", "aayush@bu.edu")))
        startCollecting(viewModel)

        viewModel.signOut()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.showNotBackedUpDialog)
        assertFalse(state.signedOut)
        assertEquals("aayush@bu.edu", state.user?.email)
        assertEquals(0, backups.clearCalls)
    }

    @Test
    fun signingOutAnyway_clearsThePhone_withoutABackup() = runTest {
        backups.nextBackup = BackupResult.Failed
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u1", "aayush@bu.edu")))
        startCollecting(viewModel)
        viewModel.signOut()
        advanceUntilIdle()

        viewModel.signOutWithoutBackup()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.showNotBackedUpDialog)
        assertTrue(viewModel.uiState.value.signedOut)
        assertEquals(1, backups.clearCalls)
        assertEquals(1, backups.backUpCalls)
    }

    @Test
    fun stayingSignedIn_afterAFailedBackup_keepsEverything() = runTest {
        backups.nextBackup = BackupResult.Failed
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u1", "aayush@bu.edu")))
        startCollecting(viewModel)
        viewModel.signOut()
        advanceUntilIdle()

        viewModel.dismissNotBackedUp()

        assertFalse(viewModel.uiState.value.showNotBackedUpDialog)
        assertFalse(viewModel.uiState.value.signedOut)
        assertEquals(0, backups.clearCalls)
    }

    @Test
    fun theDataOfAnotherAccount_isNotClearedWithoutAsking() = runTest {
        backups.nextBackup = BackupResult.OtherAccount
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u2", "b@bu.edu")))
        startCollecting(viewModel)

        viewModel.signOut()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.showNotBackedUpDialog)
        assertEquals(0, backups.clearCalls)
    }

    @Test
    fun cancel_keepsYouSignedIn() = runTest {
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u1", "aayush@bu.edu")))
        startCollecting(viewModel)

        viewModel.requestSignOut()
        viewModel.dismissSignOut()

        assertFalse(viewModel.uiState.value.showSignOutDialog)
        assertEquals("aayush@bu.edu", viewModel.uiState.value.user?.email)
    }

    @Test
    fun theme_startsDark_andAChoiceIsSaved() = runTest {
        val viewModel = newViewModel(FakeAuthRepository())
        startCollecting(viewModel)
        assertEquals(ThemeMode.DARK, viewModel.uiState.value.themeMode)

        viewModel.setThemeMode(ThemeMode.LIGHT)

        assertEquals(ThemeMode.LIGHT, profiles.savedThemeMode)
        assertEquals(ThemeMode.LIGHT, viewModel.uiState.value.themeMode)
    }

    @Test
    fun backUp_showsBusyThenTheResult_andTheLastBackupTime() = runTest {
        val counts = BackupCounts(workouts = 2, runs = 1, weights = 3)
        backups.nextBackup = BackupResult.Success(counts)
        backups.gate = CompletableDeferred()
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u1", "a@bu.edu")))
        startCollecting(viewModel)

        viewModel.backUp()
        assertTrue(viewModel.uiState.value.backupBusy)
        assertNull(viewModel.uiState.value.backupMessage)

        backups.gate!!.complete(Unit)
        backups.lastBackup.value = 5_000L

        val state = viewModel.uiState.value
        assertFalse(state.backupBusy)
        assertEquals(BackupMessage.BackedUp(counts), state.backupMessage)
        assertEquals(5_000L, state.lastBackupAt)
    }

    @Test
    fun aSecondTap_whileBusy_isIgnored() = runTest {
        backups.gate = CompletableDeferred()
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u1", "a@bu.edu")))
        startCollecting(viewModel)

        viewModel.backUp()
        viewModel.backUp()
        viewModel.restore()

        assertEquals(1, backups.backUpCalls)
        assertEquals(0, backups.restoreCalls)
    }

    @Test
    fun backUp_failure_isShown() = runTest {
        backups.nextBackup = BackupResult.Failed
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u1", "a@bu.edu")))
        startCollecting(viewModel)

        viewModel.backUp()

        assertEquals(BackupMessage.Failed, viewModel.uiState.value.backupMessage)
        assertFalse(viewModel.uiState.value.backupBusy)
    }

    @Test
    fun restore_showsWhatCameBack_orThatThereWasNothing() = runTest {
        val added = BackupCounts(workouts = 4)
        backups.nextRestore = RestoreResult.Success(added)
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u1", "a@bu.edu")))
        startCollecting(viewModel)

        viewModel.restore()
        assertEquals(BackupMessage.Restored(added), viewModel.uiState.value.backupMessage)

        backups.nextRestore = RestoreResult.NothingToRestore
        viewModel.restore()
        assertEquals(BackupMessage.NothingToRestore, viewModel.uiState.value.backupMessage)
    }

    @Test
    fun otherAccountData_showsTheChoice_andChoosingBacksUpRightAway() = runTest {
        backups.otherAccount.value = true
        backups.nextBackup = BackupResult.Success(BackupCounts(workouts = 1))
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u1", "a@bu.edu")))
        startCollecting(viewModel)
        assertTrue(viewModel.uiState.value.backupOtherAccount)

        viewModel.useDataWithThisAccount()

        assertEquals(1, backups.useDataCalls)
        assertEquals(1, backups.backUpCalls)
        assertFalse(viewModel.uiState.value.backupOtherAccount)
    }

    @Test
    fun aNewBackup_clearsTheOldMessage() = runTest {
        backups.nextBackup = BackupResult.Failed
        val viewModel = newViewModel(FakeAuthRepository(AuthUser("u1", "a@bu.edu")))
        startCollecting(viewModel)
        viewModel.backUp()

        backups.gate = CompletableDeferred()
        viewModel.backUp()

        assertNull(viewModel.uiState.value.backupMessage)
    }

    @Test
    fun units_startMetric_andAChoiceIsSaved() = runTest {
        val viewModel = newViewModel(FakeAuthRepository())
        startCollecting(viewModel)
        assertEquals(UnitPrefs(), viewModel.uiState.value.units)

        val imperial = UnitPrefs(WeightUnit.LB, HeightUnit.FT_IN, DistanceUnit.MI)
        viewModel.setUnits(imperial)

        assertEquals(imperial, profiles.savedUnits)
        assertEquals(imperial, viewModel.uiState.value.units)
    }
}
