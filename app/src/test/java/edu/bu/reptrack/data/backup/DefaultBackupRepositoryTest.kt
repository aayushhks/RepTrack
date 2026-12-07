package edu.bu.reptrack.data.backup

import edu.bu.reptrack.data.auth.AuthUser
import edu.bu.reptrack.domain.backup.BackupCounts
import edu.bu.reptrack.domain.backup.BackupResult
import edu.bu.reptrack.domain.backup.BackupRun
import edu.bu.reptrack.domain.backup.BackupSet
import edu.bu.reptrack.domain.backup.BackupSnapshot
import edu.bu.reptrack.domain.backup.BackupWeight
import edu.bu.reptrack.domain.backup.BackupWorkout
import edu.bu.reptrack.domain.backup.RestoreResult
import edu.bu.reptrack.testing.FakeAuthRepository
import edu.bu.reptrack.testing.FakeBackupOwner
import edu.bu.reptrack.testing.FakeBackupStamp
import edu.bu.reptrack.testing.FakeCloudBackupStore
import edu.bu.reptrack.testing.FakeLocalBackupStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultBackupRepositoryTest {

    private val user = AuthUser("u1", "a@bu.edu")
    private val workout = BackupWorkout(
        routineId = "upper",
        name = "Upper body",
        startedAt = 1_000L,
        finishedAt = 2_000L,
        sets = listOf(BackupSet("Bench press", 1, 60f, 8, 1_500L)),
    )
    private val snapshot = BackupSnapshot(
        workouts = listOf(workout),
        runs = listOf(BackupRun(3_000L, 4_000L, 5_000.0, 1_800_000L, 320)),
        weights = listOf(BackupWeight(5_000L, 81.5f)),
    )

    private val local = FakeLocalBackupStore(snapshot)
    private val cloud = FakeCloudBackupStore()
    private val stamp = FakeBackupStamp()

    private val owner = FakeBackupOwner()

    private fun repository(auth: FakeAuthRepository, now: Long = 9_000L) =
        DefaultBackupRepository(auth, local, cloud, stamp, owner, now = { now })

    @Test
    fun backUp_uploadsEverythingForTheSignedInAccountAndRemembersWhen() = runTest {
        val repository = repository(FakeAuthRepository(user))

        val result = repository.backUp()

        assertEquals(BackupResult.Success(BackupCounts(workouts = 1, runs = 1, weights = 1)), result)
        assertEquals(snapshot, cloud.stored["u1"])
        assertEquals(9_000L, repository.lastBackupAt.first())
    }

    @Test
    fun backUp_withoutAnAccount_uploadsNothing() = runTest {
        val repository = repository(FakeAuthRepository(initialUser = null))

        assertEquals(BackupResult.NotSignedIn, repository.backUp())
        assertEquals(0, cloud.uploadCalls)
        assertNull(repository.lastBackupAt.first())
    }

    @Test
    fun backUp_whenTheUploadFails_reportsItAndKeepsTheOldTime() = runTest {
        stamp.setLastBackup("u1", 1L)
        val repository = DefaultBackupRepository(FakeAuthRepository(user), local, FakeCloudBackupStore.offline(), stamp, owner, now = { 9_000L })

        assertEquals(BackupResult.Failed, repository.backUp())
        assertEquals(1L, repository.lastBackupAt.first())
    }

    @Test
    fun backUp_twice_leavesOneCopyInTheCloud() = runTest {
        val repository = repository(FakeAuthRepository(user))

        repository.backUp()
        repository.backUp()

        assertEquals(snapshot, cloud.stored["u1"])
    }

    @Test
    fun restore_mergesTheCloudCopyIntoThePhone() = runTest {
        cloud.stored["u1"] = snapshot
        local.addedOnMerge = BackupCounts(workouts = 1, runs = 1, weights = 1)
        val repository = repository(FakeAuthRepository(user))

        val result = repository.restore()

        assertEquals(RestoreResult.Success(BackupCounts(1, 1, 1)), result)
        assertEquals(listOf(snapshot), local.merged)
    }

    @Test
    fun restore_whenTheAccountHasNoBackup_saysSo() = runTest {
        val repository = repository(FakeAuthRepository(user))

        assertEquals(RestoreResult.NothingToRestore, repository.restore())
        assertTrue(local.merged.isEmpty())
    }

    @Test
    fun restore_whenOfflineOrSignedOut_changesNothing() = runTest {
        val offline = DefaultBackupRepository(FakeAuthRepository(user), local, FakeCloudBackupStore.offline(), stamp, owner)
        val signedOut = repository(FakeAuthRepository(initialUser = null))

        assertEquals(RestoreResult.Failed, offline.restore())
        assertEquals(RestoreResult.NotSignedIn, signedOut.restore())
        assertTrue(local.merged.isEmpty())
    }

    @Test
    fun theFirstAccountToBackUp_ownsTheDataOnThePhone() = runTest {
        val repository = repository(FakeAuthRepository(user))

        repository.backUp()

        assertEquals("u1", owner.uid.first())
        assertEquals(false, repository.belongsToOtherAccount.first())
    }

    @Test
    fun theFirstBackupOfANewPhone_bringsDownWhatTheAccountHas_beforeUploading() = runTest {
        val onTheCloud = BackupSnapshot(weights = listOf(BackupWeight(1L, 90f)))
        cloud.stored["u1"] = onTheCloud
        local.snapshot = BackupSnapshot()
        val repository = repository(FakeAuthRepository(user))

        val result = repository.backUp()

        assertEquals(listOf(onTheCloud), local.merged)
        assertTrue(result is BackupResult.Success)
        assertEquals("u1", owner.uid.first())
    }

    @Test
    fun ifBringingItDownFails_thePhoneIsNotClaimed_andNothingIsUploaded() = runTest {
        val repository = DefaultBackupRepository(FakeAuthRepository(user), local, FakeCloudBackupStore.offline(), stamp, owner)

        assertEquals(BackupResult.Failed, repository.backUp())
        assertNull(owner.uid.first())
    }

    @Test
    fun laterBackups_doNotDownloadAgain() = runTest {
        owner.set("u1")
        cloud.stored["u1"] = snapshot
        val repository = repository(FakeAuthRepository(user))

        repository.backUp()

        assertTrue(local.merged.isEmpty())
    }

    @Test
    fun anotherAccount_cannotBackUpOrRestoreUntilTheUserChooses() = runTest {
        owner.set("someone-else")
        cloud.stored["u1"] = snapshot
        val repository = repository(FakeAuthRepository(user))

        assertEquals(true, repository.belongsToOtherAccount.first())
        assertEquals(BackupResult.OtherAccount, repository.backUp())
        assertEquals(RestoreResult.OtherAccount, repository.restore())
        assertEquals(0, cloud.uploadCalls)
        assertTrue(local.merged.isEmpty())
    }

    @Test
    fun choosingToUseTheData_handsItToTheCurrentAccount() = runTest {
        owner.set("someone-else")
        val repository = repository(FakeAuthRepository(user))

        repository.useDataWithCurrentAccount()

        assertEquals(false, repository.belongsToOtherAccount.first())
        assertEquals(BackupResult.Success(BackupCounts(1, 1, 1)), repository.backUp())
        assertEquals(snapshot, cloud.stored["u1"])
    }

    @Test
    fun restore_onAFreshPhone_claimsItForTheAccount() = runTest {
        cloud.stored["u1"] = snapshot
        val repository = repository(FakeAuthRepository(user))

        repository.restore()

        assertEquals("u1", owner.uid.first())
    }

    @Test
    fun lastBackupAt_isKeptPerAccount() = runTest {
        val auth = FakeAuthRepository(user)
        val repository = repository(auth)
        repository.backUp()

        auth.signOut()
        assertNull(repository.lastBackupAt.first())

        auth.signIn("b@bu.edu", "pw")
        assertNull(repository.lastBackupAt.first())
    }

    @Test
    fun prepareAccount_forADifferentAccount_deletesThePhonesDataAndBringsDownTheOwnBackup() = runTest {
        owner.set("someone-else")
        val theirs = BackupSnapshot(weights = listOf(BackupWeight(7_000L, 70f)))
        cloud.stored["u1"] = theirs
        val repository = repository(FakeAuthRepository(user))

        repository.prepareAccount()

        assertEquals(1, local.clearCalls)
        assertEquals(listOf(theirs), local.merged)
        assertEquals("u1", owner.uid.first())
    }

    @Test
    fun prepareWithoutAccount_onAPhoneAnAccountOwns_deletesItsData() = runTest {
        owner.set("u1")
        val repository = repository(FakeAuthRepository(initialUser = null))

        repository.prepareWithoutAccount()

        assertEquals(1, local.clearCalls)
        assertEquals(BackupSnapshot(), local.snapshot)
        assertNull(owner.uid.first())
    }

    @Test
    fun prepareWithoutAccount_onAPhoneNobodyOwns_keepsTheData() = runTest {
        val repository = repository(FakeAuthRepository(initialUser = null))

        repository.prepareWithoutAccount()

        assertEquals(0, local.clearCalls)
        assertEquals(snapshot, local.snapshot)
    }

    @Test
    fun prepareAccount_forANewAccount_leavesThePhoneEmptyAndOwned() = runTest {
        owner.set("someone-else")
        val repository = repository(FakeAuthRepository(user))

        repository.prepareAccount()

        assertEquals(BackupSnapshot(), local.snapshot)
        assertTrue(local.merged.isEmpty())
        assertEquals("u1", owner.uid.first())
    }

    @Test
    fun prepareAccount_forTheSameAccount_keepsTheData() = runTest {
        owner.set("u1")
        val repository = repository(FakeAuthRepository(user))

        repository.prepareAccount()

        assertEquals(0, local.clearCalls)
        assertEquals(snapshot, local.snapshot)
    }

    @Test
    fun prepareAccount_offline_stillClearsAnotherAccountsData_andRetriesLater() = runTest {
        owner.set("someone-else")
        cloud.failure = java.io.IOException("offline")
        val repository = repository(FakeAuthRepository(user))

        repository.prepareAccount()

        assertEquals(1, local.clearCalls)
        assertNull(owner.uid.first())
    }
}
