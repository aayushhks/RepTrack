package edu.bu.reptrack.data.backup

import edu.bu.reptrack.data.auth.AuthRepository
import edu.bu.reptrack.domain.backup.BackupResult
import edu.bu.reptrack.domain.backup.RestoreResult
import edu.bu.reptrack.domain.backup.counts
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Backup is additive: it uploads everything on the phone and never deletes from the cloud, and a
 * restore only adds what the phone is missing. That way a new phone that signs in empty can
 * never wipe the backup it is about to restore.
 *
 * The data on the phone belongs to one account (see [BackupOwner]). The first account to back up or
 * restore claims it. When a different account signs in, [prepareAccount] deletes the data of the
 * old one and brings down the new account's own backup, so two accounts on one phone never mix
 * their data.
 */
class DefaultBackupRepository(
    private val auth: AuthRepository,
    private val local: LocalBackupStore,
    private val cloud: CloudBackupStore,
    private val stamp: BackupStamp,
    private val owner: BackupOwner,
    private val now: () -> Long = System::currentTimeMillis,
) : BackupRepository {

    // Keeps a backup from the background worker and the sign-in preparation from running together.
    private val lock = Mutex()

    @OptIn(ExperimentalCoroutinesApi::class)
    override val lastBackupAt: Flow<Long?> = auth.currentUser.flatMapLatest { user ->
        if (user == null) flowOf(null) else stamp.lastBackup(user.uid)
    }

    override val belongsToOtherAccount: Flow<Boolean> = combine(auth.currentUser, owner.uid) { user, ownerUid ->
        user != null && ownerUid != null && ownerUid != user.uid
    }

    override val phoneHasNoOwner: Flow<Boolean> = owner.uid.map { it == null }

    override suspend fun useDataWithCurrentAccount() {
        auth.currentUser.first()?.let { owner.set(it.uid) }
    }

    override suspend fun prepareAccount() {
        val uid = auth.currentUser.first()?.uid ?: return
        lock.withLock {
            try {
                val current = owner.uid.first()
                if (current != null && current != uid) {
                    local.clear()
                    owner.clear()
                }
                if (owner.uid.first() == null) {
                    val existing = cloud.download(uid)
                    if (!existing.isEmpty) local.merge(existing)
                    owner.set(uid)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Offline: the phone has no owner yet, so the next backup downloads the account's data.
            }
        }
    }

    override suspend fun prepareWithoutAccount() {
        lock.withLock {
            if (owner.uid.first() != null) {
                local.clear()
                owner.clear()
            }
        }
    }

    override suspend fun backUp(): BackupResult = lock.withLock { backUpLocked() }

    private suspend fun backUpLocked(): BackupResult {
        val uid = auth.currentUser.first()?.uid ?: return BackupResult.NotSignedIn
        return try {
            val current = owner.uid.first()
            if (current != null && current != uid) return BackupResult.OtherAccount
            if (current == null) {
                // The first time this phone is linked to an account, bring down what the account already
                // has (a new phone signing in), then upload. The phone only becomes the account's once
                // that worked, so a failed attempt is simply tried again.
                val existing = cloud.download(uid)
                if (!existing.isEmpty) local.merge(existing)
                owner.set(uid)
            }
            val snapshot = local.read()
            cloud.upload(uid, snapshot)
            stamp.setLastBackup(uid, now())
            BackupResult.Success(snapshot.counts())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            BackupResult.Failed
        }
    }

    override suspend fun restore(): RestoreResult {
        val uid = auth.currentUser.first()?.uid ?: return RestoreResult.NotSignedIn
        return try {
            if (!ownsOrClaims(uid)) return RestoreResult.OtherAccount
            val snapshot = cloud.download(uid)
            if (snapshot.isEmpty) RestoreResult.NothingToRestore else RestoreResult.Success(local.merge(snapshot))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            RestoreResult.Failed
        }
    }

    /** True when [uid] owns the data on the phone. A phone nobody owns yet becomes [uid]'s. */
    private suspend fun ownsOrClaims(uid: String): Boolean {
        val current = owner.uid.first()
        if (current == null) owner.set(uid)
        return current == null || current == uid
    }
}
