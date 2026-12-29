/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain.modes

import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.SmartModeState
import com.routercontrol.app.domain.model.SmartModeType

/**
 * Unified engine for the 4 Smart Network Modes:
 *  - GAME: Auto-detects consoles (PS5/PS4/Xbox/Switch/Steam Deck) for lowest Ping/Jitter
 *  - STREAMING: Auto-detects Smart TVs / Apple TV / Chromecast / Fire TV for zero 4K buffering
 *  - DOWNLOADING: Maximizes throughput for heavy downloader with Auto-Exit when download completes
 *  - BROWSING: Balanced Fair-Share bandwidth + fast DNS for video calls & study/work
 */
class SmartModesEngine {

    private var lowDownloadStreakSamples = 0

    fun activateMode(
        mode: SmartModeType,
        devices: List<ClientDevice>,
        explicitTargetMac: String? = null,
        durationMinutes: Int? = 120
    ): SmartModeState {
        lowDownloadStreakSamples = 0
        val now = System.currentTimeMillis()
        val expiresAt = durationMinutes?.takeIf { it > 0 }?.let { now + it * 60_000L }

        if (mode == SmartModeType.GAME) {
            val candidates = if (explicitTargetMac != null) {
                devices.filter { it.mac.equals(explicitTargetMac, ignoreCase = true) }
            } else {
                devices.filter { it.isGamingConsole }
            }

            val onlineConsole = candidates.firstOrNull { it.isOnline && !it.isBlocked }
            if (onlineConsole != null) {
                val bandWarnEn = if (onlineConsole.band.contains("2.4")) " (Tip: Switch to 5GHz/Ethernet for lower ping)" else ""
                val bandWarnAr = if (onlineConsole.band.contains("2.4")) " (نصيحة: وصّله على 5GHz أو كابل لـ Ping أقل)" else ""
                return SmartModeState(
                    activeMode = SmartModeType.GAME,
                    targetDeviceMac = onlineConsole.mac,
                    targetDeviceName = onlineConsole.displayLabel,
                    startedAtMillis = now,
                    expiresAtMillis = expiresAt,
                    autoRestoreEnabled = true,
                    autoExitWhenIdle = false,
                    statusNoteEn = "Detected console \"${onlineConsole.displayLabel}\" — Game Mode activated.$bandWarnEn",
                    statusNoteAr = "تم اكتشاف الكونسول «${onlineConsole.displayLabel}» وتفعيل وضع الألعاب.$bandWarnAr",
                    activationError = false,
                    isTargetOffline = false
                )
            }

            val pausedConsole = candidates.firstOrNull { it.isBlocked }
            if (pausedConsole != null) {
                return SmartModeState(
                    activeMode = SmartModeType.NORMAL,
                    targetDeviceMac = pausedConsole.mac,
                    targetDeviceName = pausedConsole.displayLabel,
                    startedAtMillis = now,
                    expiresAtMillis = null,
                    autoRestoreEnabled = true,
                    autoExitWhenIdle = false,
                    statusNoteEn = "Console \"${pausedConsole.displayLabel}\" is currently paused — Game Mode was not activated. Resume it first.",
                    statusNoteAr = "الكونسول «${pausedConsole.displayLabel}» متوقف حالياً (Paused) — لم يتم تفعيل وضع الألعاب. أعد تشغيل الإنترنت عليه أولاً.",
                    activationError = true,
                    isTargetOffline = false
                )
            }

            val offlineConsole = candidates.firstOrNull { !it.isOnline }
            if (offlineConsole != null) {
                return SmartModeState(
                    activeMode = SmartModeType.NORMAL,
                    targetDeviceMac = offlineConsole.mac,
                    targetDeviceName = offlineConsole.displayLabel,
                    startedAtMillis = now,
                    expiresAtMillis = null,
                    autoRestoreEnabled = true,
                    autoExitWhenIdle = false,
                    statusNoteEn = "Console \"${offlineConsole.displayLabel}\" is currently turned off (offline) — Game Mode was not activated. Turn it on and try again.",
                    statusNoteAr = "الكونسول «${offlineConsole.displayLabel}» مقفول حالياً (غير متصل) — لم يتم تفعيل وضع الألعاب. افتح الكونسول وحاول مرة أخرى.",
                    activationError = true,
                    isTargetOffline = true
                )
            }

            return SmartModeState(
                activeMode = SmartModeType.NORMAL,
                targetDeviceMac = null,
                targetDeviceName = null,
                startedAtMillis = now,
                expiresAtMillis = null,
                autoRestoreEnabled = true,
                autoExitWhenIdle = false,
                statusNoteEn = "No gaming console (PlayStation / Xbox / Switch / Steam Deck) found on the network — Game Mode was not activated.",
                statusNoteAr = "لم يتم العثور على أي كونسول (PlayStation / Xbox / Switch) على الشبكة — لم يتم تفعيل وضع الألعاب.",
                activationError = true,
                isTargetOffline = false
            )
        }

        val targetDevice: ClientDevice? = when {
            explicitTargetMac != null -> devices.firstOrNull { it.mac.equals(explicitTargetMac, ignoreCase = true) }
            mode == SmartModeType.STREAMING -> devices.firstOrNull { it.isOnline && !it.isBlocked && it.isStreamingDevice }
            mode == SmartModeType.DOWNLOADING -> devices.filter { it.isOnline && !it.isBlocked }
                .maxByOrNull { it.downloadMbps }
            else -> null
        }

        val (noteEn, noteAr) = when (mode) {
            SmartModeType.STREAMING -> if (targetDevice != null) {
                "Target ${targetDevice.displayLabel} selected for steady 4K/IPTV streaming." to
                    "تم اختيار ${targetDevice.displayLabel} للحفاظ على بث 4K مستقر بدون تقطيع."
            } else {
                "Streaming Mode active — watching video stability and background load." to
                    "وضع البث مفعّل — متابعة استقرار المشاهدة وحمل التحميلات الخلفية."
            }

            SmartModeType.DOWNLOADING -> if (targetDevice != null) {
                "Download target: ${targetDevice.displayLabel}. Auto-exit enabled when download finishes (< 2 Mbps)." to
                    "هدف التحميل: ${targetDevice.displayLabel} مع إيقاف تلقائي فور انتهاء التحميل (أقل من 2 Mbps)."
            } else {
                "Downloading Mode active — monitoring peak line usage with auto-restore." to
                    "وضع التحميل السريع مفعّل مع استعادة تلقائية."
            }

            SmartModeType.BROWSING ->
                "Browsing & Video Calls profile active — fair bandwidth balance and low latency focus." to
                    "وضع التصفح ومكالمات الفيديو مفعّل — توزيع عادل للسرعة واستقرار الاستجابة."

            SmartModeType.NORMAL ->
                "Standard router profile restored." to
                    "تمت استعادة الوضع الطبيعي للراوتر."

            SmartModeType.GAME -> "" to ""
        }

        return SmartModeState(
            activeMode = mode,
            targetDeviceMac = targetDevice?.mac,
            targetDeviceName = targetDevice?.displayLabel,
            startedAtMillis = now,
            expiresAtMillis = if (mode == SmartModeType.NORMAL) null else expiresAt,
            autoRestoreEnabled = true,
            autoExitWhenIdle = mode == SmartModeType.DOWNLOADING,
            statusNoteEn = noteEn,
            statusNoteAr = noteAr,
            activationError = false,
            isTargetOffline = false
        )
    }

