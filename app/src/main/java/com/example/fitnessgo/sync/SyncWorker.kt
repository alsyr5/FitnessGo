package com.example.fitnessgo.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.fitnessgo.FitnessGoApp
import java.util.concurrent.TimeUnit

private const val KEY_STARTUP_SYNC = "startup_sync"

class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val manager = (applicationContext as FitnessGoApp).container.syncManager
        val startup = inputData.getBoolean(KEY_STARTUP_SYNC, false)
        val result = if (startup) manager.runStartupSync()
        else manager.runSync()
        return when (result) {
            SyncRunResult.SUCCESS -> if (manager.shouldRetryWork()) {
                // A startup retry would be skipped as "recently synced"; hand follow-up work to the
                // immediate request chain instead. Request workers can retry directly.
                if (startup) {
                    SyncScheduler.enqueue(applicationContext)
                    Result.success()
                } else Result.retry()
            } else Result.success()
            SyncRunResult.SKIPPED -> Result.success()
            SyncRunResult.RETRY -> Result.retry()
            SyncRunResult.FAILURE -> Result.failure()
        }
    }
}

object SyncScheduler {
    private const val REQUEST_WORK_NAME = "fitnessgo-firestore-sync"
    private const val STARTUP_WORK_NAME = "fitnessgo-firestore-sync-startup"
    private const val STARTUP_SYNC_DELAY_MS = 2_000L

    fun enqueue(context: Context) = enqueue(context, REQUEST_WORK_NAME, startup = false)

    /** Lets the first screen draw before any cloud setup or database scan starts. */
    fun enqueueStartup(context: Context) = enqueue(context, STARTUP_WORK_NAME, startup = true)

    private fun enqueue(context: Context, workName: String, startup: Boolean) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInputData(workDataOf(KEY_STARTUP_SYNC to startup))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .apply {
                if (startup) setInitialDelay(STARTUP_SYNC_DELAY_MS, TimeUnit.MILLISECONDS)
            }
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(workName, ExistingWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).apply {
            cancelUniqueWork(REQUEST_WORK_NAME)
            cancelUniqueWork(STARTUP_WORK_NAME)
        }
    }
}
