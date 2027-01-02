/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.domain.model

import kotlinx.serialization.Serializable

enum class RouterDriverType(val displayName: String) {
    AUTO("Auto-Detect"),
    WE_HUAWEI("WE / Huawei (HG8145V5 / HG630 / DG8045 / DN8245V)"),
    WE_ZTE("WE / ZTE (H188A V6.0 / H168N / H288A / H108N)"),
    TP_LINK("TP-Link / Mercusys"),
    OPENWRT("OpenWrt (LuCI)"),
    MIKROTIK("MikroTik (RouterOS)"),
    GENERIC("Universal / Any Router")
}

enum class DeviceCategory {
    PHONE, LAPTOP, CONSOLE, SMART_TV, STREAMING_BOX, ACCESS_POINT, IOT, PRINTER, UNKNOWN
}

enum class SmartModeType {
    NORMAL, GAME, STREAMING, DOWNLOADING, BROWSING
}

enum class RemoteAccessMode {
    DISABLED, VPN_TUNNEL, HTTPS_DDNS, HOME_HUB_RELAY
}

enum class AppThemeMode {
    SYSTEM, LIGHT, DARK
}

enum class AuditSeverity {
    CRITICAL, WARNING, INFO, PASS
}

enum class AuditFixType {
    NONE,
    APPLY_FASTEST_DNS,
    DISABLE_WPS,
    OPTIMIZE_WIFI_CHANNEL,
    OPTIMIZE_WIFI_CHANNEL_5,
    DISABLE_UPNP,
    DISABLE_REMOTE_MGMT,
    CLOSE_INSECURE_PORTS,
    CHANGE_ADMIN_PASSWORD,
    UPGRADE_WIFI_ENCRYPTION,
    ENABLE_WEEKLY_REBOOT,
    CHECK_VDSL_LINE
}

enum class QuotaUsageSource {
    ISP_ACCOUNT,
    ROUTER_WAN,
    ROUTER_PLUS_BASELINE,
    MANUAL
}

enum class IspProviderType(val displayNameEn: String, val displayNameAr: String) {
    WE_EGYPT("WE (Telecom Egypt)", "WE (المصرية للاتصالات)")
}

enum class IspErrorKind {
    NONE,
    BAD_CREDS,
    CAPTCHA_WRONG,
    BLOCKED,
    SESSION_EXPIRED,
    NETWORK,
    ERROR
}

enum class PlacementVerdict {
    OPTIMAL_SWEET_SPOT, TOO_FAR_MOVE_CLOSER, VERY_WEAK_USE_ETHERNET, TOO_CLOSE_CAN_EXPAND
}

enum class ScheduleType {
    WIFI_SLEEP, DEVICE_BEDTIME, AUTO_REBOOT
}

data class DriverCapabilities(
    val canListDevices: Boolean = true,
    val canBlockDevice: Boolean = false,
    val canReboot: Boolean = false,
    val canReadPerDeviceSpeed: Boolean = false,
    val canReadWanStats: Boolean = false,
    val canReadVdslLine: Boolean = false,
    val canToggleWifi: Boolean = false,
    val canManageGuestWifi: Boolean = false,
    val canApplyQos: Boolean = false,
    val canSyncNativeSchedule: Boolean = false,
    val canSetDns: Boolean = false,
    val hasRealQos: Boolean = false,
    val canQueryLiveGuestStatus: Boolean = false,
    val canRenewWanIp: Boolean = false
)