    /**
     * Checks whether Downloading Mode should auto-exit because the target device
     * dropped below 2.0 Mbps for 3 consecutive polling windows (download finished).
     */
    fun shouldAutoExitDownloading(
        state: SmartModeState,
        targetCurrentMbps: Double
    ): Boolean {
        if (state.activeMode != SmartModeType.DOWNLOADING || !state.autoExitWhenIdle) return false
        if (targetCurrentMbps < 2.0) {
            lowDownloadStreakSamples++
        } else {
            lowDownloadStreakSamples = 0
        }
        return lowDownloadStreakSamples >= 3
    }

    /**
     * Returns true when latency or packet loss degraded significantly after applying router QoS rules,
     * triggering an automatic safe rollback to NORMAL.
     */
    fun shouldAutoRollbackPing(
        baselinePingMs: Int,
        baselineLossPct: Double,
        afterPingMs: Int,
        afterLossPct: Double
    ): Boolean {
        if (baselinePingMs <= 0) return false
        if (afterPingMs < 0 && afterLossPct >= 50.0) return true
        val pingSpiked = afterPingMs > 0 && afterPingMs >= baselinePingMs + 40 && afterPingMs >= (baselinePingMs * 1.8).toInt()
        val lossSpiked = afterLossPct >= baselineLossPct + 20.0
        return pingSpiked || lossSpiked
    }

    fun gradeBufferbloat(deltaMs: Int): String = when {
        deltaMs <= 5 -> "A+"
        deltaMs <= 15 -> "A"
        deltaMs <= 30 -> "B"
        deltaMs <= 60 -> "C"
        deltaMs <= 120 -> "D"
        else -> "F"
    }

    fun recommendedModeForBufferbloat(grade: String): SmartModeType = when (grade) {
        "A+", "A" -> SmartModeType.NORMAL
        "B", "C" -> SmartModeType.BROWSING
        else -> SmartModeType.GAME
    }
}
