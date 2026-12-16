package com.caisse.vlm.sync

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
import androidx.work.workDataOf
import com.caisse.vlm.CaisseApplication
import java.util.concurrent.TimeUnit

/** Background task: runs as soon as internet is available, and retries on failure. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as CaisseApplication).repository
        // Requested after a local change: several changes in a row each queue a run, one after the other.
        // The first run sends everything; the following ones find nothing left and stop without a network call.
        if (inputData.getBoolean(KEY_PENDING_ONLY, false) && !repo.sync.hasPending()) return Result.success()
        return when (repo.sync.sync()) {
            is SyncResult.Success, SyncResult.NotConfigured -> Result.success()
            is SyncResult.Failure -> if (runAttemptCount < 8) Result.retry() else Result.failure()
        }
    }

    companion object {
        /** Run only if changes are waiting to be sent (sync requested after a local change). */
        const val KEY_PENDING_ONLY = "pending_only"
    }
}

object SyncScheduler {
    private val online = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /**
     * Requests a quick sync (groups entries made within a few seconds).
     * [pendingOnly]: after a local change, skip the run when an earlier one already sent everything.
     */
    fun requestSync(context: Context, delaySeconds: Long = 3, pendingOnly: Boolean = delaySeconds > 0) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(online)
            .setInputData(workDataOf(SyncWorker.KEY_PENDING_ONLY to pendingOnly))
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("sync-now", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Periodic sync to receive changes from other devices. */
    fun schedulePeriodic(context: Context) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(15, TimeUnit.MINUTES).setConstraints(online).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("sync-periodic", ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
