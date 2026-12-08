package edu.bu.reptrack.ui.auth

import androidx.lifecycle.SavedStateHandle
import edu.bu.reptrack.data.auth.AuthError
import edu.bu.reptrack.data.auth.AuthResult
import edu.bu.reptrack.testing.FakeAuthRepository
import edu.bu.reptrack.testing.FakeProfileRepository
import edu.bu.reptrack.testing.MainDispatcherRule
import edu.bu.reptrack.domain.backup.BackupCounts
import edu.bu.reptrack.domain.backup.RestoreResult
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SignInViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val auth = FakeAuthRepository()
    private val profile = FakeProfileRepository()

    private fun newViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        SignInViewModel(auth, profile, savedState)

    private fun SignInViewModel.fillValidForm() {
        onEmailChange("runner@bu.edu")
        onPasswordChange("secret1")
    }

    @Test
    fun startsInSignInMode_empty_withNoErrors() = runTest {
        val state = newViewModel().uiState.value

        assertEquals(SignInMode.SIGN_IN, state.mode)
        assertEquals("", state.email)
        assertEquals("", state.password)
        assertFalse(state.emailInvalid)
        assertFalse(state.passwordTooShort)
        assertNull(state.authError)
        assertFalse(state.isLoading)
        assertFalse(state.isDone)
    }

    @Test
    fun badEmail_showsAnError_andDoesNotCallTheRepository() = runTest {
        val viewModel = newViewModel()

        viewModel.onEmailChange("not-an-email")
        viewModel.onPasswordChange("secret1")
        viewModel.submit()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.emailInvalid)
        assertFalse(state.passwordTooShort)
        assertFalse(state.isDone)
        assertTrue(auth.signInCalls.isEmpty())
        assertTrue(auth.createAccountCalls.isEmpty())
    }

    @Test
    fun shortPassword_isBlocked() = runTest {
        val viewModel = newViewModel()

        viewModel.onEmailChange("runner@bu.edu")
        viewModel.onPasswordChange("12345")
        viewModel.submit()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.passwordTooShort)
        assertFalse(state.emailInvalid)
        assertFalse(state.isDone)
        assertTrue(auth.signInCalls.isEmpty())
    }

    @Test
    fun success_finishes_andSendsTheTrimmedEmail() = runTest {
        val viewModel = newViewModel()

        viewModel.onEmailChange("  runner@bu.edu ")
        viewModel.onPasswordChange("secret1")
        viewModel.submit()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertTrue(state.isDone)
        assertFalse(state.isLoading)
        assertNull(state.authError)
        assertEquals(listOf("runner@bu.edu" to "secret1"), auth.signInCalls.toList())
    }

    @Test
    fun failure_showsTheMatchingError_andDoesNotFinish() = runTest {
        AuthError.entries.forEach { error ->
            val viewModel = newViewModel()
            auth.nextResult = AuthResult.Failure(error)

            viewModel.fillValidForm()
            viewModel.submit()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(error, state.authError)
            assertFalse(state.isDone)
            assertFalse(state.isLoading)
        }
    }

    @Test
    fun editingAField_clearsTheErrorMessage() = runTest {
        val viewModel = newViewModel()
        auth.nextResult = AuthResult.Failure(AuthError.WRONG_EMAIL_OR_PASSWORD)
        viewModel.fillValidForm()
        viewModel.submit()
        advanceUntilIdle()

        viewModel.onPasswordChange("secret12")

        assertNull(viewModel.uiState.value.authError)
    }

    @Test
    fun createAccountMode_callsCreateAccount_notSignIn() = runTest {
        val viewModel = newViewModel()

        viewModel.onToggleMode()
        viewModel.fillValidForm()
        viewModel.submit()
        advanceUntilIdle()

        assertEquals(SignInMode.CREATE_ACCOUNT, viewModel.uiState.value.mode)
        assertTrue(viewModel.uiState.value.isDone)
        assertEquals(listOf("runner@bu.edu" to "secret1"), auth.createAccountCalls.toList())
        assertTrue(auth.signInCalls.isEmpty())
    }

    @Test
    fun togglingTheMode_clearsErrors() = runTest {
        val viewModel = newViewModel()
        auth.nextResult = AuthResult.Failure(AuthError.EMAIL_IN_USE)
        viewModel.fillValidForm()
        viewModel.submit()
        advanceUntilIdle()

        viewModel.onToggleMode()

        assertNull(viewModel.uiState.value.authError)
    }

    @Test
    fun emailAndMode_surviveInSavedState() = runTest {
        val savedState = SavedStateHandle()
        val first = newViewModel(savedState)
        first.onEmailChange("runner@bu.edu")
        first.onToggleMode()
        advanceUntilIdle()

        // A new ViewModel with the same saved state is what the app gets after rotation or process death.
        val second = newViewModel(savedState)

        assertEquals("runner@bu.edu", second.uiState.value.email)
        assertEquals(SignInMode.CREATE_ACCOUNT, second.uiState.value.mode)
    }

    @Test
    fun password_isNeverWrittenToSavedState() = runTest {
        val savedState = SavedStateHandle()
        val viewModel = newViewModel(savedState)

        viewModel.onEmailChange("runner@bu.edu")
        viewModel.onPasswordChange("secret1")
        viewModel.submit()
        advanceUntilIdle()

        assertFalse(savedState.keys().contains("password"))
        assertFalse(savedState.keys().any { savedState.get<Any?>(it) == "secret1" })
    }

    @Test
    fun skip_remembersTheChoice_andFinishes() = runTest {
        val viewModel = newViewModel()

        viewModel.skip()
        advanceUntilIdle()

        assertTrue(profile.signInSkipped)
        assertTrue(viewModel.uiState.value.isDone)
        assertTrue(auth.signInCalls.isEmpty())
    }

    // ---- An account that already exists gets its profile back ----

    private val savedProfile = UserProfile(178f, 82f, 76f, FitnessGoal.BUILD_MUSCLE, TrainingPlace.GYM)
    private var restoreCalls = 0

    /** Signing in with a backup that holds a profile, like an account used on another phone. */
    private fun withBackup(restore: suspend () -> RestoreResult) =
        SignInViewModel(auth, profile, SavedStateHandle()) {
            restoreCalls++
            restore()
        }

    @Test
    fun signingIn_bringsBackTheProfile_soSetupIsNotAskedAgain() = runTest {
        val viewModel = withBackup {
            profile.saveProfile(savedProfile)
            RestoreResult.Success(BackupCounts(profile = true))
        }
        viewModel.fillValidForm()

        viewModel.submit()
        advanceUntilIdle()

        assertEquals(1, restoreCalls)
        assertTrue(viewModel.uiState.value.isDone)
        assertFalse(viewModel.uiState.value.needsSetup)
        assertEquals(savedProfile, profile.savedProfile)
    }

    @Test
    fun signingIn_withNothingBackedUp_stillAsksForSetup() = runTest {
        val viewModel = withBackup { RestoreResult.NothingToRestore }
        viewModel.fillValidForm()

        viewModel.submit()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isDone)
        assertTrue(viewModel.uiState.value.needsSetup)
    }

    @Test
    fun whileTheBackupComesBack_itSaysSo_andWaits() = runTest {
        val gate = CompletableDeferred<Unit>()
        val viewModel = withBackup {
            gate.await()
            RestoreResult.NothingToRestore
        }
        viewModel.fillValidForm()

        viewModel.submit()
        runCurrent()

        assertTrue(viewModel.uiState.value.isRestoring)
        assertTrue(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.isDone)

        gate.complete(Unit)
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.isRestoring)
        assertTrue(viewModel.uiState.value.isDone)
    }

    @Test
    fun aBackupThatFails_stillSignsIn_andAsksForSetup() = runTest {
        val viewModel = withBackup { throw java.io.IOException("offline") }
        viewModel.fillValidForm()

        viewModel.submit()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isDone)
        assertTrue(viewModel.uiState.value.needsSetup)
    }

    @Test
    fun aBackupThatNeverAnswers_isGivenUpOn_after15Seconds() = runTest {
        val viewModel = withBackup { awaitCancellation() }
        viewModel.fillValidForm()

        viewModel.submit()
        advanceTimeBy(14_000)
        assertFalse(viewModel.uiState.value.isDone)
        advanceTimeBy(1_001)

        assertTrue(viewModel.uiState.value.isDone)
        assertTrue(viewModel.uiState.value.needsSetup)
    }

    @Test
    fun creatingAnAccount_doesNotLookForABackup() = runTest {
        val viewModel = withBackup { RestoreResult.Success(BackupCounts()) }
        viewModel.onToggleMode()
        viewModel.fillValidForm()

        viewModel.submit()
        advanceUntilIdle()

        assertEquals(0, restoreCalls)
        assertTrue(viewModel.uiState.value.needsSetup)
    }

    @Test
    fun aPhoneWhereSetupWasDone_goesStraightToTheTabs() = runTest {
        profile.saveProfile(savedProfile)
        val viewModel = newViewModel()
        viewModel.fillValidForm()

        viewModel.submit()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.needsSetup)
    }

    @Test
    fun skipping_onAPhoneWhereSetupWasDone_goesStraightToTheTabs() = runTest {
        profile.saveProfile(savedProfile)
        val viewModel = newViewModel()

        viewModel.skip()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.isDone)
        assertFalse(viewModel.uiState.value.needsSetup)
    }

    @Test
    fun afterUsingTheAppWithoutAnAccount_signInSaysThePhonesWorkoutsGoToTheAccount() = runTest {
        profile.skipSignIn()

        val viewModel = newViewModel()
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.usesPhoneData)
    }

    @Test
    fun aFirstSignIn_saysNothingAboutThePhonesWorkouts() = runTest {
        val viewModel = newViewModel()
        advanceUntilIdle()

        assertFalse(viewModel.uiState.value.usesPhoneData)
    }
}
