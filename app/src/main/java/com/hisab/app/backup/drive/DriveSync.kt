package com.hisab.app.backup.drive

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hisab.app.HisabApp
import java.util.concurrent.TimeUnit

/**
 * When phones sync through Google Drive:
 * - every 15 minutes (the shortest interval Android allows for background work)
 * - about 20 seconds after a change on this phone (quick edits become one upload)
 * - whenever the app is opened
 * The first sync of each day also saves that day's backup file. Everything waits for an internet connection.
 */
object DriveSync {
    private const val PERIODIC = "drive-sync-periodic"
    private const val SOON = "drive-sync-soon"
    private const val NOW = "drive-sync-now"
    private const val OLD_DAILY = "drive-backup-daily"
    private const val OLD_SOON = "drive-backup-soon"

    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Turns automatic sync on or off. */
    fun schedule(context: Context, enabled: Boolean) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(OLD_DAILY)
        wm.cancelUniqueWork(OLD_SOON)
        if (enabled) {
            val periodic = PeriodicWorkRequestBuilder<DriveSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(online)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, periodic)
        } else {
            wm.cancelUniqueWork(PERIODIC)
            wm.cancelUniqueWork(SOON)
            wm.cancelUniqueWork(NOW)
        }
    }

    /** Syncs shortly after a change. Each new change restarts the wait. */
    fun soon(context: Context) = enqueue(context, SOON, delaySeconds = 20, ExistingWorkPolicy.REPLACE)

    /** Syncs right away, e.g. when the app is opened, to pick up the other phone's changes. */
    fun now(context: Context) = enqueue(context, NOW, delaySeconds = 0, ExistingWorkPolicy.KEEP)

    private fun enqueue(context: Context, name: String, delaySeconds: Long, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<DriveSyncWorker>()
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setConstraints(online)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(name, policy, request)
    }
}

class DriveSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as HisabApp).container
        val drive = container.settings.current().drive
        if (drive.email == null || !drive.autoBackup) return Result.success()
        val backup = container.driveBackup
        val outcome = backup.sync().mapCatching {
            if (backup.backupDue()) backup.backup().getOrThrow()
        }
        return outcome.fold(
            onSuccess = { Result.success() },
            onFailure = { e ->
                val permanent = e is NeedsSignIn || e is IllegalStateException ||
                    (e is DriveApiException && e.code in 400..499 && e.code != 408 && e.code != 429)
                if (permanent || runAttemptCount >= 5) Result.failure() else Result.retry()
            },
        )
    }
}

/** The worker of earlier versions. Kept so jobs they scheduled finish quietly; [DriveSync.schedule] cancels them. */
class DriveBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = Result.success()
}
