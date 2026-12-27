/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.routercontrol.app.RouterControlApp
import java.util.concurrent.TimeUnit

/**
 * Guarantees that temporarily paused devices and parental groups automatically reconnect
 * once their timer expires — even if the user swiped the app away or the phone was asleep.
 *
 * If the router is temporarily unreachable (e.g., phone off home Wi-Fi), the worker returns
 * [Result.retry] with backoff so it reconnects the device as soon as the router is reachable.
 */
class DeviceResumeWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? RouterControlApp ?: return Result.failure()
        val repo = app.container.repository
        val allResolved = runCatching {
            repo.ensureInitializedForWorker()
            repo.checkAndResumeExpiredPauses()
        }.getOrDefault(false)

        return if (allResolved) Result.success() else Result.retry()
    }

    companion object {
        private const val WORK_PREFIX = "rc_auto_resume_"

        fun schedule(context: Context, key: String, resumeAtMillis: Long) {
            val delayMs = (resumeAtMillis - System.currentTimeMillis()).coerceAtLeast(1_000L)
            val uniqueName = "$WORK_PREFIX${sanitizeKey(key)}"
            val request = OneTimeWorkRequestBuilder<DeviceResumeWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .addTag("rc_auto_resume")
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                uniqueName,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancel(context: Context, key: String) {
            val uniqueName = "$WORK_PREFIX${sanitizeKey(key)}"
            WorkManager.getInstance(context).cancelUniqueWork(uniqueName)
        }

        private fun sanitizeKey(raw: String): String =
            raw.trim().lowercase().replace(Regex("[^a-z0-9_]"), "_")
    }
}