@Serializable
data class ClientDevice(
    val mac: String,
    val ip: String,
    val hostname: String = "",
    val customName: String = "",
    val vendor: String = "Unknown",
    val category: DeviceCategory = DeviceCategory.UNKNOWN,
    val isOnline: Boolean = true,
    val isTrusted: Boolean = false,
    val isBlocked: Boolean = false,
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val totalConsumedGb: Double = 0.0,
    val signalDbm: Int? = null,
    val band: String = "2.4 GHz",
    val connectedApBssid: String? = null,
    val parentalGroup: String? = null,
    val blockedUntilMillis: Long? = null,
    val customIcon: String? = null,
    val lastSeenMillis: Long = System.currentTimeMillis()
) {
    val displayLabel: String
        get() = customName.ifBlank { hostname.ifBlank { "$vendor ($ip)" } }

    val isTimedPause: Boolean
        get() = isBlocked && (blockedUntilMillis ?: 0L) > 0L

    fun remainingPauseMinutes(nowMillis: Long = System.currentTimeMillis()): Int {
        val until = blockedUntilMillis ?: return 0
        if (!isBlocked || until <= nowMillis) return 0
        val diffMs = until - nowMillis
        return ((diffMs + 59_999L) / 60_000L).toInt().coerceAtLeast(1)
    }

    val isGamingConsole: Boolean
        get() {
            if (category == DeviceCategory.CONSOLE) return true
            val combined = "$customName $hostname $vendor".trim()
            if (combined.isBlank()) return false
            return CONSOLE_NAME_REGEX.containsMatchIn(combined)
        }

    val isStreamingDevice: Boolean
        get() = category == DeviceCategory.SMART_TV || category == DeviceCategory.STREAMING_BOX

    val isGuestWifi: Boolean
        get() = band.contains("Guest", ignoreCase = true)

    val isEthernet: Boolean
        get() = band.contains("Ethernet", ignoreCase = true) ||
            band.equals("LAN", ignoreCase = true) ||
            band.startsWith("LAN ", ignoreCase = true)

    val is5Ghz: Boolean
        get() = band.contains("5 GHz", ignoreCase = true) ||
            band.contains("5GHz", ignoreCase = true) ||
            Regex("""(?i)(?:^|[^0-9.])5\s*g(?:$|[^a-z0-9])""").containsMatchIn(band.substringBefore("•"))

    val is24Ghz: Boolean
        get() = band.contains("2.4", ignoreCase = true)

    /** Clean short band label without embedded SSID or Guest suffix (e.g. "5 GHz", "2.4 GHz", "Ethernet"). */
    val baseBandLabel: String
        get() = when {
            isEthernet -> "Ethernet"
            is5Ghz -> "5 GHz"
            is24Ghz -> "2.4 GHz"
            else -> band.substringBefore("•").trim().ifBlank { "Wi-Fi" }
        }

    /** Real connected Wi-Fi network name (SSID) when reported by the router (encoded after "•" in [band]). */
    val networkSsid: String?
        get() = band.split("•")
            .drop(1)
            .map { it.trim() }
            .firstOrNull { part ->
                part.isNotBlank() &&
                    !part.equals("Guest", ignoreCase = true) &&
                    !part.equals("5 GHz", ignoreCase = true) &&
                    !part.equals("2.4 GHz", ignoreCase = true)
            }

    companion object {
        private val CONSOLE_NAME_REGEX = Regex(
            """(?i)(?:^|[^a-z0-9])(?:ps\s*[345]|psp|ps\s*vita|playstation|xbox|nintendo(?:\s*switch)?|steam\s*deck|rog\s*ally|legion\s*go|console)(?:[^a-z0-9]|$)|بلاي\s*ستيشن|بلاى\s*ستيشن|بلايستيشن|اكس\s*بوكس|إكس\s*بوكس|نينتندو|كونسول"""
        )

        fun matchesConsoleName(name: String): Boolean =
            name.isNotBlank() && CONSOLE_NAME_REGEX.containsMatchIn(name)
    }
}

@Serializable
data class RouterProfile(
    val id: Long = 0,
    val name: String = "Home Router",
    val gatewayIp: String = "192.168.1.1",
    val port: Int = 80,
    val useHttps: Boolean = false,
    val driverType: RouterDriverType = RouterDriverType.AUTO,
    val wifiSsid: String = "",
    val encryptedUsername: String = "",
    val encryptedPassword: String = "",
    val remoteMode: RemoteAccessMode = RemoteAccessMode.DISABLED,
    val remoteEndpoint: String = "",
    val encryptedRemoteToken: String = "",
    val isActive: Boolean = true,
    val tlsCertSha256: String = "",
    val ssdpUuid: String = "",
    val gatewayMac: String = "",
    val knownBssids: List<String> = emptyList(),
    val knownSsids: List<String> = emptyList(),
    val subnetPrefix: String = "",
    val lastSeenMillis: Long = 0L
) {
    val hasHardwareFingerprint: Boolean
        get() = tlsCertSha256.isNotBlank() ||
            ssdpUuid.isNotBlank() ||
            gatewayMac.isNotBlank() ||
            knownBssids.isNotEmpty()
}

