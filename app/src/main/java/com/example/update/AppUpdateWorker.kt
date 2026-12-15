package com.example.update

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.BuildConfig
import com.example.data.local.RappelPreferences
import com.example.notifications.NotificationHelper
import java.util.concurrent.TimeUnit

class AppUpdateWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = RappelPreferences(applicationContext)
        val source = prefs.effectiveUpdateSourceUrl(BuildConfig.DEFAULT_UPDATE_SOURCE)
        if (source.isBlank()) {
            prefs.clearPendingUpdate()
            return Result.success()
        }

        val now = System.currentTimeMillis()
        if (now - prefs.lastUpdateCheckAtMillis < AppUpdateScheduler.UPDATE_CHECK_INTERVAL_MILLIS) {
            prefs.getPendingUpdateIfNewer(
                currentVersionCode = BuildConfig.VERSION_CODE,
                currentVersionName = BuildConfig.VERSION_NAME
            )
            return Result.success()
        }

        val result = AppUpdateChecker.checkForUpdate(
            rawSource = source,
            currentVersionCode = BuildConfig.VERSION_CODE,
            currentVersionName = BuildConfig.VERSION_NAME
        )

        return when (result) {
            is AppUpdateStatus.UpdateAvailable -> {
                prefs.lastUpdateCheckAtMillis = now
                prefs.savePendingUpdate(result)
                if (prefs.lastNotifiedUpdateVersion != result.latestVersionName) {
                    prefs.lastNotifiedUpdateVersion = result.latestVersionName
                    NotificationHelper.showAppUpdateNotification(
                        context = applicationContext,
                        versionName = result.latestVersionName,
                        downloadUrl = result.downloadUrl
                    )
                }
                Result.success()
            }

            is AppUpdateStatus.UpToDate, AppUpdateStatus.SourceNotConfigured -> {
                prefs.lastUpdateCheckAtMillis = now
                prefs.clearPendingUpdate()
                NotificationHelper.dismissAppUpdateNotification(applicationContext)
                Result.success()
            }

            is AppUpdateStatus.Error -> {
                if (runAttemptCount >= 2) {
                    prefs.lastUpdateCheckAtMillis = now
                    Result.success()
                } else {
                    Result.retry()
                }
            }

            AppUpdateStatus.Idle, AppUpdateStatus.Checking -> Result.success()
        }
    }
}

object AppUpdateScheduler {

    const val UPDATE_CHECK_INTERVAL_HOURS = 2L
    const val UPDATE_CHECK_INTERVAL_MILLIS = UPDATE_CHECK_INTERVAL_HOURS * 60 * 60_000L
    private const val UNIQUE_WORK_NAME = "rappel_periodic_update_check_2h"
    private const val UNIQUE_IMMEDIATE_WORK_NAME = "rappel_initial_update_check"

    fun ensureScheduled(context: Context, forceUpdate: Boolean = false) {
        val appContext = context.applicationContext
        val prefs = RappelPreferences(appContext)
        val effectiveSource = prefs.effectiveUpdateSourceUrl(BuildConfig.DEFAULT_UPDATE_SOURCE)

        runCatching {
            val workManager = WorkManager.getInstance(appContext)
            if (effectiveSource.isBlank()) {
                workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
                workManager.cancelUniqueWork(UNIQUE_IMMEDIATE_WORK_NAME)
                return
            }

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<AppUpdateWorker>(
                UPDATE_CHECK_INTERVAL_HOURS,
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .setInitialDelay(UPDATE_CHECK_INTERVAL_HOURS, TimeUnit.HOURS)
                .build()

            workManager.enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                if (forceUpdate) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
                request
            )

            if (prefs.lastUpdateCheckAtMillis == 0L) {
                val immediateRequest = OneTimeWorkRequestBuilder<AppUpdateWorker>()
                    .setConstraints(constraints)
                    .build()
                workManager.enqueueUniqueWork(
                    UNIQUE_IMMEDIATE_WORK_NAME,
                    ExistingWorkPolicy.KEEP,
                    immediateRequest
                )
            }
        }
    }
}
