/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.routercontrol.app.RouterControlApp
import java.util.concurrent.TimeUnit

/**
 * Battery-friendly periodic background worker that refreshes live WE (my.te.eg) quota
 * using the existing encrypted session ONLY.
 *
 * Anti-lockout guarantee:
 * - Never submits login credentials or triggers CAPTCHA requests in the background.
 * - If the WE session has expired, simply marks `ispSessionValid = false` and returns
 *   [Result.success] (never retries on auth expiry), so WE never rate-limits the user's line.
 */
class IspQuotaSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? RouterControlApp ?: return Result.failure()
        val repo = app.container.repository
        runCatching {
            repo.ensureInitializedForWorker()
            repo.syncQuotaFromIspSilentlyForWorker()
        }
        return Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "rc_isp_quota_periodic_sync"

        fun schedule(context: Context, intervalHours: Long = 6L) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<IspQuotaSyncWorker>(
                intervalHours.coerceIn(4L, 24L),
                TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .addTag(UNIQUE_WORK_NAME)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