@Serializable
data class IgnoredNetworkEntry(
    val id: Long = 0,
    val label: String = "",
    val gatewayIp: String = "",
    val subnetPrefix: String = "",
    val ssid: String = "",
    val bssid: String = "",
    val tlsCertSha256: String = "",
    val ssdpUuid: String = "",
    val gatewayMac: String = "",
    val createdAtMillis: Long = System.currentTimeMillis()
)

enum class AwayDisplayMode {
    READ_ONLY_CACHE,
    HIDE_DEVICES
}

data class RouterFingerprint(
    val gatewayIp: String = "",
    val subnetPrefix: String = "",
    val ssid: String = "",
    val bssid: String = "",
    val gatewayMac: String = "",
    val tlsCertSha256: String = "",
    val ssdpUuid: String = "",
    val isOnWifi: Boolean = false,
    val detectedDriver: RouterDriverType = RouterDriverType.AUTO,
    val detectedUseHttps: Boolean = false
) {
    val displayNetworkName: String
        get() = ssid.takeIf { it.isNotBlank() && !it.equals("Wi-Fi Network", ignoreCase = true) }
            ?: gatewayIp.ifBlank { "Wi-Fi" }
}

sealed class PlacePromptState {
    data object None : PlacePromptState()
    data class SwitchToSavedPlace(
        val targetProfile: RouterProfile,
        val fingerprint: RouterFingerprint
    ) : PlacePromptState()
    data class NewRouterDetected(
        val fingerprint: RouterFingerprint,
        val suggestedName: String
    ) : PlacePromptState()
    data class PasswordChanged(
        val profile: RouterProfile,
        val reason: String
    ) : PlacePromptState()
}

@Serializable
data class AccessPointNode(
    val id: Long = 0,
    val routerProfileId: Long = 1,
    val name: String,
    val bssid: String,
    val ipAddress: String,
    val vendor: String = "Unknown",
    val driverType: RouterDriverType = RouterDriverType.GENERIC,
    val ssid: String = "",
    val band: String = "5 GHz",
    val channel: Int = 36,
    val rssiDbm: Int = -62,
    val backhaulType: String = "Wireless",
    val connectedClientsCount: Int = 0,
    val useMainRouterCredentials: Boolean = false,
    val encryptedUsername: String = "",
    val encryptedPassword: String = "",
    val isAuthenticated: Boolean = false,
    val isOnline: Boolean = true,
    val placementVerdict: PlacementVerdict = PlacementVerdict.OPTIMAL_SWEET_SPOT,
    val placementAdviceEn: String = "",
    val placementAdviceAr: String = "",
    val customName: String = "",
    val customIcon: String? = null
) {
    val displayLabel: String
        get() = customName.trim().ifBlank { name.trim().ifBlank { ssid.trim().ifBlank { ipAddress } } }

    val needsCredentials: Boolean
        get() = !useMainRouterCredentials && encryptedUsername.isBlank()
}

data class BandwidthSnapshot(
    val timestampMillis: Long = System.currentTimeMillis(),
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val pingMs: Int = 0,
    val jitterMs: Int = 0,
    val packetLossPercent: Double = 0.0,
    val wanRxBytesTotal: Long = 0L,
    val wanTxBytesTotal: Long = 0L
)

data class VdslLineStats(
    val snrDownDb: Double,
    val snrUpDb: Double,
    val attenuationDownDb: Double,
    val attenuationUpDb: Double,
    val maxRateDownMbps: Double,
    val actualRateDownMbps: Double,
    val crcErrors: Int
)

