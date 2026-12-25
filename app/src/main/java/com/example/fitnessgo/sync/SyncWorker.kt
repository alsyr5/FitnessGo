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
import com.example.fitnessgo.FitnessGoApp
import java.util.concurrent.TimeUnit

class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val manager = (applicationContext as FitnessGoApp).container.syncManager
        return when (manager.runSync()) {
            SyncRunResult.SUCCESS ->
                if (manager.shouldRetryWork()) Result.retry() else Result.success()
            SyncRunResult.SKIPPED -> Result.success()
            SyncRunResult.RETRY -> Result.retry()
            SyncRunResult.FAILURE -> Result.failure()
        }
    }
}

object SyncScheduler {
    private const val WORK_NAME = "fitnessgo-firestore-sync"

    fun enqueue(context: Context) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.KEEP, request)
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
