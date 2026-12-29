/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.routercontrol.app.RouterControlApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Optional Foreground Service powering continuous offline Live Guard
 * (intruder alerts, abnormal speed detection, Guest Wi-Fi auto-off timer)
 * and the offline Amazon Alexa Local Smart Bridge.
 */
class RouterMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as RouterControlApp
        val repo = app.container.repository
        val notif = app.container.notifications.buildMonitorForegroundNotification(
            statusText = "Offline Live Guard Active",
            alexaBridgeActive = repo.alexaBridgeEnabled.value
        )
        startForeground(101, notif)

        // Single monitoring loop only (onStartCommand can be called repeatedly).
        // Light router-table refresh every 30s; the heavier LAN sweep only every 4th pass (~2 min)
        // to keep radio/CPU wakeups low.
        if (monitorJob?.isActive == true) return START_STICKY
        monitorJob = serviceScope.launch {
            var pass = 0
            while (isActive) {
                val sweep = pass % 4 == 0
                runCatching { repo.refreshAll(includeLanSweep = sweep) }
                pass++
                delay(30_000L)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
