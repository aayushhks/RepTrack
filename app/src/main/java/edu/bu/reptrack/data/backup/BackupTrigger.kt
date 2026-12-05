package edu.bu.reptrack.data.backup

import edu.bu.reptrack.data.auth.AuthUser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Asks for a backup whenever something that is backed up changes while a user is signed in.
 * When the app starts, or a user signs in, it asks only if there was no backup yet or the last one
 * is older than [staleAfterMs], so opening the app does not upload everything again each time.
 */
class BackupTrigger(
    private val currentUser: Flow<AuthUser?>,
    private val changes: Flow<Unit>,
    private val lastBackupAt: (uid: String) -> Flow<Long?>,
    private val scheduler: BackupScheduler,
    private val now: () -> Long = System::currentTimeMillis,
    private val staleAfterMs: Long = DAY_MS,
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    suspend fun run() {
        var firstUser = true
        currentUser
            .map { it?.uid }
            .distinctUntilChanged()
            .flatMapLatest { uid ->
                // Only a user who was already signed in when the app started may skip a recent backup.
                // Someone who signs in later may have logged workouts while signed out, so they always get one.
                val appStart = firstUser
                firstUser = false
                if (uid == null) emptyFlow() else requests(uid, skipIfRecent = appStart)
            }
            .collect { scheduler.requestBackup() }
    }

    private fun requests(uid: String, skipIfRecent: Boolean): Flow<Unit> = flow {
        var first = true
        changes.collect {
            if (first) {
                first = false
                val last = lastBackupAt(uid).first()
                if (skipIfRecent && last != null && now() - last < staleAfterMs) return@collect
            }
            emit(Unit)
        }
    }

    private companion object {
        const val DAY_MS = 24 * 60 * 60 * 1000L
    }
}