data class RouterConfigSnapshot(
    val modelName: String = "Router",
    val firmwareVersion: String = "Unknown",
    val uptimeSeconds: Long = 0L,
    val cpuUsagePercent: Int = 0,
    val ramUsagePercent: Int = 0,
    val wifiEncryption: String = "WPA2-AES",
    val wifiEncryption5: String? = null,
    val wpsEnabled: Boolean = false,
    val wpsEnabled5: Boolean? = null,
    val upnpEnabled: Boolean? = null,
    val remoteManagementEnabled: Boolean = false,
    val usingDefaultAdminPassword: Boolean = false,
    val currentDnsPrimary: String = "192.168.1.1",
    val currentDnsSecondary: String = "8.8.8.8",
    val wifiChannel24: Int = 6,
    val wifiChannel5: Int = 36,
    val autoChannel24: Boolean = false,
    val autoChannel5: Boolean = false,
    val ssid24: String = "",
    val password24: String = "",
    val ssid5: String = "",
    val password5: String = "",
    val wifiEnabled: Boolean = true,
    val guestWifiEnabled: Boolean = false,
    val vdslStats: VdslLineStats? = null
)

data class AuditRecommendation(
    val id: String,
    val category: String,
    val severity: AuditSeverity,
    val titleEn: String,
    val titleAr: String,
    val detailEn: String,
    val detailAr: String,
    val actionHintEn: String,
    val actionHintAr: String,
    val fixType: AuditFixType = AuditFixType.NONE,
    val fixValue: String = "",
    val isResolved: Boolean = false
)

data class AuditReport(
    val healthScore: Int,
    val timestampMillis: Long = System.currentTimeMillis(),
    val recommendations: List<AuditRecommendation>,
    val openGatewayPorts: List<Int> = emptyList(),
    val recommendedChannel24: Int = 11,
    val recommendedChannel5: Int = 36,
    val channelCongestion: Map<Int, Int> = emptyMap(),
    val channelCongestion5: Map<Int, Int> = emptyMap(),
    val dnsBenchmarks: List<DnsBenchmarkResult> = emptyList()
)

data class DnsBenchmarkResult(
    val name: String,
    val primaryIp: String,
    val secondaryIp: String,
    val latencyMs: Int,
    val isFamilySafe: Boolean = false,
    val blocksAds: Boolean = false
)

enum class QosEnforcementLevel {
    NATIVE_PRIORITY,
    POLICER_LIMIT,
    BAND_CAP,
    ADVISORY_ONLY
}

@Serializable
data class RouterQosRuleRef(
    val domain: String,
    val policerId: String = "",
    val targetMac: String = "",
    val direction: String = "",
    val limitMbps: Double = 0.0
)

@Serializable
data class RouterQosProbeResult(
    val supported: Boolean = false,
    val enforcementLevel: QosEnforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
    val readOnlySafe: Boolean = true,
    val qosCurrentlyEnabled: Boolean = false,
    val hasExistingUserRules: Boolean = false,
    val hasGlobalBandwidthCeiling: Boolean = false,
    val existingRulesCount: Int = 0,
    val diagCode: String = "",
    val messageEn: String = "",
    val messageAr: String = ""
)

@Serializable
data class CachedQosCapability(
    val driverType: String = "",
    val routerModel: String = "",
    val probe: RouterQosProbeResult = RouterQosProbeResult(),
    val checkedAtMillis: Long = 0L
)

@Serializable
data class SmartModePreferences(
    val allowRouterQosWrites: Boolean = false,
    val durationMinutes: Int = 120,
    val otherDevicesCapMbps: Int = 5,
    val browsingCapMbps: Int = 10,
    val autoRollbackOnHighPing: Boolean = true,
    val excludedMacs: Set<String> = emptySet()
)

data class SmartModeApplyConfig(
    val allowRouterWrites: Boolean = false,
    val targetMaxMbps: Int = 0,
    val otherDevicesCapMbps: Int = 5,
    val otherDeviceMacs: List<String> = emptyList(),
    val excludedMacs: Set<String> = emptySet(),
    val knownOwnedRules: List<RouterQosRuleRef> = emptyList(),
    val lineMaxDownKbps: Int = 0,
    val lineMaxUpKbps: Int = 0,
    val durationMinutes: Int? = 120
)

