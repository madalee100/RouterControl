/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import com.routercontrol.app.RouterControlApp
import com.routercontrol.app.core.smarthome.CloudRelayEnvelope
import com.routercontrol.app.core.smarthome.RelayConnectionState
import com.routercontrol.app.core.smarthome.SmartHomeCapabilityResolver
import com.routercontrol.app.core.smarthome.SmartHomeDeviceRole
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.WebSocket

/**
 * Dedicated 24/7 Home Relay Hub Foreground Service.
 *
 * STRICT SAFETY GUARANTEE:
 * This service ONLY runs when THIS device is explicitly set to [SmartHomeDeviceRole.HOME_RELAY_HUB]
 * (e.g., an old Redmi Note 7 left at home on Wi-Fi). If started while the device is in
 * [SmartHomeDeviceRole.CONTROLLER] mode (the default on the user's primary phone), it exits
 * immediately without opening any sockets or holding any locks.
 */
class SmartHomeRelayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var connectionLoopJob: Job? = null
    private var heartbeatJob: Job? = null
    private var activeSocket: WebSocket? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as RouterControlApp
        val repo = app.container.repository

        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }

        // Strict guard: NEVER stay alive on a Primary Phone (CONTROLLER role)
        val currentState = repo.smartHomeState.value
        if (currentState.deviceRole != SmartHomeDeviceRole.HOME_RELAY_HUB || !currentState.isPaired) {
            repo.updateRelayConnectionStatus(RelayConnectionState.IDLE, "Controller mode — zero background relay")
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = app.container.notifications.buildRelayHubForegroundNotification(
            statusText = "Home Relay Hub • Connecting to Cloud Bridge..."
        )
        startForeground(NOTIF_ID, notif)
        acquireWifiLock()
        startRelayLoop(app)

        return START_STICKY
    }

    private fun startRelayLoop(app: RouterControlApp) {
        if (connectionLoopJob?.isActive == true) return
        val repo = app.container.repository
        val bridgeClient = repo.smartHomeBridgeClient

        connectionLoopJob = serviceScope.launch {
            var backoffMs = 2_000L
            while (isActive) {
                val state = repo.smartHomeState.value
                val token = repo.getDecryptedSmartHomeDeviceToken()
                if (state.deviceRole != SmartHomeDeviceRole.HOME_RELAY_HUB ||
                    !state.isPaired ||
                    state.bridgeUrl.isBlank() ||
                    state.homeId.isBlank() ||
                    token.isBlank()
                ) {
                    repo.updateRelayConnectionStatus(RelayConnectionState.IDLE, "Relay Hub stopped")
                    stopSelf()
                    break
                }

                repo.updateRelayConnectionStatus(RelayConnectionState.CONNECTING, "Connecting to Cloud Bridge...")
                updateNotification(app, "Home Relay Hub • Connecting...")

                val closedSignal = kotlinx.coroutines.CompletableDeferred<String>()
                val ws = bridgeClient.openRelayWebSocket(
                    bridgeUrl = state.bridgeUrl,
                    homeId = state.homeId,
                    deviceToken = token,
                    onOpen = { socket ->
                        backoffMs = 2_000L
                        repo.updateRelayConnectionStatus(RelayConnectionState.CONNECTED, "Connected (24/7 Outbound WSS)")
                        updateNotification(app, "Home Relay Hub • Online (Google Home & Alexa Ready)")
                        serviceScope.launch {
                            sendHelloAndState(repo, socket)
                            startHeartbeat(repo, socket)
                        }
                    },
                    onEnvelope = { socket, envelope ->
                        handleEnvelope(app, repo, socket, envelope)
                    },
                    onClosed = { reason ->
                        heartbeatJob?.cancel()
                        if (!closedSignal.isCompleted) closedSignal.complete("Closed: $reason")
                    },
                    onFailure = { error ->
                        heartbeatJob?.cancel()
                        if (!closedSignal.isCompleted) closedSignal.complete("Disconnected: $error")
                    }
                )
                activeSocket = ws

                val disconnectReason = closedSignal.await()
                activeSocket = null
                heartbeatJob?.cancel()

                // Re-check role before reconnecting
                val latest = repo.smartHomeState.value
                if (latest.deviceRole != SmartHomeDeviceRole.HOME_RELAY_HUB || !latest.isPaired) {
                    repo.updateRelayConnectionStatus(RelayConnectionState.IDLE, "Stopped")
                    stopSelf()
                    break
                }

                repo.updateRelayConnectionStatus(
                    RelayConnectionState.RECONNECTING,
                    "$disconnectReason — retrying in ${backoffMs / 1000}s"
                )
                updateNotification(app, "Home Relay Hub • Reconnecting (${backoffMs / 1000}s)...")
                delay(backoffMs)
                backoffMs = (backoffMs * 2).coerceAtMost(30_000L)
            }
        }
    }

    private suspend fun sendHelloAndState(repo: com.routercontrol.app.data.repository.RouterControlRepository, socket: WebSocket) {
        val battery = readBatteryHealth()
        repo.updateHubBatteryHealth(battery.percent, battery.isCharging, battery.tempC)
        val deviceInfo = repo.buildThisDeviceRelayInfo(
            batteryPercent = battery.percent,
            isCharging = battery.isCharging,
            batteryTempC = battery.tempC
        )
        val routerState = repo.buildRouterLiveStateSnapshot(syncLiveFromRouter = false)
        val hello = CloudRelayEnvelope(
            type = "HELLO",
            device = deviceInfo,
            state = routerState
        )
        socket.send(SmartHomeCapabilityResolver.encodeEnvelope(hello))
        // Immediately follow HELLO with a non-blocking live router sync so Cloud Bridge heals any missed changes
        serviceScope.launch {
            val liveState = withTimeoutOrNull(10_000L) {
                repo.buildRouterLiveStateSnapshot(syncLiveFromRouter = true)
            } ?: return@launch
            if (activeSocket === socket) {
                val push = CloudRelayEnvelope(
                    type = "STATE_PUSH",
                    device = deviceInfo,
                    state = liveState
                )
                socket.send(SmartHomeCapabilityResolver.encodeEnvelope(push))
            }
        }
    }

    private fun startHeartbeat(repo: com.routercontrol.app.data.repository.RouterControlRepository, socket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = serviceScope.launch {
            while (isActive) {
                delay(30_000L)
                val battery = readBatteryHealth()
                repo.updateHubBatteryHealth(battery.percent, battery.isCharging, battery.tempC)
                val ping = CloudRelayEnvelope(
                    type = "PING",
                    device = repo.buildThisDeviceRelayInfo(
                        batteryPercent = battery.percent,
                        isCharging = battery.isCharging,
                        batteryTempC = battery.tempC
                    )
                )
                val sent = socket.send(SmartHomeCapabilityResolver.encodeEnvelope(ping))
                if (sent) {
                    repo.recordRelayHeartbeat()
                } else {
                    break
                }
            }
        }
    }

    private fun handleEnvelope(
        app: RouterControlApp,
        repo: com.routercontrol.app.data.repository.RouterControlRepository,
        socket: WebSocket,
        envelope: CloudRelayEnvelope
    ) {
        when (envelope.type) {
            "HELLO_ACK", "ACTIVE_STATUS" -> {
                val active = envelope.isActivePrimary == true
                repo.updateRelayConnectionStatus(
                    RelayConnectionState.CONNECTED,
                    if (active) "Active Home Relay Hub (Online)" else "Standby Home Relay Hub (Online)"
                )
                updateNotification(
                    app,
                    if (active) "Active Home Relay Hub • Online" else "Standby Home Relay Hub • Online"
                )
            }
            "PONG" -> repo.recordRelayHeartbeat()
            "COMMAND" -> {
                val cmd = envelope.command ?: return
                serviceScope.launch {
                    val result = repo.executeCloudRelayCommand(cmd)
                    val reply = CloudRelayEnvelope(
                        type = "COMMAND_RESULT",
                        result = result,
                        state = result.state
                    )
                    socket.send(SmartHomeCapabilityResolver.encodeEnvelope(reply))
                }
            }
        }
    }

    private data class BatteryHealth(val percent: Int, val isCharging: Boolean, val tempC: Double)

    private fun readBatteryHealth(): BatteryHealth {
        val intent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return BatteryHealth(-1, false, 0.0)
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val percent = if (level >= 0) (level * 100) / scale else -1
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
        return BatteryHealth(percent, charging, tempTenths / 10.0)
    }

    private fun acquireWifiLock() {
        runCatching {
            val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wm.createWifiLock(mode, "RouterControl:HomeRelayHub").apply {
                setReferenceCounted(false)
                acquire()
            }
        }
    }

    private fun releaseWifiLock() {
        runCatching {
            if (wifiLock?.isHeld == true) wifiLock?.release()
        }
        wifiLock = null
    }

    private fun updateNotification(app: RouterControlApp, text: String) {
        runCatching {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            nm.notify(NOTIF_ID, app.container.notifications.buildRelayHubForegroundNotification(text))
        }
    }

    override fun onDestroy() {
        heartbeatJob?.cancel()
        connectionLoopJob?.cancel()
        runCatching { activeSocket?.close(1000, "Service stopped") }
        activeSocket = null
        releaseWifiLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val NOTIF_ID = 102
        const val ACTION_STOP = "com.routercontrol.app.ACTION_STOP_RELAY_HUB"
    }
}
