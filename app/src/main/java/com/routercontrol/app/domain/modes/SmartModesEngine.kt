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

        val targetDevice: ClientDevice? = when {
            explicitTargetMac != null -> devices.firstOrNull { it.mac.equals(explicitTargetMac, ignoreCase = true) }
            mode == SmartModeType.GAME -> devices.firstOrNull { it.isOnline && !it.isBlocked && it.isGamingConsole }
            mode == SmartModeType.STREAMING -> devices.firstOrNull { it.isOnline && !it.isBlocked && it.isStreamingDevice }
            mode == SmartModeType.DOWNLOADING -> devices.filter { it.isOnline && !it.isBlocked }
                .maxByOrNull { it.downloadMbps }
            else -> null
        }

        val (noteEn, noteAr) = when (mode) {
            SmartModeType.GAME -> if (targetDevice != null) {
                val bandWarnEn = if (targetDevice.band.contains("2.4")) " (Tip: Switch to 5GHz/Ethernet for lower ping)" else ""
                val bandWarnAr = if (targetDevice.band.contains("2.4")) " (نصيحة: وصّله على 5GHz أو كابل لـ Ping أقل)" else ""
                "Auto-detected ${targetDevice.displayLabel}. Gaming QoS & Ping Guard active.$bandWarnEn" to
                    "تم اكتشاف ${targetDevice.displayLabel} تلقائياً وتفعيل أولوية اللعب وحماية الـ Ping.$bandWarnAr"
            } else {
                "Game Mode active (Ping & Bufferbloat Guard enabled for all devices)." to
                    "وضع الألعاب مفعّل (حماية الـ Ping ومنع الـ Lag نشطة على الشبكة)."
            }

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
            statusNoteAr = noteAr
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