data class SmartModeState(
    val activeMode: SmartModeType = SmartModeType.NORMAL,
    val targetDeviceMac: String? = null,
    val targetDeviceName: String? = null,
    val startedAtMillis: Long = 0L,
    val expiresAtMillis: Long? = null,
    val autoRestoreEnabled: Boolean = true,
    val autoExitWhenIdle: Boolean = true,
    val pingMs: Int = 0,
    val jitterMs: Int = 0,
    val packetLossPercent: Double = 0.0,
    val baselinePingMs: Int = 0,
    val baselineJitterMs: Int = 0,
    val baselinePacketLossPercent: Double = 0.0,
    val hasLivePing: Boolean = false,
    val bufferbloatGrade: String = "",
    val bufferbloatDeltaMs: Int = 0,
    val enforcementLevel: QosEnforcementLevel = QosEnforcementLevel.ADVISORY_ONLY,
    val appliedOnRouter: Boolean = false,
    val routerDiagCode: String = "",
    val appliedRulesCount: Int = 0,
    val autoRolledBack: Boolean = false,
    val isBusy: Boolean = false,
    val isCheckingQosSupport: Boolean = false,
    val isMeasuringPing: Boolean = false,
    val qosProbe: RouterQosProbeResult? = null,
    val statusNoteEn: String = "",
    val statusNoteAr: String = "",
    val activationError: Boolean = false,
    val isTargetOffline: Boolean = false
)

@Serializable
data class GuestWifiState(
    val isEnabled: Boolean = false,
    val ssid: String = "Home_Guest",
    val password: String = "Guest2027!",
    val clientIsolation: Boolean = true,
    val maxSpeedMbps: Int = 0,
    val durationMinutes: Int = 0,
    val expiresAtMillis: Long = 0L
) {
    fun remainingMinutes(nowMillis: Long = System.currentTimeMillis()): Int {
        if (!isEnabled || expiresAtMillis <= nowMillis) return 0
        return ((expiresAtMillis - nowMillis) / 60_000L).toInt().coerceAtLeast(1)
    }

    fun wifiQrPayload(): String {
        val escapedSsid = ssid.replace(";", "\\;").replace(":", "\\:")
        val escapedPass = password.replace(";", "\\;").replace(":", "\\:")
        return "WIFI:T:WPA;S:$escapedSsid;P:$escapedPass;;"
    }
}

@Serializable
data class IspQuotaBundle(
    val name: String,
    val isMain: Boolean = true,
    val totalGb: Double = 0.0,
    val usedGb: Double = 0.0,
    val remainingGb: Double = 0.0,
    val expiresMillis: Long = 0L
)

data class IspQuotaSnapshot(
    val provider: IspProviderType = IspProviderType.WE_EGYPT,
    val maskedNumber: String = "",
    val ownerName: String = "",
    val planNameAr: String = "",
    val planNameEn: String = "",
    val totalGb: Double = 0.0,
    val usedGb: Double = 0.0,
    val remainingGb: Double = 0.0,
    val balanceEgp: Double? = null,
    val renewalCostEgp: Double? = null,
    val planDownMbps: Double? = null,
    val planUpMbps: Double? = null,
    val effectiveMillis: Long = 0L,
    val expiresMillis: Long = 0L,
    val remainingDaysHint: Int? = null,
    val bundles: List<IspQuotaBundle> = emptyList(),
    val landlineInfo: WeLandlineInfo? = null,
    val syncedAtMillis: Long = System.currentTimeMillis()
) {
    fun displayPlanName(isArabic: Boolean): String =
        if (isArabic) planNameAr.ifBlank { planNameEn } else planNameEn.ifBlank { planNameAr }
}

data class WeLandlineInfo(
    val number: String = "",
    val maskedNumber: String = "",
    val statusLabel: String = "",
    val isActive: Boolean = true,
    val hasUnpaidBill: Boolean = false,
    val balanceEgp: Double? = null
)

