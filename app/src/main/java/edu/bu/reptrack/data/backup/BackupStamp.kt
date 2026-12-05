package edu.bu.reptrack.data.backup

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** When each account was last backed up from this phone. Kept per account, so switching accounts is honest. */
interface BackupStamp {
    fun lastBackup(uid: String): Flow<Long?>

    suspend fun setLastBackup(uid: String, millis: Long)
}

/** One DataStore file for backup times. */
val Context.backupDataStore: DataStore<Preferences> by preferencesDataStore(name = "backup")

class DataStoreBackupStamp(private val dataStore: DataStore<Preferences>) : BackupStamp {
    private fun key(uid: String) = longPreferencesKey("last_backup_$uid")

    override fun lastBackup(uid: String): Flow<Long?> = dataStore.data.map { it[key(uid)] }

    override suspend fun setLastBackup(uid: String, millis: Long) {
        dataStore.edit { it[key(uid)] = millis }
    }
}
