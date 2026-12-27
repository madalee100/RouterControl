/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.service

import android.app.Service
import android.content.Intent
import android.os.IBinder
import com.routercontrol.app.RouterControlApp
import kotlinx.coroutines.CoroutineScope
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

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as RouterControlApp
        val repo = app.container.repository
        val notif = app.container.notifications.buildMonitorForegroundNotification(
            statusText = "Offline Live Guard Active",
            alexaBridgeActive = repo.alexaBridgeEnabled.value
        )
        startForeground(101, notif)

        serviceScope.launch {
            while (isActive) {
                runCatching { repo.refreshAll() }
                delay(15_000L)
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