data class QuotaHistoryPoint(
    val timestampMillis: Long,
    val dayKey: String,
    val consumedGb: Double,
    val totalGb: Double,
    val remainingGb: Double,
    val source: String
)

data class DailyQuotaBar(
    val dayKey: String,
    val shortLabel: String,
    val usedGb: Double,
    val isToday: Boolean = false
)

data class QuotaRenewalReadiness(
    val balanceEgp: Double?,
    val renewalCostExVatEgp: Double?,
    val renewalCostIncVatEgp: Double?,
    val shortfallEgp: Double,
    val isReady: Boolean
)

@Serializable
data class QuotaSaverState(
    val isEnabled: Boolean = false,
    val autoEnableEnabled: Boolean = false,
    val autoEnableThresholdPercent: Int = 15,
    val previousSmartMode: String = "",
    val previousSpeedThresholdMbps: Double = 25.0,
    val activatedAtMillis: Long = 0L
)

data class IspAuthUiState(
    val provider: IspProviderType = IspProviderType.WE_EGYPT,
    val isLoading: Boolean = false,
    val isSyncing: Boolean = false,
    val captchaToken: String? = null,
    val captchaImageBase64: String? = null,
    val pendingLandline: String = "",
    val requiresReauth: Boolean = false,
    val errorKind: IspErrorKind = IspErrorKind.NONE,
    val errorMessageEn: String? = null,
    val errorMessageAr: String? = null
) {
    val awaitingCaptcha: Boolean
        get() = !captchaToken.isNullOrBlank() && !captchaImageBase64.isNullOrBlank()
}

@Serializable
data class QuotaState(
    val monthlyCapGb: Double = 250.0,
    val consumedGb: Double = 0.0,
    val renewalDayOfMonth: Int = 1,
    val alertAt75Enabled: Boolean = true,
    val alertAt90Enabled: Boolean = true,
    val estimatedDaysRemaining: Int = 30,
    val dailyAverageGb: Double = 0.0,
    val cycleStartMillis: Long = 0L,
    val nextRenewalMillis: Long = 0L,
    val daysUntilRenewal: Int = 30,
    val usageSource: QuotaUsageSource = QuotaUsageSource.MANUAL,
    val lastRouterRxBytes: Long = 0L,
    val lastRouterTxBytes: Long = 0L,
    val lastSyncedMillis: Long = 0L,
    val archivedLastCycleGb: Double = 0.0,
    val ispProvider: String = "",
    val ispPlanName: String = "",
    val ispMaskedNumber: String = "",
    val ispBalanceEgp: Double? = null,
    val ispRenewalCostEgp: Double? = null,
    val ispPlanSpeedDownMbps: Double? = null,
    val ispBundles: List<IspQuotaBundle> = emptyList(),
    val ispConnected: Boolean = false,
    val ispLastSyncedMillis: Long = 0L,
    val ispSessionValid: Boolean = false,
    val ispLandlineStatus: String = "",
    val ispLandlineHasDueBill: Boolean = false,
    val ispLandlineMaskedNumber: String = "",
    val ispAutoSyncEnabled: Boolean = false
) {
    val usagePercent: Float
        get() = if (monthlyCapGb <= 0.0) 0f else (consumedGb / monthlyCapGb).toFloat().coerceIn(0f, 1f)

    val remainingGb: Double
        get() = (monthlyCapGb - consumedGb).coerceAtLeast(0.0)

    val remainingPercent: Int
        get() = ((1f - usagePercent) * 100f).toInt().coerceIn(0, 100)

    val dailySafeBudgetGb: Double
        get() = if (daysUntilRenewal <= 0) remainingGb else (remainingGb / daysUntilRenewal.coerceAtLeast(1))
}

@Serializable
data class RouterSchedule(
    val id: Long = 0,
    val title: String,
    val type: ScheduleType,
    val targetId: String? = null, // Device MAC, Group name, AP BSSID, or null for Main Router
    val startHour: Int,
    val startMinute: Int,
    val endHour: Int? = null,
    val endMinute: Int? = null,
    val daysOfWeekMask: Int = 0b1111111, // Mon..Sun bitmask
    val enabled: Boolean = true,
    val syncToRouterNative: Boolean = true
)

