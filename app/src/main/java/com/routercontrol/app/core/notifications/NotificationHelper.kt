/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.routercontrol.app.MainActivity
import com.routercontrol.app.R
import com.routercontrol.app.receiver.NotificationActionReceiver

class NotificationHelper(private val context: Context) {

    fun ensureChannelsCreated() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val channels = listOf(
            NotificationChannel(
                CHANNEL_SECURITY,
                context.getString(R.string.channel_security_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_security_desc)
                enableVibration(true)
            },
            NotificationChannel(
                CHANNEL_SPEED,
                context.getString(R.string.channel_speed_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_speed_desc)
            },
            NotificationChannel(
                CHANNEL_SYSTEM,
                context.getString(R.string.channel_system_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.channel_system_desc)
            },
            NotificationChannel(
                CHANNEL_MONITOR,
                context.getString(R.string.channel_monitor_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.channel_monitor_desc)
                setShowBadge(false)
            }
        )
        channels.forEach { nm.createNotificationChannel(it) }
    }

    fun buildMonitorForegroundNotification(
        statusText: String,
        alexaBridgeActive: Boolean
    ): Notification {
        ensureChannelsCreated()
        val openIntent = PendingIntent.getActivity(
            context,
            100,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val suffix = if (alexaBridgeActive) " • Alexa Bridge ON" else ""
        return NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText("$statusText$suffix")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .build()
    }

    fun buildRelayHubForegroundNotification(statusText: String): Notification {
        ensureChannelsCreated()
        val openIntent = PendingIntent.getActivity(
            context,
            102,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(context, CHANNEL_MONITOR)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("${context.getString(R.string.app_name)} — Home Relay Hub")
            .setContentText(statusText)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openIntent)
            .build()
    }

    fun notifyNewUnknownDevice(mac: String, deviceName: String, ip: String) {
        if (!hasNotificationPermission()) return
        ensureChannelsCreated()

        val blockIntent = PendingIntent.getBroadcast(
            context,
            mac.hashCode(),
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_BLOCK_DEVICE
                putExtra(EXTRA_MAC, mac)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val trustIntent = PendingIntent.getBroadcast(
            context,
            mac.hashCode() + 1,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_TRUST_DEVICE
                putExtra(EXTRA_MAC, mac)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SECURITY)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(context.getString(R.string.notif_new_device_title))
            .setContentText(formatUnknownDeviceBody(deviceName, ip, mac))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.notif_action_block), blockIntent)
            .addAction(0, context.getString(R.string.notif_action_trust), trustIntent)
            .build()

        safeNotify(2000 + (mac.hashCode() and 0x0FFF), notification)
    }

    fun notifyDeviceConnected(
        mac: String,
        deviceName: String,
        ip: String,
        networkName: String,
        isTrusted: Boolean
    ) {
        if (!hasNotificationPermission()) return
        ensureChannelsCreated()

        val netLabel = networkName.ifBlank { "Wi-Fi" }
        val cleanName = stripDuplicateIpSuffix(deviceName, ip)
        val openIntent = PendingIntent.getActivity(
            context,
            mac.hashCode() + 3,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val blockIntent = PendingIntent.getBroadcast(
            context,
            mac.hashCode() + 4,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_BLOCK_DEVICE
                putExtra(EXTRA_MAC, mac)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_SECURITY)
            .setSmallIcon(if (isTrusted) android.R.drawable.stat_sys_data_bluetooth else android.R.drawable.ic_dialog_alert)
            .setContentTitle(context.getString(R.string.notif_device_connected_title, netLabel))
            .setContentText(context.getString(R.string.notif_device_connected_body, cleanName, netLabel, ip))
            .setPriority(if (isTrusted) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .addAction(0, context.getString(R.string.notif_action_block), blockIntent)

        if (!isTrusted) {
            val trustIntent = PendingIntent.getBroadcast(
                context,
                mac.hashCode() + 5,
                Intent(context, NotificationActionReceiver::class.java).apply {
                    action = ACTION_TRUST_DEVICE
                    putExtra(EXTRA_MAC, mac)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, context.getString(R.string.notif_action_trust), trustIntent)
        }

        safeNotify(2500 + (mac.hashCode() and 0x0FFF), builder.build())
    }

    fun notifyPauseEnded(label: String, idSeed: String) {
        if (!hasNotificationPermission()) return
        ensureChannelsCreated()
        val notification = NotificationCompat.Builder(context, CHANNEL_SYSTEM)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(context.getString(R.string.notif_pause_ended_title))
            .setContentText(context.getString(R.string.notif_pause_ended_body, label))
            .setAutoCancel(true)
            .build()
        safeNotify(4500 + (idSeed.hashCode() and 0x0FFF), notification)
    }

    fun notifyAbnormalSpeed(deviceName: String, mac: String, speedMbps: Double, thresholdMbps: Double) {
        if (!hasNotificationPermission()) return
        ensureChannelsCreated()

        val blockIntent = PendingIntent.getBroadcast(
            context,
            mac.hashCode() + 2,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_BLOCK_DEVICE
                putExtra(EXTRA_MAC, mac)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SPEED)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(R.string.notif_speed_spike_title))
            .setContentText("$deviceName: ${"%.1f".format(speedMbps)} Mbps (limit ${"%.0f".format(thresholdMbps)} Mbps)")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.notif_action_block), blockIntent)
            .build()

        safeNotify(3000 + (mac.hashCode() and 0x0FFF), notification)
    }

    fun notifyGuestWifiExpiring(remainingMinutes: Int) {
        if (!hasNotificationPermission()) return
        ensureChannelsCreated()

        val extendIntent = PendingIntent.getBroadcast(
            context,
            4001,
            Intent(context, NotificationActionReceiver::class.java).apply {
                action = ACTION_EXTEND_GUEST_30M
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SYSTEM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(context.getString(R.string.notif_guest_expiring_title))
            .setContentText("$remainingMinutes min remaining")
            .setAutoCancel(true)
            .addAction(0, context.getString(R.string.notif_action_extend_30m), extendIntent)
            .build()

        safeNotify(4001, notification)
    }

    fun notifySystemInfo(id: Int, title: String, message: String) {
        if (!hasNotificationPermission()) return
        ensureChannelsCreated()
        val notification = NotificationCompat.Builder(context, CHANNEL_SYSTEM)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(message)
            .setAutoCancel(true)
            .build()
        safeNotify(id, notification)
    }

    private fun safeNotify(id: Int, notification: Notification) {
        if (!hasNotificationPermission()) return
        try {
            NotificationManagerCompat.from(context).notify(id, notification)
        } catch (_: SecurityException) {
            // Ignored when POST_NOTIFICATIONS is revoked at runtime
        }
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    companion object {
        const val CHANNEL_SECURITY = "rc_security_alerts"
        const val CHANNEL_SPEED = "rc_speed_anomalies"
        const val CHANNEL_SYSTEM = "rc_system_updates"
        const val CHANNEL_MONITOR = "rc_live_monitor"

        const val ACTION_BLOCK_DEVICE = "com.routercontrol.app.ACTION_BLOCK_DEVICE"
        const val ACTION_TRUST_DEVICE = "com.routercontrol.app.ACTION_TRUST_DEVICE"
        const val ACTION_EXTEND_GUEST_30M = "com.routercontrol.app.ACTION_EXTEND_GUEST_30M"
        const val EXTRA_MAC = "extra_mac"

        /**
         * Removes a trailing `(<ip>)` already embedded inside `ClientDevice.displayLabel`
         * so notification text never duplicates the IP address twice.
         */
        fun stripDuplicateIpSuffix(deviceName: String, ip: String): String {
            val trimmedName = deviceName.trim()
            val trimmedIp = ip.trim()
            if (trimmedIp.isBlank()) return trimmedName
            val suffix = " ($trimmedIp)"
            return if (trimmedName.endsWith(suffix)) {
                trimmedName.removeSuffix(suffix).trim().ifBlank { trimmedName }
            } else {
                trimmedName
            }
        }

        /**
         * Formats the body of a New Device Connected alert without duplicating the IP
         * or exposing synthetic `02:A1:...` LAN-scanner placeholder MACs.
         */
        fun formatUnknownDeviceBody(deviceName: String, ip: String, mac: String): String {
            val cleanName = stripDuplicateIpSuffix(deviceName, ip)
            val cleanIp = ip.trim()
            val cleanMac = mac.trim().uppercase()
            val showMac = cleanMac.isNotBlank() &&
                !com.routercontrol.app.core.network.OfflineLanScanner.isSyntheticMac(cleanMac)
            return when {
                cleanIp.isNotBlank() && showMac -> "$cleanName ($cleanIp • $cleanMac)"
                cleanIp.isNotBlank() -> "$cleanName • $cleanIp"
                showMac -> "$cleanName ($cleanMac)"
                else -> cleanName
            }
        }
    }
}
