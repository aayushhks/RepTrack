package edu.bu.reptrack.data.profile

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import edu.bu.reptrack.domain.profile.FitnessGoal
import edu.bu.reptrack.domain.profile.Gender
import edu.bu.reptrack.domain.profile.TrainingPlace
import edu.bu.reptrack.domain.profile.UserProfile
import edu.bu.reptrack.domain.settings.ThemeMode
import edu.bu.reptrack.domain.units.UnitPrefs
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** One DataStore file for the profile, kept in the app's private storage. */
val Context.profileDataStore: DataStore<Preferences> by preferencesDataStore(name = "profile")

/** [ProfileRepository] backed by Preferences DataStore. */
class DataStoreProfileRepository(
    private val dataStore: DataStore<Preferences>,
) : ProfileRepository {

    private object Keys {
        val HEIGHT_CM = floatPreferencesKey("height_cm")
        val WEIGHT_KG = floatPreferencesKey("weight_kg")
        val GOAL_WEIGHT_KG = floatPreferencesKey("goal_weight_kg")
        val GOAL = stringPreferencesKey("goal")
        val PLACE = stringPreferencesKey("place")
        val GENDER = stringPreferencesKey("gender")
        val WEEKLY_MINUTES = intPreferencesKey("weekly_minutes")
        val WEEKLY_DISTANCE_M = doublePreferencesKey("weekly_distance_m")
        val SETUP_DONE = booleanPreferencesKey("setup_done")
        val SKIPPED_SIGN_IN = booleanPreferencesKey("skipped_sign_in")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val WEIGHT_UNIT = stringPreferencesKey("weight_unit")
        val HEIGHT_UNIT = stringPreferencesKey("height_unit")
        val DISTANCE_UNIT = stringPreferencesKey("distance_unit")
    }

    // A read error (for example a corrupted file) falls back to empty values instead of crashing.
    private val safeData: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    override val isSetupDone: Flow<Boolean> = safeData.map { it[Keys.SETUP_DONE] ?: false }

    override val skippedSignIn: Flow<Boolean> = safeData.map { it[Keys.SKIPPED_SIGN_IN] ?: false }

    override val themeMode: Flow<ThemeMode> = safeData.map { enumOrDefault(it[Keys.THEME_MODE], ThemeMode.DARK) }

    // Pounds, feet and inches and miles until the user picks, at setup or in Profile.
    override val units: Flow<UnitPrefs> = safeData.map {
        UnitPrefs(
            weight = enumOrDefault(it[Keys.WEIGHT_UNIT], UnitPrefs.US.weight),
            height = enumOrDefault(it[Keys.HEIGHT_UNIT], UnitPrefs.US.height),
            distance = enumOrDefault(it[Keys.DISTANCE_UNIT], UnitPrefs.US.distance),
        )
    }.distinctUntilChanged()

    override suspend fun setUnits(units: UnitPrefs) {
        dataStore.edit { prefs ->
            prefs[Keys.WEIGHT_UNIT] = units.weight.name
            prefs[Keys.HEIGHT_UNIT] = units.height.name
            prefs[Keys.DISTANCE_UNIT] = units.distance.name
        }
    }

    override val profile: Flow<UserProfile?> = safeData.map { prefs ->
        val height = prefs[Keys.HEIGHT_CM] ?: return@map null
        val weight = prefs[Keys.WEIGHT_KG] ?: return@map null
        val goalWeight = prefs[Keys.GOAL_WEIGHT_KG] ?: return@map null
        UserProfile(
            heightCm = height,
            weightKg = weight,
            goalWeightKg = goalWeight,
            goal = enumOrDefault(prefs[Keys.GOAL], FitnessGoal.STAY_FIT),
            place = enumOrDefault(prefs[Keys.PLACE], TrainingPlace.GYM),
            gender = Gender.entries.firstOrNull { it.name == prefs[Keys.GENDER] },
            weeklyMinutesGoal = prefs[Keys.WEEKLY_MINUTES],
            weeklyDistanceGoalM = prefs[Keys.WEEKLY_DISTANCE_M],
        )
    }

    override suspend fun saveProfile(profile: UserProfile) {
        dataStore.edit { prefs ->
            prefs[Keys.HEIGHT_CM] = profile.heightCm
            prefs[Keys.WEIGHT_KG] = profile.weightKg
            prefs[Keys.GOAL_WEIGHT_KG] = profile.goalWeightKg
            prefs[Keys.GOAL] = profile.goal.name
            prefs[Keys.PLACE] = profile.place.name
            profile.gender?.let { prefs[Keys.GENDER] = it.name } ?: prefs.remove(Keys.GENDER)
            // Empty goals are not saved, so the defaults apply.
            profile.weeklyMinutesGoal?.let { prefs[Keys.WEEKLY_MINUTES] = it } ?: prefs.remove(Keys.WEEKLY_MINUTES)
            profile.weeklyDistanceGoalM?.let { prefs[Keys.WEEKLY_DISTANCE_M] = it } ?: prefs.remove(Keys.WEEKLY_DISTANCE_M)
            prefs[Keys.SETUP_DONE] = true
        }
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs -> prefs[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun skipSetup() {
        dataStore.edit { prefs -> prefs[Keys.SETUP_DONE] = true }
    }

    override suspend fun skipSignIn() {
        dataStore.edit { prefs -> prefs[Keys.SKIPPED_SIGN_IN] = true }
    }

    override suspend fun clearProfile() {
        dataStore.edit { prefs ->
            listOf(
                Keys.HEIGHT_CM, Keys.WEIGHT_KG, Keys.GOAL_WEIGHT_KG, Keys.GOAL, Keys.PLACE, Keys.GENDER,
                Keys.WEEKLY_MINUTES, Keys.WEEKLY_DISTANCE_M, Keys.SETUP_DONE, Keys.SKIPPED_SIGN_IN,
            ).forEach { prefs.remove(it) }
        }
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default
}
