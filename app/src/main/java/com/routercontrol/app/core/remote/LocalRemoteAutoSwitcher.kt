/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.core.remote

import com.routercontrol.app.domain.model.RemoteAccessMode
import com.routercontrol.app.domain.model.RouterProfile

data class ResolvedEndpoint(
    val baseUrl: String,
    val isRemote: Boolean,
    val modeLabel: String,
    val securityWarning: String? = null
)

/**
 * Automatically switches between local LAN IP (when at home Wi-Fi)
 * and user-enabled Opt-In remote endpoint (when at work or on 4G/5G).
 * Remote access is strictly DISABLED by default to preserve 100% offline privacy.
 */
class LocalRemoteAutoSwitcher {

    fun resolveEndpoint(
        profile: RouterProfile,
        currentWifiSsid: String,
        isOnWifi: Boolean,
        isLocalGatewayReachable: Boolean
    ): ResolvedEndpoint {
        val localScheme = if (profile.useHttps) "https" else "http"
        val localPortSuffix = if ((profile.useHttps && profile.port == 443) || (!profile.useHttps && profile.port == 80)) "" else ":${profile.port}"
        val localUrl = "$localScheme://${profile.gatewayIp}$localPortSuffix"

        val isAtHomeWifi = isOnWifi && (
            profile.wifiSsid.isBlank() ||
                profile.wifiSsid.equals(currentWifiSsid, ignoreCase = true)
            ) && isLocalGatewayReachable

        if (isAtHomeWifi || profile.remoteMode == RemoteAccessMode.DISABLED || profile.remoteEndpoint.isBlank()) {
            return ResolvedEndpoint(
                baseUrl = localUrl,
                isRemote = false,
                modeLabel = "LOCAL"
            )
        }

        val cleanedRemote = profile.remoteEndpoint.trim().trimEnd('/')
        return when (profile.remoteMode) {
            RemoteAccessMode.VPN_TUNNEL -> {
                val url = if (cleanedRemote.startsWith("http://") || cleanedRemote.startsWith("https://")) {
                    cleanedRemote
                } else {
                    "http://$cleanedRemote"
                }
                ResolvedEndpoint(baseUrl = url, isRemote = true, modeLabel = "REMOTE_VPN")
            }

            RemoteAccessMode.HTTPS_DDNS -> {
                val warning = validateHttpsDdns(cleanedRemote)
                val safeUrl = if (cleanedRemote.startsWith("https://")) cleanedRemote else "https://$cleanedRemote"
                ResolvedEndpoint(
                    baseUrl = safeUrl,
                    isRemote = true,
                    modeLabel = "REMOTE_HTTPS",
                    securityWarning = warning
                )
            }

            RemoteAccessMode.HOME_HUB_RELAY -> {
                val safeUrl = if (cleanedRemote.startsWith("https://") || cleanedRemote.startsWith("http://")) {
                    cleanedRemote
                } else {
                    "https://$cleanedRemote"
                }
                ResolvedEndpoint(baseUrl = safeUrl, isRemote = true, modeLabel = "REMOTE_HOME_HUB")
            }

            RemoteAccessMode.DISABLED -> ResolvedEndpoint(localUrl, false, "LOCAL")
        }
    }

    fun validateHttpsDdns(endpoint: String): String? {
        val lower = endpoint.lowercase().trim()
        if (lower.startsWith("http://")) {
            return "Insecure HTTP blocked for Remote DDNS. Use HTTPS with a custom port or WireGuard/Tailscale VPN."
        }
        if (lower.endsWith(":80")) {
            return "Avoid exposing port 80 on the public internet. Use HTTPS on a non-standard port or VPN."
        }
        return null
    }
}
