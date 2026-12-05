package edu.bu.reptrack.data.backup

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import edu.bu.reptrack.RepTrackApplication
import edu.bu.reptrack.domain.backup.BackupResult
import java.util.concurrent.TimeUnit

/** Runs one backup in the background. WorkManager only starts it when the phone has a network. */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as RepTrackApplication).container
        return when (container.backupRepository.backUp()) {
            is BackupResult.Success, BackupResult.NotSignedIn, BackupResult.OtherAccount -> Result.success()
            BackupResult.Failed -> if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val UNIQUE_NAME = "backup"
        private const val MAX_ATTEMPTS = 5
    }
}

/**
 * [BackupScheduler] on WorkManager. Asking again replaces the waiting request, so a burst of
 * changes (for example, several sets in a row) becomes one backup shortly after the last one.
 */
class WorkManagerBackupScheduler(context: Context) : BackupScheduler {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun requestBackup() {
        val request = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(DELAY_SECONDS, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, BACKOFF_SECONDS, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(BackupWorker.UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    private companion object {
        const val DELAY_SECONDS = 20L
        const val BACKOFF_SECONDS = 30L
    }
}
