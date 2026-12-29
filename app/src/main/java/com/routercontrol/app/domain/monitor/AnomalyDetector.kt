/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain.monitor

import com.routercontrol.app.domain.model.ClientDevice

data class SpeedAnomalyAlert(
    val device: ClientDevice,
    val speedMbps: Double,
    val thresholdMbps: Double,
    val isAdaptiveSpike: Boolean
)

/**
 * 100% Offline Abnormal Speed & New Intruder Detection Engine.
 * Combines user-configured Mbps threshold with Exponential Moving Average (EMA)
 * adaptive spike detection + consecutive-hit confirmation to prevent false alarms.
 */
class AnomalyDetector(
    private val emaAlpha: Double = 0.25,
    private val requiredConsecutiveHits: Int = 2
) {
    private val deviceEma = mutableMapOf<String, Double>()
    private val consecutiveHits = mutableMapOf<String, Int>()
    private val lastAlertAt = mutableMapOf<String, Long>()

    fun evaluateDevices(
        devices: List<ClientDevice>,
        thresholdMbps: Double,
        adaptiveEnabled: Boolean = true,
        nowMillis: Long = System.currentTimeMillis(),
        cooldownMillis: Long = 120_000L
    ): List<SpeedAnomalyAlert> {
        val alerts = mutableListOf<SpeedAnomalyAlert>()

        for (dev in devices) {
            if (!dev.isOnline || dev.isBlocked) continue
            val totalMbps = dev.downloadMbps + dev.uploadMbps
            val prevEma = deviceEma[dev.mac] ?: totalMbps
            val newEma = emaAlpha * totalMbps + (1.0 - emaAlpha) * prevEma
            deviceEma[dev.mac] = newEma

            val hitsFixedThreshold = totalMbps >= thresholdMbps
            val hitsAdaptiveSpike = adaptiveEnabled && prevEma >= 2.0 && totalMbps >= (prevEma * 2.5) && totalMbps >= 12.0

            if (hitsFixedThreshold || hitsAdaptiveSpike) {
                val hits = (consecutiveHits[dev.mac] ?: 0) + 1
                consecutiveHits[dev.mac] = hits
                val last = lastAlertAt[dev.mac]
                val cooldownPassed = last == null || (nowMillis - last) >= cooldownMillis
                if (hits >= requiredConsecutiveHits && cooldownPassed) {
                    lastAlertAt[dev.mac] = nowMillis
                    alerts += SpeedAnomalyAlert(
                        device = dev,
                        speedMbps = totalMbps,
                        thresholdMbps = thresholdMbps,
                        isAdaptiveSpike = hitsAdaptiveSpike && !hitsFixedThreshold
                    )
                }
            } else {
                consecutiveHits[dev.mac] = 0
            }
        }
        return alerts
    }

    /**
     * Returns online, untrusted devices whose MAC has never been seen in Room before.
     * Skips firing on the initial baseline scan (when [hasKnownBaseline] is false) so a
     * fresh install does not flood the user with one intruder alert per home device.
     */
    fun detectNewUnknownDevices(
        knownMacs: Set<String>,
        currentDevices: List<ClientDevice>,
        hasKnownBaseline: Boolean = knownMacs.isNotEmpty(),
        ignoreSyntheticMacs: Boolean = false
    ): List<ClientDevice> {
        if (!hasKnownBaseline) return emptyList()
        return currentDevices.filter { dev ->
            dev.isOnline &&
                !dev.isTrusted &&
                (!ignoreSyntheticMacs || !com.routercontrol.app.core.network.OfflineLanScanner.isSyntheticMac(dev.mac)) &&
                dev.mac.uppercase() !in knownMacs
        }
    }

    /**
     * Returns online, unblocked devices that just connected since the previous scan.
     * Skips firing on the very first baseline scan so app startup doesn't spam notifications.
     */
    fun detectNewlyConnectedDevices(
        previouslyOnlineMacs: Set<String>,
        currentDevices: List<ClientDevice>,
        hasBaseline: Boolean
    ): List<ClientDevice> {
        if (!hasBaseline) return emptyList()
        return currentDevices.filter { dev ->
            dev.isOnline && !dev.isBlocked && dev.mac.uppercase() !in previouslyOnlineMacs
        }
    }
}
