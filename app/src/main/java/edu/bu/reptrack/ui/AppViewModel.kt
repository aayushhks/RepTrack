package edu.bu.reptrack.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import edu.bu.reptrack.RepTrackApplication
import edu.bu.reptrack.data.auth.AuthRepository
import edu.bu.reptrack.data.profile.ProfileRepository
import edu.bu.reptrack.data.run.ActiveRun
import edu.bu.reptrack.domain.auth.FirstScreen
import edu.bu.reptrack.domain.settings.ThemeMode
import edu.bu.reptrack.domain.units.UnitPrefs
import edu.bu.reptrack.ui.run.RunInProgress
import edu.bu.reptrack.ui.run.inProgress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** App-level state: the theme, and whether the app opens on sign in, goal setup or the tabs. */
class AppViewModel(
    authRepository: AuthRepository,
    profileRepository: ProfileRepository,
    /** The run being recorded, if any. It outlives every screen. */
    activeRun: StateFlow<ActiveRun?> = MutableStateFlow(null),
) : ViewModel() {

    /** A walk or run still recording, so a bar above the tabs can go back to it from anywhere. */
    val runInProgress: StateFlow<RunInProgress?> = activeRun.inProgress(viewModelScope)

    /** Dark until DataStore answers, so the default look shows without a flash. */
    val themeMode: StateFlow<ThemeMode> = profileRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.DARK)

    /** The units the user picked. Pounds, feet and miles until DataStore answers, like a new user's. */
    val units: StateFlow<UnitPrefs> = profileRepository.units
        .stateIn(viewModelScope, SharingStarted.Eagerly, UnitPrefs.US)

    /** Null while DataStore is still being read, then true or false. */
    val isSetupDone: StateFlow<Boolean?> = profileRepository.isSetupDone
        .map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * Null until Firebase and DataStore have both answered. The app reads this once, to pick
     * its first screen, so later changes (like signing in) do not rebuild the navigation graph.
     */
    val firstScreen: StateFlow<FirstScreen?> = combine(
        authRepository.currentUser,
        profileRepository.skippedSignIn,
        profileRepository.isSetupDone,
    ) { user, skippedSignIn, setupDone ->
        FirstScreen.decide(signedIn = user != null, skippedSignIn = skippedSignIn, setupDone = setupDone)
    }
        .map<FirstScreen, FirstScreen?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as RepTrackApplication
                AppViewModel(
                    app.container.authRepository,
                    app.container.profileRepository,
                    activeRun = app.container.runRecorder.active,
                )
            }
        }
    }
}