@Serializable
data class TimelineEvent(
    val id: Long = 0,
    val timestampMillis: Long = System.currentTimeMillis(),
    val category: String,
    val titleEn: String,
    val titleAr: String,
    val detailEn: String,
    val detailAr: String,
    val severity: AuditSeverity = AuditSeverity.INFO
)

data class GitHubReleaseInfo(
    val tagName: String,
    val versionCode: Int,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val sha256Url: String?,
    val publishedAt: String
)

data class NetworkStatusSummary(
    val connectionMode: String = "LOCAL", // LOCAL, REMOTE, OFFLINE
    val gatewayIp: String = "192.168.1.1",
    val ssid: String = "",
    val routerModel: String = "Home Router",
    val activeDriverName: String = "AUTO",
    val isRouterAuthenticated: Boolean = false,
    val routerAuthMessage: String = "",
    val isReconnectingAfterReboot: Boolean = false,
    val rebootElapsedSeconds: Int = 0,
    val rebootExpectedSeconds: Int = 75,
    val rebootPhase: String = REBOOT_PHASE_IDLE,
    val rebootTargetName: String = "",
    val rebootTargetIp: String = "",
    val rebootTargetIsAp: Boolean = false
) {
    val rebootProgress: Float
        get() = when (rebootPhase) {
            REBOOT_PHASE_RECONNECTED -> 1f
            REBOOT_PHASE_IDLE -> 0f
            REBOOT_PHASE_SENDING -> 0.08f
            else -> (rebootElapsedSeconds.toFloat() / rebootExpectedSeconds.coerceAtLeast(1))
                .coerceIn(0.08f, 0.95f)
        }

    companion object {
        const val REBOOT_PHASE_IDLE = "IDLE"
        const val REBOOT_PHASE_SENDING = "SENDING"
        const val REBOOT_PHASE_WAITING_DOWN = "WAITING_DOWN"
        const val REBOOT_PHASE_REBOOTING = "REBOOTING"
        const val REBOOT_PHASE_RECONNECTED = "RECONNECTED"
        const val REBOOT_PHASE_TIMEOUT = "TIMEOUT"
    }
}

data class RouterAdminWebViewRequest(
    val url: String,
    val titleEn: String,
    val titleAr: String,
    val hintEn: String,
    val hintAr: String,
    val username: String = "",
    val password: String = ""
)

data class WifiRadioInfo(
    val band: String, // "2.4G" or "5G"
    val ssid: String = "",
    val password: String = "",
    val channel: Int = 0, // 0 = Auto
    val autoChannel: Boolean = false,
    val enabled: Boolean = true,
    val supported: Boolean = true
)

data class RouterWifiSettings(
    val radio24: WifiRadioInfo = WifiRadioInfo(band = "2.4G", channel = 6),
    val radio5: WifiRadioInfo = WifiRadioInfo(band = "5G", channel = 36),
    val hasDualBand: Boolean = true,
    val loadedFromRouter: Boolean = false
)

enum class DnsPresetCategory {
    SPEED, SECURITY, AD_BLOCK, FAMILY, PRIVACY
}

data class GlobalDnsPreset(
    val id: String,
    val name: String,
    val primaryIp: String,
    val secondaryIp: String,
    val category: DnsPresetCategory,
    val tagEn: String,
    val tagAr: String,
    val isFamilySafe: Boolean = false,
    val blocksAds: Boolean = false
)

data class WifiChannelScanReport(
    val channelCounts24: Map<Int, Int> = emptyMap(),
    val channelCounts5: Map<Int, Int> = emptyMap(),
    val recommendedChannel24: Int = 11,
    val recommendedChannel5: Int = 36,
    val totalNetworks24: Int = 0,
    val totalNetworks5: Int = 0,
    val scanSucceeded: Boolean = false,
    val scannedAtMillis: Long = System.currentTimeMillis()
)

