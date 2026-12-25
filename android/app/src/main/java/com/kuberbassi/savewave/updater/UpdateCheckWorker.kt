package com.kuberbassi.savewave.updater

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

class UpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!AppUpdater.isAutoUpdateEnabled(applicationContext)) {
            return Result.success()
        }

        val info = AppUpdater.checkForUpdate(applicationContext).getOrElse { err ->
            Log.w(TAG, "Background update check failed: ${err.message}")
            return Result.retry()
        }

        if (!info.updateAvailable || info.downloadUrl == null) {
            return Result.success()
        }

        if (!applicationContext.packageManager.canRequestPackageInstalls()) {
            Log.i(TAG, "Update v${info.latestVersion} available, awaiting install permission")
            return Result.success()
        }

        val result = AppUpdater.downloadAndInstall(applicationContext, info)
        if (result is UpdateInstallResult.Failed) {
            Log.w(TAG, "Background update install failed: ${result.reason}")
            return Result.retry()
        }
        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "savewave-update-check"
        private const val TAG = "SavewaveUpdateWorker"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<UpdateCheckWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }
    }
}
