package edu.bu.reptrack.data.backup

import edu.bu.reptrack.domain.backup.BackupCounts
import edu.bu.reptrack.domain.backup.BackupResult
import edu.bu.reptrack.domain.backup.BackupSnapshot
import edu.bu.reptrack.domain.backup.RestoreResult
import kotlinx.coroutines.flow.Flow

/** The data on the phone, read for a backup and filled in again by a restore. */
interface LocalBackupStore {
    /** Finished workouts, runs, weigh-ins and the profile. */
    suspend fun read(): BackupSnapshot

    /**
     * Adds what is missing on the phone and returns what was added. Nothing already on the phone
     * is changed or deleted, so restoring twice does not make copies.
     */
    suspend fun merge(snapshot: BackupSnapshot): BackupCounts

    /** Emits once at the start and again whenever a backed up item is added or removed. */
    fun changes(): Flow<Unit>

    /** Deletes everything that is backed up from the phone, for when its account signs out. */
    suspend fun clear()
}

/** The copy in the cloud, for one account. Throws when the network or the server fails. */
interface CloudBackupStore {
    suspend fun upload(uid: String, snapshot: BackupSnapshot)

    suspend fun download(uid: String): BackupSnapshot
}

/** Backup and restore. Screens and the worker talk to this, never to Room or Firestore directly. */
interface BackupRepository {
    /** When the signed-in account was last backed up from this phone, or null. Updates live. */
    val lastBackupAt: Flow<Long?>

    /** True when the data on this phone belongs to a different account than the one signed in. Updates live. */
    val belongsToOtherAccount: Flow<Boolean>

    /** The user's choice to use the data on this phone with the account that is signed in now. */
    suspend fun useDataWithCurrentAccount()

    /** Uploads everything on the phone to the signed-in account. Safe to repeat. */
    suspend fun backUp(): BackupResult

    /** Brings back what the cloud has and the phone does not. */
    suspend fun restore(): RestoreResult

    /**
     * Deletes everything that is backed up from this phone and forgets which account it belonged
     * to. Used when signing out, after a backup, so the next account to sign in starts empty and
     * gets its own data back from its own backup.
     */
    suspend fun clearPhone()
}

/** Asks for a backup to run soon, when there is a network. */
interface BackupScheduler {
    fun requestBackup()
}
