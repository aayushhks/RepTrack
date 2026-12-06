package edu.bu.reptrack.testing

import edu.bu.reptrack.data.profile.ProfileRepository
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.domain.settings.ThemeMode
import edu.bu.reptrack.domain.units.UnitPrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** In-memory [ProfileRepository] for tests. */
class FakeProfileRepository(
    setupDone: Boolean = false,
    signInSkipped: Boolean = false,
) : ProfileRepository {
    private val profileFlow = MutableStateFlow<UserProfile?>(null)
    private val setupDoneFlow = MutableStateFlow(setupDone)
    private val skippedSignInFlow = MutableStateFlow(signInSkipped)

    override val profile: Flow<UserProfile?> = profileFlow
    override val isSetupDone: Flow<Boolean> = setupDoneFlow
    override val skippedSignIn: Flow<Boolean> = skippedSignInFlow

    private val themeModeFlow = MutableStateFlow(ThemeMode.DARK)
    override val themeMode: Flow<ThemeMode> = themeModeFlow
    val savedThemeMode: ThemeMode get() = themeModeFlow.value

    private val unitsFlow = MutableStateFlow(UnitPrefs())
    override val units: Flow<UnitPrefs> = unitsFlow
    val savedUnits: UnitPrefs get() = unitsFlow.value

    override suspend fun setUnits(units: UnitPrefs) {
        unitsFlow.value = units
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        themeModeFlow.value = mode
    }

    val savedProfile: UserProfile? get() = profileFlow.value
    val setupDone: Boolean get() = setupDoneFlow.value
    val signInSkipped: Boolean get() = skippedSignInFlow.value

    override suspend fun saveProfile(profile: UserProfile) {
        profileFlow.value = profile
        setupDoneFlow.value = true
    }

    override suspend fun skipSetup() {
        setupDoneFlow.value = true
    }

    override suspend fun skipSignIn() {
        skippedSignInFlow.value = true
    }

    override suspend fun clearProfile() {
        profileFlow.value = null
        setupDoneFlow.value = false
        skippedSignInFlow.value = false
    }
}
