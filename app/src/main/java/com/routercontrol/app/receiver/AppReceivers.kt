/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.routercontrol.app.RouterControlApp
import com.routercontrol.app.core.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? RouterControlApp ?: return
        val repo = app.container.repository
        val mac = intent.getStringExtra(NotificationHelper.EXTRA_MAC).orEmpty()

        CoroutineScope(Dispatchers.IO).launch {
            when (intent.action) {
                NotificationHelper.ACTION_BLOCK_DEVICE -> if (mac.isNotBlank()) repo.toggleBlockDevice(mac, true)
                NotificationHelper.ACTION_TRUST_DEVICE -> if (mac.isNotBlank()) repo.trustDevice(mac)
                NotificationHelper.ACTION_EXTEND_GUEST_30M -> repo.extendGuestWifi(30)
            }
        }
    }
}

class ScheduleAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val actionType = intent.getStringExtra("schedule_type").orEmpty()
        if (actionType.isBlank()) return
        val app = context.applicationContext as? RouterControlApp ?: return
        val repo = app.container.repository
        CoroutineScope(Dispatchers.IO).launch {
            when (actionType) {
                "AUTO_REBOOT" -> repo.rebootMainRouter()
                "GUEST_AUTO_OFF" -> repo.disableGuestWifi()
            }
        }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ALLOWED_BOOT_ACTIONS) return
        // Re-initializes local schedules, timed pause timers, and (ONLY on dedicated HOME_RELAY_HUB devices)
        // restarts the 24/7 SmartHomeRelayService after reboot or APK update.
        // On a Primary Phone (CONTROLLER role), SmartHomeRelayService is NEVER started.
        val app = context.applicationContext as? RouterControlApp ?: return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val repo = app.container.repository
                repo.ensureInitializedForWorker()
                repo.checkAndResumeExpiredPauses()
                repo.startRelayHubServiceIfDedicatedHub()
                if (repo.liveGuardEnabled.value) {
                    repo.refreshAll()
                }
            }
        }
    }

    companion object {
        private val ALLOWED_BOOT_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED
        )
    }
}
