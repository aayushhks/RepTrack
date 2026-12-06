package edu.bu.reptrack.data.profile

import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.domain.settings.ThemeMode
import edu.bu.reptrack.domain.units.UnitPrefs
import kotlinx.coroutines.flow.Flow

/** Reads and saves the user's profile. Screens talk to this, not to DataStore directly. */
interface ProfileRepository {
    /** The saved profile, or null if setup was skipped or never done. */
    val profile: Flow<UserProfile?>

    /** True once the user finished or skipped the setup screen. */
    val isSetupDone: Flow<Boolean>

    /** True once the user chose "Use without an account" on the sign-in screen. */
    val skippedSignIn: Flow<Boolean>

    /** Dark, light or follow the phone. Dark until the user changes it. */
    val themeMode: Flow<ThemeMode>

    /** Kg or pounds, cm or feet and inches, km or miles. Pounds, feet and miles until the user changes it. */
    val units: Flow<UnitPrefs>

    suspend fun saveProfile(profile: UserProfile)

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setUnits(units: UnitPrefs)

    suspend fun skipSetup()

    suspend fun skipSignIn()

    /**
     * Forgets the profile, that setup was done and that sign in was skipped, for when the
     * account signs out. The theme and units stay: they belong to the phone, not the account.
     */
    suspend fun clearProfile()
}
