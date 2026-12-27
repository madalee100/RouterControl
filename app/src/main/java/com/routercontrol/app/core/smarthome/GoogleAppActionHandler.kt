/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.smarthome

import android.net.Uri
import com.routercontrol.app.domain.model.SmartModeType

sealed class VoiceAppAction {
    data object RebootMainRouter : VoiceAppAction()
    data class RebootAccessPoint(val apQuery: String) : VoiceAppAction()
    data class ToggleAccessPointWifi(val apQuery: String, val enabled: Boolean) : VoiceAppAction()
    data class ActivateSmartMode(val mode: SmartModeType) : VoiceAppAction()
    data class StartGuestWifi(val minutes: Int) : VoiceAppAction()
    data class ToggleFamilyShield(val enabled: Boolean) : VoiceAppAction()
    data object OpenAccessPoints : VoiceAppAction()
    data object OpenDashboard : VoiceAppAction()
}

/**
 * Parses deep links from Google Assistant / Google Home App Actions (shortcuts.xml)
 * supporting the Main Router, every configured Access Point, Guest Wi-Fi, and all 4 Smart Modes.
 */
object GoogleAppActionHandler {

    fun parseUri(uri: Uri?): VoiceAppAction? {
        if (uri == null || uri.scheme != "routercontrol") return null
        val path = uri.path.orEmpty().lowercase()
        return when {
            path.contains("reboot_ap") -> {
                val ap = uri.getQueryParameter("ap").orEmpty()
                VoiceAppAction.RebootAccessPoint(ap)
            }
            path.contains("reboot") -> VoiceAppAction.RebootMainRouter
            path.contains("mode") -> {
                val type = uri.getQueryParameter("type").orEmpty().lowercase()
                val mode = when {
                    type.contains("game") -> SmartModeType.GAME
                    type.contains("stream") -> SmartModeType.STREAMING
                    type.contains("download") -> SmartModeType.DOWNLOADING
                    type.contains("brows") -> SmartModeType.BROWSING
                    else -> SmartModeType.NORMAL
                }
                VoiceAppAction.ActivateSmartMode(mode)
            }
            path.contains("guest") -> {
                val mins = uri.getQueryParameter("minutes")?.toIntOrNull() ?: 120
                VoiceAppAction.StartGuestWifi(mins)
            }
            path.contains("aps") -> VoiceAppAction.OpenAccessPoints
            path.contains("voice") -> {
                val feature = uri.getQueryParameter("feature").orEmpty().lowercase()
                when {
                    feature.contains("game") -> VoiceAppAction.ActivateSmartMode(SmartModeType.GAME)
                    feature.contains("stream") -> VoiceAppAction.ActivateSmartMode(SmartModeType.STREAMING)
                    feature.contains("download") -> VoiceAppAction.ActivateSmartMode(SmartModeType.DOWNLOADING)
                    feature.contains("brows") -> VoiceAppAction.ActivateSmartMode(SmartModeType.BROWSING)
                    feature.contains("guest") -> VoiceAppAction.StartGuestWifi(120)
                    feature.contains("family") || feature.contains("shield") || feature.contains("adult") ->
                        VoiceAppAction.ToggleFamilyShield(true)
                    feature.contains("ap") && feature.contains("restart") -> VoiceAppAction.RebootAccessPoint(feature)
                    feature.contains("ap") || feature.contains("access point") -> VoiceAppAction.OpenAccessPoints
                    feature.contains("reboot") || feature.contains("restart") -> VoiceAppAction.RebootMainRouter
                    else -> VoiceAppAction.OpenDashboard
                }
            }
            else -> VoiceAppAction.OpenDashboard
        }
    }
}
