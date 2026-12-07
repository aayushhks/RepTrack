package edu.bu.reptrack.fakes

import edu.bu.reptrack.data.backup.BackupRepository
import edu.bu.reptrack.domain.backup.BackupCounts
import edu.bu.reptrack.domain.backup.BackupResult
import edu.bu.reptrack.domain.backup.RestoreResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** [BackupRepository] that does nothing, for UI tests that never reach the cloud. */
class FakeBackupRepository : BackupRepository {
    override val lastBackupAt: Flow<Long?> = flowOf(null)
    override val belongsToOtherAccount: Flow<Boolean> = flowOf(false)
    override val phoneHasNoOwner: Flow<Boolean> = flowOf(false)

    override suspend fun useDataWithCurrentAccount() = Unit

    override suspend fun prepareAccount() = Unit

    override suspend fun prepareWithoutAccount() = Unit

    override suspend fun backUp(): BackupResult = BackupResult.Success(BackupCounts())

    override suspend fun restore(): RestoreResult = RestoreResult.NothingToRestore
}
