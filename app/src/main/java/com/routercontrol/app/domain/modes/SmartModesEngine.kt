/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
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
        val expiresAt = durationMinutes?.let { now + it * 60_000L }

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
                    statusNoteEn = "Detected console \"${onlineConsole.displayLabel}\" — Game Mode activated (Gaming QoS & Ping Guard active).$bandWarnEn",
                    statusNoteAr = "تم اكتشاف الكونسول «${onlineConsole.displayLabel}» وتفعيل وضع الألعاب بنجاح (أولوية اللعب وحماية الـ Ping نشطة).$bandWarnAr",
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
                "Auto-detected ${targetDevice.displayLabel}. Guaranteed 4K/IPTV bandwidth slice active." to
                    "تم اكتشاف ${targetDevice.displayLabel} تلقائياً وتخصيص سرعة مستقرة للبث 4K بدون تقطيع."
            } else {
                "Streaming Mode active — stabilizing video throughput and limiting background downloads." to
                    "وضع البث مفعّل — تثبيت سرعة المشاهدة ومنع التحميلات الخلفية من التقطيع."
            }

            SmartModeType.DOWNLOADING -> if (targetDevice != null) {
                "Max Throughput unlocked for ${targetDevice.displayLabel}. Auto-exit enabled when download finishes." to
                    "تم فتح أقصى سرعة للجهاز ${targetDevice.displayLabel} مع إيقاف تلقائي فور انتهاء التحميل."
            } else {
                "Downloading Mode active — maximizing line speed with auto-restore." to
                    "وضع التحميل السريع مفعّل بأقصى سرعة متاحة مع استعادة تلقائية."
            }

            SmartModeType.BROWSING ->
                "Fair-Share balanced QoS active for smooth video calls, work, and fast DNS browsing." to
                    "توزيع عادل للسرعة بين كل الأجهزة لاستقرار التصفح ومكالمات الفيديو والعمل."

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
}
