package com.example.fitnessgo.updates

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.fitnessgo.FitnessGoApp
import com.example.fitnessgo.repository.CheckOutcome
import java.util.concurrent.TimeUnit

class LibraryUpdateWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val repository = (applicationContext as FitnessGoApp).container.updateRepository
        repository.recoverPendingPublication()
        if (repository.checkForUpdates() is CheckOutcome.Available) repository.applyUpdate()
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "fitnessgo-daily-exercise-library-update"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<LibraryUpdateWorker>(24, TimeUnit.HOURS)
                // Daily checks should not compete with the first launch after install.
                .setInitialDelay(24, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }
    }
}
