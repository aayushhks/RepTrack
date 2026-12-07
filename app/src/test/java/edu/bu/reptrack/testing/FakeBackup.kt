package edu.bu.reptrack.testing

import edu.bu.reptrack.data.backup.BackupOwner
import edu.bu.reptrack.data.backup.BackupRepository
import edu.bu.reptrack.data.backup.BackupScheduler
import edu.bu.reptrack.data.backup.BackupStamp
import edu.bu.reptrack.data.backup.CloudBackupStore
import edu.bu.reptrack.data.backup.LocalBackupStore
import edu.bu.reptrack.domain.backup.BackupCounts
import edu.bu.reptrack.domain.backup.BackupResult
import edu.bu.reptrack.domain.backup.BackupSnapshot
import edu.bu.reptrack.domain.backup.RestoreResult
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** In-memory [BackupRepository] for ViewModel tests. Set the next results, and read the call counts. */
class FakeBackupRepository : BackupRepository {
    val lastBackup = MutableStateFlow<Long?>(null)
    val otherAccount = MutableStateFlow(false)
    val noOwner = MutableStateFlow(false)

    @Volatile
    var useDataCalls = 0

    @Volatile
    var prepareCalls = 0

    @Volatile
    var prepareWithoutAccountCalls = 0

    override val belongsToOtherAccount: Flow<Boolean> = otherAccount

    override val phoneHasNoOwner: Flow<Boolean> = noOwner

    override suspend fun useDataWithCurrentAccount() {
        useDataCalls++
        otherAccount.value = false
    }

    @Volatile
    var nextBackup: BackupResult = BackupResult.Success(BackupCounts())

    @Volatile
    var nextRestore: RestoreResult = RestoreResult.Success(BackupCounts())

    /** When set, backUp() and restore() wait for it, so a test can look at the busy state. */
    @Volatile
    var gate: CompletableDeferred<Unit>? = null

    @Volatile
    var backUpCalls = 0

    @Volatile
    var restoreCalls = 0

    override val lastBackupAt: Flow<Long?> = lastBackup

    override suspend fun prepareAccount() {
        prepareCalls++
    }

    override suspend fun prepareWithoutAccount() {
        prepareWithoutAccountCalls++
    }

    override suspend fun backUp(): BackupResult {
        backUpCalls++
        gate?.await()
        return nextBackup
    }

    override suspend fun restore(): RestoreResult {
        restoreCalls++
        gate?.await()
        return nextRestore
    }
}

/** In-memory [LocalBackupStore]: [snapshot] is what is "on the phone". */
class FakeLocalBackupStore(var snapshot: BackupSnapshot = BackupSnapshot()) : LocalBackupStore {
    val merged = mutableListOf<BackupSnapshot>()
    var clearCalls = 0
    var addedOnMerge = BackupCounts()
    private val changeFlow = MutableStateFlow(0)

    override suspend fun read(): BackupSnapshot = snapshot

    override suspend fun merge(snapshot: BackupSnapshot): BackupCounts {
        merged += snapshot
        return addedOnMerge
    }

    override suspend fun clear() {
        clearCalls++
        snapshot = BackupSnapshot()
    }

    override fun changes(): Flow<Unit> = changeFlow.map { }

    fun notifyChange() {
        changeFlow.value++
    }
}

/** In-memory [CloudBackupStore]. Set [failure] to make every call throw, like a lost connection. */
class FakeCloudBackupStore : CloudBackupStore {
    val stored = mutableMapOf<String, BackupSnapshot>()
    var failure: Exception? = null
    var uploadCalls = 0

    override suspend fun upload(uid: String, snapshot: BackupSnapshot) {
        uploadCalls++
        failure?.let { throw it }
        stored[uid] = snapshot
    }

    override suspend fun download(uid: String): BackupSnapshot {
        failure?.let { throw it }
        return stored[uid] ?: BackupSnapshot()
    }

    companion object {
        fun offline() = FakeCloudBackupStore().apply { failure = IOException("offline") }
    }
}

class FakeBackupStamp : BackupStamp {
    private val times = MutableStateFlow<Map<String, Long>>(emptyMap())

    override fun lastBackup(uid: String): Flow<Long?> = times.map { it[uid] }

    override suspend fun setLastBackup(uid: String, millis: Long) {
        times.value = times.value + (uid to millis)
    }
}

class FakeBackupOwner(initial: String? = null) : BackupOwner {
    private val owner = MutableStateFlow(initial)

    override val uid: Flow<String?> = owner

    override suspend fun set(uid: String) {
        owner.value = uid
    }

    override suspend fun clear() {
        owner.value = null
    }
}

class FakeBackupScheduler : BackupScheduler {
    var requests = 0

    override fun requestBackup() {
        requests++
    }
}
