package edu.bu.reptrack.data.backup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Which account the workouts on this phone belong to. Workouts stay on the phone after sign-out, so
 * without this a second account that signs in would upload the first one's data into its own backup.
 */
interface BackupOwner {
    /** The account that owns the data on the phone, or null until one backs up or restores. */
    val uid: Flow<String?>

    suspend fun set(uid: String)

    /** Forgets the owner, once the phone's data is cleared, so the next account can claim it. */
    suspend fun clear()
}

class DataStoreBackupOwner(private val dataStore: DataStore<Preferences>) : BackupOwner {
    private val key = stringPreferencesKey("owner_uid")

    override val uid: Flow<String?> = dataStore.data.map { it[key] }

    override suspend fun set(uid: String) {
        dataStore.edit { it[key] = uid }
    }

    override suspend fun clear() {
        dataStore.edit { it.remove(key) }
    }
}
