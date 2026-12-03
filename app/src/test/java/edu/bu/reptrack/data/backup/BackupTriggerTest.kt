package edu.bu.reptrack.data.backup

import edu.bu.reptrack.data.auth.AuthUser
import edu.bu.reptrack.testing.FakeBackupScheduler
import edu.bu.reptrack.testing.FakeBackupStamp
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BackupTriggerTest {

    private val dayMs = 24 * 60 * 60 * 1000L
    private val user = MutableStateFlow<AuthUser?>(null)
    private val changes = MutableStateFlow(0)
    private val stamp = FakeBackupStamp()
    private val scheduler = FakeBackupScheduler()
    private var clock = 10 * dayMs

    private fun TestScope.startTrigger() {
        val trigger = BackupTrigger(user, changes.map { }, stamp::lastBackup, scheduler, now = { clock })
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { trigger.run() }
    }

    @Test
    fun signedOut_neverAsksForABackup() = runTest {
        startTrigger()
        changes.value++

        assertEquals(0, scheduler.requests)
    }

    @Test
    fun signingInWithNoBackupYet_asksRightAway() = runTest {
        startTrigger()

        user.value = AuthUser("u1", "a@bu.edu")

        assertEquals(1, scheduler.requests)
    }

    @Test
    fun startingWithARecentBackup_doesNotUploadAgain() = runTest {
        stamp.setLastBackup("u1", clock - dayMs / 2)
        user.value = AuthUser("u1", "a@bu.edu")

        startTrigger()

        assertEquals(0, scheduler.requests)
    }

    @Test
    fun startingWithAnOldBackup_asksForANewOne() = runTest {
        stamp.setLastBackup("u1", clock - 2 * dayMs)
        user.value = AuthUser("u1", "a@bu.edu")

        startTrigger()

        assertEquals(1, scheduler.requests)
    }

    @Test
    fun signingInAfterStart_alwaysAsks_evenWithARecentBackup() = runTest {
        stamp.setLastBackup("u1", clock - dayMs / 2)
        startTrigger()

        user.value = AuthUser("u1", "a@bu.edu")

        // Workouts may have been logged while signed out, so a recent backup does not count.
        assertEquals(1, scheduler.requests)
    }

    @Test
    fun everyChangeAfterThat_asksForABackup() = runTest {
        stamp.setLastBackup("u1", clock)
        user.value = AuthUser("u1", "a@bu.edu")
        startTrigger()

        changes.value++
        changes.value++

        assertEquals(2, scheduler.requests)
    }

    @Test
    fun afterSigningOut_changesAreIgnored() = runTest {
        stamp.setLastBackup("u1", clock)
        user.value = AuthUser("u1", "a@bu.edu")
        startTrigger()
        user.value = null

        changes.value++

        assertEquals(0, scheduler.requests)
    }
}
