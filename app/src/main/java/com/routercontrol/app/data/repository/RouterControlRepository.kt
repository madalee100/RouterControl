/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.data.repository

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.routercontrol.app.core.network.DeviceDeduplicator
import com.routercontrol.app.core.network.DiscoveredGateway
import com.routercontrol.app.core.network.GatewayDiscovery
import com.routercontrol.app.core.network.OfflineLanScanner
import com.routercontrol.app.core.network.OuiVendorDatabase
import com.routercontrol.app.core.network.PlaceMatchEngine
import com.routercontrol.app.core.network.PlaceMatchOutcome
import com.routercontrol.app.core.network.RouterFingerprintCollector
import com.routercontrol.app.core.notifications.NotificationHelper
import com.routercontrol.app.core.remote.LocalRemoteAutoSwitcher
import com.routercontrol.app.core.security.KeystoreCryptoManager
import com.routercontrol.app.core.smarthome.AlexaLocalHueBridge
import com.routercontrol.app.core.smarthome.CloudRelayCommand
import com.routercontrol.app.core.smarthome.CloudRelayCommandResult
import com.routercontrol.app.core.smarthome.CreateHomeRequest
import com.routercontrol.app.core.smarthome.GoogleHomeShortcutPublisher
import com.routercontrol.app.core.smarthome.PairDeviceRequest
import com.routercontrol.app.core.smarthome.RelayConnectionState
import com.routercontrol.app.core.smarthome.RelayDeviceInfo
import com.routercontrol.app.core.smarthome.RelayPairingPayload
import com.routercontrol.app.core.smarthome.RouterLiveStateSnapshot
import com.routercontrol.app.core.smarthome.SmartHomeBridgeClient
import com.routercontrol.app.core.smarthome.SmartHomeCapabilityResolver
import com.routercontrol.app.core.smarthome.SmartHomeCapabilitySet
import com.routercontrol.app.core.smarthome.SmartHomeDeviceRole
import com.routercontrol.app.core.smarthome.SmartHomeExposurePrefs
import com.routercontrol.app.core.smarthome.SmartHomeUiState
import com.routercontrol.app.core.smarthome.UpdateSelfRequest
import com.routercontrol.app.core.smarthome.VirtualSmartSwitch
import com.routercontrol.app.service.RouterMonitorService
import com.routercontrol.app.service.SmartHomeRelayService
import com.routercontrol.app.core.updater.GitHubReleaseUpdater
import com.routercontrol.app.core.updater.UpdateCheckResult
import com.routercontrol.app.data.drivers.DriverActionResult
import com.routercontrol.app.data.drivers.RouterCredentials
import com.routercontrol.app.data.drivers.RouterDriverRegistry
import com.routercontrol.app.data.local.RouterControlDatabase
import com.routercontrol.app.data.isp.StoredCookie
import com.routercontrol.app.data.isp.WeFetchResult
import com.routercontrol.app.data.isp.WeIspQuotaClient
import com.routercontrol.app.data.isp.WeIspSession
import com.routercontrol.app.data.isp.WeLoginResult
import com.routercontrol.app.data.local.entity.AccessPointEntity
import com.routercontrol.app.data.local.entity.DeviceEntity
import com.routercontrol.app.data.local.entity.IgnoredNetworkEntity
import com.routercontrol.app.data.local.entity.QuotaSnapshotEntity
import com.routercontrol.app.data.local.entity.RouterProfileEntity
import com.routercontrol.app.data.local.entity.ScheduleEntity
import com.routercontrol.app.data.local.entity.TimelineEventEntity
import com.routercontrol.app.domain.audit.RouterAuditorEngine
import com.routercontrol.app.domain.backup.EncryptedBackupManager
import com.routercontrol.app.domain.backup.RouterBackupPayload
import com.routercontrol.app.domain.guest.TimedGuestWifiManager
import com.routercontrol.app.domain.mesh.AccessPointSanitizer
import com.routercontrol.app.domain.mesh.PlacementAdvisor
import com.routercontrol.app.domain.model.AccessPointNode
import com.routercontrol.app.domain.model.AppThemeMode
import com.routercontrol.app.domain.model.AuditFixType
import com.routercontrol.app.domain.model.AuditRecommendation
import com.routercontrol.app.domain.model.AuditReport
import com.routercontrol.app.domain.model.AuditSeverity
import com.routercontrol.app.domain.model.AwayDisplayMode
import com.routercontrol.app.domain.model.BandwidthSnapshot
import com.routercontrol.app.domain.model.CachedQosCapability
import com.routercontrol.app.domain.model.ClientDevice
import com.routercontrol.app.domain.model.DeviceCategory
import com.routercontrol.app.domain.model.DnsBenchmarkResult
import com.routercontrol.app.domain.model.GitHubReleaseInfo
import com.routercontrol.app.domain.model.GuestWifiState
import com.routercontrol.app.domain.model.IgnoredNetworkEntry
import com.routercontrol.app.domain.model.IspAuthUiState
import com.routercontrol.app.domain.model.IspErrorKind
import com.routercontrol.app.domain.model.IspProviderType
import com.routercontrol.app.domain.model.IspQuotaBundle
import com.routercontrol.app.domain.model.IspQuotaSnapshot
import com.routercontrol.app.domain.model.NetworkStatusSummary
import com.routercontrol.app.domain.model.PlacePromptState
import com.routercontrol.app.domain.model.QosEnforcementLevel
import com.routercontrol.app.domain.model.QuotaHistoryPoint
import com.routercontrol.app.domain.model.QuotaSaverState
import com.routercontrol.app.domain.model.QuotaState
import com.routercontrol.app.domain.model.QuotaUsageSource
import com.routercontrol.app.domain.model.RemoteAccessMode
import com.routercontrol.app.domain.model.RouterAdminWebViewRequest
import com.routercontrol.app.domain.model.RouterConfigSnapshot
import com.routercontrol.app.domain.model.RouterDriverType
import com.routercontrol.app.domain.model.RouterFingerprint
import com.routercontrol.app.domain.model.RouterProfile
import com.routercontrol.app.domain.model.RouterQosProbeResult
import com.routercontrol.app.domain.model.RouterQosRuleRef
import com.routercontrol.app.domain.model.RouterSchedule
import com.routercontrol.app.domain.model.RouterWifiSettings
import com.routercontrol.app.domain.model.ScheduleType
import com.routercontrol.app.domain.model.SmartModeApplyConfig
import com.routercontrol.app.domain.model.SmartModePreferences
import com.routercontrol.app.domain.model.SmartModeState
import com.routercontrol.app.domain.model.SmartModeType
import com.routercontrol.app.domain.model.TimelineEvent
import com.routercontrol.app.domain.model.WifiChannelScanReport
import com.routercontrol.app.domain.model.WifiRadioInfo
import com.routercontrol.app.domain.modes.SmartModesEngine
import com.routercontrol.app.core.work.DeviceResumeWorker
import com.routercontrol.app.core.work.IspQuotaSyncWorker
import com.routercontrol.app.ui.widgets.RouterGlanceWidget
import androidx.glance.appwidget.updateAll
import com.routercontrol.app.domain.monitor.AnomalyDetector
import com.routercontrol.app.domain.parental.AdultContentShieldEngine
import com.routercontrol.app.domain.parental.AdultContentShieldState
import com.routercontrol.app.domain.parental.FamilyShieldProvider
import com.routercontrol.app.domain.quota.MonthlyQuotaTracker
import com.routercontrol.app.domain.toolkit.NetworkToolkitEngine
import com.routercontrol.app.domain.toolkit.PingStats
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.Locale

private val Context.appPrefs by preferencesDataStore(name = "router_control_prefs")

@Serializable
private data class PlacePrefsBundle(
    val quota: QuotaState = QuotaState(),
    val quotaSaver: QuotaSaverState = QuotaSaverState(),
    val guestWifi: GuestWifiState = GuestWifiState(),
    val pausedGroups: Map<String, Long> = emptyMap(),
    val savedGroups: List<String> = emptyList(),
    val adultShieldEnabled: Boolean = false,
    val adultShieldProvider: String = FamilyShieldProvider.CLOUDFLARE_FAMILY.name
)

@OptIn(ExperimentalCoroutinesApi::class)
class RouterControlRepository(
    private val context: Context,
    private val db: RouterControlDatabase,
    private val crypto: KeystoreCryptoManager,
    private val gatewayDiscovery: GatewayDiscovery,
    private val lanScanner: OfflineLanScanner,
    private val driverRegistry: RouterDriverRegistry,
    private val remoteSwitcher: LocalRemoteAutoSwitcher,
    private val notifications: NotificationHelper,
    val auditor: RouterAuditorEngine,
    val smartModesEngine: SmartModesEngine,
    val guestWifiManager: TimedGuestWifiManager,
    val quotaTracker: MonthlyQuotaTracker,
    val toolkit: NetworkToolkitEngine,
    val anomalyDetector: AnomalyDetector,
    val backupManager: EncryptedBackupManager,
    val updater: GitHubReleaseUpdater,
    private val weIspClient: WeIspQuotaClient = WeIspQuotaClient(),
    private val fingerprintCollector: RouterFingerprintCollector = RouterFingerprintCollector(gatewayDiscovery, driverRegistry)
) {
    private val scopeExceptionHandler = CoroutineExceptionHandler { _, _ ->
        // Prevent background network failures (e.g. Wi-Fi dropping during reboot) from crashing the app
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + scopeExceptionHandler)

    private val _activeProfile = MutableStateFlow(RouterProfile(id = 1L, driverType = RouterDriverType.AUTO))
    val activeProfile: StateFlow<RouterProfile> = _activeProfile.asStateFlow()

    val allProfiles: Flow<List<RouterProfile>> = db.routerProfileDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    val ignoredNetworks: Flow<List<IgnoredNetworkEntry>> = db.ignoredNetworkDao().observeAll().map { list ->
        list.map { it.toDomain() }
    }

    private val _placePrompt = MutableStateFlow<PlacePromptState>(PlacePromptState.None)
    val placePrompt: StateFlow<PlacePromptState> = _placePrompt.asStateFlow()

    private val _awayDisplayMode = MutableStateFlow(AwayDisplayMode.READ_ONLY_CACHE)
    val awayDisplayMode: StateFlow<AwayDisplayMode> = _awayDisplayMode.asStateFlow()

    private val _isAwayFromActivePlace = MutableStateFlow(false)
    val isAwayFromActivePlace: StateFlow<Boolean> = _isAwayFromActivePlace.asStateFlow()

    private val _lastDetectedFingerprint = MutableStateFlow<RouterFingerprint?>(null)
    val lastDetectedFingerprint: StateFlow<RouterFingerprint?> = _lastDetectedFingerprint.asStateFlow()

    @Volatile
    private var dismissedPromptKey: String? = null
    @Volatile
    private var authFailedProfileIdThisSession: Long? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var networkChangeDebounceJob: Job? = null
    private val placeSwitchMutex = Mutex()

    private fun activeProfileId(): Long = _activeProfile.value.id.coerceAtLeast(1L)

    private val activeProfileIdFlow: Flow<Long> = _activeProfile
        .map { it.id.coerceAtLeast(1L) }
        .distinctUntilChanged()

    private val _networkStatus = MutableStateFlow(NetworkStatusSummary())
    val networkStatus: StateFlow<NetworkStatusSummary> = _networkStatus.asStateFlow()

    private val _rebootScreenVisible = MutableStateFlow(false)
    val rebootScreenVisible: StateFlow<Boolean> = _rebootScreenVisible.asStateFlow()

    private var rebootTrackerJob: Job? = null
    private var lastRebootTargetIp: String? = null
    private var lastRebootTargetPort: Int = 80
    private var lastRebootTargetName: String = ""
    private var lastRebootTargetIsAp: Boolean = false
    private var lastRebootExpectedSec: Int = 75

    private val _devices = MutableStateFlow<List<ClientDevice>>(emptyList())
    val devices: StateFlow<List<ClientDevice>> = _devices.asStateFlow()

    private val _isScanningDevices = MutableStateFlow(false)
    val isScanningDevices: StateFlow<Boolean> = _isScanningDevices.asStateFlow()

    private val _accessPoints = MutableStateFlow<List<AccessPointNode>>(emptyList())
    val accessPoints: StateFlow<List<AccessPointNode>> = _accessPoints.asStateFlow()

    private val _isDiscoveringAps = MutableStateFlow(false)
    val isDiscoveringAps: StateFlow<Boolean> = _isDiscoveringAps.asStateFlow()

    private val apDiscoveryMutex = Mutex()
    @Volatile
    private var lastVerifiedApSubnet: String? = null

    private val _bandwidth = MutableStateFlow(BandwidthSnapshot())
    val bandwidth: StateFlow<BandwidthSnapshot> = _bandwidth.asStateFlow()

    private val _isSpeedTesting = MutableStateFlow(false)
    val isSpeedTesting: StateFlow<Boolean> = _isSpeedTesting.asStateFlow()

    private val _speedHistory = MutableStateFlow<List<Double>>(emptyList())
    val speedHistory: StateFlow<List<Double>> = _speedHistory.asStateFlow()

    private val _routerConfig = MutableStateFlow(RouterConfigSnapshot())
    val routerConfig: StateFlow<RouterConfigSnapshot> = _routerConfig.asStateFlow()

    private val _auditReport = MutableStateFlow<AuditReport?>(null)
    val auditReport: StateFlow<AuditReport?> = _auditReport.asStateFlow()

    private val _wifiSettings = MutableStateFlow(RouterWifiSettings())
    val wifiSettings: StateFlow<RouterWifiSettings> = _wifiSettings.asStateFlow()

    private val _dnsBenchmarks = MutableStateFlow<List<DnsBenchmarkResult>>(emptyList())
    val dnsBenchmarks: StateFlow<List<DnsBenchmarkResult>> = _dnsBenchmarks.asStateFlow()

    private val _channelScanReport = MutableStateFlow<WifiChannelScanReport?>(null)
    val channelScanReport: StateFlow<WifiChannelScanReport?> = _channelScanReport.asStateFlow()

    private val _isLoadingWifiSettings = MutableStateFlow(false)
    val isLoadingWifiSettings: StateFlow<Boolean> = _isLoadingWifiSettings.asStateFlow()

    private val _isBenchmarkingDns = MutableStateFlow(false)
    val isBenchmarkingDns: StateFlow<Boolean> = _isBenchmarkingDns.asStateFlow()

    private val _isScanningChannels = MutableStateFlow(false)
    val isScanningChannels: StateFlow<Boolean> = _isScanningChannels.asStateFlow()

    private val _isApplyingRouterSetting = MutableStateFlow(false)
    val isApplyingRouterSetting: StateFlow<Boolean> = _isApplyingRouterSetting.asStateFlow()

    private val _smartMode = MutableStateFlow(SmartModeState())
    val smartMode: StateFlow<SmartModeState> = _smartMode.asStateFlow()

    private val _smartModePrefs = MutableStateFlow(SmartModePreferences())
    val smartModePrefs: StateFlow<SmartModePreferences> = _smartModePrefs.asStateFlow()

    private val _ownedQosRules = MutableStateFlow<List<RouterQosRuleRef>>(emptyList())
    val ownedQosRules: StateFlow<List<RouterQosRuleRef>> = _ownedQosRules.asStateFlow()

    private val _cachedQosCapability = MutableStateFlow<CachedQosCapability?>(null)
    val cachedQosCapability: StateFlow<CachedQosCapability?> = _cachedQosCapability.asStateFlow()

    private val _isApplyingSmartMode = MutableStateFlow(false)
    val isApplyingSmartMode: StateFlow<Boolean> = _isApplyingSmartMode.asStateFlow()

    private val _guestWifi = MutableStateFlow(GuestWifiState())
    val guestWifi: StateFlow<GuestWifiState> = _guestWifi.asStateFlow()

    private val _isTogglingGuestWifi = MutableStateFlow(false)
    val isTogglingGuestWifi: StateFlow<Boolean> = _isTogglingGuestWifi.asStateFlow()

    @Volatile
    private var lastLocalGuestChangeAtMs: Long = 0L

    private val _quota = MutableStateFlow(QuotaState())
    val quota: StateFlow<QuotaState> = _quota.asStateFlow()

    private val _quotaSaver = MutableStateFlow(QuotaSaverState())
    val quotaSaver: StateFlow<QuotaSaverState> = _quotaSaver.asStateFlow()

    val quotaHistory: Flow<List<QuotaHistoryPoint>> = activeProfileIdFlow.flatMapLatest { pid ->
        db.quotaSnapshotDao().observeByProfile(pid).map { rows ->
            rows.map {
                QuotaHistoryPoint(
                    timestampMillis = it.timestampMillis,
                    dayKey = it.dayKey,
                    consumedGb = it.consumedGb,
                    totalGb = it.totalGb,
                    remainingGb = it.remainingGb,
                    source = it.source
                )
            }
        }
    }

    private val _ispAuthState = MutableStateFlow(IspAuthUiState())
    val ispAuthState: StateFlow<IspAuthUiState> = _ispAuthState.asStateFlow()

    private val ispSyncMutex = Mutex()
    private val ispJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private data class PendingWeAuth(
        val landline: String,
        val password: String,
        val rememberPassword: Boolean,
        val captchaToken: String,
        val seedCookies: List<StoredCookie>
    )

    @Volatile
    private var pendingWeAuth: PendingWeAuth? = null

    private val adultShieldEngine = AdultContentShieldEngine()
    private val _adultShield = MutableStateFlow(AdultContentShieldState())
    val adultShield: StateFlow<AdultContentShieldState> = _adultShield.asStateFlow()

    private val _alexaBridgeEnabled = MutableStateFlow(false)
    val alexaBridgeEnabled: StateFlow<Boolean> = _alexaBridgeEnabled.asStateFlow()

    val smartHomeBridgeClient = SmartHomeBridgeClient()
    private val smartHomeCommandMutex = Mutex()
    @Volatile
    private var isExecutingSmartHomeCommand = false
    @Volatile
    private var cachedEncryptedSmartHomeToken: String = ""

    private val _smartHomeState = MutableStateFlow(
        SmartHomeUiState(
            deviceRole = SmartHomeDeviceRole.CONTROLLER,
            thisDeviceName = buildFriendlyDeviceName()
        )
    )
    val smartHomeState: StateFlow<SmartHomeUiState> = _smartHomeState.asStateFlow()

    private val _liveGuardEnabled = MutableStateFlow(false)
    val liveGuardEnabled: StateFlow<Boolean> = _liveGuardEnabled.asStateFlow()

    private val _notifyAllConnections = MutableStateFlow(true)
    val notifyAllConnections: StateFlow<Boolean> = _notifyAllConnections.asStateFlow()

    private val _pausedGroups = MutableStateFlow<Map<String, Long>>(emptyMap())
    val pausedGroups: StateFlow<Map<String, Long>> = _pausedGroups.asStateFlow()

    private val _savedGroups = MutableStateFlow<List<String>>(emptyList())
    val savedGroups: StateFlow<List<String>> = _savedGroups.asStateFlow()

    private val activeResumeTimers = mutableMapOf<String, Job>()
    private val previouslyOnlineMacs = mutableSetOf<String>()
    private val previousDeviceNetworkByMac = mutableMapOf<String, String>()
    private var hasConnectionBaseline = false
    @Volatile
    private var isInitializedForWorker = false

    private val _speedThresholdMbps = MutableStateFlow(25.0)
    val speedThresholdMbps: StateFlow<Double> = _speedThresholdMbps.asStateFlow()

    private val _lastActionBanner = MutableStateFlow<String?>(null)
    val lastActionBanner: StateFlow<String?> = _lastActionBanner.asStateFlow()

    private val _webViewFallbackRequest = MutableStateFlow<RouterAdminWebViewRequest?>(null)
    val webViewFallbackRequest: StateFlow<RouterAdminWebViewRequest?> = _webViewFallbackRequest.asStateFlow()

    private val _availableUpdate = MutableStateFlow<GitHubReleaseInfo?>(null)
    val availableUpdate: StateFlow<GitHubReleaseInfo?> = _availableUpdate.asStateFlow()

    private val _updateDownloadProgress = MutableStateFlow(-1f)
    val updateDownloadProgress: StateFlow<Float> = _updateDownloadProgress.asStateFlow()

    private val _updateDismissedTag = MutableStateFlow<String?>(null)
    val updateDismissedTag: StateFlow<String?> = _updateDismissedTag.asStateFlow()

    val schedules: Flow<List<RouterSchedule>> = activeProfileIdFlow.flatMapLatest { pid ->
        db.scheduleDao().observeByProfile(pid).map { list ->
            list.map { it.toDomain() }
        }
    }

    val timeline: Flow<List<TimelineEvent>> = activeProfileIdFlow.flatMapLatest { pid ->
        db.timelineDao().observeRecentByProfile(pid).map { list ->
            list.map { it.toDomain() }
        }
    }

    val themeMode: Flow<AppThemeMode> = context.appPrefs.data.map { prefs ->
        val raw = prefs[KEY_THEME] ?: AppThemeMode.LIGHT.name
        runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.LIGHT)
    }

    val accentSeedArgb: Flow<Long> = context.appPrefs.data.map { prefs ->
        prefs[KEY_ACCENT_SEED_ARGB] ?: 0xFF4F8A78L
    }

    val biometricLockEnabled: Flow<Boolean> = context.appPrefs.data.map { it[KEY_BIOMETRIC] ?: false }
    val hapticsEnabled: Flow<Boolean> = context.appPrefs.data.map { it[KEY_HAPTICS_ENABLED] ?: true }
    val onboardingCompleted: Flow<Boolean> = context.appPrefs.data.map { it[KEY_ONBOARDING_DONE] ?: false }
    val autoCheckUpdates: Flow<Boolean> = context.appPrefs.data.map { it[KEY_AUTO_UPDATES] ?: true }
    val githubRepoSlug: Flow<String> = context.appPrefs.data.map {
        it[KEY_GITHUB_REPO] ?: "madalee100/RouterControl"
    }

    val alexaBridge: AlexaLocalHueBridge by lazy {
        AlexaLocalHueBridge(
            context = context,
            localIpProvider = { gatewayDiscovery.discover().localIp },
            switchesProvider = { getExposedSmartSwitches() },
            onSwitchCommand = { sw, turnOn -> handleAlexaSwitchCommand(sw, turnOn) }
        )
    }

    fun getLocalBridgeEndpoint(): String = "http://${gatewayDiscovery.discover().localIp}:${alexaBridge.httpPort}"

    fun getExposedSmartSwitches(): List<VirtualSmartSwitch> =
        AlexaLocalHueBridge.buildDefaultSwitches(
            activeMode = _smartMode.value.activeMode,
            guestWifiEnabled = _guestWifi.value.isEnabled,
            mainWifiEnabled = _routerConfig.value.wifiEnabled,
            accessPoints = _accessPoints.value
        ).map { sw ->
            if (sw.actionType == "TOGGLE_ADULT_SHIELD") sw.copy(isOn = _adultShield.value.isEnabled) else sw
        }

    suspend fun triggerSmartSwitchManually(sw: VirtualSmartSwitch, turnOn: Boolean) {
        handleAlexaSwitchCommand(sw, turnOn)
    }

    fun syncGoogleHomeShortcuts(): Int {
        val count = GoogleHomeShortcutPublisher.publishDynamicShortcuts(context, _accessPoints.value)
        postBanner("Synced $count voice shortcuts to Google Assistant & Google Home Routines")
        return count
    }

    private fun placeBundleKey(profileId: Long) = stringPreferencesKey("place_bundle_${profileId.coerceAtLeast(1L)}")
    private fun placeWeSessionKey(profileId: Long) = stringPreferencesKey("place_we_enc_session_${profileId.coerceAtLeast(1L)}")
    private fun placeSmartModePrefsKey(profileId: Long) = stringPreferencesKey("place_smart_mode_prefs_${profileId.coerceAtLeast(1L)}")
    private fun placeOwnedQosRulesKey(profileId: Long) = stringPreferencesKey("place_owned_qos_rules_${profileId.coerceAtLeast(1L)}")
    private fun placeQosCacheKey(profileId: Long) = stringPreferencesKey("place_qos_capability_${profileId.coerceAtLeast(1L)}")

    private fun hydrateQuotaFromPrefs(prefs: androidx.datastore.preferences.core.Preferences): QuotaState {
        val savedBundles = prefs[KEY_QUOTA_ISP_BUNDLES_JSON]?.let { raw ->
            runCatching { ispJson.decodeFromString<List<IspQuotaBundle>>(raw) }.getOrNull()
        } ?: emptyList()
        val hasEncryptedWeSession = !prefs[KEY_WE_ENC_SESSION].isNullOrBlank()
        return QuotaState(
            monthlyCapGb = prefs[KEY_QUOTA_CAP] ?: 250.0,
            consumedGb = prefs[KEY_QUOTA_CONSUMED_GB] ?: 0.0,
            renewalDayOfMonth = prefs[KEY_QUOTA_RENEWAL] ?: 1,
            cycleStartMillis = prefs[KEY_QUOTA_CYCLE_START] ?: 0L,
            nextRenewalMillis = prefs[KEY_QUOTA_NEXT_RENEWAL] ?: 0L,
            lastRouterRxBytes = prefs[KEY_QUOTA_LAST_RX] ?: 0L,
            lastRouterTxBytes = prefs[KEY_QUOTA_LAST_TX] ?: 0L,
            lastSyncedMillis = prefs[KEY_QUOTA_LAST_SYNCED] ?: 0L,
            archivedLastCycleGb = prefs[KEY_QUOTA_ARCHIVED_GB] ?: 0.0,
            usageSource = runCatching {
                QuotaUsageSource.valueOf(prefs[KEY_QUOTA_SOURCE] ?: QuotaUsageSource.MANUAL.name)
            }.getOrDefault(QuotaUsageSource.MANUAL),
            ispProvider = prefs[KEY_QUOTA_ISP_PROVIDER] ?: "",
            ispPlanName = prefs[KEY_QUOTA_ISP_PLAN_NAME] ?: "",
            ispMaskedNumber = prefs[KEY_QUOTA_ISP_MASKED_NUM] ?: "",
            ispBalanceEgp = prefs[KEY_QUOTA_ISP_BALANCE],
            ispRenewalCostEgp = prefs[KEY_QUOTA_ISP_RENEWAL_COST],
            ispPlanSpeedDownMbps = prefs[KEY_QUOTA_ISP_SPEED_DOWN],
            ispBundles = savedBundles,
            ispConnected = (prefs[KEY_QUOTA_ISP_CONNECTED] ?: false) && hasEncryptedWeSession,
            ispLastSyncedMillis = prefs[KEY_QUOTA_ISP_LAST_SYNCED] ?: 0L,
            ispSessionValid = (prefs[KEY_QUOTA_ISP_SESSION_VALID] ?: false) && hasEncryptedWeSession,
            ispLandlineStatus = prefs[KEY_QUOTA_ISP_LANDLINE_STATUS] ?: "",
            ispLandlineHasDueBill = prefs[KEY_QUOTA_ISP_LANDLINE_DUE] ?: false,
            ispLandlineMaskedNumber = prefs[KEY_QUOTA_ISP_LANDLINE_NUM] ?: "",
            ispAutoSyncEnabled = prefs[KEY_QUOTA_ISP_AUTO_SYNC] ?: false
        )
    }

    private fun hydrateQuotaSaverFromPrefs(prefs: androidx.datastore.preferences.core.Preferences): QuotaSaverState =
        QuotaSaverState(
            isEnabled = prefs[KEY_QUOTA_SAVER_ON] ?: false,
            autoEnableEnabled = prefs[KEY_QUOTA_SAVER_AUTO] ?: false,
            autoEnableThresholdPercent = (prefs[KEY_QUOTA_SAVER_THRESHOLD] ?: 15).coerceIn(5, 50),
            previousSmartMode = prefs[KEY_QUOTA_SAVER_PREV_MODE] ?: "",
            previousSpeedThresholdMbps = prefs[KEY_QUOTA_SAVER_PREV_SPEED] ?: 25.0,
            activatedAtMillis = prefs[KEY_QUOTA_SAVER_ACTIVATED_AT] ?: 0L
        )

    private suspend fun persistCurrentPlaceBundle(profileId: Long = activeProfileId()) {
        val bundle = PlacePrefsBundle(
            quota = _quota.value,
            quotaSaver = _quotaSaver.value,
            guestWifi = _guestWifi.value,
            pausedGroups = _pausedGroups.value,
            savedGroups = _savedGroups.value,
            adultShieldEnabled = _adultShield.value.isEnabled,
            adultShieldProvider = _adultShield.value.provider.name
        )
        val encoded = runCatching { ispJson.encodeToString(bundle) }.getOrNull() ?: return
        context.appPrefs.edit { it[placeBundleKey(profileId)] = encoded }
    }

    /**
     * Loads per-place state (WE Quota, Quota Saver, Guest Wi-Fi, Groups, Adult Shield) for [profileId].
     * Seamlessly migrates pre-v2.1 flat DataStore keys into the user's primary place on first upgrade.
     */
    private suspend fun loadPlaceStateForProfile(
        profileId: Long,
        prefs: androidx.datastore.preferences.core.Preferences,
        allowLegacyMigration: Boolean = true
    ) {
        val existingJson = prefs[placeBundleKey(profileId)]
        var migratedLegacy = false
        val rawBundle = if (!existingJson.isNullOrBlank()) {
            runCatching { ispJson.decodeFromString<PlacePrefsBundle>(existingJson) }.getOrDefault(PlacePrefsBundle())
        } else if (allowLegacyMigration && prefs[KEY_LEGACY_PLACE_MIGRATED_ID] == null) {
            migratedLegacy = true
            val guestExp = prefs[KEY_GUEST_EXPIRES] ?: 0L
            val savedGuestEnabled = prefs[KEY_GUEST_ENABLED] ?: false
            val guestEnabled = savedGuestEnabled && (guestExp == 0L || guestExp > System.currentTimeMillis())
            PlacePrefsBundle(
                quota = hydrateQuotaFromPrefs(prefs),
                quotaSaver = hydrateQuotaSaverFromPrefs(prefs),
                guestWifi = GuestWifiState(
                    isEnabled = guestEnabled,
                    ssid = prefs[KEY_GUEST_SSID] ?: "Home_Guest",
                    password = prefs[KEY_GUEST_PASS] ?: "Guest2027!",
                    clientIsolation = prefs[KEY_GUEST_ISOLATION] ?: true,
                    maxSpeedMbps = prefs[KEY_GUEST_MAX_SPEED] ?: 0,
                    durationMinutes = prefs[KEY_GUEST_DURATION] ?: 0,
                    expiresAtMillis = if (guestEnabled) guestExp else 0L
                ),
                pausedGroups = decodePausedGroups(prefs[KEY_PAUSED_GROUPS_JSON]),
                savedGroups = decodeSavedGroups(prefs[KEY_SAVED_GROUPS_JSON]),
                adultShieldEnabled = prefs[KEY_ADULT_SHIELD_ON] ?: false,
                adultShieldProvider = prefs[KEY_ADULT_SHIELD_PROVIDER] ?: FamilyShieldProvider.CLOUDFLARE_FAMILY.name
            )
        } else {
            PlacePrefsBundle()
        }

        if (migratedLegacy) {
            val legacyWeEnc = prefs[KEY_WE_ENC_SESSION].orEmpty()
            context.appPrefs.edit {
                if (legacyWeEnc.isNotBlank() && it[placeWeSessionKey(profileId)].isNullOrBlank()) {
                    it[placeWeSessionKey(profileId)] = legacyWeEnc
                }
                it[KEY_LEGACY_PLACE_MIGRATED_ID] = profileId
            }
        }

        val hasPlaceWeSession = !context.appPrefs.data.first()[placeWeSessionKey(profileId)].isNullOrBlank()
        var loadedQuota = rawBundle.quota.copy(
            ispConnected = rawBundle.quota.ispConnected && hasPlaceWeSession,
            ispSessionValid = rawBundle.quota.ispSessionValid && hasPlaceWeSession
        )
        if (prefs[KEY_QUOTA_BG_SYNC_MIGRATED] != true) {
            loadedQuota = loadedQuota.copy(ispAutoSyncEnabled = false)
            context.appPrefs.edit { it[KEY_QUOTA_BG_SYNC_MIGRATED] = true }
        }
        val (rolledQuota, didResetOnLaunch) = quotaTracker.rollOverCycleIfDue(loadedQuota)
        _quota.value = rolledQuota
        _quotaSaver.value = rawBundle.quotaSaver
        val g = rawBundle.guestWifi
        val gEnabled = g.isEnabled && (g.expiresAtMillis == 0L || g.expiresAtMillis > System.currentTimeMillis())
        _guestWifi.value = g.copy(isEnabled = gEnabled, expiresAtMillis = if (gEnabled) g.expiresAtMillis else 0L)
        _pausedGroups.value = rawBundle.pausedGroups
        _savedGroups.value = rawBundle.savedGroups
        _adultShield.value = adultShieldEngine.buildState(
            rawBundle.adultShieldEnabled,
            FamilyShieldProvider.CLOUDFLARE_FAMILY,
            appliedNatively = true
        )

        val smPrefsRaw = prefs[placeSmartModePrefsKey(profileId)].orEmpty()
        _smartModePrefs.value = if (smPrefsRaw.isNotBlank()) {
            runCatching { ispJson.decodeFromString<SmartModePreferences>(smPrefsRaw) }
                .getOrDefault(SmartModePreferences())
        } else {
            SmartModePreferences()
        }
        val ownedRaw = prefs[placeOwnedQosRulesKey(profileId)].orEmpty()
        _ownedQosRules.value = if (ownedRaw.isNotBlank()) {
            runCatching { ispJson.decodeFromString<List<RouterQosRuleRef>>(ownedRaw) }
                .getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val qosCacheRaw = prefs[placeQosCacheKey(profileId)].orEmpty()
        val cachedCap = if (qosCacheRaw.isNotBlank()) {
            runCatching { ispJson.decodeFromString<CachedQosCapability>(qosCacheRaw) }.getOrNull()
        } else {
            null
        }
        _cachedQosCapability.value = cachedCap
        _smartMode.value = _smartMode.value.copy(
            qosProbe = cachedCap?.probe,
            enforcementLevel = cachedCap?.probe?.enforcementLevel ?: QosEnforcementLevel.ADVISORY_ONLY,
            routerDiagCode = cachedCap?.probe?.diagCode.orEmpty()
        )

        if (migratedLegacy || didResetOnLaunch || loadedQuota.nextRenewalMillis == 0L) {
            persistCurrentPlaceBundle(profileId)
        }
        if (didResetOnLaunch && _quotaSaver.value.isEnabled) {
            setQuotaSaverEnabled(false)
        }
        if (rolledQuota.ispConnected && rolledQuota.ispAutoSyncEnabled) {
            IspQuotaSyncWorker.schedule(context)
        } else {
            IspQuotaSyncWorker.cancel(context)
        }
    }

    suspend fun ensureInitializedForWorker() {
        if (isInitializedForWorker) return
        val prefs = context.appPrefs.data.first()
        _notifyAllConnections.value = prefs[KEY_NOTIFY_ALL_CONNECTIONS] ?: true
        _liveGuardEnabled.value = prefs[KEY_LIVE_GUARD] ?: false
        _speedThresholdMbps.value = prefs[KEY_SPEED_THRESHOLD] ?: 25.0
        _awayDisplayMode.value = runCatching {
            AwayDisplayMode.valueOf(prefs[KEY_AWAY_DISPLAY_MODE] ?: AwayDisplayMode.READ_ONLY_CACHE.name)
        }.getOrDefault(AwayDisplayMode.READ_ONLY_CACHE)
        db.routerProfileDao().getActive()?.let { _activeProfile.value = it.toDomain() }
        loadPlaceStateForProfile(activeProfileId(), prefs)
        loadSmartHomePrefs(prefs)
        isInitializedForWorker = true
    }

    suspend fun initialize() {
        notifications.ensureChannelsCreated()
        val prefs = context.appPrefs.data.first()
        _speedThresholdMbps.value = prefs[KEY_SPEED_THRESHOLD] ?: 25.0
        _alexaBridgeEnabled.value = false
        _liveGuardEnabled.value = prefs[KEY_LIVE_GUARD] ?: false
        _notifyAllConnections.value = prefs[KEY_NOTIFY_ALL_CONNECTIONS] ?: true
        _awayDisplayMode.value = runCatching {
            AwayDisplayMode.valueOf(prefs[KEY_AWAY_DISPLAY_MODE] ?: AwayDisplayMode.READ_ONLY_CACHE.name)
        }.getOrDefault(AwayDisplayMode.READ_ONLY_CACHE)

        // 1. Resolve active Place FIRST so all per-place DataStore & Room state loads for the right profileId
        val savedProfile = db.routerProfileDao().getActive() ?: db.routerProfileDao().getAll().firstOrNull()
        if (savedProfile != null) {
            if (!savedProfile.isActive) db.routerProfileDao().setActive(savedProfile.id)
            _activeProfile.value = savedProfile.toDomain().copy(isActive = true)
        } else {
            val gw = gatewayDiscovery.discover()
            val defaultProfile = RouterProfile(
                name = "Home Router",
                gatewayIp = gw.gatewayIp,
                wifiSsid = gw.ssid,
                driverType = RouterDriverType.AUTO,
                isActive = true
            )
            val id = db.routerProfileDao().upsert(defaultProfile.toEntity())
            _activeProfile.value = defaultProfile.copy(id = id)
        }

        val pid = activeProfileId()
        loadPlaceStateForProfile(pid, prefs)

        // Seed realistic default schedules on first launch for this place if empty
        if (db.scheduleDao().getEnabledByProfile(pid).isEmpty()) {
            db.scheduleDao().upsert(
                ScheduleEntity(
                    profileId = pid,
                    title = "Night Wi-Fi Sleep",
                    type = ScheduleType.WIFI_SLEEP.name,
                    targetId = null,
                    startHour = 1,
                    startMinute = 30,
                    endHour = 7,
                    endMinute = 0,
                    daysOfWeekMask = 0b1111111,
                    enabled = false,
                    syncToRouterNative = true
                )
            )
            db.scheduleDao().upsert(
                ScheduleEntity(
                    profileId = pid,
                    title = "Weekly Friday 4 AM Reboot",
                    type = ScheduleType.AUTO_REBOOT.name,
                    targetId = null,
                    startHour = 4,
                    startMinute = 0,
                    endHour = null,
                    endMinute = null,
                    daysOfWeekMask = 0b0010000,
                    enabled = true,
                    syncToRouterNative = false
                )
            )
        }

        val gwInit = gatewayDiscovery.discover()
        val savedApsRaw = db.accessPointDao().getByProfile(pid).map { PlacementAdvisor.enrichAccessPoint(it.toDomain()) }
        val sanitizedAps = AccessPointSanitizer.sanitizeCachedAccessPoints(
            saved = savedApsRaw,
            subnetPrefix = if (gwInit.isOnWifi) gwInit.subnetPrefix else "",
            gatewayIp = _activeProfile.value.gatewayIp.ifBlank { gwInit.gatewayIp }
        )
        if (gwInit.isOnWifi && sanitizedAps.size < savedApsRaw.size) {
            val keepIds = sanitizedAps.mapNotNull { it.id.takeIf { id -> id > 0L } }
            if (keepIds.isEmpty()) db.accessPointDao().deleteByProfile(pid)
            else db.accessPointDao().deleteNotInIds(pid, keepIds)
        }
        _accessPoints.value = sanitizedAps

        // Automatic self-healing cache migration (v2.0.3): purges stale uncustomized synthetic-MAC
        // rows left over from pre-v2.0.2 mobile-data scans and fixes misclassified network switches
        // so upgrading users never need to manually Clear App Data.
        if (prefs[KEY_AUTO_CLEAN_CACHE_V203] != true) {
            runCatching {
                val cachedAll = db.deviceDao().getByProfile(pid).map { it.toDomain() }
                val pollutedMacs = DeviceDeduplicator.findPollutedCacheMacsToPrune(
                    knownDevices = cachedAll,
                    activeSubnetPrefix = if (gwInit.isOnWifi) gwInit.subnetPrefix else ""
                )
                if (pollutedMacs.isNotEmpty()) {
                    pollutedMacs.chunked(200).forEach { chunk ->
                        db.deviceDao().deleteByMacs(pid, chunk)
                    }
                }
                // Repair previously misclassified network switches (e.g. switch0baaca saved as CONSOLE)
                cachedAll
                    .filter { it.mac !in pollutedMacs && it.category == DeviceCategory.CONSOLE }
                    .forEach { dev ->
                        val combined = "${dev.customName} ${dev.hostname}".trim()
                        if (combined.isNotBlank() && !ClientDevice.matchesConsoleName(combined)) {
                            val rechecked = com.routercontrol.app.core.network.OuiVendorDatabase.lookup(dev.mac, dev.hostname)
                            db.deviceDao().setCategory(pid, dev.mac, rechecked.defaultCategory.name)
                        }
                    }
                context.appPrefs.edit { it[KEY_AUTO_CLEAN_CACHE_V203] = true }
            }
        }

        loadSmartHomePrefs(prefs)
        refreshEffectiveSmartHomeCapabilities()

        isInitializedForWorker = true
        // Reschedule any pending timed pause timers persisted before app restart
        restorePendingPauseTimers()
        if (_liveGuardEnabled.value) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, RouterMonitorService::class.java))
            }
        }
        // Strictly starts SmartHomeRelayService ONLY on dedicated HOME_RELAY_HUB devices (never on Primary Phone)
        startRelayHubServiceIfDedicatedHub()
        // Refresh router devices FIRST so LAN AP discovery has the router's authoritative device table
        refreshAll()
        if (gwInit.isOnWifi && !_isAwayFromActivePlace.value) {
            runCatching { discoverAccessPoints() }
        }
        runFullAudit()
    }

    suspend fun ensureAccessPointsVerified() {
        val gw = gatewayDiscovery.discover()
        if (!gw.isOnWifi || gw.subnetPrefix.isBlank()) return
        if (lastVerifiedApSubnet != gw.subnetPrefix) {
            runCatching { discoverAccessPoints() }
        }
    }

    suspend fun scanDevicesUnified() {
        if (_isScanningDevices.value) return
        _isScanningDevices.value = true
        try {
            val gw = gatewayDiscovery.discover()
            val profile = _activeProfile.value
            val resolved = remoteSwitcher.resolveEndpoint(profile, gw.ssid, gw.isOnWifi, gw.isOnWifi)
            val isAr = Locale.getDefault().language.startsWith("ar")
            if (!gw.isOnWifi && !resolved.isRemote) {
                refreshAllInternal(includeLanSweep = false, pruneUncustomizedOffline = false)
                postBanner(
                    if (isAr) "اتصل بشبكة Wi-Fi لفحص أجهزة الراوتر (أنت على بيانات الهاتف حالياً)"
                    else "Connect to Wi-Fi to scan local router devices (currently on mobile data)"
                )
                return
            }
            refreshAllInternal(includeLanSweep = true, pruneUncustomizedOffline = true)
            val total = _devices.value.size
            val online = _devices.value.count { it.isOnline && !it.isBlocked }
            postBanner(
                if (isAr) "تم تحديث الشبكة الموحدة: $online متصل الآن (إجمالي $total جهاز)"
                else "Unified network scan complete: $online online ($total total)"
            )
        } finally {
            _isScanningDevices.value = false
        }
    }

    private suspend fun fetchAccessPointDevices(
        profile: RouterProfile,
        gatewayIp: String
    ): List<ClientDevice> = coroutineScope {
        val aps = _accessPoints.value
        if (aps.isEmpty()) return@coroutineScope emptyList()

        val perApResults = aps.map { ap ->
            async(Dispatchers.IO) {
                if (ap.ipAddress.isBlank() || ap.ipAddress == gatewayIp || ap.ipAddress == profile.gatewayIp) {
                    return@async ap.bssid to emptyList<ClientDevice>()
                }
                if (ap.driverType == RouterDriverType.GENERIC || ap.driverType == RouterDriverType.AUTO) {
                    return@async ap.bssid to emptyList<ClientDevice>()
                }
                val user = if (ap.useMainRouterCredentials) {
                    crypto.decrypt(profile.encryptedUsername)
                } else {
                    crypto.decrypt(ap.encryptedUsername)
                }
                val pass = if (ap.useMainRouterCredentials) {
                    crypto.decrypt(profile.encryptedPassword)
                } else {
                    crypto.decrypt(ap.encryptedPassword)
                }
                if (pass.isBlank() && user.isBlank()) {
                    return@async ap.bssid to emptyList<ClientDevice>()
                }
                val apDriver = driverRegistry.getDriver(ap.driverType)
                val apCreds = RouterCredentials(
                    baseUrl = "http://${ap.ipAddress}",
                    username = user,
                    password = pass
                )
                val clients = runCatching {
                    apDriver.login(apCreds)
                    apDriver.getConnectedDevices(apCreds)
                }.getOrDefault(emptyList())
                    // Only accept real hardware MACs reported natively by the AP API.
                    // Never allow an AP driver's fallback LAN subnet scan (synthetic 02:A1: MACs)
                    // to bypass filterLanSweepAgainstRouter or stack duplicate ghosts on top of router devices!
                    .filter {
                        !OfflineLanScanner.isSyntheticMac(it.mac) &&
                            it.ip != gatewayIp &&
                            it.ip != profile.gatewayIp &&
                            it.ip != ap.ipAddress
                    }
                    .map { dev ->
                        dev.copy(
                            connectedApBssid = ap.bssid.uppercase(),
                            band = if (dev.band.isBlank() || dev.band.equals("Ethernet", ignoreCase = true)) {
                                ap.band.ifBlank { "Wi-Fi" }
                            } else {
                                dev.band
                            }
                        )
                    }
                ap.bssid to clients
            }
        }.awaitAll()

        val countsByBssid = perApResults.associate { (bssid, list) ->
            bssid.uppercase() to list.count { it.isOnline }
        }
        if (countsByBssid.isNotEmpty()) {
            _accessPoints.value = _accessPoints.value.map { ap ->
                val liveCount = countsByBssid[ap.bssid.uppercase()]
                if (liveCount != null) ap.copy(connectedClientsCount = liveCount) else ap
            }
        }
        perApResults.flatMap { it.second }
    }

    suspend fun refreshAll(includeLanSweep: Boolean = true) {
        val phase = _networkStatus.value.rebootPhase
        if (phase == NetworkStatusSummary.REBOOT_PHASE_SENDING ||
            phase == NetworkStatusSummary.REBOOT_PHASE_WAITING_DOWN ||
            phase == NetworkStatusSummary.REBOOT_PHASE_REBOOTING ||
            _webViewFallbackRequest.value != null ||
            _isTogglingGuestWifi.value ||
            _isApplyingSmartMode.value ||
            isExecutingSmartHomeCommand
        ) {
            return
        }
        val startedScanHere = !_isScanningDevices.value
        if (startedScanHere) _isScanningDevices.value = true
        try {
            refreshAllInternal(includeLanSweep = includeLanSweep, pruneUncustomizedOffline = false)
        } finally {
            if (startedScanHere) _isScanningDevices.value = false
        }
    }

    private suspend fun refreshAllInternal(
        includeLanSweep: Boolean,
        pruneUncustomizedOffline: Boolean = false
    ) {
        val gw = gatewayDiscovery.discover()
        val initialProfile = _activeProfile.value
        val initialResolved = remoteSwitcher.resolveEndpoint(
            profile = initialProfile,
            currentWifiSsid = gw.ssid,
            isOnWifi = gw.isOnWifi,
            isLocalGatewayReachable = gw.isOnWifi
        )

        // Never probe 192.168.1.x, local AP IPs, or run LAN sweeps over cellular/mobile data
        // when Remote Access is disabled — doing so can hit carrier CGNAT/internal nodes and
        // wipe or pollute the user's cached home devices with false alerts.
        if (!gw.isOnWifi && !initialResolved.isRemote) {
            _isAwayFromActivePlace.value = true
            val cachedDevices = if (_awayDisplayMode.value == AwayDisplayMode.HIDE_DEVICES) {
                emptyList()
            } else {
                db.deviceDao().getByProfile(activeProfileId()).map { it.toDomain().copy(isOnline = false) }
            }
            _devices.value = cachedDevices
            val guest = _guestWifi.value
            if (guest.isEnabled && guest.expiresAtMillis > 0L) {
                val rem = guest.remainingMinutes()
                if (System.currentTimeMillis() >= guest.expiresAtMillis) {
                    disableGuestWifi()
                } else if (rem <= 5) {
                    notifications.notifyGuestWifiExpiring(rem)
                }
            }
            if (isPairedController()) {
                runCatching { syncGuestWifiFromCloudBridge(queryLive = false, respectLocalGraceWindow = true) }
            }
            _networkStatus.value = _networkStatus.value.copy(
                connectionMode = "OFFLINE",
                gatewayIp = initialProfile.gatewayIp,
                ssid = "",
                activeDriverName = initialProfile.driverType.name,
                isRouterAuthenticated = false,
                routerAuthMessage = "Connect to Wi-Fi to reach your router"
            )
            return
        }

        // Strict Credential Gate (LAN only): fingerprint the connected router WITHOUT sending any
        // credentials. Never transmit saved admin passwords to a different or unknown router.
        var matchedFingerprint: RouterFingerprint? = null
        var shouldLearnFingerprint = false
        if (gw.isOnWifi && !initialResolved.isRemote) {
            val fp = runCatching { fingerprintCollector.collect(gw, probeDriverBrand = false) }
                .getOrElse { RouterFingerprint(gatewayIp = gw.gatewayIp, subnetPrefix = gw.subnetPrefix, ssid = gw.ssid, bssid = gw.bssid, isOnWifi = true) }
            _lastDetectedFingerprint.value = fp

            val allProfilesList = db.routerProfileDao().getAll().map { it.toDomain() }
            val apBssidsByProfile = db.accessPointDao().getAll()
                .groupBy { it.routerProfileId }
                .mapValues { (_, list) -> list.map { it.bssid }.toSet() }
            val ignoredList = db.ignoredNetworkDao().getAll().map { it.toDomain() }

            when (val match = PlaceMatchEngine.evaluate(fp, initialProfile, allProfilesList, apBssidsByProfile, ignoredList)) {
                is PlaceMatchOutcome.NotApplicable -> {
                    _isAwayFromActivePlace.value = true
                    applyAwayDevicesView(initialProfile.id)
                    _networkStatus.value = _networkStatus.value.copy(
                        connectionMode = "OFFLINE",
                        gatewayIp = initialProfile.gatewayIp,
                        ssid = gw.ssid,
                        activeDriverName = initialProfile.driverType.name,
                        isRouterAuthenticated = false,
                        routerAuthMessage = "Away from ${initialProfile.name}"
                    )
                    return
                }
                is PlaceMatchOutcome.Ignored -> {
                    _isAwayFromActivePlace.value = true
                    if (_placePrompt.value !is PlacePromptState.None) {
                        _placePrompt.value = PlacePromptState.None
                    }
                    applyAwayDevicesView(initialProfile.id)
                    _networkStatus.value = _networkStatus.value.copy(
                        connectionMode = "OFFLINE",
                        gatewayIp = initialProfile.gatewayIp,
                        ssid = gw.ssid,
                        activeDriverName = initialProfile.driverType.name,
                        isRouterAuthenticated = false,
                        routerAuthMessage = "On ignored network (${match.entry.label.ifBlank { gw.ssid }})"
                    )
                    return
                }
                is PlaceMatchOutcome.MatchedOther -> {
                    _isAwayFromActivePlace.value = true
                    applyAwayDevicesView(initialProfile.id)
                    val promptKey = "switch:${match.profile.id}:${fp.gatewayIp}:${fp.bssid}:${fp.tlsCertSha256}"
                    if (dismissedPromptKey != promptKey) {
                        _placePrompt.value = PlacePromptState.SwitchToSavedPlace(match.profile, fp)
                    }
                    _networkStatus.value = _networkStatus.value.copy(
                        connectionMode = "OFFLINE",
                        gatewayIp = initialProfile.gatewayIp,
                        ssid = gw.ssid,
                        activeDriverName = initialProfile.driverType.name,
                        isRouterAuthenticated = false,
                        routerAuthMessage = "Connected to ${match.profile.name} — tap to switch"
                    )
                    return
                }
                is PlaceMatchOutcome.NewRouter -> {
                    _isAwayFromActivePlace.value = true
                    applyAwayDevicesView(initialProfile.id)
                    val promptKey = "new:${fp.gatewayIp}:${fp.bssid}:${fp.tlsCertSha256}:${fp.ssdpUuid}"
                    if (dismissedPromptKey != promptKey && _placePrompt.value !is PlacePromptState.NewRouterDetected) {
                        val detected = runCatching { driverRegistry.autoDetect(fp.gatewayIp) }.getOrNull()
                        val enrichedFp = fp.copy(
                            detectedDriver = detected?.driver?.type ?: RouterDriverType.AUTO,
                            detectedUseHttps = detected?.useHttps ?: false
                        )
                        _lastDetectedFingerprint.value = enrichedFp
                        _placePrompt.value = PlacePromptState.NewRouterDetected(
                            fingerprint = enrichedFp,
                            suggestedName = enrichedFp.displayNetworkName
                        )
                    }
                    _networkStatus.value = _networkStatus.value.copy(
                        connectionMode = "OFFLINE",
                        gatewayIp = initialProfile.gatewayIp,
                        ssid = gw.ssid,
                        activeDriverName = initialProfile.driverType.name,
                        isRouterAuthenticated = false,
                        routerAuthMessage = "Different router detected (${fp.displayNetworkName})"
                    )
                    return
                }
                is PlaceMatchOutcome.MatchedActive -> {
                    _isAwayFromActivePlace.value = false
                    matchedFingerprint = fp
                    shouldLearnFingerprint = match.shouldLearnSignals
                    if (_placePrompt.value is PlacePromptState.SwitchToSavedPlace ||
                        _placePrompt.value is PlacePromptState.NewRouterDetected
                    ) {
                        _placePrompt.value = PlacePromptState.None
                    }
                }
            }
        } else {
            _isAwayFromActivePlace.value = false
        }

        val (profile, driver) = if (gw.isOnWifi) {
            ensureBestDriverForProfile(initialProfile)
        } else {
            initialProfile to driverRegistry.getDriver(initialProfile.driverType)
        }
        val creds = buildCredentials(profile, gw.ssid, gw.isOnWifi)

        val loginResult = if (profile.driverType == RouterDriverType.GENERIC || profile.driverType == RouterDriverType.AUTO) {
            DriverActionResult(false, "Generic offline mode — select your router brand in Settings")
        } else if (profile.encryptedPassword.isBlank()) {
            DriverActionResult(false, "Router password not saved — enter credentials in Settings")
        } else if (authFailedProfileIdThisSession == profile.id) {
            DriverActionResult(false, "Router password rejected — update password to retry")
        } else {
            driver.login(creds)
        }

        if (loginResult.success) {
            authFailedProfileIdThisSession = null
            if (_placePrompt.value is PlacePromptState.PasswordChanged) {
                _placePrompt.value = PlacePromptState.None
            }
            if (matchedFingerprint != null && (shouldLearnFingerprint || !profile.hasHardwareFingerprint)) {
                val learned = PlaceMatchEngine.mergeFingerprintIntoProfile(profile, matchedFingerprint)
                db.routerProfileDao().upsert(learned.toEntity())
                _activeProfile.value = learned
            }
        } else if (profile.encryptedPassword.isNotBlank() &&
            authFailedProfileIdThisSession != profile.id &&
            isLikelyAuthRejection(loginResult.message)
        ) {
            authFailedProfileIdThisSession = profile.id
            _placePrompt.value = PlacePromptState.PasswordChanged(
                profile = profile,
                reason = loginResult.message
            )
        }

        // Unified Network Discovery: query Main Router + all configured Access Points + active LAN subnet in parallel
        // so devices that roam from Main Router <-> Access Point always appear online as one unified home network.
        val (mainDevices, apDevices, lanSweepDevices) = coroutineScope {
            val mainDeferred = async(Dispatchers.IO) {
                runCatching { driver.getConnectedDevices(creds) }.getOrDefault(emptyList())
            }
            val apDeferred = async(Dispatchers.IO) {
                if (gw.isOnWifi) {
                    fetchAccessPointDevices(profile, gw.gatewayIp)
                } else {
                    emptyList()
                }
            }
            val lanDeferred = async(Dispatchers.IO) {
                if (gw.isOnWifi && gw.subnetPrefix.isNotBlank() && (includeLanSweep || _accessPoints.value.isNotEmpty())) {
                    runCatching {
                        lanScanner.scanSubnet(gw.subnetPrefix, gw.gatewayIp, maxHosts = 254)
                            .filter { it.ip != profile.gatewayIp && it.ip != gw.gatewayIp }
                    }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }
            }
            Triple(mainDeferred.await(), apDeferred.await(), lanDeferred.await())
        }

        val routerDevices = mainDevices + apDevices
        val hasAuthoritativeRouterDevices = routerDevices.any { !OfflineLanScanner.isSyntheticMac(it.mac) }
        val filteredLanSweep = DeviceDeduplicator.filterLanSweepAgainstRouter(routerDevices, lanSweepDevices)
        val rawDevices = routerDevices + filteredLanSweep
        val selfName = listOf(Build.MANUFACTURER, Build.MODEL)
            .filter { it.isNotBlank() }
            .joinToString(" ")
            .replaceFirstChar { it.uppercase() }
        val fetchedDevices = if (gw.isOnWifi) {
            lanScanner.enrichDevicesWithNames(
                devices = rawDevices,
                localIp = gw.localIp,
                localDeviceName = selfName,
                context = context
            )
        } else {
            DeviceDeduplicator.deduplicate(rawDevices)
        }
        // Ensure any expired timed pauses are reconnected right away
        runCatching { checkAndResumeExpiredPauses() }

        val pid = activeProfileId()
        val knownDomain = db.deviceDao().getByProfile(pid).map { it.toDomain() }
        val reconciled = DeviceDeduplicator.reconcileWithKnownDevices(
            fetchedDevices = fetchedDevices,
            knownDevices = knownDomain,
            hasAuthoritativeRouterDevices = hasAuthoritativeRouterDevices,
            nowMillis = System.currentTimeMillis(),
            pruneUncustomizedOffline = pruneUncustomizedOffline
        )
        val mergedDevices = reconciled.mergedDevices
        val recognizedKnownMacs = reconciled.recognizedKnownMacs

        if (reconciled.obsoleteMacsToDelete.isNotEmpty()) {
            db.deviceDao().deleteByMacs(pid, reconciled.obsoleteMacsToDelete.toList())
        }
        // Clear stale DHCP IPs from older offline cached rows so reassigned IPs never inherit old device names
        reconciled.staleIpsToClear.forEach { (ip, activeMac) ->
            db.deviceDao().clearIpForOtherMacs(pid, ip, activeMac)
        }

        // Sync savedGroups dropdown list with any groups currently on devices
        val discoveredGroups = mergedDevices
            .mapNotNull { it.parentalGroup?.trim()?.takeIf { g -> g.isNotBlank() } }
        if (discoveredGroups.isNotEmpty()) {
            val combinedGroups = (_savedGroups.value + discoveredGroups).distinct()
            if (combinedGroups != _savedGroups.value) {
                persistSavedGroups(combinedGroups)
            }
        }

        // Detect new unknown devices & new connections across the unified home network (Router + APs treated as one)
        val defaultNetworkLabel = gw.ssid.ifBlank { profile.wifiSsid }.ifBlank { profile.name }.ifBlank { "Wi-Fi" }
        val apNameByBssid = _accessPoints.value.associate { it.bssid.uppercase() to it.displayLabel.ifBlank { defaultNetworkLabel } }
        val currentOnlineMacs = mutableSetOf<String>()
        val notifiedThisCycle = mutableSetOf<String>()

        if (_notifyAllConnections.value) {
            val newlyConnected = anomalyDetector.detectNewlyConnectedDevices(
                previouslyOnlineMacs = previouslyOnlineMacs,
                currentDevices = mergedDevices,
                hasBaseline = hasConnectionBaseline
            )
            newlyConnected.forEach { dev ->
                if (gw.localIp.isNotBlank() && dev.ip == gw.localIp) return@forEach
                val normMac = DeviceDeduplicator.normalizeMac(dev.mac)
                val netLabel = dev.connectedApBssid?.let { apNameByBssid[it.uppercase()] } ?: defaultNetworkLabel
                notifications.notifyDeviceConnected(
                    mac = normMac,
                    deviceName = dev.displayLabel,
                    ip = dev.ip,
                    networkName = netLabel,
                    isTrusted = dev.isTrusted
                )
                notifiedThisCycle += normMac
                logEvent(
                    category = if (dev.isTrusted) "Device" else "Security",
                    titleEn = "${dev.displayLabel} joined $netLabel",
                    titleAr = "اتصال ${dev.displayLabel} بشبكة $netLabel",
                    detailEn = "IP ${dev.ip} • ${if (dev.isTrusted) "Known device" else "New device"}",
                    detailAr = "العنوان ${dev.ip} • ${if (dev.isTrusted) "جهاز معروف" else "جهاز جديد"}",
                    severity = if (dev.isTrusted) AuditSeverity.INFO else AuditSeverity.WARNING
                )
            }
        }

        val hasRealMacHistory = hasAuthoritativeRouterDevices ||
            knownDomain.any { !OfflineLanScanner.isSyntheticMac(it.mac) }
        val newUnknowns = anomalyDetector.detectNewUnknownDevices(
            knownMacs = recognizedKnownMacs,
            currentDevices = mergedDevices,
            hasKnownBaseline = knownDomain.isNotEmpty(),
            ignoreSyntheticMacs = hasRealMacHistory
        )
        newUnknowns.forEach { intruder ->
            if (gw.localIp.isNotBlank() && intruder.ip == gw.localIp) return@forEach
            val normMac = DeviceDeduplicator.normalizeMac(intruder.mac)
            if (normMac !in notifiedThisCycle) {
                notifications.notifyNewUnknownDevice(normMac, intruder.displayLabel, intruder.ip)
                logEvent(
                    category = "Security",
                    titleEn = "New Device Connected: ${intruder.displayLabel}",
                    titleAr = "اتصال جهاز جديد: ${intruder.displayLabel}",
                    detailEn = "IP ${intruder.ip} • MAC $normMac",
                    detailAr = "العنوان ${intruder.ip} • الماك $normMac",
                    severity = AuditSeverity.WARNING
                )
            }
        }

        mergedDevices.forEach { dev ->
            if (dev.isOnline && !dev.isBlocked) {
                val normMac = DeviceDeduplicator.normalizeMac(dev.mac)
                currentOnlineMacs += normMac
                val netLabel = dev.connectedApBssid?.let { apNameByBssid[it.uppercase()] } ?: defaultNetworkLabel
                previousDeviceNetworkByMac[normMac] = netLabel
            }
        }
        previouslyOnlineMacs.clear()
        previouslyOnlineMacs.addAll(currentOnlineMacs)
        hasConnectionBaseline = true

        mergedDevices.forEach { db.deviceDao().upsert(it.toEntity(pid)) }
        _devices.value = mergedDevices

        // Speed anomalies detection
        val anomalies = anomalyDetector.evaluateDevices(mergedDevices, _speedThresholdMbps.value)
        anomalies.forEach { alert ->
            notifications.notifyAbnormalSpeed(
                alert.device.displayLabel,
                alert.device.mac,
                alert.speedMbps,
                alert.thresholdMbps
            )
            logEvent(
                category = "Speed",
                titleEn = "Abnormal Speed: ${alert.device.displayLabel}",
                titleAr = "سرعة غير طبيعية: ${alert.device.displayLabel}",
                detailEn = "${"%.1f".format(alert.speedMbps)} Mbps exceeded limit (${"%.0f".format(alert.thresholdMbps)} Mbps)",
                detailAr = "استهلاك ${"%.1f".format(alert.speedMbps)} ميجا تجاوز الحد (${"%.0f".format(alert.thresholdMbps)} ميجا)",
                severity = AuditSeverity.WARNING
            )
        }

        // No automatic background speed polling (zero internet/quota impact).
        // Speed & latency tests run strictly on-demand when the user taps "Run Speed Test".
        val currentMode = _smartMode.value
        if (currentMode.activeMode != SmartModeType.NORMAL) {
            val exp = currentMode.expiresAtMillis
            if (exp != null && exp > 0L && System.currentTimeMillis() >= exp) {
                activateSmartMode(SmartModeType.NORMAL)
                logEvent(
                    category = "Modes",
                    titleEn = "${currentMode.activeMode.name} Mode Expired",
                    titleAr = "انتهت مدة وضع ${currentMode.activeMode.name}",
                    detailEn = "Timer finished — restored normal network profile safely.",
                    detailAr = "انتهى المؤقت وتمت استعادة الوضع الطبيعي بأمان.",
                    severity = AuditSeverity.INFO
                )
            } else {
                val targetMbps = mergedDevices.firstOrNull { it.mac == currentMode.targetDeviceMac }?.downloadMbps ?: 0.0
                if (smartModesEngine.shouldAutoExitDownloading(currentMode, targetMbps)) {
                    activateSmartMode(SmartModeType.NORMAL)
                    logEvent(
                        category = "Modes",
                        titleEn = "Downloading Mode Auto-Exited",
                        titleAr = "تم إيقاف وضع التحميل تلقائياً",
                        detailEn = "Download finished — restored normal network profile.",
                        detailAr = "انتهى التحميل وتمت استعادة الوضع الطبيعي للشبكة.",
                        severity = AuditSeverity.INFO
                    )
                }
            }
        }

        // Check Guest Wi-Fi auto-off timer
        val guest = _guestWifi.value
        if (guest.isEnabled && guest.expiresAtMillis > 0L) {
            val rem = guest.remainingMinutes()
            if (System.currentTimeMillis() >= guest.expiresAtMillis) {
                disableGuestWifi()
            } else if (rem <= 5) {
                notifications.notifyGuestWifiExpiring(rem)
            }
        }

        val rawConfig = driver.getRouterConfig(creds)
        val liveCh24 = if (gw.isOnWifi && gw.frequencyMhz in 2400..2500) {
            GatewayDiscovery.frequencyToChannel(gw.frequencyMhz).takeIf { it in 1..13 }
        } else {
            null
        }
        val liveCh5 = if (gw.isOnWifi && gw.frequencyMhz in 5150..5850) {
            GatewayDiscovery.frequencyToChannel(gw.frequencyMhz).takeIf { it in 36..165 }
        } else {
            null
        }
        val config = rawConfig.copy(
            wifiChannel24 = liveCh24 ?: rawConfig.wifiChannel24,
            wifiChannel5 = liveCh5 ?: rawConfig.wifiChannel5
        )
        _routerConfig.value = config

        // Sync actual Guest Wi-Fi ON/OFF status from live router first; fall back to Cloud Relay Hub if unreachable/busy
        val localLiveGuest = runCatching { driver.getGuestWifiStatus(creds) }.getOrNull()
        if (localLiveGuest != null) {
            applyLiveGuestStatus(localLiveGuest.enabled, localLiveGuest.ssid, localLiveGuest.password)
        } else if (isPairedController()) {
            runCatching { syncGuestWifiFromCloudBridge(queryLive = false, respectLocalGraceWindow = true) }
        }

        // Sync Monthly Quota from router WAN byte counters & auto-reset if renewal date passed
        runCatching {
            val prevPct = _quota.value.usagePercent
            val stats = driver.getBandwidthStats(creds)
            val updatedQuota = quotaTracker.applyRouterWanReading(
                current = _quota.value,
                rxBytes = stats.wanRxBytesTotal,
                txBytes = stats.wanTxBytesTotal
            )
            if (updatedQuota != _quota.value) {
                _quota.value = updatedQuota
                persistQuotaState(updatedQuota)
                quotaTracker.checkThresholdAlert(prevPct, updatedQuota)?.let { pct ->
                    notifications.notifySystemInfo(
                        8000 + pct,
                        "Monthly Quota Alert ($pct%)",
                        "${"%.1f".format(updatedQuota.consumedGb)} / ${"%.0f".format(updatedQuota.monthlyCapGb)} GB used"
                    )
                }
            }
        }

        val resolved = remoteSwitcher.resolveEndpoint(profile, gw.ssid, gw.isOnWifi, gw.isOnWifi)
        _networkStatus.value = _networkStatus.value.copy(
            connectionMode = if (!gw.isOnWifi && !resolved.isRemote) "OFFLINE" else resolved.modeLabel,
            gatewayIp = profile.gatewayIp,
            ssid = gw.ssid,
            routerModel = config.modelName,
            activeDriverName = profile.driverType.name,
            isRouterAuthenticated = loginResult.success,
            routerAuthMessage = loginResult.message
        )

        // Check router QoS / Set Limit Speed support once by default and cache definitive results per router.
        runCatching { ensureQosSupportCheckedIfNeeded() }
    }

    suspend fun runOnDemandSpeedTest() {
        if (_isSpeedTesting.value) return
        _isSpeedTesting.value = true
        _speedHistory.value = emptyList()
        try {
            val res = toolkit.runOnDemandSpeedTest(
                gatewayIp = _activeProfile.value.gatewayIp,
                onSampleMbps = { sample ->
                    _speedHistory.value = (_speedHistory.value + sample).takeLast(24)
                    _bandwidth.value = _bandwidth.value.copy(downloadMbps = sample)
                },
                onUploadSampleMbps = { up ->
                    _bandwidth.value = _bandwidth.value.copy(uploadMbps = up)
                }
            )
            _bandwidth.value = res.snapshot
            if (_speedHistory.value.size < 2 && res.downloadSuccess) {
                _speedHistory.value = listOf(res.snapshot.downloadMbps * 0.7, res.snapshot.downloadMbps)
            }
            if (res.snapshot.pingMs > 0) {
                _smartMode.value = _smartMode.value.copy(
                    pingMs = res.snapshot.pingMs,
                    jitterMs = res.snapshot.jitterMs,
                    packetLossPercent = res.snapshot.packetLossPercent
                )
            }
            if (res.success) {
                val upText = if (res.uploadSuccess) " • Up ${"%.1f".format(res.snapshot.uploadMbps)} Mbps" else ""
                val serverText = if (res.serverUsed.isNotBlank()) " (${res.serverUsed})" else ""
                postBanner("Down ${"%.1f".format(res.snapshot.downloadMbps)} Mbps$upText • Ping ${res.snapshot.pingMs}ms$serverText")
            } else {
                val isAr = Locale.getDefault().language.startsWith("ar")
                postBanner(
                    if (isAr) "تعذّر قياس السرعة — تأكد من اتصال الإنترنت (${res.errorMessage ?: ""})"
                    else "Speed test failed — ${res.errorMessage ?: "check your internet connection"}"
                )
            }
        } finally {
            _isSpeedTesting.value = false
        }
    }

    suspend fun completeOnboarding() {
        context.appPrefs.edit { it[KEY_ONBOARDING_DONE] = true }
    }

    suspend fun saveRouterProfile(
        name: String,
        gatewayIp: String,
        driverType: RouterDriverType,
        username: String,
        password: String,
        remoteMode: RemoteAccessMode = _activeProfile.value.remoteMode,
        remoteEndpoint: String = _activeProfile.value.remoteEndpoint
    ): DriverActionResult {
        val gw = gatewayDiscovery.discover()
        val encUser = if (username.isNotBlank()) crypto.encrypt(username) else _activeProfile.value.encryptedUsername
        val encPass = if (password.isNotBlank()) crypto.encrypt(password) else _activeProfile.value.encryptedPassword

        val targetIp = gatewayIp.ifBlank { gw.gatewayIp.ifBlank { "192.168.1.1" } }
        val (resolvedDriver, resolvedUseHttps) = if (driverType == RouterDriverType.AUTO && gw.isOnWifi) {
            val detected = driverRegistry.autoDetect(targetIp, _activeProfile.value.useHttps)
            detected.driver.type to detected.useHttps
        } else {
            driverType to _activeProfile.value.useHttps
        }

        db.routerProfileDao().clearActiveFlags()
        val updated = _activeProfile.value.copy(
            name = name.ifBlank { "Home Router" },
            gatewayIp = targetIp,
            port = if (resolvedUseHttps) 443 else 80,
            useHttps = resolvedUseHttps,
            driverType = resolvedDriver,
            wifiSsid = if (gw.isOnWifi && gw.ssid.isNotBlank()) gw.ssid else _activeProfile.value.wifiSsid,
            encryptedUsername = encUser,
            encryptedPassword = encPass,
            remoteMode = remoteMode,
            remoteEndpoint = remoteEndpoint,
            isActive = true
        )
        val id = db.routerProfileDao().upsert(updated.toEntity())
        _activeProfile.value = updated.copy(id = id)

        val resolvedEndpoint = remoteSwitcher.resolveEndpoint(_activeProfile.value, gw.ssid, gw.isOnWifi, gw.isOnWifi)
        if (!gw.isOnWifi && !resolvedEndpoint.isRemote) {
            val isAr = Locale.getDefault().language.startsWith("ar")
            val msg = if (isAr) "تم حفظ إعدادات الراوتر — اتصل بـ Wi-Fi لتسجيل الدخول"
            else "Router settings saved — connect to Wi-Fi to log in"
            postBanner(msg)
            refreshAll()
            return DriverActionResult(false, msg)
        }

        val driver = driverRegistry.getDriver(resolvedDriver)
        val result = driver.login(buildCredentials(_activeProfile.value, gw.ssid, gw.isOnWifi))
        if (result.success) {
            authFailedProfileIdThisSession = null
            if (_placePrompt.value is PlacePromptState.PasswordChanged) {
                _placePrompt.value = PlacePromptState.None
            }
            if (gw.isOnWifi) {
                val fp = runCatching { fingerprintCollector.collect(gw, probeDriverBrand = false) }.getOrNull()
                if (fp != null) {
                    val fingerprinted = PlaceMatchEngine.mergeFingerprintIntoProfile(_activeProfile.value, fp)
                    db.routerProfileDao().upsert(fingerprinted.toEntity())
                    _activeProfile.value = fingerprinted
                }
            }
        }
        postBanner(result.message)
        refreshAll()
        return result
    }

    // =========================================================================
    // Multi-Place Detection, Switching & Isolation
    // =========================================================================

    private suspend fun applyAwayDevicesView(profileId: Long) {
        val pid = profileId.coerceAtLeast(1L)
        _devices.value = if (_awayDisplayMode.value == AwayDisplayMode.HIDE_DEVICES) {
            emptyList()
        } else {
            db.deviceDao().getByProfile(pid).map { it.toDomain().copy(isOnline = false) }
        }
        _accessPoints.value = if (_awayDisplayMode.value == AwayDisplayMode.HIDE_DEVICES) {
            emptyList()
        } else {
            db.accessPointDao().getByProfile(pid).map { PlacementAdvisor.enrichAccessPoint(it.toDomain().copy(isOnline = false)) }
        }
    }

    private fun isLikelyAuthRejection(message: String): Boolean {
        val m = message.lowercase(Locale.US)
        if (m.isBlank()) return false
        val isConnectivity = m.contains("timeout") || m.contains("unreachable") ||
            m.contains("connect") || m.contains("failed to reach") ||
            m.contains("no route") || m.contains("refused") || m.contains("busy") ||
            m.contains("already logged in") || m.contains("another session")
        if (isConnectivity) return false
        return m.contains("password") || m.contains("credential") || m.contains("unauthorized") ||
            m.contains("401") || m.contains("403") || m.contains("invalid") ||
            m.contains("incorrect") || m.contains("login failed") || m.contains("auth")
    }

    /**
     * Registers an event-driven network callback while the Activity is in the foreground.
     * Unregistered on stop — zero background battery drain.
     */
    fun startNetworkMonitoring() {
        if (networkCallback != null) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = cm.getNetworkCapabilities(network)
                if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true) {
                    scheduleForegroundNetworkRecheck()
                }
            }

            override fun onLost(network: Network) {
                scheduleForegroundNetworkRecheck()
            }
        }
        runCatching {
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        }
    }

    fun stopNetworkMonitoring() {
        networkChangeDebounceJob?.cancel()
        networkChangeDebounceJob = null
        val cb = networkCallback ?: return
        networkCallback = null
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun scheduleForegroundNetworkRecheck() {
        networkChangeDebounceJob?.cancel()
        networkChangeDebounceJob = scope.launch {
            delay(1_200L)
            dismissedPromptKey = null
            if (isInitializedForWorker) {
                runCatching { refreshAll(includeLanSweep = false) }
            }
        }
    }

    /** Returns the set of Place IDs that currently have a WE ISP account linked. */
    val placesWithWeLinked: Flow<Set<Long>> = context.appPrefs.data.map { prefs ->
        val result = HashSet<Long>()
        prefs.asMap().forEach { (key, value) ->
            if (key.name.startsWith("place_we_enc_session_") && (value as? String)?.isNotBlank() == true) {
                key.name.removePrefix("place_we_enc_session_").toLongOrNull()?.let { result += it }
            }
        }
        result
    }

    suspend fun setAwayDisplayMode(mode: AwayDisplayMode) {
        _awayDisplayMode.value = mode
        context.appPrefs.edit { it[KEY_AWAY_DISPLAY_MODE] = mode.name }
        if (_isAwayFromActivePlace.value) {
            applyAwayDevicesView(activeProfileId())
        }
    }

    fun dismissPlacePromptForSession(newAwayMode: AwayDisplayMode? = null) {
        val current = _placePrompt.value
        dismissedPromptKey = when (current) {
            is PlacePromptState.SwitchToSavedPlace ->
                "switch:${current.targetProfile.id}:${current.fingerprint.gatewayIp}:${current.fingerprint.bssid}:${current.fingerprint.tlsCertSha256}"
            is PlacePromptState.NewRouterDetected ->
                "new:${current.fingerprint.gatewayIp}:${current.fingerprint.bssid}:${current.fingerprint.tlsCertSha256}:${current.fingerprint.ssdpUuid}"
            is PlacePromptState.PasswordChanged ->
                "pass:${current.profile.id}"
            PlacePromptState.None -> dismissedPromptKey
        }
        _placePrompt.value = PlacePromptState.None
        if (newAwayMode != null) {
            scope.launch { setAwayDisplayMode(newAwayMode) }
        }
    }

    suspend fun switchActivePlace(profileId: Long): Boolean = withContext(Dispatchers.IO) {
        placeSwitchMutex.withLock {
        val target = db.routerProfileDao().findById(profileId)?.toDomain() ?: return@withLock false
        val currentPid = activeProfileId()
        if (currentPid != target.id) {
            persistCurrentPlaceBundle(currentPid)
        }
        db.routerProfileDao().setActive(target.id)
        val activated = target.copy(isActive = true)
        _activeProfile.value = activated
        _placePrompt.value = PlacePromptState.None
        dismissedPromptKey = null
        authFailedProfileIdThisSession = null
        pendingWeAuth = null
        _ispAuthState.value = IspAuthUiState()
        lastVerifiedApSubnet = null

        val prefs = context.appPrefs.data.first()
        loadPlaceStateForProfile(activated.id, prefs, allowLegacyMigration = false)
        _devices.value = db.deviceDao().getByProfile(activated.id).map { it.toDomain().copy(isOnline = false) }
        _accessPoints.value = db.accessPointDao().getByProfile(activated.id).map { PlacementAdvisor.enrichAccessPoint(it.toDomain()) }
        _routerConfig.value = RouterConfigSnapshot()
        _auditReport.value = null
        _wifiSettings.value = RouterWifiSettings()
        _dnsBenchmarks.value = emptyList()
        _channelScanReport.value = null

        val isAr = Locale.getDefault().language.startsWith("ar")
        postBanner(
            if (isAr) "تم التبديل إلى «${activated.name}»"
            else "Switched to \"${activated.name}\""
        )
        refreshGlanceWidget()
        scope.launch {
            runCatching { refreshAll() }
            runCatching { syncQuotaOnAppOpen() }
            runCatching { runFullAudit() }
        }
        true
        }
    }

    suspend fun addNewPlace(
        name: String,
        gatewayIp: String,
        driverType: RouterDriverType,
        useHttps: Boolean,
        username: String,
        password: String,
        fingerprint: RouterFingerprint? = null,
        testConnectionFirst: Boolean = true
    ): DriverActionResult = withContext(Dispatchers.IO) {
        placeSwitchMutex.withLock {
        val isAr = Locale.getDefault().language.startsWith("ar")
        val gw = gatewayDiscovery.discover()
        val fp = fingerprint ?: _lastDetectedFingerprint.value
        val targetIp = gatewayIp.trim().ifBlank { fp?.gatewayIp?.ifBlank { gw.gatewayIp } ?: "192.168.1.1" }
        val cleanName = name.trim().ifBlank { fp?.displayNetworkName?.ifBlank { "Home 2" } ?: "Home 2" }

        val (resolvedDriver, resolvedUseHttps) = if (driverType == RouterDriverType.AUTO && gw.isOnWifi) {
            val detected = runCatching { driverRegistry.autoDetect(targetIp, useHttps) }.getOrNull()
            if (detected != null) detected.driver.type to detected.useHttps else driverType to useHttps
        } else {
            driverType to useHttps
        }

        val cleanUser = username.trim().ifBlank { "admin" }
        val port = if (resolvedUseHttps) 443 else 80
        val scheme = if (resolvedUseHttps) "https" else "http"
        val testCreds = RouterCredentials(
            baseUrl = "$scheme://$targetIp",
            username = cleanUser,
            password = password,
            allowLanFallback = gw.isOnWifi
        )

        if (testConnectionFirst &&
            gw.isOnWifi &&
            password.isNotBlank() &&
            resolvedDriver != RouterDriverType.GENERIC &&
            resolvedDriver != RouterDriverType.AUTO
        ) {
            val testResult = runCatching { driverRegistry.getDriver(resolvedDriver).login(testCreds) }
                .getOrElse { DriverActionResult(false, it.message ?: "Login error") }
            if (!testResult.success) {
                return@withLock testResult
            }
        }

        persistCurrentPlaceBundle(activeProfileId())
        db.routerProfileDao().clearActiveFlags()

        val baseProfile = RouterProfile(
            id = 0L,
            name = cleanName,
            gatewayIp = targetIp,
            port = port,
            useHttps = resolvedUseHttps,
            driverType = resolvedDriver,
            wifiSsid = fp?.ssid?.takeIf { !PlaceMatchEngine.isGenericSsid(it) }
                ?: gw.ssid.takeIf { !PlaceMatchEngine.isGenericSsid(it) }
                ?: "",
            encryptedUsername = crypto.encrypt(cleanUser),
            encryptedPassword = if (password.isNotBlank()) crypto.encrypt(password) else "",
            isActive = true
        )
        val merged = if (fp != null && fp.isOnWifi) {
            PlaceMatchEngine.mergeFingerprintIntoProfile(baseProfile, fp)
        } else {
            baseProfile
        }
        val newId = db.routerProfileDao().upsert(merged.toEntity())
        val saved = merged.copy(id = newId, isActive = true)
        _activeProfile.value = saved
        _placePrompt.value = PlacePromptState.None
        dismissedPromptKey = null
        authFailedProfileIdThisSession = null
        pendingWeAuth = null
        _ispAuthState.value = IspAuthUiState()
        lastVerifiedApSubnet = null

        val prefs = context.appPrefs.data.first()
        loadPlaceStateForProfile(newId, prefs, allowLegacyMigration = false)
        _devices.value = emptyList()
        _accessPoints.value = emptyList()
        _routerConfig.value = RouterConfigSnapshot()
        _auditReport.value = null
        _wifiSettings.value = RouterWifiSettings()
        _dnsBenchmarks.value = emptyList()
        _channelScanReport.value = null

        // Seed clean default schedules for the new place
        db.scheduleDao().upsert(
            ScheduleEntity(
                profileId = newId,
                title = "Night Wi-Fi Sleep",
                type = ScheduleType.WIFI_SLEEP.name,
                targetId = null,
                startHour = 1,
                startMinute = 30,
                endHour = 7,
                endMinute = 0,
                daysOfWeekMask = 0b1111111,
                enabled = false,
                syncToRouterNative = true
            )
        )

        val okMsg = if (isAr) "تمت إضافة المكان «$cleanName» بنجاح" else "Added place \"$cleanName\""
        postBanner(okMsg)
        refreshGlanceWidget()
        scope.launch {
            runCatching { refreshAll() }
            runCatching { if (gw.isOnWifi) discoverAccessPoints() }
            runCatching { runFullAudit() }
        }
        DriverActionResult(true, okMsg)
        }
    }

    /**
     * Handles "This is my same home": either attaches a new AP/BSSID to the active place,
     * or updates credentials & hardware identity when the user replaced their main router.
     */
    suspend fun attachCurrentNetworkToActivePlace(
        fingerprint: RouterFingerprint,
        replaceRouterCredentials: Boolean = false,
        newGatewayIp: String = "",
        newDriverType: RouterDriverType? = null,
        newUseHttps: Boolean? = null,
        newUsername: String = "",
        newPassword: String = ""
    ): DriverActionResult = withContext(Dispatchers.IO) {
        placeSwitchMutex.withLock {
        val isAr = Locale.getDefault().language.startsWith("ar")
        val current = _activeProfile.value
        val targetIp = newGatewayIp.trim().ifBlank { fingerprint.gatewayIp.ifBlank { current.gatewayIp } }
        val targetDriver = newDriverType ?: fingerprint.detectedDriver.takeIf { it != RouterDriverType.AUTO } ?: current.driverType
        val targetHttps = newUseHttps ?: if (replaceRouterCredentials) fingerprint.detectedUseHttps else current.useHttps

        if (replaceRouterCredentials && newPassword.isNotBlank() &&
            targetDriver != RouterDriverType.GENERIC && targetDriver != RouterDriverType.AUTO
        ) {
            val cleanUser = newUsername.trim().ifBlank { crypto.decrypt(current.encryptedUsername).ifBlank { "admin" } }
            val scheme = if (targetHttps) "https" else "http"
            val testRes = runCatching {
                driverRegistry.getDriver(targetDriver).login(
                    RouterCredentials(
                        baseUrl = "$scheme://$targetIp",
                        username = cleanUser,
                        password = newPassword,
                        allowLanFallback = true
                    )
                )
            }.getOrElse { DriverActionResult(false, it.message ?: "Login error") }
            if (!testRes.success) return@withLock testRes
        }

        val baseForMerge = if (replaceRouterCredentials) {
            // Router was physically replaced: reset old cert/UUID/gatewayMac so new router identity takes over
            current.copy(
                gatewayIp = targetIp,
                port = if (targetHttps) 443 else 80,
                useHttps = targetHttps,
                driverType = targetDriver,
                encryptedUsername = if (newUsername.isNotBlank()) crypto.encrypt(newUsername.trim()) else current.encryptedUsername,
                encryptedPassword = if (newPassword.isNotBlank()) crypto.encrypt(newPassword) else current.encryptedPassword,
                tlsCertSha256 = "",
                ssdpUuid = "",
                gatewayMac = ""
            )
        } else {
            current
        }

        val updated = PlaceMatchEngine.mergeFingerprintIntoProfile(baseForMerge, fingerprint)
        db.routerProfileDao().upsert(updated.toEntity())
        _activeProfile.value = updated
        _placePrompt.value = PlacePromptState.None
        dismissedPromptKey = null
        authFailedProfileIdThisSession = null

        val msg = if (replaceRouterCredentials) {
            if (isAr) "تم تحديث راوتر «${updated.name}» مع الحفاظ على كل الأجهزة"
            else "Updated router for \"${updated.name}\" (devices & WE quota preserved)"
        } else {
            if (isAr) "تم ربط الشبكة بـ «${updated.name}»"
            else "Linked network to \"${updated.name}\""
        }
        postBanner(msg)
        scope.launch { runCatching { refreshAll() } }
        DriverActionResult(true, msg)
        }
    }

    suspend fun updateActivePlacePassword(username: String, password: String): DriverActionResult = withContext(Dispatchers.IO) {
        val current = _activeProfile.value
        val cleanUser = username.trim().ifBlank { crypto.decrypt(current.encryptedUsername).ifBlank { "admin" } }
        authFailedProfileIdThisSession = null
        val res = saveRouterProfile(
            name = current.name,
            gatewayIp = current.gatewayIp,
            driverType = current.driverType,
            username = cleanUser,
            password = password,
            remoteMode = current.remoteMode,
            remoteEndpoint = current.remoteEndpoint
        )
        if (res.success) {
            _placePrompt.value = PlacePromptState.None
        }
        res
    }

    suspend fun ignoreCurrentNetwork(fingerprint: RouterFingerprint, customLabel: String = "") {
        val label = customLabel.trim().ifBlank { fingerprint.displayNetworkName }
        db.ignoredNetworkDao().insert(
            IgnoredNetworkEntry(
                label = label,
                gatewayIp = fingerprint.gatewayIp,
                subnetPrefix = fingerprint.subnetPrefix,
                ssid = fingerprint.ssid,
                bssid = PlaceMatchEngine.normalizeMac(fingerprint.bssid),
                tlsCertSha256 = fingerprint.tlsCertSha256,
                ssdpUuid = fingerprint.ssdpUuid,
                gatewayMac = PlaceMatchEngine.normalizeMac(fingerprint.gatewayMac)
            ).toEntity()
        )
        _placePrompt.value = PlacePromptState.None
        val isAr = Locale.getDefault().language.startsWith("ar")
        postBanner(
            if (isAr) "تم تجاهل الشبكة «$label» — لن نسألك عنها مرة أخرى"
            else "Ignored \"$label\" — won't prompt for this network again"
        )
    }

    suspend fun removeIgnoredNetwork(id: Long) {
        db.ignoredNetworkDao().deleteById(id)
        dismissedPromptKey = null
    }

    suspend fun renamePlace(profileId: Long, newName: String) {
        val cleaned = newName.trim()
        if (cleaned.isBlank()) return
        db.routerProfileDao().rename(profileId, cleaned)
        if (_activeProfile.value.id == profileId) {
            _activeProfile.value = _activeProfile.value.copy(name = cleaned)
        }
    }

    suspend fun deletePlace(profileId: Long): Boolean = placeSwitchMutex.withLock {
        val all = db.routerProfileDao().getAll()
        if (all.size <= 1) return@withLock false
        val remaining = all.firstOrNull { it.id != profileId } ?: return@withLock false
        val deletingActive = _activeProfile.value.id == profileId

        db.deviceDao().deleteByProfile(profileId)
        db.accessPointDao().deleteByProfile(profileId)
        db.scheduleDao().deleteByProfile(profileId)
        db.timelineDao().clearByProfile(profileId)
        db.quotaSnapshotDao().clearByProfile(profileId)
        db.routerProfileDao().deleteById(profileId)
        context.appPrefs.edit {
            it.remove(placeBundleKey(profileId))
            it.remove(placeWeSessionKey(profileId))
        }

        if (deletingActive) {
            db.routerProfileDao().setActive(remaining.id)
            val next = remaining.toDomain().copy(isActive = true)
            _activeProfile.value = next
            val prefs = context.appPrefs.data.first()
            loadPlaceStateForProfile(next.id, prefs, allowLegacyMigration = false)
            _devices.value = db.deviceDao().getByProfile(next.id).map { it.toDomain().copy(isOnline = false) }
            _accessPoints.value = db.accessPointDao().getByProfile(next.id).map { PlacementAdvisor.enrichAccessPoint(it.toDomain()) }
            refreshGlanceWidget()
            scope.launch { runCatching { refreshAll() } }
        }
        true
    }

    suspend fun autoDetectGatewayIp(): String {
        val gw = gatewayDiscovery.discover()
        if (!gw.isOnWifi) {
            val isAr = Locale.getDefault().language.startsWith("ar")
            postBanner(
                if (isAr) "اتصل بشبكة Wi-Fi لاكتشاف عنوان الراوتر تلقائياً"
                else "Connect to Wi-Fi to auto-detect your router IP"
            )
            return _activeProfile.value.gatewayIp.ifBlank { "192.168.1.1" }
        }
        postBanner("Gateway detected: ${gw.gatewayIp} (${gw.ssid})")
        return gw.gatewayIp
    }

    suspend fun toggleBlockDevice(mac: String, block: Boolean): DriverActionResult =
        if (block) pauseDevice(mac, durationMinutes = null) else resumeDevice(mac)

    private suspend fun syncBlockOnAccessPoints(
        profile: RouterProfile,
        normMac: String,
        block: Boolean
    ): Boolean {
        val targetDevice = _devices.value.firstOrNull { it.mac.equals(normMac, ignoreCase = true) }
        val aps = _accessPoints.value.filter { ap ->
            ap.ipAddress.isNotBlank() &&
                ap.ipAddress != profile.gatewayIp &&
                ap.driverType != RouterDriverType.GENERIC &&
                ap.driverType != RouterDriverType.AUTO &&
                (ap.useMainRouterCredentials || ap.encryptedPassword.isNotBlank()) &&
                (!block || targetDevice?.connectedApBssid.isNullOrBlank() ||
                    ap.bssid.equals(targetDevice?.connectedApBssid, ignoreCase = true))
        }
        if (aps.isEmpty()) return false
        var anySucceeded = false
        for (ap in aps) {
            val user = if (ap.useMainRouterCredentials) crypto.decrypt(profile.encryptedUsername) else crypto.decrypt(ap.encryptedUsername)
            val pass = if (ap.useMainRouterCredentials) crypto.decrypt(profile.encryptedPassword) else crypto.decrypt(ap.encryptedPassword)
            val apDriver = driverRegistry.getDriver(ap.driverType)
            val apCreds = RouterCredentials("http://${ap.ipAddress}", user, pass)
            val apRes = runCatching {
                if (apDriver.type != RouterDriverType.WE_HUAWEI) apDriver.login(apCreds)
                if (block) apDriver.blockDevice(apCreds, normMac) else apDriver.unblockDevice(apCreds, normMac)
            }.getOrNull()
            if (apRes?.success == true) anySucceeded = true
        }
        return anySucceeded
    }

    suspend fun pauseDevice(mac: String, durationMinutes: Int?): DriverActionResult {
        val normMac = DeviceDeduplicator.normalizeMac(mac)
        if (OfflineLanScanner.isSyntheticMac(normMac)) {
            val msg = "Real MAC address unavailable for this device — save router admin credentials in Settings and refresh devices first."
            postBanner(msg)
            return DriverActionResult(false, msg, fallbackRequired = false)
        }
        val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
        val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
        if (profile.encryptedPassword.isNotBlank() && driver.type != RouterDriverType.WE_HUAWEI) {
            driver.login(creds)
        }
        val mainRes = driver.blockDevice(creds, normMac)
        val apSynced = syncBlockOnAccessPoints(profile, normMac, block = true)
        val res = if (!mainRes.success && apSynced) {
            DriverActionResult(true, "Blocked $normMac via Access Point")
        } else {
            mainRes
        }
        val blockedUntil = if (durationMinutes != null && durationMinutes > 0) {
            System.currentTimeMillis() + durationMinutes * 60_000L
        } else {
            null
        }
        if (res.success) {
            db.deviceDao().setBlockedWithTimer(activeProfileId(), normMac, blocked = true, blockedUntilMillis = blockedUntil)
            _devices.value = _devices.value.map {
                if (it.mac.equals(normMac, true)) it.copy(isBlocked = true, blockedUntilMillis = blockedUntil) else it
            }
            val label = _devices.value.firstOrNull { it.mac.equals(normMac, true) }?.displayLabel ?: normMac
            if (blockedUntil != null) {
                scheduleAutoResume("dev_$normMac", blockedUntil)
            } else {
                cancelAutoResume("dev_$normMac")
            }
            val durEn = if (durationMinutes != null) "for ${formatDurationEn(durationMinutes)}" else "until resumed"
            val durAr = if (durationMinutes != null) "لمدة ${formatDurationAr(durationMinutes)}" else "حتى تعيد تشغيله"
            logEvent(
                category = "Device",
                titleEn = "Paused $label $durEn",
                titleAr = "تم إيقاف $label $durAr",
                detailEn = res.message,
                detailAr = res.message,
                severity = AuditSeverity.WARNING
            )
            val scopeNote = Regex("""\(([^()]+)\)\s*$""").find(res.message)?.groupValues?.getOrNull(1)
            val baseBanner = if (durationMinutes != null) {
                "Paused $label for ${formatDurationEn(durationMinutes)}"
            } else {
                "Paused $label until you resume it"
            }
            postBanner(if (scopeNote != null) "$baseBanner ($scopeNote)" else baseBanner)
        } else if (res.fallbackRequired) {
            openRouterAdminWebView(
                titleEn = "Pause Device ($normMac)",
                titleAr = "إيقاف الجهاز ($normMac)",
                hintEn = "${res.message.ifBlank { "Your router requires applying MAC filter directly in its admin page" }.trimEnd('.')}. Tap Auto-Fill to sign in.",
                hintAr = "تعذّر تفعيل الحظر تلقائياً (${res.message.ifBlank { "تحقق من إعدادات MAC Filter" }}). اضغط «ملء البيانات» لتسجيل الدخول."
            )
        } else {
            postBanner(res.message)
        }
        return res
    }

    suspend fun resumeDevice(mac: String, fromAutoTimer: Boolean = false): DriverActionResult {
        val normMac = DeviceDeduplicator.normalizeMac(mac)
        if (OfflineLanScanner.isSyntheticMac(normMac)) {
            db.deviceDao().setBlockedWithTimer(activeProfileId(), normMac, blocked = false, blockedUntilMillis = null)
            _devices.value = _devices.value.map {
                if (it.mac.equals(normMac, true)) it.copy(isBlocked = false, blockedUntilMillis = null) else it
            }
            cancelAutoResume("dev_$normMac")
            return DriverActionResult(true, "Cleared local pause state for $normMac")
        }
        val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
        val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
        if (profile.encryptedPassword.isNotBlank() && driver.type != RouterDriverType.WE_HUAWEI) {
            driver.login(creds)
        }
        val mainRes = driver.unblockDevice(creds, normMac)
        val apSynced = syncBlockOnAccessPoints(profile, normMac, block = false)
        val res = if (!mainRes.success && apSynced) {
            DriverActionResult(true, "Reconnected $normMac via Access Point")
        } else {
            mainRes
        }
        val label = _devices.value.firstOrNull { it.mac.equals(normMac, true) }?.displayLabel
            ?: db.deviceDao().findByMac(activeProfileId(), normMac)?.let { it.customName.ifBlank { it.hostname.ifBlank { normMac } } }
            ?: normMac
        if (res.success) {
            db.deviceDao().setBlockedWithTimer(activeProfileId(), normMac, blocked = false, blockedUntilMillis = null)
            _devices.value = _devices.value.map {
                if (it.mac.equals(normMac, true)) it.copy(isBlocked = false, blockedUntilMillis = null) else it
            }
            cancelAutoResume("dev_$normMac")
            logEvent(
                category = "Device",
                titleEn = if (fromAutoTimer) "Auto-Resumed $label" else "Reconnected $label",
                titleAr = if (fromAutoTimer) "تم إعادة تشغيل $label تلقائياً" else "تمت إعادة توصيل $label",
                detailEn = if (fromAutoTimer) "Pause timer expired — device is back online." else res.message,
                detailAr = if (fromAutoTimer) "انتهى وقت الإيقاف المؤقت وعاد الجهاز للاتصال." else res.message,
                severity = AuditSeverity.INFO
            )
            if (fromAutoTimer) {
                notifications.notifyPauseEnded(label, normMac)
            } else {
                postBanner("Reconnected $label")
            }
        } else if (res.fallbackRequired && !fromAutoTimer) {
            openRouterAdminWebView(
                titleEn = "Reconnect Device ($normMac)",
                titleAr = "إعادة توصيل الجهاز ($normMac)",
                hintEn = "${res.message.ifBlank { "Your router requires removing the MAC filter in its admin page." }} Tap Auto-Fill to sign in.",
                hintAr = "تعذّر إزالة الحظر تلقائياً (${res.message.ifBlank { "تحقق من إعدادات MAC Filter" }}). اضغط «ملء البيانات» لتسجيل الدخول."
            )
        } else if (!fromAutoTimer) {
            postBanner(res.message)
        }
        return res
    }

    suspend fun trustDevice(mac: String) {
        val normMac = DeviceDeduplicator.normalizeMac(mac)
        db.deviceDao().setTrusted(activeProfileId(), normMac, true)
        _devices.value = _devices.value.map { if (it.mac.equals(normMac, true)) it.copy(isTrusted = true) else it }
        val isAr = Locale.getDefault().language.startsWith("ar")
        val label = _devices.value.firstOrNull { it.mac.equals(normMac, true) }?.displayLabel ?: normMac
        postBanner(if (isAr) "تم الوثوق بـ $label" else "Marked $label as Trusted")
    }

    suspend fun trustAllDevices() {
        val untrustedCount = _devices.value.count { !it.isTrusted && !it.isBlocked }
        val updatedRows = db.deviceDao().trustAllUnblocked(activeProfileId())
        _devices.value = _devices.value.map { dev ->
            if (!dev.isBlocked && !dev.isTrusted) dev.copy(isTrusted = true) else dev
        }
        val count = maxOf(untrustedCount, updatedRows)
        val isAr = Locale.getDefault().language.startsWith("ar")
        if (count > 0) {
            logEvent(
                category = "Security",
                titleEn = "Trusted all $count devices",
                titleAr = "تم الوثوق بجميع الأجهزة ($count)",
                detailEn = "Marked $count unblocked devices as trusted in one tap.",
                detailAr = "تم تمييز $count جهاز كأجهزة موثوقة بضغطة واحدة.",
                severity = AuditSeverity.INFO
            )
            postBanner(
                if (isAr) "تم الوثوق بـ $count جهاز بنجاح"
                else "Trusted all $count devices"
            )
        } else {
            postBanner(
                if (isAr) "جميع الأجهزة موثوقة بالفعل"
                else "All devices are already trusted"
            )
        }
    }

    suspend fun renameDevice(mac: String, newName: String) {
        val normMac = DeviceDeduplicator.normalizeMac(mac)
        val trimmed = newName.trim()
        db.deviceDao().setCustomName(activeProfileId(), normMac, trimmed)
        val isConsoleName = ClientDevice.matchesConsoleName(trimmed)
        if (isConsoleName) {
            db.deviceDao().setCategory(activeProfileId(), normMac, DeviceCategory.CONSOLE.name)
        }
        _devices.value = _devices.value.map {
            if (it.mac.equals(normMac, true)) {
                it.copy(
                    customName = trimmed,
                    category = if (isConsoleName) DeviceCategory.CONSOLE else it.category
                )
            } else {
                it
            }
        }
    }

    suspend fun selectConsoleForGameMode(mac: String) {
        val normMac = DeviceDeduplicator.normalizeMac(mac)
        db.deviceDao().setCategory(activeProfileId(), normMac, DeviceCategory.CONSOLE.name)
        _devices.value = _devices.value.map {
            if (it.mac.equals(normMac, true)) it.copy(category = DeviceCategory.CONSOLE) else it
        }
        activateSmartMode(SmartModeType.GAME, explicitMac = normMac)
    }

    suspend fun assignParentalGroup(mac: String, groupName: String?) {
        val normMac = DeviceDeduplicator.normalizeMac(mac)
        val cleaned = groupName?.trim()?.takeIf { it.isNotBlank() }
        db.deviceDao().setParentalGroup(activeProfileId(), normMac, cleaned)
        _devices.value = _devices.value.map { if (it.mac.equals(normMac, true)) it.copy(parentalGroup = cleaned) else it }
        if (cleaned != null && _savedGroups.value.none { it.equals(cleaned, ignoreCase = true) }) {
            persistSavedGroups(_savedGroups.value + cleaned)
        }
    }

    suspend fun setDeviceCustomIcon(mac: String, iconKey: String?) {
        val normMac = DeviceDeduplicator.normalizeMac(mac)
        val cleaned = iconKey?.trim()?.takeIf { it.isNotBlank() }
        db.deviceDao().setCustomIcon(activeProfileId(), normMac, cleaned)
        _devices.value = _devices.value.map {
            if (it.mac.equals(normMac, true)) it.copy(customIcon = cleaned) else it
        }
    }

    suspend fun toggleParentalGroup(groupName: String, pause: Boolean) {
        if (pause) pauseParentalGroup(groupName, durationMinutes = null)
        else resumeParentalGroup(groupName)
    }

    suspend fun pauseParentalGroup(groupName: String, durationMinutes: Int?) {
        val cleaned = groupName.trim()
        if (cleaned.isBlank()) return
        val members = _devices.value.filter { it.parentalGroup.equals(cleaned, ignoreCase = true) }
        val pauseUntil = if (durationMinutes != null && durationMinutes > 0) {
            System.currentTimeMillis() + durationMinutes * 60_000L
        } else {
            0L // 0L denotes paused until manually resumed
        }

        var anySucceeded = false
        members.forEach { dev ->
            val res = pauseDevice(dev.mac, durationMinutes)
            if (res.success) anySucceeded = true
        }
        if (members.isEmpty() || anySucceeded) {
            val updatedMap = _pausedGroups.value.toMutableMap()
            updatedMap[cleaned] = pauseUntil
            persistPausedGroups(updatedMap)
            if (pauseUntil > 0L) {
                scheduleAutoResume("grp_$cleaned", pauseUntil)
            } else {
                cancelAutoResume("grp_$cleaned")
            }
            postBanner(
                if (durationMinutes != null) "Paused '$cleaned' (${members.size} devices) for ${formatDurationEn(durationMinutes)}"
                else "Paused '$cleaned' (${members.size} devices) until resumed"
            )
        }
    }

    suspend fun resumeParentalGroup(groupName: String, fromAutoTimer: Boolean = false) {
        val cleaned = groupName.trim()
        val members = _devices.value.filter { it.parentalGroup.equals(cleaned, ignoreCase = true) }
        var allOk = true
        members.forEach { dev ->
            if (dev.isBlocked) {
                val res = resumeDevice(dev.mac, fromAutoTimer = false)
                if (!res.success) allOk = false
            }
        }
        // Also check persisted DB entries in case a member wasn't in the last live scan
        db.deviceDao().getByProfile(activeProfileId())
            .filter { it.parentalGroup.equals(cleaned, ignoreCase = true) && it.isBlocked }
            .forEach { saved ->
                if (members.none { it.mac.equals(saved.mac, true) }) {
                    val res = resumeDevice(saved.mac, fromAutoTimer = false)
                    if (!res.success) allOk = false
                }
            }
        if (allOk) {
            val updatedMap = _pausedGroups.value.toMutableMap()
            updatedMap.remove(cleaned)
            persistPausedGroups(updatedMap)
            cancelAutoResume("grp_$cleaned")
            if (fromAutoTimer) {
                notifications.notifyPauseEnded(cleaned, "grp_$cleaned")
            } else {
                postBanner("Resumed group '$cleaned' (${members.size} devices)")
            }
        }
    }

    /**
     * Checks all expired device and group pause timers and reconnects them on the router.
     * Returns true if every expired timer succeeded (or none were expired), false if any
     * router call failed so WorkManager can retry automatically.
     */
    suspend fun checkAndResumeExpiredPauses(nowMillis: Long = System.currentTimeMillis()): Boolean {
        var allResolved = true

        val expiredDevices = db.deviceDao().getExpiredPausedDevices(activeProfileId(), nowMillis)
        for (entity in expiredDevices) {
            val res = resumeDevice(entity.mac, fromAutoTimer = true)
            if (!res.success) allResolved = false
        }

        val expiredGroups = _pausedGroups.value
            .filter { (_, until) -> until > 0L && until <= nowMillis }
            .keys
            .toList()
        for (groupName in expiredGroups) {
            val groupMembersStillBlocked = db.deviceDao().getByProfile(activeProfileId())
                .filter { it.parentalGroup.equals(groupName, ignoreCase = true) && it.isBlocked }
            var groupOk = true
            groupMembersStillBlocked.forEach { member ->
                val res = resumeDevice(member.mac, fromAutoTimer = false)
                if (!res.success) groupOk = false
            }
            if (groupOk) {
                val updatedMap = _pausedGroups.value.toMutableMap()
                updatedMap.remove(groupName)
                persistPausedGroups(updatedMap)
                cancelAutoResume("grp_$groupName")
                notifications.notifyPauseEnded(groupName, "grp_$groupName")
            } else {
                allResolved = false
            }
        }

        return allResolved
    }

    private suspend fun restorePendingPauseTimers() {
        val now = System.currentTimeMillis()
        db.deviceDao().getPausedDevices(activeProfileId()).forEach { entity ->
            val until = entity.blockedUntilMillis ?: return@forEach
            if (until > now) {
                scheduleAutoResume("dev_${entity.mac}", until)
            }
        }
        _pausedGroups.value.forEach { (groupName, until) ->
            if (until > now) {
                scheduleAutoResume("grp_$groupName", until)
            }
        }
    }

    private fun scheduleAutoResume(key: String, resumeAtMillis: Long) {
        DeviceResumeWorker.schedule(context, key, resumeAtMillis)
        activeResumeTimers.remove(key)?.cancel()
        val delayMs = (resumeAtMillis - System.currentTimeMillis()).coerceAtLeast(1_000L)
        activeResumeTimers[key] = scope.launch {
            delay(delayMs)
            val resolved = runCatching { checkAndResumeExpiredPauses() }.getOrDefault(false)
            if (!resolved) {
                // Re-schedule a short retry via WorkManager in case the router was briefly unreachable
                DeviceResumeWorker.schedule(context, key, System.currentTimeMillis() + 30_000L)
            }
        }
    }

    private fun cancelAutoResume(key: String) {
        DeviceResumeWorker.cancel(context, key)
        activeResumeTimers.remove(key)?.cancel()
    }

    private suspend fun persistPausedGroups(map: Map<String, Long>) {
        _pausedGroups.value = map
        persistCurrentPlaceBundle()
    }

    private suspend fun persistSavedGroups(groups: List<String>) {
        val cleaned = groups.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        _savedGroups.value = cleaned
        persistCurrentPlaceBundle()
    }

    private fun decodePausedGroups(raw: String?): Map<String, Long> =
        if (raw.isNullOrBlank()) emptyMap()
        else runCatching { Json.decodeFromString<Map<String, Long>>(raw) }.getOrDefault(emptyMap())

    private fun decodeSavedGroups(raw: String?): List<String> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { Json.decodeFromString<List<String>>(raw) }.getOrDefault(emptyList())

    private fun formatDurationEn(minutes: Int): String = when {
        minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60}h"
        minutes >= 60 -> "${minutes / 60}h ${minutes % 60}m"
        else -> "${minutes}m"
    }

    private fun formatDurationAr(minutes: Int): String = when {
        minutes == 60 -> "ساعة"
        minutes == 120 -> "ساعتين"
        minutes >= 60 && minutes % 60 == 0 -> "${minutes / 60} ساعات"
        minutes >= 60 -> "${minutes / 60} س و ${minutes % 60} د"
        else -> "$minutes دقيقة"
    }

    suspend fun rebootMainRouter(): DriverActionResult = withContext(Dispatchers.IO) {
        if (_networkStatus.value.isReconnectingAfterReboot) {
            _rebootScreenVisible.value = true
            return@withContext DriverActionResult(true, "Router reboot already in progress")
        }

        // Immediately show full-screen timer so user gets instant visual feedback
        _networkStatus.value = _networkStatus.value.copy(
            isReconnectingAfterReboot = true,
            rebootElapsedSeconds = 0,
            rebootExpectedSeconds = 75,
            rebootPhase = NetworkStatusSummary.REBOOT_PHASE_SENDING,
            rebootTargetName = "",
            rebootTargetIp = _activeProfile.value.gatewayIp,
            rebootTargetIsAp = false
        )
        _rebootScreenVisible.value = true

        val result = runCatching {
            val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
            val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
            val res = driver.reboot(creds)
            profile to res
        }.getOrElse { err ->
            _networkStatus.value = _networkStatus.value.copy(
                isReconnectingAfterReboot = false,
                rebootPhase = NetworkStatusSummary.REBOOT_PHASE_IDLE
            )
            _rebootScreenVisible.value = false
            val msg = err.message?.takeIf { it.isNotBlank() } ?: "Could not restart router — opening admin page"
            runCatching {
                openRouterAdminWebView(
                    titleEn = "Router Admin — Reboot",
                    titleAr = "لوحة الراوتر — إعادة التشغيل",
                    hintEn = "$msg. Sign in below to restart manually.",
                    hintAr = "تعذر إرسال أمر إعادة التشغيل تلقائياً. سجّل الدخول أدناه لإعادة التشغيل يدوياً."
                )
            }
            return@withContext DriverActionResult(false, msg, fallbackRequired = true)
        }

        val (profile, res) = result
        if (!res.success) {
            _networkStatus.value = _networkStatus.value.copy(
                isReconnectingAfterReboot = false,
                rebootPhase = NetworkStatusSummary.REBOOT_PHASE_IDLE
            )
            _rebootScreenVisible.value = false
            if (res.fallbackRequired) {
                runCatching {
                    val canRebootNatively = driverRegistry.getDriver(profile.driverType).capabilities.canReboot
                    val detailEn = res.message
                        .substringBefore(" — opening")
                        .trim()
                        .takeIf { it.isNotBlank() }
                    openRouterAdminWebView(
                        titleEn = "Router Admin — Reboot",
                        titleAr = "لوحة الراوتر — إعادة التشغيل",
                        hintEn = if (canRebootNatively && detailEn != null) {
                            "$detailEn. Sign in below to reboot manually."
                        } else {
                            "Direct API reboot isn't supported on this router model/firmware (${profile.driverType.name}). Sign in below to reboot, or choose your router brand in Settings."
                        },
                        hintAr = if (canRebootNatively && detailEn != null) {
                            "تعذر إرسال أمر إعادة التشغيل التلقائي ($detailEn). سجّل الدخول أدناه لإعادة التشغيل يدوياً."
                        } else {
                            "الريستارت التلقائي غير مدعوم لهذا الموديل (${profile.driverType.name}). سجّل الدخول أدناه لعمل ريستارت أو اختر نوع الراوتر من الإعدادات."
                        }
                    )
                }
            } else {
                postBanner(res.message)
            }
            return@withContext res
        }

        if (_adultShield.value.needsDeviceRefresh) {
            _adultShield.value = _adultShield.value.copy(needsDeviceRefresh = false)
        }

        runCatching {
            logEvent(
                category = "Router",
                titleEn = "Router Reboot Initiated",
                titleAr = "تم بدء إعادة تشغيل الراوتر",
                detailEn = res.message,
                detailAr = res.message,
                severity = AuditSeverity.WARNING
            )
        }

        startRebootReconnectTracker(
            targetIp = profile.gatewayIp,
            targetPort = profile.port,
            targetName = "",
            isAccessPoint = false,
            expectedSec = 75
        )
        return@withContext res
    }

    fun dismissRebootScreen() {
        _rebootScreenVisible.value = false
        val phase = _networkStatus.value.rebootPhase
        if (phase == NetworkStatusSummary.REBOOT_PHASE_RECONNECTED ||
            phase == NetworkStatusSummary.REBOOT_PHASE_TIMEOUT
        ) {
            _networkStatus.value = _networkStatus.value.copy(
                isReconnectingAfterReboot = false,
                rebootPhase = NetworkStatusSummary.REBOOT_PHASE_IDLE,
                rebootTargetName = "",
                rebootTargetIp = "",
                rebootTargetIsAp = false
            )
        }
    }

    fun showRebootScreen() {
        if (_networkStatus.value.isReconnectingAfterReboot) {
            _rebootScreenVisible.value = true
        }
    }

    fun retryCheckRouterOnline() {
        val ip = lastRebootTargetIp?.takeIf { it.isNotBlank() } ?: _activeProfile.value.gatewayIp
        val port = if (lastRebootTargetIp != null) lastRebootTargetPort else _activeProfile.value.port
        startRebootReconnectTracker(
            targetIp = ip,
            targetPort = port,
            targetName = lastRebootTargetName,
            isAccessPoint = lastRebootTargetIsAp,
            expectedSec = lastRebootExpectedSec,
            skipWaitForDrop = true
        )
    }

    private fun startRebootReconnectTracker(
        targetIp: String,
        targetPort: Int = 80,
        targetName: String = "",
        isAccessPoint: Boolean = false,
        expectedSec: Int = 75,
        skipWaitForDrop: Boolean = false
    ) {
        lastRebootTargetIp = targetIp
        lastRebootTargetPort = targetPort
        lastRebootTargetName = targetName
        lastRebootTargetIsAp = isAccessPoint
        lastRebootExpectedSec = expectedSec

        rebootTrackerJob?.cancel()
        rebootTrackerJob = scope.launch {
            val maxWaitSec = if (isAccessPoint) 120 else 135
            val startMillis = System.currentTimeMillis()
            var sawTargetDrop = skipWaitForDrop
            var consecutiveUpHits = 0

            _networkStatus.value = _networkStatus.value.copy(
                isReconnectingAfterReboot = true,
                rebootElapsedSeconds = 0,
                rebootExpectedSeconds = expectedSec,
                rebootTargetName = targetName,
                rebootTargetIp = targetIp,
                rebootTargetIsAp = isAccessPoint,
                rebootPhase = if (skipWaitForDrop) {
                    NetworkStatusSummary.REBOOT_PHASE_REBOOTING
                } else {
                    NetworkStatusSummary.REBOOT_PHASE_WAITING_DOWN
                }
            )

            while (true) {
                delay(1000L)
                val elapsed = ((System.currentTimeMillis() - startMillis) / 1000L).toInt().coerceAtLeast(1)
                val alive = runCatching {
                    lanScanner.isPortOpen(targetIp, targetPort, 600) ||
                        lanScanner.isPortOpen(targetIp, 80, 500) ||
                        lanScanner.isPortOpen(targetIp, 443, 500)
                }.getOrDefault(false)

                if (!sawTargetDrop) {
                    if (!alive || elapsed >= 18) {
                        // Target has dropped offline (or 18s grace passed for fast-rebooting models)
                        sawTargetDrop = true
                        consecutiveUpHits = 0
                        _networkStatus.value = _networkStatus.value.copy(
                            rebootElapsedSeconds = elapsed,
                            rebootPhase = NetworkStatusSummary.REBOOT_PHASE_REBOOTING
                        )
                    } else {
                        _networkStatus.value = _networkStatus.value.copy(
                            rebootElapsedSeconds = elapsed,
                            rebootPhase = NetworkStatusSummary.REBOOT_PHASE_WAITING_DOWN
                        )
                    }
                } else {
                    _networkStatus.value = _networkStatus.value.copy(
                        rebootElapsedSeconds = elapsed,
                        rebootPhase = NetworkStatusSummary.REBOOT_PHASE_REBOOTING
                    )
                    if (alive && elapsed >= if (skipWaitForDrop) 1 else 10) {
                        consecutiveUpHits++
                        if (consecutiveUpHits >= 2) {
                            _networkStatus.value = _networkStatus.value.copy(
                                isReconnectingAfterReboot = true,
                                rebootElapsedSeconds = elapsed,
                                rebootPhase = NetworkStatusSummary.REBOOT_PHASE_RECONNECTED,
                                connectionMode = if (isAccessPoint) _networkStatus.value.connectionMode else "LOCAL"
                            )
                            runCatching {
                                if (isAccessPoint) {
                                    val label = targetName.ifBlank { targetIp }
                                    notifications.notifySystemInfo(
                                        6002,
                                        "Access Point Back Online",
                                        "$label reconnected in ${elapsed}s"
                                    )
                                    logEvent(
                                        category = "Access Point",
                                        titleEn = "$label Back Online (${elapsed}s)",
                                        titleAr = "$label عاد للعمل خلال ${elapsed} ثانية",
                                        detailEn = "Access Point $targetIp is responding normally.",
                                        detailAr = "نقطة الوصول $targetIp تستجيب بشكل طبيعي.",
                                        severity = AuditSeverity.PASS
                                    )
                                    _accessPoints.value = _accessPoints.value.map { ap ->
                                        if (ap.ipAddress == targetIp) ap.copy(isOnline = true) else ap
                                    }
                                } else {
                                    notifications.notifySystemInfo(
                                        6001,
                                        "Router Back Online",
                                        "Reconnected successfully in ${elapsed}s"
                                    )
                                    logEvent(
                                        category = "Router",
                                        titleEn = "Router Back Online (${elapsed}s)",
                                        titleAr = "الراوتر عاد للعمل خلال ${elapsed} ثانية",
                                        detailEn = "Gateway $targetIp is responding normally.",
                                        detailAr = "الراوتر $targetIp يستجيب بشكل طبيعي.",
                                        severity = AuditSeverity.PASS
                                    )
                                }
                            }
                            runCatching {
                                if (isAccessPoint) discoverAccessPoints() else refreshAll()
                            }
                            delay(2800L)
                            _networkStatus.value = _networkStatus.value.copy(
                                isReconnectingAfterReboot = false,
                                rebootPhase = NetworkStatusSummary.REBOOT_PHASE_IDLE,
                                rebootTargetName = "",
                                rebootTargetIp = "",
                                rebootTargetIsAp = false
                            )
                            _rebootScreenVisible.value = false
                            break
                        }
                    } else {
                        consecutiveUpHits = 0
                    }
                }

                if (elapsed >= maxWaitSec) {
                    _networkStatus.value = _networkStatus.value.copy(
                        isReconnectingAfterReboot = true,
                        rebootElapsedSeconds = elapsed,
                        rebootPhase = NetworkStatusSummary.REBOOT_PHASE_TIMEOUT
                    )
                    break
                }
            }
        }
    }

    // =========================================================================
    // Multi-Access Point Discovery (LAN-Verified Only — Never Neighbors' Wi-Fi!)
    // =========================================================================
    suspend fun discoverAccessPoints(): List<AccessPointNode> = withContext(Dispatchers.IO) {
        apDiscoveryMutex.withLock {
            _isDiscoveringAps.value = true
            try {
                val profile = _activeProfile.value
                val gw = gatewayDiscovery.discover()
                val savedDomain = db.accessPointDao().getByProfile(activeProfileId()).map { it.toDomain() }

                // When off Wi-Fi (e.g. cellular/remote), do not wipe verified APs — just return sanitized cache
                if (!gw.isOnWifi || gw.subnetPrefix.isBlank()) {
                    val sanitized = AccessPointSanitizer.sanitizeCachedAccessPoints(
                        saved = savedDomain,
                        subnetPrefix = "",
                        gatewayIp = profile.gatewayIp.ifBlank { gw.gatewayIp }
                    ).map { PlacementAdvisor.enrichAccessPoint(it, _routerConfig.value.wifiChannel24) }
                    _accessPoints.value = sanitized
                    return@withLock sanitized
                }

                val scanResults = gatewayDiscovery.getWifiScanResults()
                val mainGwIp = profile.gatewayIp.ifBlank { gw.gatewayIp }

                // Build candidate LAN IPs STRICTLY on our own subnet (never neighboring Wi-Fi SSIDs!)
                val lanDevicesByIp = _devices.value
                    .filter {
                        it.ip.startsWith("${gw.subnetPrefix}.") &&
                            it.ip != gw.gatewayIp &&
                            it.ip != mainGwIp
                    }
                    .associateBy { it.ip.trim() }

                val candidateIps = LinkedHashSet<String>()
                // 1) Common static AP IPs on our subnet (.2, .3, .4, .5, .10, .50, .100, .200, .250, .253, .254)
                candidateIps += lanScanner.probeLikelyAccessPointIps(gw.subnetPrefix, gw.gatewayIp)
                    .filter { it != mainGwIp }
                // 2) Known LAN devices from our router that look like APs/extenders/networking gear (excludes TVs/IoT/Phones)
                lanDevicesByIp.values.forEach { dev ->
                    if (AccessPointSanitizer.isCandidateLanDeviceForAp(dev)) {
                        candidateIps += dev.ip.trim()
                    }
                }
                // 3) Previously user-saved AP IPs on our subnet (with saved credentials or custom name/icon)
                savedDomain.forEach { ap ->
                    val ip = ap.ipAddress.trim()
                    if (AccessPointSanitizer.hasUserState(ap) &&
                        ip.startsWith("${gw.subnetPrefix}.") &&
                        ip != gw.gatewayIp &&
                        ip != mainGwIp
                    ) {
                        candidateIps += ip
                    }
                }

                val tpLinkDriver = driverRegistry.getDriver(RouterDriverType.TP_LINK) as? com.routercontrol.app.data.drivers.tplink.TpLinkDriver

                val discovered = coroutineScope {
                    candidateIps.map { ip ->
                        async {
                            val lanDev = lanDevicesByIp[ip]
                            val existing = AccessPointSanitizer.selectBestExistingMatch(ip, lanDev?.mac, savedDomain)
                            val hasSavedCreds = existing != null &&
                                (existing.encryptedPassword.isNotBlank() || existing.useMainRouterCredentials)

                            val detected = driverRegistry.autoDetect(ip, preferredUseHttps = false)
                            val isVerifiedAp = detected.driver.type != RouterDriverType.GENERIC
                            val portReachable = isVerifiedAp || lanScanner.isPortOpen(ip, 80, 260) || lanScanner.isPortOpen(ip, 443, 260)

                            // Only accept real verified APs on our LAN (or user-saved APs with credentials)
                            if (!isVerifiedAp && !(hasSavedCreds && portReachable) && !(lanDev?.category == DeviceCategory.ACCESS_POINT && portReachable)) {
                                return@async null
                            }

                            val resolvedDriver = when {
                                isVerifiedAp -> detected.driver.type
                                existing != null -> existing.driverType
                                else -> guessDriverFromVendor(lanDev?.vendor.orEmpty())
                            }

                            val apUrl = "${if (detected.useHttps) "https" else "http"}://$ip"
                            val probedModel = if (resolvedDriver == RouterDriverType.TP_LINK && tpLinkDriver != null) {
                                tpLinkDriver.detectModelLabel(apUrl)
                            } else null

                            val canonicalBssid = lanDev?.mac?.uppercase()
                                ?.takeIf { it.isNotBlank() && !OfflineLanScanner.isSyntheticMac(it) }
                                ?: existing?.bssid?.uppercase()?.takeIf { it.isNotBlank() && !it.startsWith("AP:") }
                                ?: "AP:${ip.replace('.', ':')}"

                            // Strictly enrich signal/channel from Wi-Fi scan ONLY by REAL hardware 5-octet MAC prefix
                            // (NEVER match by stale existing.ssid, which could belong to a neighbor's Wi-Fi!)
                            val hasRealMac = !canonicalBssid.startsWith("AP:") && canonicalBssid.count { it == ':' } == 5
                            val macPrefix5 = if (hasRealMac) canonicalBssid.split(":").take(5).joinToString(":") else ""
                            val matchedScan = if (macPrefix5.length == 14) {
                                scanResults.firstOrNull { sr ->
                                    sr.BSSID?.uppercase().orEmpty().startsWith(macPrefix5)
                                }
                            } else null

                            val resolvedVendor = when {
                                resolvedDriver == RouterDriverType.TP_LINK -> "TP-Link"
                                !lanDev?.vendor.isNullOrBlank() && lanDev?.vendor != "Unknown" -> lanDev!!.vendor
                                !existing?.vendor.isNullOrBlank() && !existing!!.vendor.equals("Unknown", true) -> existing.vendor
                                else -> resolvedDriver.name
                            }

                            // Drop stale neighbor SSIDs previously stored as `existing.name` before LAN-only discovery
                            val existingNameLooksStaleNeighbor = existing != null &&
                                existing.name.isNotBlank() &&
                                existing.name.equals(existing.ssid, ignoreCase = true) &&
                                matchedScan == null

                            val lanHostLabel = lanDev?.customName?.takeIf { it.isNotBlank() }
                                ?: lanDev?.hostname?.takeIf {
                                    it.isNotBlank() &&
                                        !it.equals("Unknown", true) &&
                                        !it.startsWith("192.168.") &&
                                        !it.startsWith("10.")
                                }

                            val resolvedName = probedModel
                                ?: lanHostLabel
                                ?: existing?.name?.takeIf {
                                    it.isNotBlank() &&
                                        !existingNameLooksStaleNeighbor &&
                                        !it.startsWith("Access Point (")
                                }
                                ?: matchedScan?.SSID?.takeIf { it.isNotBlank() }
                                ?: "$resolvedVendor ($ip)"

                            val resolvedSsid = matchedScan?.SSID?.takeIf { it.isNotBlank() }
                                ?: if (existingNameLooksStaleNeighbor) "" else existing?.ssid.orEmpty()

                            val node = AccessPointNode(
                                id = existing?.id ?: 0,
                                routerProfileId = profile.id,
                                name = resolvedName,
                                bssid = canonicalBssid,
                                ipAddress = ip,
                                vendor = resolvedVendor,
                                driverType = resolvedDriver,
                                ssid = resolvedSsid,
                                band = matchedScan?.let { if (it.frequency >= 5000) "5 GHz" else "2.4 GHz" }
                                    ?: lanDev?.baseBandLabel
                                    ?: existing?.band
                                    ?: "5 GHz",
                                channel = matchedScan?.let { GatewayDiscovery.frequencyToChannel(it.frequency) }
                                    ?: existing?.channel
                                    ?: 36,
                                rssiDbm = matchedScan?.level
                                    ?: lanDev?.signalDbm
                                    ?: existing?.rssiDbm
                                    ?: gw.rssiDbm,
                                backhaulType = existing?.backhaulType ?: if (lanDev?.isEthernet == true) "Ethernet" else "Wireless",
                                connectedClientsCount = existing?.connectedClientsCount ?: 0,
                                useMainRouterCredentials = existing?.useMainRouterCredentials ?: false,
                                encryptedUsername = existing?.encryptedUsername.orEmpty(),
                                encryptedPassword = existing?.encryptedPassword.orEmpty(),
                                isAuthenticated = existing?.isAuthenticated ?: false,
                                isOnline = portReachable,
                                customName = existing?.customName.orEmpty(),
                                customIcon = existing?.customIcon
                            )
                            PlacementAdvisor.enrichAccessPoint(node, _routerConfig.value.wifiChannel24)
                        }
                    }.awaitAll().filterNotNull()
                }

                // Preserve authenticated user-configured APs on this subnet even if temporarily offline
                val discoveredIps = discovered.map { it.ipAddress.trim() }.toSet()
                val discoveredRealBssids = discovered
                    .map { it.bssid.uppercase() }
                    .filter { !it.startsWith("AP:") }
                    .toSet()
                val offlineAuthenticated = savedDomain
                    .filter { old ->
                        val ip = old.ipAddress.trim()
                        old.isAuthenticated &&
                            ip.startsWith("${gw.subnetPrefix}.") &&
                            ip != gw.gatewayIp &&
                            ip != mainGwIp &&
                            ip !in discoveredIps &&
                            old.bssid.uppercase() !in discoveredRealBssids
                    }
                    .let { AccessPointSanitizer.sanitizeCachedAccessPoints(it, gw.subnetPrefix, mainGwIp) }
                    .map { PlacementAdvisor.enrichAccessPoint(it.copy(isOnline = false), _routerConfig.value.wifiChannel24) }

                val finalNodes = AccessPointSanitizer.sanitizeCachedAccessPoints(
                    saved = discovered + offlineAuthenticated,
                    subnetPrefix = gw.subnetPrefix,
                    gatewayIp = mainGwIp
                )

                // Re-read latest saved AP state right before persisting so any rename/icon edit made
                // while discovery was running is never overwritten by a stale pre-scan snapshot.
                val pid = activeProfileId()
                val latestSaved = db.accessPointDao().getByProfile(pid).map { it.toDomain() }
                val persisted = finalNodes.map { ap ->
                    val latestMatch = AccessPointSanitizer.selectBestExistingMatch(
                        ip = ap.ipAddress,
                        realMac = ap.bssid.takeIf { !it.startsWith("AP:") },
                        saved = latestSaved
                    )
                    val merged = ap.copy(
                        id = latestMatch?.id ?: ap.id,
                        routerProfileId = pid,
                        customName = latestMatch?.customName?.takeIf { it.isNotBlank() } ?: ap.customName,
                        customIcon = latestMatch?.customIcon?.takeIf { !it.isNullOrBlank() } ?: ap.customIcon
                    )
                    val id = db.accessPointDao().upsert(merged.toEntity())
                    merged.copy(id = if (merged.id == 0L) id else merged.id)
                }

                // Strictly sync Room table to ONLY the persisted verified IDs — zero zombie/neighbor/duplicate rows!
                val keepIds = persisted.mapNotNull { it.id.takeIf { id -> id > 0L } }
                if (keepIds.isEmpty()) {
                    db.accessPointDao().deleteByProfile(pid)
                } else {
                    db.accessPointDao().deleteNotInIds(pid, keepIds)
                }

                lastVerifiedApSubnet = gw.subnetPrefix
                _accessPoints.value = persisted
                persisted
            } finally {
                _isDiscoveringAps.value = false
            }
        }
    }

    /**
     * Renames an Access Point and/or sets its persistent custom icon (survives rescans and restarts).
     */
    suspend fun updateAccessPointAppearance(
        ap: AccessPointNode,
        customName: String,
        customIcon: String?
    ) = withContext(Dispatchers.IO) {
        val pid = activeProfileId()
        val cleanedName = customName.trim()
        val cleanedIcon = customIcon?.trim()?.takeIf { it.isNotBlank() }
        val updated = ap.copy(routerProfileId = pid, customName = cleanedName, customIcon = cleanedIcon)
        val persistedId = run {
            val byIdUpdated = if (ap.id > 0L) {
                db.accessPointDao().updateAppearance(ap.id, cleanedName, cleanedIcon)
            } else 0
            if (byIdUpdated > 0) {
                ap.id
            } else {
                val existingRow = db.accessPointDao().findByBssid(pid, ap.bssid)
                    ?: db.accessPointDao().findByIp(pid, ap.ipAddress)
                if (existingRow != null) {
                    db.accessPointDao().updateAppearance(existingRow.id, cleanedName, cleanedIcon)
                    existingRow.id
                } else {
                    db.accessPointDao().upsert(updated.toEntity())
                }
            }
        }
        val finalNode = updated.copy(id = persistedId)
        _accessPoints.value = _accessPoints.value.map { existing ->
            val sameAp = (persistedId > 0L && existing.id == persistedId) ||
                (ap.id > 0L && existing.id == ap.id) ||
                existing.ipAddress.equals(ap.ipAddress, ignoreCase = true) ||
                existing.bssid.equals(ap.bssid, ignoreCase = true)
            if (sameAp) finalNode else existing
        }
    }

    suspend fun renameAccessPoint(ap: AccessPointNode, newName: String) {
        updateAccessPointAppearance(ap, customName = newName, customIcon = ap.customIcon)
    }

    suspend fun setAccessPointCustomIcon(ap: AccessPointNode, iconKey: String?) {
        updateAccessPointAppearance(ap, customName = ap.customName, customIcon = iconKey)
    }

    /**
     * Prompts and stores independent encrypted username & password for each Access Point
     * (or links to main router credentials for Mesh systems), then verifies login immediately.
     */
    suspend fun saveAndTestAccessPointCredentials(
        ap: AccessPointNode,
        ipAddress: String,
        driverType: RouterDriverType,
        useMainCreds: Boolean,
        username: String,
        password: String
    ): DriverActionResult {
        val cleanIp = ipAddress.trim()
        val encUser = if (useMainCreds) "" else crypto.encrypt(username)
        val encPass = if (useMainCreds) "" else crypto.encrypt(password)
        val actualUser = if (useMainCreds) crypto.decrypt(_activeProfile.value.encryptedUsername) else username
        val actualPass = if (useMainCreds) crypto.decrypt(_activeProfile.value.encryptedPassword) else password

        val resolvedDriverType = if (driverType == RouterDriverType.GENERIC || driverType == RouterDriverType.AUTO) {
            val detected = driverRegistry.autoDetect(cleanIp, preferredUseHttps = false)
            if (detected.driver.type != RouterDriverType.GENERIC) detected.driver.type else driverType
        } else {
            driverType
        }

        val driver = driverRegistry.getDriver(resolvedDriverType)
        val loginRes = driver.login(RouterCredentials("http://$cleanIp", actualUser, actualPass))

        val updated = PlacementAdvisor.enrichAccessPoint(
            ap.copy(
                ipAddress = cleanIp,
                driverType = resolvedDriverType,
                useMainRouterCredentials = useMainCreds,
                encryptedUsername = encUser,
                encryptedPassword = encPass,
                isAuthenticated = loginRes.success
            ),
            _routerConfig.value.wifiChannel24
        )
        val id = db.accessPointDao().upsert(updated.toEntity())
        val finalNode = updated.copy(id = if (updated.id == 0L) id else updated.id)
        _accessPoints.value = _accessPoints.value.map {
            if ((ap.id > 0L && it.id == ap.id) || it.bssid == ap.bssid) finalNode else it
        }
        postBanner("AP '${finalNode.displayLabel}': ${loginRes.message}")
        return loginRes
    }

    suspend fun rebootAccessPoint(ap: AccessPointNode): DriverActionResult = withContext(Dispatchers.IO) {
        val apLabel = ap.displayLabel
        if (ap.needsCredentials) {
            return@withContext DriverActionResult(false, "Credentials required for $apLabel")
        }
        if (_networkStatus.value.isReconnectingAfterReboot) {
            _rebootScreenVisible.value = true
            return@withContext DriverActionResult(true, "Reboot already in progress")
        }

        // Immediately show the same full-screen countdown + mini-game screen used for main router reboot
        _networkStatus.value = _networkStatus.value.copy(
            isReconnectingAfterReboot = true,
            rebootElapsedSeconds = 0,
            rebootExpectedSeconds = 55,
            rebootPhase = NetworkStatusSummary.REBOOT_PHASE_SENDING,
            rebootTargetName = apLabel,
            rebootTargetIp = ap.ipAddress,
            rebootTargetIsAp = true
        )
        _rebootScreenVisible.value = true

        val user = if (ap.useMainRouterCredentials) {
            crypto.decrypt(_activeProfile.value.encryptedUsername)
        } else {
            crypto.decrypt(ap.encryptedUsername)
        }
        val pass = if (ap.useMainRouterCredentials) {
            crypto.decrypt(_activeProfile.value.encryptedPassword)
        } else {
            crypto.decrypt(ap.encryptedPassword)
        }
        val apUrl = "http://${ap.ipAddress}"

        val res = runCatching {
            val resolvedDriverType = if (ap.driverType == RouterDriverType.GENERIC || ap.driverType == RouterDriverType.AUTO) {
                val detected = driverRegistry.autoDetect(ap.ipAddress, preferredUseHttps = false)
                if (detected.driver.type != RouterDriverType.GENERIC) {
                    val upgraded = ap.copy(driverType = detected.driver.type)
                    db.accessPointDao().upsert(upgraded.toEntity())
                    _accessPoints.value = _accessPoints.value.map { if (it.bssid == ap.bssid) upgraded else it }
                    detected.driver.type
                } else {
                    ap.driverType
                }
            } else {
                ap.driverType
            }
            val driver = driverRegistry.getDriver(resolvedDriverType)
            driver.reboot(RouterCredentials(apUrl, user, pass))
        }.getOrElse { err ->
            DriverActionResult(false, err.message ?: "Could not reboot $apLabel", fallbackRequired = true)
        }

        if (!res.success) {
            _networkStatus.value = _networkStatus.value.copy(
                isReconnectingAfterReboot = false,
                rebootPhase = NetworkStatusSummary.REBOOT_PHASE_IDLE,
                rebootTargetName = "",
                rebootTargetIp = "",
                rebootTargetIsAp = false
            )
            _rebootScreenVisible.value = false
            if (res.fallbackRequired) {
                _webViewFallbackRequest.value = RouterAdminWebViewRequest(
                    url = apUrl,
                    titleEn = "AP Admin — $apLabel",
                    titleAr = "لوحة نقطة الوصول — $apLabel",
                    hintEn = "Sign in below to reboot $apLabel directly.",
                    hintAr = "سجّل الدخول أدناه لإعادة تشغيل $apLabel.",
                    username = user,
                    password = pass
                )
            } else {
                postBanner(res.message)
            }
            return@withContext res
        }

        runCatching {
            logEvent(
                category = "Access Point",
                titleEn = "Rebooted AP: $apLabel",
                titleAr = "تمت إعادة تشغيل الـ AP: $apLabel",
                detailEn = "IP ${ap.ipAddress} — ${res.message}",
                detailAr = "العنوان ${ap.ipAddress} — ${res.message}",
                severity = AuditSeverity.INFO
            )
        }
        startRebootReconnectTracker(
            targetIp = ap.ipAddress,
            targetPort = 80,
            targetName = apLabel,
            isAccessPoint = true,
            expectedSec = 55
        )
        return@withContext res
    }

    // =========================================================================
    // Smart Modes (Game, Streaming, Downloading, Browsing)
    // =========================================================================
    private fun isDefinitiveQosProbe(result: RouterQosProbeResult): Boolean {
        if (result.supported) return true
        val code = result.diagCode.trim().lowercase()
        return code.isNotBlank() && code !in TRANSIENT_QOS_DIAG_CODES
    }

    private fun isCacheValidForCurrentRouter(
        cached: CachedQosCapability?,
        driverType: RouterDriverType,
        routerModel: String
    ): Boolean {
        if (cached == null || !isDefinitiveQosProbe(cached.probe)) return false
        if (!cached.driverType.equals(driverType.name, ignoreCase = true)) return false
        val currentModel = routerModel.trim()
        val cachedModel = cached.routerModel.trim()
        val currentGeneric = currentModel.isBlank() ||
            currentModel.equals("Home Router", ignoreCase = true) ||
            currentModel.equals("Router", ignoreCase = true)
        val cachedGeneric = cachedModel.isBlank() ||
            cachedModel.equals("Home Router", ignoreCase = true) ||
            cachedModel.equals("Router", ignoreCase = true)
        return currentGeneric || cachedGeneric || cachedModel.equals(currentModel, ignoreCase = true)
    }

    /**
     * Checks router Set Limit Speed (QoS) support once by default for the active router profile
     * and remembers definitive supported/unsupported verdicts in DataStore so the router is not
     * re-probed on every launch.
     */
    suspend fun ensureQosSupportCheckedIfNeeded() {
        if (_smartMode.value.isCheckingQosSupport || _isApplyingSmartMode.value || _isTogglingGuestWifi.value) return
        val status = _networkStatus.value
        val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
        val cached = _cachedQosCapability.value
        if (isCacheValidForCurrentRouter(cached, driver.type, status.routerModel)) {
            if (_smartMode.value.qosProbe != cached!!.probe) {
                _smartMode.value = _smartMode.value.copy(
                    qosProbe = cached.probe,
                    enforcementLevel = cached.probe.enforcementLevel,
                    routerDiagCode = cached.probe.diagCode
                )
            }
            return
        }
        val staticallyKnownDriver = driver.type == RouterDriverType.WE_ZTE || driver.type == RouterDriverType.GENERIC
        if (status.connectionMode == "OFFLINE" && !staticallyKnownDriver) return
        if (!status.isRouterAuthenticated && !staticallyKnownDriver && profile.encryptedPassword.isNotBlank()) return

        probeRouterQosSupport(force = false, silent = true)
    }

    suspend fun probeRouterQosSupport(force: Boolean = true, silent: Boolean = false): RouterQosProbeResult {
        if (_isApplyingSmartMode.value || _isTogglingGuestWifi.value) {
            return _smartMode.value.qosProbe ?: RouterQosProbeResult(
                supported = false,
                readOnlySafe = true,
                diagCode = "busy",
                messageEn = "Router is busy with another action — try again in a few seconds.",
                messageAr = "الراوتر مشغول بعملية أخرى الآن — حاول بعد ثوانٍ."
            )
        }
        val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
        val routerModel = _networkStatus.value.routerModel.trim()
        val cached = _cachedQosCapability.value
        if (!force && isCacheValidForCurrentRouter(cached, driver.type, routerModel)) {
            val cachedProbe = cached!!.probe
            _smartMode.value = _smartMode.value.copy(
                qosProbe = cachedProbe,
                enforcementLevel = cachedProbe.enforcementLevel,
                routerDiagCode = cachedProbe.diagCode
            )
            return cachedProbe
        }

        _isApplyingSmartMode.value = true
        _smartMode.value = _smartMode.value.copy(isBusy = true, isCheckingQosSupport = true)
        return try {
            val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
            val result = driver.probeQosSupport(creds)
            _smartMode.value = _smartMode.value.copy(
                qosProbe = result,
                enforcementLevel = result.enforcementLevel,
                routerDiagCode = result.diagCode,
                isBusy = false,
                isCheckingQosSupport = false
            )
            if (isDefinitiveQosProbe(result)) {
                val entry = CachedQosCapability(
                    driverType = driver.type.name,
                    routerModel = routerModel,
                    probe = result,
                    checkedAtMillis = System.currentTimeMillis()
                )
                _cachedQosCapability.value = entry
                persistQosCapability(activeProfileId(), entry)
                if (!result.supported && _smartModePrefs.value.allowRouterQosWrites) {
                    updateSmartModePreferences { it.copy(allowRouterQosWrites = false) }
                }
            }
            if (!silent) {
                val isArabic = Locale.getDefault().language.startsWith("ar")
                postBanner(if (isArabic) result.messageAr else result.messageEn)
            }
            result
        } finally {
            _isApplyingSmartMode.value = false
            _smartMode.value = _smartMode.value.copy(isBusy = false, isCheckingQosSupport = false)
        }
    }

    /**
     * Enables or disables Set Limit Speed (router QoS writes) from the Home Page.
     * When disabling, cleans up any RouterControl-owned QoS rules immediately; when enabling
     * while a non-NORMAL mood is already active, reapplies the active mood with limits enabled.
     */
    suspend fun setLimitSpeedEnabled(enabled: Boolean) {
        val probe = _smartMode.value.qosProbe
        if (enabled && probe?.supported != true) return
        updateSmartModePreferences { it.copy(allowRouterQosWrites = enabled) }
        val currentMode = _smartMode.value.activeMode
        if (!enabled) {
            if (_ownedQosRules.value.isNotEmpty()) {
                val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
                val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
                runCatching { driver.clearSmartModeQos(creds, _ownedQosRules.value) }
                _ownedQosRules.value = emptyList()
                persistOwnedQosRules(activeProfileId(), emptyList())
                _smartMode.value = _smartMode.value.copy(
                    appliedOnRouter = false,
                    appliedRulesCount = 0
                )
            }
        } else if (currentMode != SmartModeType.NORMAL) {
            activateSmartMode(currentMode, _smartMode.value.targetDeviceMac)
        }
    }

    private suspend fun persistQosCapability(profileId: Long, entry: CachedQosCapability) {
        val raw = runCatching { ispJson.encodeToString(entry) }.getOrDefault("")
        if (raw.isNotBlank()) {
            context.appPrefs.edit { it[placeQosCacheKey(profileId)] = raw }
        }
    }

    suspend fun updateSmartModePreferences(transform: (SmartModePreferences) -> SmartModePreferences) {
        val next = transform(_smartModePrefs.value)
        _smartModePrefs.value = next
        persistSmartModePrefs(activeProfileId(), next)
    }

    suspend fun toggleSmartModeExcludedMac(mac: String) {
        val norm = DeviceDeduplicator.normalizeMac(mac).uppercase()
        updateSmartModePreferences { cur ->
            val updated = cur.excludedMacs.toMutableSet()
            if (!updated.add(norm)) updated.remove(norm)
            cur.copy(excludedMacs = updated)
        }
    }

    suspend fun extendSmartMode(extraMinutes: Int = 30) {
        val cur = _smartMode.value
        if (cur.activeMode == SmartModeType.NORMAL) return
        val base = (cur.expiresAtMillis ?: System.currentTimeMillis()).coerceAtLeast(System.currentTimeMillis())
        _smartMode.value = cur.copy(expiresAtMillis = base + extraMinutes * 60_000L)
        val isArabic = Locale.getDefault().language.startsWith("ar")
        postBanner(
            if (isArabic) "تم تمديد المود +$extraMinutes دقيقة"
            else "Extended mood by +$extraMinutes min"
        )
    }

    suspend fun measureMoodPingNow() {
        if (_smartMode.value.isMeasuringPing) return
        _smartMode.value = _smartMode.value.copy(isMeasuringPing = true)
        try {
            val ping = toolkit.runPingTest("1.1.1.1", count = 4)
                .takeIf { it.avgMs > 0 }
                ?: toolkit.runPingTest(_activeProfile.value.gatewayIp.ifBlank { "192.168.1.1" }, count = 4)
            if (ping.avgMs > 0) {
                _smartMode.value = _smartMode.value.copy(
                    pingMs = ping.avgMs,
                    jitterMs = ping.jitterMs,
                    packetLossPercent = ping.packetLossPercent,
                    hasLivePing = true,
                    isMeasuringPing = false
                )
            } else {
                _smartMode.value = _smartMode.value.copy(isMeasuringPing = false)
            }
        } catch (_: Throwable) {
            _smartMode.value = _smartMode.value.copy(isMeasuringPing = false)
        }
    }

    suspend fun runMoodBufferbloatCheck() {
        if (_smartMode.value.isMeasuringPing) return
        _smartMode.value = _smartMode.value.copy(isMeasuringPing = true)
        try {
            val baseline = toolkit.runPingTest("1.1.1.1", count = 5)
            val loaded = toolkit.runPingTest("8.8.8.8", count = 5)
            val baseMs = if (baseline.avgMs > 0) baseline.avgMs else 0
            val delta = if (baseMs > 0 && loaded.maxMs > 0) {
                (loaded.maxMs - baseMs).coerceAtLeast(0)
            } else 0
            val grade = smartModesEngine.gradeBufferbloat(delta)
            _smartMode.value = _smartMode.value.copy(
                pingMs = if (baseMs > 0) baseMs else _smartMode.value.pingMs,
                jitterMs = if (baseMs > 0) baseline.jitterMs else _smartMode.value.jitterMs,
                packetLossPercent = if (baseMs > 0) baseline.packetLossPercent else _smartMode.value.packetLossPercent,
                baselinePingMs = if (baseMs > 0) baseMs else _smartMode.value.baselinePingMs,
                hasLivePing = baseMs > 0,
                bufferbloatGrade = if (baseMs > 0) grade else "",
                bufferbloatDeltaMs = delta,
                isMeasuringPing = false
            )
            val isArabic = Locale.getDefault().language.startsWith("ar")
            if (baseMs > 0) {
                postBanner(
                    if (isArabic) "نتيجة فحص الاستجابة: $grade (+${delta}ms)"
                    else "Bufferbloat grade: $grade (+${delta}ms)"
                )
            }
        } catch (_: Throwable) {
            _smartMode.value = _smartMode.value.copy(isMeasuringPing = false)
        }
    }

    suspend fun activateSmartMode(mode: SmartModeType, explicitMac: String? = null) {
        if (_isApplyingSmartMode.value || _isTogglingGuestWifi.value) {
            val isArabic = Locale.getDefault().language.startsWith("ar")
            postBanner(
                if (isArabic) "الراوتر مشغول بعملية أخرى — انتظر ثوانٍ وحاول مرة أخرى."
                else "Router is busy with another operation — wait a moment and retry."
            )
            return
        }
        _isApplyingSmartMode.value = true
        _smartMode.value = _smartMode.value.copy(isBusy = true, autoRolledBack = false)
        try {
            activateSmartModeInternal(mode, explicitMac)
        } finally {
            _isApplyingSmartMode.value = false
            _smartMode.value = _smartMode.value.copy(isBusy = false)
        }
    }

    private suspend fun activateSmartModeInternal(mode: SmartModeType, explicitMac: String? = null) {
        val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
        val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
        val smPrefs = _smartModePrefs.value
        val isArabic = Locale.getDefault().language.startsWith("ar")

        val evaluationDevices = if (mode == SmartModeType.GAME) {
            // Pull live online/offline status from the router first so we know immediately if the console is ON or OFF
            if (profile.driverType != RouterDriverType.GENERIC && profile.encryptedPassword.isNotBlank()) {
                runCatching {
                    val liveRaw = driver.getConnectedDevices(creds)
                    if (liveRaw.isNotEmpty()) {
                        val liveByMac = DeviceDeduplicator.deduplicate(liveRaw)
                            .associateBy { DeviceDeduplicator.normalizeMac(it.mac) }
                        val updated = _devices.value.map { existing ->
                            val norm = DeviceDeduplicator.normalizeMac(existing.mac)
                            val live = liveByMac[norm]
                            if (live != null) {
                                existing.copy(
                                    ip = live.ip.ifBlank { existing.ip },
                                    band = live.band.ifBlank { existing.band },
                                    isOnline = live.isOnline
                                )
                            } else {
                                existing.copy(isOnline = false)
                            }
                        }.toMutableList()
                        val existingMacs = updated.map { DeviceDeduplicator.normalizeMac(it.mac) }.toSet()
                        liveByMac.values.forEach { live ->
                            val norm = DeviceDeduplicator.normalizeMac(live.mac)
                            if (norm !in existingMacs) {
                                updated += live.copy(mac = norm)
                            }
                        }
                        _devices.value = DeviceDeduplicator.deduplicate(updated)
                    }
                }
            }

            // Also include any previously known consoles from Room DB as offline if absent from live scan
            val currentList = _devices.value
            val currentMacs = currentList.map { DeviceDeduplicator.normalizeMac(it.mac) }.toSet()
            val savedOfflineConsoles = db.deviceDao().getByProfile(activeProfileId()).mapNotNull { entity ->
                val norm = DeviceDeduplicator.normalizeMac(entity.mac)
                if (norm in currentMacs) return@mapNotNull null
                val cat = runCatching { DeviceCategory.valueOf(entity.category) }.getOrDefault(DeviceCategory.UNKNOWN)
                val device = ClientDevice(
                    mac = norm,
                    ip = entity.ip,
                    hostname = entity.hostname,
                    customName = entity.customName,
                    vendor = entity.vendor,
                    category = cat,
                    isTrusted = entity.isTrusted,
                    isBlocked = entity.isBlocked,
                    isOnline = false,
                    parentalGroup = entity.parentalGroup,
                    blockedUntilMillis = entity.blockedUntilMillis,
                    customIcon = entity.customIcon
                )
                if (device.isGamingConsole || (explicitMac != null && norm.equals(explicitMac, ignoreCase = true))) {
                    device
                } else {
                    null
                }
            }
            currentList + savedOfflineConsoles
        } else {
            _devices.value
        }

        val duration = if (mode == SmartModeType.NORMAL) null else smPrefs.durationMinutes.takeIf { it > 0 }
        val baseState = smartModesEngine.activateMode(mode, evaluationDevices, explicitMac, durationMinutes = duration)

        if (baseState.activationError) {
            _smartMode.value = baseState.copy(
                qosProbe = _smartMode.value.qosProbe,
                bufferbloatGrade = _smartMode.value.bufferbloatGrade,
                bufferbloatDeltaMs = _smartMode.value.bufferbloatDeltaMs,
                pingMs = _smartMode.value.pingMs,
                jitterMs = _smartMode.value.jitterMs,
                hasLivePing = _smartMode.value.hasLivePing
            )
            logEvent(
                category = "Smart Modes",
                titleEn = "Game Mode Not Activated",
                titleAr = "لم يتم تفعيل وضع الألعاب",
                detailEn = baseState.statusNoteEn,
                detailAr = baseState.statusNoteAr,
                severity = AuditSeverity.WARNING
            )
            postBanner(if (isArabic) baseState.statusNoteAr else baseState.statusNoteEn)
            return
        }

        // Measure fast live baseline ping before applying any router QoS rules (read-only).
        val baselinePing = runCatching { toolkit.runPingTest("1.1.1.1", count = 3) }.getOrNull()
        val hasBaseline = baselinePing != null && baselinePing.avgMs > 0

        val capMbps = if (mode == SmartModeType.BROWSING) smPrefs.browsingCapMbps else smPrefs.otherDevicesCapMbps
        val otherOnlineMacs = _devices.value
            .filter { it.isOnline && !it.isBlocked && !it.mac.equals(baseState.targetDeviceMac, ignoreCase = true) }
            .sortedByDescending { it.downloadMbps }
            .map { it.mac }

        val applyConfig = SmartModeApplyConfig(
            allowRouterWrites = smPrefs.allowRouterQosWrites,
            otherDevicesCapMbps = capMbps,
            otherDeviceMacs = otherOnlineMacs,
            excludedMacs = smPrefs.excludedMacs,
            knownOwnedRules = _ownedQosRules.value,
            durationMinutes = duration
        )

        val driverRes = if (mode == SmartModeType.NORMAL) {
            driver.clearSmartModeQos(creds, _ownedQosRules.value)
        } else {
            driver.applySmartModeQos(creds, mode, baseState.targetDeviceMac, applyConfig)
        }

        // Persist ONLY RouterControl-owned rule references for safe future cleanup.
        _ownedQosRules.value = driverRes.ownedRules
        persistOwnedQosRules(activeProfileId(), driverRes.ownedRules)

        // Optional post-apply ping check + automatic safe rollback if latency degraded sharply.
        var afterPing = baselinePing
        var rolledBack = false
        if (mode != SmartModeType.NORMAL &&
            driverRes.appliedOnRouter &&
            smPrefs.autoRollbackOnHighPing &&
            hasBaseline
        ) {
            val probeAfter = runCatching { toolkit.runPingTest("1.1.1.1", count = 3) }.getOrNull()
            if (probeAfter != null && smartModesEngine.shouldAutoRollbackPing(
                    baselinePingMs = baselinePing!!.avgMs,
                    baselineLossPct = baselinePing.packetLossPercent,
                    afterPingMs = probeAfter.avgMs,
                    afterLossPct = probeAfter.packetLossPercent
                )
            ) {
                driver.clearSmartModeQos(creds, driverRes.ownedRules)
                _ownedQosRules.value = emptyList()
                persistOwnedQosRules(activeProfileId(), emptyList())
                rolledBack = true
            }
            if (probeAfter != null && probeAfter.avgMs > 0) afterPing = probeAfter
        }

        val finalMode = if (rolledBack) SmartModeType.NORMAL else mode
        val finalNoteEn = when {
            rolledBack -> "Auto-rolled back to Normal because Ping spiked after applying QoS rules (router restored safely)."
            driverRes.diagCode == "safe_mode_off" -> "${baseState.statusNoteEn} (Safe read-only mode: no router settings changed.)"
            driverRes.appliedOnRouter -> "${baseState.statusNoteEn} (${driverRes.message})"
            driverRes.diagCode.isNotBlank() && driverRes.diagCode != "ok" && driverRes.diagCode != "noop" ->
                "${baseState.statusNoteEn} (Read-only fallback: ${driverRes.message})"
            else -> baseState.statusNoteEn
        }
        val finalNoteAr = when {
            rolledBack -> "تم الرجوع التلقائي للوضع العادي بسبب ارتفاع الـ Ping بعد تطبيق القواعد (الراوتر عاد بأمان)."
            driverRes.diagCode == "safe_mode_off" -> "${baseState.statusNoteAr} (وضع الحماية الآمن مفعّل: لم يتم تغيير أي إعداد في الراوتر.)"
            driverRes.appliedOnRouter -> "${baseState.statusNoteAr} (تم تطبيق ${driverRes.ownedRules.size} قاعدة آمنة على الراوتر.)"
            driverRes.diagCode.isNotBlank() && driverRes.diagCode != "ok" && driverRes.diagCode != "noop" ->
                "${baseState.statusNoteAr} (وضع مراقبة آمن بدون تعديل: ${driverRes.diagCode})"
            else -> baseState.statusNoteAr
        }

        val effectivePing = afterPing?.takeIf { it.avgMs > 0 }
        _smartMode.value = baseState.copy(
            activeMode = finalMode,
            expiresAtMillis = if (finalMode == SmartModeType.NORMAL) null else baseState.expiresAtMillis,
            pingMs = effectivePing?.avgMs ?: _smartMode.value.pingMs,
            jitterMs = effectivePing?.jitterMs ?: _smartMode.value.jitterMs,
            packetLossPercent = effectivePing?.packetLossPercent ?: _smartMode.value.packetLossPercent,
            baselinePingMs = if (hasBaseline) baselinePing!!.avgMs else _smartMode.value.baselinePingMs,
            baselineJitterMs = if (hasBaseline) baselinePing!!.jitterMs else _smartMode.value.baselineJitterMs,
            baselinePacketLossPercent = if (hasBaseline) baselinePing!!.packetLossPercent else _smartMode.value.baselinePacketLossPercent,
            hasLivePing = effectivePing != null || _smartMode.value.hasLivePing,
            bufferbloatGrade = _smartMode.value.bufferbloatGrade,
            bufferbloatDeltaMs = _smartMode.value.bufferbloatDeltaMs,
            enforcementLevel = if (rolledBack) QosEnforcementLevel.ADVISORY_ONLY else driverRes.qosLevel,
            appliedOnRouter = !rolledBack && driverRes.appliedOnRouter,
            routerDiagCode = if (rolledBack) "auto_rollback" else driverRes.diagCode,
            appliedRulesCount = if (rolledBack) 0 else driverRes.ownedRules.size,
            autoRolledBack = rolledBack,
            qosProbe = _smartMode.value.qosProbe,
            statusNoteEn = finalNoteEn,
            statusNoteAr = finalNoteAr
        )

        logEvent(
            category = "Smart Modes",
            titleEn = if (rolledBack) {
                "Auto-Rolled Back ${mode.name} Mode"
            } else if (finalMode == SmartModeType.GAME && baseState.targetDeviceName != null) {
                "Game Mode Active (${baseState.targetDeviceName})"
            } else {
                "Activated ${finalMode.name} Mode"
            },
            titleAr = if (rolledBack) {
                "تراجع تلقائي من وضع ${mode.name}"
            } else if (finalMode == SmartModeType.GAME && baseState.targetDeviceName != null) {
                "تفعيل وضع الألعاب (${baseState.targetDeviceName})"
            } else {
                "تفعيل وضع ${finalMode.name}"
            },
            detailEn = finalNoteEn,
            detailAr = finalNoteAr,
            severity = if (rolledBack) AuditSeverity.WARNING else AuditSeverity.PASS
        )
        postBanner(if (isArabic) finalNoteAr else finalNoteEn)
    }

    private suspend fun persistSmartModePrefs(profileId: Long, prefs: SmartModePreferences) {
        val raw = runCatching { ispJson.encodeToString(prefs) }.getOrDefault("")
        if (raw.isNotBlank()) {
            context.appPrefs.edit { it[placeSmartModePrefsKey(profileId)] = raw }
        }
    }

    private suspend fun persistOwnedQosRules(profileId: Long, rules: List<RouterQosRuleRef>) {
        val raw = runCatching { ispJson.encodeToString(rules) }.getOrDefault("[]")
        context.appPrefs.edit { it[placeOwnedQosRulesKey(profileId)] = raw }
    }

    // =========================================================================
    // Guest Wi-Fi (Turn ON / Turn OFF + Client Isolation + QR)
    // =========================================================================
    private fun isPairedController(): Boolean {
        val st = _smartHomeState.value
        return st.isPaired && st.deviceRole == SmartHomeDeviceRole.CONTROLLER
    }

    private suspend fun applyLiveGuestStatus(
        enabled: Boolean,
        ssid: String = "",
        password: String = "",
        clientIsolation: Boolean? = null
    ) {
        val cur = _guestWifi.value
        val nextSsid = if (ssid.isNotBlank()) {
            SmartHomeCapabilityResolver.sanitizeGuestSsid(ssid, cur.ssid)
        } else {
            cur.ssid
        }
        val nextPass = SmartHomeCapabilityResolver.validateGuestPassword(password) ?: cur.password
        val nextIso = clientIsolation ?: cur.clientIsolation
        val synced = cur.copy(
            isEnabled = enabled,
            ssid = nextSsid,
            password = nextPass,
            clientIsolation = nextIso,
            expiresAtMillis = if (enabled) cur.expiresAtMillis else 0L
        )
        if (synced != cur) {
            _guestWifi.value = synced
            persistGuestWifiState(synced)
        }
    }

    private suspend fun applyCloudSnapshotToLocalState(
        snapshot: RouterLiveStateSnapshot?,
        respectLocalGraceWindow: Boolean = false
    ) {
        if (snapshot == null || snapshot.updatedAtMs <= 0L) return
        if (respectLocalGraceWindow && (System.currentTimeMillis() - lastLocalGuestChangeAtMs) < 15_000L) {
            return
        }
        val cloudPass = if (snapshot.guestWifiEnabled) {
            SmartHomeCapabilityResolver.validateGuestPassword(snapshot.guestPassword).orEmpty()
        } else {
            ""
        }
        applyLiveGuestStatus(
            enabled = snapshot.guestWifiEnabled,
            ssid = snapshot.guestSsid,
            password = cloudPass,
            clientIsolation = snapshot.guestClientIsolation
        )
    }

    private suspend fun syncGuestWifiFromCloudBridge(
        queryLive: Boolean,
        respectLocalGraceWindow: Boolean = false
    ): Boolean {
        val st = _smartHomeState.value
        val token = getDecryptedSmartHomeDeviceToken()
        if (!isPairedController() || token.isBlank() || st.bridgeUrl.isBlank() || st.homeId.isBlank()) {
            return false
        }
        val listResp = smartHomeBridgeClient.listRelays(st.bridgeUrl, st.homeId, token).getOrNull() ?: return false
        _smartHomeState.value = _smartHomeState.value.copy(
            registeredRelays = listResp.relays,
            googleLinked = listResp.googleLinked,
            alexaLinked = listResp.alexaLinked
        )
        applyCloudSnapshotToLocalState(listResp.lastState, respectLocalGraceWindow = respectLocalGraceWindow)
        val hasOnlineHub = listResp.relays.any {
            it.role == SmartHomeDeviceRole.HOME_RELAY_HUB.name && it.isOnline
        }
        if (!queryLive) {
            return hasOnlineHub && (listResp.lastState?.updatedAtMs ?: 0L) > 0L
        }
        if (!hasOnlineHub) return false
        val cmd = CloudRelayCommand(
            commandId = "sync_${UUID.randomUUID().toString().take(8)}",
            source = "controller",
            action = "QUERY"
        )
        val queryRes = smartHomeBridgeClient.sendControllerCommand(st.bridgeUrl, st.homeId, token, cmd).getOrNull()
        if (queryRes?.ok == true && queryRes.state != null) {
            applyCloudSnapshotToLocalState(queryRes.state, respectLocalGraceWindow = false)
            return true
        }
        return false
    }

    private suspend fun sendGuestWifiViaActiveRelay(
        enabled: Boolean,
        ssid: String? = null,
        password: String? = null,
        clientIsolation: Boolean? = null
    ): CloudRelayCommandResult? {
        val st = _smartHomeState.value
        val token = getDecryptedSmartHomeDeviceToken()
        if (!isPairedController() || token.isBlank() || st.bridgeUrl.isBlank() || st.homeId.isBlank()) {
            return null
        }
        val cmd = CloudRelayCommand(
            commandId = "guest_${UUID.randomUUID().toString().take(8)}",
            source = "controller",
            action = "SET_GUEST_WIFI",
            enabled = enabled,
            ssid = if (enabled) ssid else null,
            password = if (enabled) password else null,
            clientIsolation = if (enabled) clientIsolation else null
        )
        return smartHomeBridgeClient.sendControllerCommand(st.bridgeUrl, st.homeId, token, cmd).getOrNull()
    }

    private fun isRouterSessionBusyMessage(msg: String): Boolean {
        val low = msg.lowercase()
        return low.contains("busy") || low.contains("locked") || low.contains("other user") || low.contains("timed out")
    }

    /**
     * Pushes a status-only SYNC_GUEST_STATE update to the Active Relay Hub after a local
     * router change so the Hub, Cloud Bridge, and Google Home / Alexa stay aligned without
     * making the Hub touch the router a second time. Automatically falls back to QUERY if
     * the Relay Hub is still running an older APK version.
     */
    private fun notifyRelayHubGuestStateAsync(state: GuestWifiState) {
        if (!isPairedController()) return
        scope.launch {
            val st = _smartHomeState.value
            val token = getDecryptedSmartHomeDeviceToken()
            if (token.isBlank() || st.bridgeUrl.isBlank() || st.homeId.isBlank()) return@launch
            val syncCmd = CloudRelayCommand(
                commandId = "gsync_${UUID.randomUUID().toString().take(8)}",
                source = "controller",
                action = "SYNC_GUEST_STATE",
                enabled = state.isEnabled,
                ssid = state.ssid,
                password = if (state.isEnabled) state.password else null,
                clientIsolation = state.clientIsolation
            )
            val res = runCatching {
                smartHomeBridgeClient.sendControllerCommand(st.bridgeUrl, st.homeId, token, syncCmd).getOrNull()
            }.getOrNull()
            if (res?.errorCode == "functionNotSupported") {
                delay(1_000L)
                val queryCmd = CloudRelayCommand(
                    commandId = "resync_${UUID.randomUUID().toString().take(8)}",
                    source = "controller",
                    action = "QUERY"
                )
                runCatching {
                    smartHomeBridgeClient.sendControllerCommand(st.bridgeUrl, st.homeId, token, queryCmd)
                }
            }
        }
    }

    suspend fun syncGuestWifiFromRouter() {
        val cloudLastState = if (isPairedController()) {
            val st = _smartHomeState.value
            val token = getDecryptedSmartHomeDeviceToken()
            if (token.isNotBlank() && st.bridgeUrl.isNotBlank() && st.homeId.isNotBlank()) {
                runCatching {
                    smartHomeBridgeClient.listRelays(st.bridgeUrl, st.homeId, token).getOrNull()
                }.getOrNull()?.also { resp ->
                    _smartHomeState.value = _smartHomeState.value.copy(
                        registeredRelays = resp.relays,
                        googleLinked = resp.googleLinked,
                        alexaLinked = resp.alexaLinked
                    )
                }?.lastState
            } else {
                null
            }
        } else {
            null
        }

        val gw = runCatching { gatewayDiscovery.discover() }.getOrNull()
        val canQueryLocal = gw?.isOnWifi == true && _activeProfile.value.encryptedPassword.isNotBlank()
        if (canQueryLocal) {
            val localStatus = runCatching {
                val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
                if (profile.driverType == RouterDriverType.GENERIC || profile.driverType == RouterDriverType.AUTO) {
                    null
                } else {
                    val creds = buildCredentials(profile, gw?.ssid ?: _networkStatus.value.ssid, true)
                    withTimeoutOrNull(12_000L) { driver.getGuestWifiStatus(creds) }
                }
            }.getOrNull()
            if (localStatus != null) {
                val mergedPassword = localStatus.password.ifBlank {
                    if (localStatus.enabled && cloudLastState?.guestWifiEnabled == true) {
                        SmartHomeCapabilityResolver.validateGuestPassword(cloudLastState.guestPassword).orEmpty()
                    } else {
                        ""
                    }
                }
                val mergedIsolation = if (localStatus.enabled && cloudLastState?.guestWifiEnabled == true) {
                    cloudLastState.guestClientIsolation
                } else {
                    null
                }
                applyLiveGuestStatus(
                    enabled = localStatus.enabled,
                    ssid = localStatus.ssid,
                    password = mergedPassword,
                    clientIsolation = mergedIsolation
                )
                // Self-heal Relay Hub & Cloud Bridge if router ground truth differs from Cloud lastState
                if (isPairedController() && cloudLastState != null) {
                    val updated = _guestWifi.value
                    val cloudOutOfSync = cloudLastState.guestWifiEnabled != updated.isEnabled ||
                        (updated.isEnabled && (
                            cloudLastState.guestSsid != updated.ssid ||
                                cloudLastState.guestPassword != updated.password
                            ))
                    if (cloudOutOfSync) {
                        notifyRelayHubGuestStateAsync(updated)
                    }
                }
                return
            }
        }

        if (isPairedController()) {
            if (cloudLastState != null) {
                applyCloudSnapshotToLocalState(cloudLastState, respectLocalGraceWindow = true)
            }
            runCatching { syncGuestWifiFromCloudBridge(queryLive = true) }
        }
    }

    suspend fun startGuestWifi(
        ssid: String,
        password: String,
        durationMinutes: Int = 0,
        clientIsolation: Boolean = true,
        maxSpeedMbps: Int = 0
    ): DriverActionResult {
        if (_isTogglingGuestWifi.value) {
            return DriverActionResult(false, "Guest Wi-Fi update already in progress")
        }
        val cleanSsid = SmartHomeCapabilityResolver.sanitizeGuestSsid(ssid, _guestWifi.value.ssid)
        val cleanPassword = SmartHomeCapabilityResolver.validateGuestPassword(password)
        if (cleanPassword == null) {
            val isAr = Locale.getDefault().language.startsWith("ar")
            val msg = if (isAr) "كلمة مرور شبكة الضيوف يجب أن تكون بين 8 و63 حرفاً"
            else "Guest Wi-Fi password must be 8–63 characters"
            postBanner(msg)
            return DriverActionResult(false, msg)
        }
        _isTogglingGuestWifi.value = true
        try {
            val state = guestWifiManager.startSession(cleanSsid, cleanPassword, durationMinutes, clientIsolation, maxSpeedMbps)
            val gw = runCatching { gatewayDiscovery.discover() }.getOrNull()
            val canUseLocal = gw?.isOnWifi == true && _activeProfile.value.encryptedPassword.isNotBlank()

            if (!canUseLocal && isPairedController()) {
                val relayRes = withTimeoutOrNull(14_000L) {
                    sendGuestWifiViaActiveRelay(
                        enabled = true,
                        ssid = state.ssid,
                        password = state.password,
                        clientIsolation = state.clientIsolation
                    )
                }
                if (relayRes?.ok == true) {
                    val confirmedSsid = relayRes.state?.guestSsid?.ifBlank { state.ssid } ?: state.ssid
                    val confirmedPass = SmartHomeCapabilityResolver.validateGuestPassword(relayRes.state?.guestPassword) ?: state.password
                    val confirmedIso = relayRes.state?.guestClientIsolation ?: state.clientIsolation
                    val syncedOn = state.copy(
                        ssid = confirmedSsid,
                        password = confirmedPass,
                        clientIsolation = confirmedIso,
                        isEnabled = true
                    )
                    lastLocalGuestChangeAtMs = System.currentTimeMillis()
                    _guestWifi.value = syncedOn
                    persistGuestWifiState(syncedOn)
                    postBanner(relayRes.message.ifBlank { "Guest Wi-Fi '${syncedOn.ssid}' ON" })
                    return DriverActionResult(true, relayRes.message.ifBlank { "Guest Wi-Fi ON" })
                }
                val errMsg = relayRes?.message?.ifBlank { "Home Relay Hub did not respond" }
                    ?: "Home Relay Hub did not respond"
                postBanner(errMsg)
                return DriverActionResult(false, errMsg)
            }

            val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
            val creds = buildCredentials(profile, gw?.ssid ?: _networkStatus.value.ssid, true)
            val res = withTimeoutOrNull(35_000L) {
                if (profile.encryptedPassword.isNotBlank() && driver.type != RouterDriverType.WE_HUAWEI) {
                    driver.login(creds)
                }
                driver.setGuestWifi(
                    credentials = creds,
                    enabled = true,
                    ssid = state.ssid,
                    password = state.password,
                    clientIsolation = state.clientIsolation,
                    maxSpeedMbps = state.maxSpeedMbps
                )
            } ?: run {
                // Radio reset can stall the HTTP reply even after the router applied the change — verify once.
                val live = runCatching {
                    withTimeoutOrNull(6_000L) { driver.getGuestWifiStatus(creds) }
                }.getOrNull()
                if (live?.enabled == true) {
                    DriverActionResult(true, "Guest Wi-Fi '${live.ssid.ifBlank { state.ssid }}' ON")
                } else {
                    DriverActionResult(
                        success = false,
                        message = "Router timed out while enabling Guest Wi-Fi — check Wi-Fi or retry in 30s",
                        fallbackRequired = false
                    )
                }
            }

            if (!res.success && isPairedController() && isRouterSessionBusyMessage(res.message)) {
                val relayRes = withTimeoutOrNull(14_000L) {
                    sendGuestWifiViaActiveRelay(
                        enabled = true,
                        ssid = state.ssid,
                        password = state.password,
                        clientIsolation = state.clientIsolation
                    )
                }
                if (relayRes?.ok == true) {
                    val confirmedSsid = relayRes.state?.guestSsid?.ifBlank { state.ssid } ?: state.ssid
                    val confirmedPass = SmartHomeCapabilityResolver.validateGuestPassword(relayRes.state?.guestPassword) ?: state.password
                    val confirmedIso = relayRes.state?.guestClientIsolation ?: state.clientIsolation
                    val syncedOn = state.copy(
                        ssid = confirmedSsid,
                        password = confirmedPass,
                        clientIsolation = confirmedIso,
                        isEnabled = true
                    )
                    lastLocalGuestChangeAtMs = System.currentTimeMillis()
                    _guestWifi.value = syncedOn
                    persistGuestWifiState(syncedOn)
                    postBanner(relayRes.message.ifBlank { "Guest Wi-Fi '${syncedOn.ssid}' ON" })
                    return DriverActionResult(true, relayRes.message.ifBlank { "Guest Wi-Fi ON" })
                }
            }

            if (res.success) {
                lastLocalGuestChangeAtMs = System.currentTimeMillis()
                _guestWifi.value = state
                persistGuestWifiState(state)
                logEvent(
                    category = "Guest Wi-Fi",
                    titleEn = "Guest Wi-Fi Turned On",
                    titleAr = "تم تشغيل شبكة الضيوف",
                    detailEn = "SSID: ${state.ssid} • Isolation: $clientIsolation",
                    detailAr = "الشبكة: ${state.ssid} • العزل: $clientIsolation",
                    severity = AuditSeverity.INFO
                )
                postBanner(res.message.ifBlank { "Guest Wi-Fi '${state.ssid}' ON" })
                notifyRelayHubGuestStateAsync(state)
            } else if (res.fallbackRequired) {
                // Keep live enabled state if already ON while saving chosen SSID/password locally
                val wasEnabled = _guestWifi.value.isEnabled
                val saved = state.copy(isEnabled = wasEnabled, expiresAtMillis = if (wasEnabled) _guestWifi.value.expiresAtMillis else 0L)
                persistGuestWifiState(saved)
                _guestWifi.value = saved
                openRouterAdminWebView(
                    titleEn = "Guest Wi-Fi Setup (${state.ssid})",
                    titleAr = "إعداد شبكة الضيوف (${state.ssid})",
                    hintEn = "${res.message}. Enable Guest SSID '${state.ssid}', password '${state.password}'.",
                    hintAr = "${res.message}. فعّل شبكة الضيوف '${state.ssid}'، كلمة المرور '${state.password}'."
                )
            } else {
                postBanner(res.message)
            }
            return res
        } finally {
            _isTogglingGuestWifi.value = false
        }
    }

    suspend fun extendGuestWifi(extraMinutes: Int = 30) {
        val extended = guestWifiManager.extendSession(_guestWifi.value, extraMinutes)
        _guestWifi.value = extended
        persistGuestWifiState(extended)
        postBanner("Guest Wi-Fi extended by +$extraMinutes min")
    }

    suspend fun disableGuestWifi(): DriverActionResult {
        if (_isTogglingGuestWifi.value) {
            return DriverActionResult(false, "Guest Wi-Fi update already in progress")
        }
        _isTogglingGuestWifi.value = true
        try {
            val stopped = guestWifiManager.stopSession(_guestWifi.value)
            val gw = runCatching { gatewayDiscovery.discover() }.getOrNull()
            val canUseLocal = gw?.isOnWifi == true && _activeProfile.value.encryptedPassword.isNotBlank()

            if (!canUseLocal && isPairedController()) {
                val relayRes = withTimeoutOrNull(14_000L) { sendGuestWifiViaActiveRelay(enabled = false) }
                if (relayRes?.ok == true) {
                    val confirmedSsid = relayRes.state?.guestSsid?.ifBlank { stopped.ssid } ?: stopped.ssid
                    val syncedOff = stopped.copy(ssid = confirmedSsid, isEnabled = false, expiresAtMillis = 0L)
                    lastLocalGuestChangeAtMs = System.currentTimeMillis()
                    _guestWifi.value = syncedOff
                    persistGuestWifiState(syncedOff)
                    logEvent(
                        category = "Guest Wi-Fi",
                        titleEn = "Guest Wi-Fi Turned Off",
                        titleAr = "تم إغلاق شبكة الضيوف",
                        detailEn = "Guest Wi-Fi '${syncedOff.ssid}' turned off via Home Relay Hub.",
                        detailAr = "تم إغلاق شبكة الضيوف '${syncedOff.ssid}' عبر جهاز الربط المنزلي.",
                        severity = AuditSeverity.INFO
                    )
                    postBanner(relayRes.message.ifBlank { "Guest Wi-Fi turned OFF" })
                    return DriverActionResult(true, relayRes.message.ifBlank { "Guest Wi-Fi turned OFF" })
                }
                val errMsg = relayRes?.message?.ifBlank { "Home Relay Hub did not confirm Guest Wi-Fi OFF" }
                    ?: "Home Relay Hub did not respond"
                postBanner(errMsg)
                return DriverActionResult(false, errMsg)
            }

            val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
            val creds = buildCredentials(profile, gw?.ssid ?: _networkStatus.value.ssid, true)
            val res = withTimeoutOrNull(35_000L) {
                if (profile.encryptedPassword.isNotBlank() && driver.type != RouterDriverType.WE_HUAWEI) {
                    driver.login(creds)
                }
                driver.setGuestWifi(
                    credentials = creds,
                    enabled = false,
                    ssid = stopped.ssid,
                    password = stopped.password,
                    clientIsolation = stopped.clientIsolation,
                    maxSpeedMbps = 0
                )
            } ?: run {
                // Radio reset can stall the HTTP reply even after the router turned Guest Wi-Fi off — verify once.
                val live = runCatching {
                    withTimeoutOrNull(6_000L) { driver.getGuestWifiStatus(creds) }
                }.getOrNull()
                if (live != null && !live.enabled) {
                    DriverActionResult(true, "Guest Wi-Fi turned OFF")
                } else {
                    DriverActionResult(
                        success = false,
                        message = "Router timed out while disabling Guest Wi-Fi — check Wi-Fi or retry in 30s",
                        fallbackRequired = false
                    )
                }
            }

            if (!res.success && isPairedController() && isRouterSessionBusyMessage(res.message)) {
                val relayRes = withTimeoutOrNull(14_000L) { sendGuestWifiViaActiveRelay(enabled = false) }
                if (relayRes?.ok == true) {
                    val confirmedSsid = relayRes.state?.guestSsid?.ifBlank { stopped.ssid } ?: stopped.ssid
                    val syncedOff = stopped.copy(ssid = confirmedSsid, isEnabled = false, expiresAtMillis = 0L)
                    lastLocalGuestChangeAtMs = System.currentTimeMillis()
                    _guestWifi.value = syncedOff
                    persistGuestWifiState(syncedOff)
                    postBanner(relayRes.message.ifBlank { "Guest Wi-Fi turned OFF" })
                    return DriverActionResult(true, relayRes.message.ifBlank { "Guest Wi-Fi turned OFF" })
                }
            }

            if (res.success) {
                lastLocalGuestChangeAtMs = System.currentTimeMillis()
                _guestWifi.value = stopped
                persistGuestWifiState(stopped)
                logEvent(
                    category = "Guest Wi-Fi",
                    titleEn = "Guest Wi-Fi Turned Off",
                    titleAr = "تم إغلاق شبكة الضيوف",
                    detailEn = "Guest Wi-Fi '${stopped.ssid}' turned off.",
                    detailAr = "تم إغلاق شبكة الضيوف '${stopped.ssid}'.",
                    severity = AuditSeverity.INFO
                )
                postBanner(res.message.ifBlank { "Guest Wi-Fi turned OFF" })
                notifyRelayHubGuestStateAsync(stopped)
            } else if (res.fallbackRequired) {
                openRouterAdminWebView(
                    titleEn = "Disable Guest Wi-Fi",
                    titleAr = "إغلاق شبكة الضيوف",
                    hintEn = res.message,
                    hintAr = "${res.message}. افتح لوحة الراوتر لإغلاق شبكة الضيوف يدوياً."
                )
            } else {
                postBanner(res.message)
            }
            return res
        } finally {
            _isTogglingGuestWifi.value = false
        }
    }

    // =========================================================================
    // Audit, 1-Click Security Fixes, Schedules, Quota, Toolkit, Backup & Updates
    // =========================================================================
    suspend fun fixAuditIssue(rec: AuditRecommendation): DriverActionResult {
        val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
        val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
        if (profile.encryptedPassword.isNotBlank() && driver.type != RouterDriverType.WE_HUAWEI) {
            driver.login(creds)
        }
        val isAr = Locale.getDefault().language.startsWith("ar")

        val res = when (rec.fixType) {
            AuditFixType.APPLY_FASTEST_DNS -> {
                val currentPrimary = _routerConfig.value.currentDnsPrimary
                val freshBenchmarks = auditor.benchmarkDnsServers(currentDnsPrimary = currentPrimary)
                _auditReport.value = _auditReport.value?.copy(dnsBenchmarks = freshBenchmarks)

                val winner = RouterAuditorEngine.pickFastestStandardDns(freshBenchmarks, excludePrimaryIp = currentPrimary)
                val (primary, secondary, winnerLabel) = if (winner != null) {
                    Triple(winner.primaryIp, winner.secondaryIp, "${winner.name} (${winner.latencyMs} ms)")
                } else {
                    val parts = rec.fixValue.split(",")
                    val pIp = parts.getOrNull(0)?.trim().orEmpty()
                    val sIp = parts.getOrNull(1)?.trim().orEmpty()
                    if (pIp.isBlank()) {
                        return DriverActionResult(
                            success = false,
                            message = if (isAr) "تعذّر الوصول لأي خادم DNS أثناء الاختبار" else "No DNS server responded during benchmark"
                        )
                    }
                    Triple(pIp, sIp, pIp)
                }

                val r = driver.setDnsServers(creds, primary, secondary)
                if (r.success) {
                    _routerConfig.value = _routerConfig.value.copy(
                        currentDnsPrimary = primary,
                        currentDnsSecondary = secondary
                    )
                    r.copy(
                        message = if (isAr) {
                            "تم الاختبار والتبديل إلى الأسرع: $winnerLabel"
                        } else {
                            "Tested live & switched to fastest DNS: $winnerLabel"
                        }
                    )
                } else {
                    r.copy(
                        message = if (isAr) {
                            "الأسرع حالياً: $winnerLabel — ${r.message}"
                        } else {
                            "Fastest DNS: $winnerLabel — ${r.message}"
                        }
                    )
                }
            }
            AuditFixType.DISABLE_WPS -> {
                val r = driver.setWpsEnabled(creds, false)
                if (r.success) {
                    _routerConfig.value = _routerConfig.value.copy(wpsEnabled = false)
                }
                r
            }
            AuditFixType.OPTIMIZE_WIFI_CHANNEL -> {
                val ch = rec.fixValue.toIntOrNull() ?: (_auditReport.value?.recommendedChannel24 ?: 11)
                val r = driver.setWifiChannel(creds, ch)
                if (r.success) {
                    _routerConfig.value = _routerConfig.value.copy(wifiChannel24 = ch, autoChannel24 = false)
                    _wifiSettings.value = _wifiSettings.value.copy(
                        radio24 = _wifiSettings.value.radio24.copy(channel = ch, autoChannel = false)
                    )
                }
                r
            }
            AuditFixType.OPTIMIZE_WIFI_CHANNEL_5 -> {
                val ch = rec.fixValue.toIntOrNull() ?: (_auditReport.value?.recommendedChannel5 ?: 36)
                val r = driver.setWifiChannel5(creds, ch)
                if (r.success) {
                    _routerConfig.value = _routerConfig.value.copy(wifiChannel5 = ch, autoChannel5 = false)
                    _wifiSettings.value = _wifiSettings.value.copy(
                        radio5 = _wifiSettings.value.radio5.copy(channel = ch, autoChannel = false)
                    )
                }
                r
            }
            AuditFixType.DISABLE_UPNP -> {
                val r = driver.setUpnpEnabled(creds, false)
                if (r.success) {
                    _routerConfig.value = _routerConfig.value.copy(upnpEnabled = false)
                }
                r
            }
            AuditFixType.DISABLE_REMOTE_MGMT -> {
                val r = driver.setRemoteManagementEnabled(creds, false)
                if (r.success) {
                    _routerConfig.value = _routerConfig.value.copy(remoteManagementEnabled = false)
                }
                r
            }
            AuditFixType.ENABLE_WEEKLY_REBOOT -> {
                upsertSchedule(
                    RouterSchedule(
                        title = if (isAr) "إعادة تشغيل أسبوعي تلقائي" else "Weekly Auto-Reboot (4 AM)",
                        type = ScheduleType.AUTO_REBOOT,
                        startHour = 4,
                        startMinute = 0,
                        daysOfWeekMask = 0b0010000,
                        enabled = true,
                        syncToRouterNative = false
                    )
                )
                DriverActionResult(true, if (isAr) "تم تفعيل جدول الريستارت الأسبوعي" else "Enabled weekly 4 AM Auto-Reboot schedule")
            }
            AuditFixType.CHANGE_ADMIN_PASSWORD,
            AuditFixType.UPGRADE_WIFI_ENCRYPTION,
            AuditFixType.CLOSE_INSECURE_PORTS -> {
                DriverActionResult(
                    success = false,
                    message = if (isAr) rec.actionHintAr else rec.actionHintEn,
                    fallbackRequired = true
                )
            }
            AuditFixType.CHECK_VDSL_LINE,
            AuditFixType.NONE -> {
                DriverActionResult(true, if (isAr) rec.actionHintAr else rec.actionHintEn)
            }
        }

        if (res.success) {
            markAuditIssueResolved(rec.id)
            logEvent(
                category = "Security",
                titleEn = "Fixed: ${rec.titleEn}",
                titleAr = "تم حل: ${rec.titleAr}",
                detailEn = res.message,
                detailAr = res.message,
                severity = AuditSeverity.PASS
            )
            postBanner(res.message)
            runCatching { runFullAudit() }
        } else if (res.fallbackRequired) {
            if (res.message.isNotBlank()) postBanner(res.message)
            openRouterAdminWebView(
                titleEn = rec.titleEn,
                titleAr = rec.titleAr,
                hintEn = "${rec.actionHintEn.trimEnd('.')}. Tap Auto-Fill to log in.",
                hintAr = "${rec.actionHintAr.trimEnd('.')}. اضغط «ملء البيانات» لتسجيل الدخول."
            )
        } else {
            postBanner(res.message)
        }
        return res
    }

    suspend fun fixAllSafeIssues(): Int {
        val report = _auditReport.value ?: return 0
        val autoFixTypes = setOf(
            AuditFixType.APPLY_FASTEST_DNS,
            AuditFixType.DISABLE_WPS,
            AuditFixType.OPTIMIZE_WIFI_CHANNEL,
            AuditFixType.OPTIMIZE_WIFI_CHANNEL_5,
            AuditFixType.ENABLE_WEEKLY_REBOOT
        )
        val targets = report.recommendations.filter { !it.isResolved && it.fixType in autoFixTypes }
        var fixed = 0
        for (rec in targets) {
            val r = fixAuditIssue(rec)
            if (r.success) fixed++
        }
        val isAr = Locale.getDefault().language.startsWith("ar")
        postBanner(
            if (isAr) "تم تطبيق $fixed إصلاحات تلقائياً"
            else "Applied $fixed safe fix(es)"
        )
        return fixed
    }

    private fun markAuditIssueResolved(id: String) {
        val current = _auditReport.value ?: return
        val updated = current.recommendations.map { if (it.id == id) it.copy(isResolved = true) else it }
        _auditReport.value = current.copy(recommendations = updated)
    }
    @Suppress("DEPRECATION")
    private fun filterExternalWifiScans(
        scanResults: List<android.net.wifi.ScanResult>,
        gw: DiscoveredGateway
    ): List<android.net.wifi.ScanResult> {
        val ownBssids = buildSet {
            gw.bssid.trim().lowercase().takeIf { it.isNotEmpty() }?.let(::add)
            _accessPoints.value.forEach { ap ->
                ap.bssid.trim().lowercase().takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
        val ownSsids = buildSet {
            listOf(
                gw.ssid,
                _activeProfile.value.wifiSsid,
                _routerConfig.value.ssid24,
                _routerConfig.value.ssid5
            ).forEach { ssid ->
                ssid.trim().lowercase().takeIf { it.isNotEmpty() }?.let(::add)
            }
            _accessPoints.value.forEach { ap ->
                ap.ssid.trim().lowercase().takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
        return scanResults.filterNot { sr ->
            RouterAuditorEngine.isOwnNetworkScan(
                bssid = sr.BSSID,
                ssid = sr.SSID,
                ownBssids = ownBssids,
                ownSsids = ownSsids
            )
        }
    }

    suspend fun runFullAudit(): AuditReport {
        val gw = gatewayDiscovery.discover()
        val scanResults = if (gw.isOnWifi) gatewayDiscovery.getWifiScanResults() else emptyList()
        val externalScans = filterExternalWifiScans(scanResults, gw)
        val channelCounts = externalScans
            .filter { it.frequency in 2400..2500 }
            .groupingBy { GatewayDiscovery.frequencyToChannel(it.frequency) }
            .eachCount()
        val channelCounts5 = externalScans
            .filter { it.frequency in 5150..5850 }
            .groupingBy { GatewayDiscovery.frequencyToChannel(it.frequency) }
            .eachCount()
        val report = auditor.runFullAudit(
            gatewayIp = _activeProfile.value.gatewayIp,
            config = _routerConfig.value,
            nearbyChannelCounts = channelCounts,
            nearbyChannelCounts5 = channelCounts5,
            probeLiveNetwork = gw.isOnWifi,
            ispPlanDownMbps = _quota.value.ispPlanSpeedDownMbps,
            measuredDownMbps = _bandwidth.value.downloadMbps.takeIf { it > 0.0 }
        )
        _auditReport.value = report
        if (report.dnsBenchmarks.isNotEmpty()) {
            _dnsBenchmarks.value = report.dnsBenchmarks
        }
        return report
    }

    suspend fun upsertSchedule(schedule: RouterSchedule) {
        db.scheduleDao().upsert(schedule.toEntity(activeProfileId()))
        postBanner("Saved schedule: ${schedule.title}")
    }

    suspend fun deleteSchedule(schedule: RouterSchedule) {
        db.scheduleDao().delete(schedule.toEntity(activeProfileId()))
    }

    suspend fun updateQuotaSettings(
        capGb: Double,
        renewalDay: Int,
        manualConsumedGb: Double? = null
    ) {
        val safeCap = capGb.coerceAtLeast(1.0)
        val safeDay = renewalDay.coerceIn(1, 31)
        val bounds = quotaTracker.computeCycleBounds(safeDay)
        val base = _quota.value.copy(
            monthlyCapGb = safeCap,
            renewalDayOfMonth = safeDay,
            consumedGb = manualConsumedGb?.coerceAtLeast(0.0) ?: _quota.value.consumedGb,
            usageSource = if (manualConsumedGb != null) QuotaUsageSource.ROUTER_PLUS_BASELINE else _quota.value.usageSource,
            cycleStartMillis = bounds.cycleStartMillis,
            nextRenewalMillis = bounds.nextRenewalMillis,
            daysUntilRenewal = bounds.daysUntilRenewal
        )
        val updated = quotaTracker.updateUsage(base, 0.0, dayOfCycle = bounds.daysElapsed)
        _quota.value = updated
        persistQuotaState(updated)
        recordQuotaSnapshot(updated)
        refreshGlanceWidget()
        postBanner("Monthly plan updated (${"%.0f".format(safeCap)} GB • renews day $safeDay)")
    }

    suspend fun syncQuotaFromRouter(): QuotaState {
        val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
        val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
        if (profile.encryptedPassword.isNotBlank() && driver.type != RouterDriverType.WE_HUAWEI) {
            driver.login(creds)
        }
        val stats = runCatching { driver.getBandwidthStats(creds) }.getOrNull()
        val updated = if (stats != null && (stats.wanRxBytesTotal > 0L || stats.wanTxBytesTotal > 0L)) {
            quotaTracker.applyRouterWanReading(
                current = _quota.value,
                rxBytes = stats.wanRxBytesTotal,
                txBytes = stats.wanTxBytesTotal,
                forceRouterOverride = true
            )
        } else {
            val (rolled, _) = quotaTracker.rollOverCycleIfDue(_quota.value)
            rolled
        }
        _quota.value = updated
        persistQuotaState(updated)
        recordQuotaSnapshot(updated)
        refreshGlanceWidget()
        val isAr = Locale.getDefault().language.startsWith("ar")
        if (stats != null && (stats.wanRxBytesTotal > 0L || stats.wanTxBytesTotal > 0L)) {
            val routerCounterGb = (stats.wanRxBytesTotal + stats.wanTxBytesTotal).toDouble() / (1024.0 * 1024.0 * 1024.0)
            postBanner(
                if (isAr) "تم تحديث الاستهلاك من الراوتر: ${"%.1f".format(updated.consumedGb)} GB (عداد الراوتر: ${"%.2f".format(routerCounterGb)} GB)"
                else "Synced from router: ${"%.1f".format(updated.consumedGb)} GB used (router counter: ${"%.2f".format(routerCounterGb)} GB)"
            )
        } else {
            postBanner(
                if (isAr) "الراوتر لا يعرض عدّاد الاستهلاك مباشرة — يمكنك إدخال الاستهلاك يدوياً"
                else "Router doesn't expose live WAN counters — enter baseline usage manually"
            )
        }
        return updated
    }

    suspend fun getSavedWeLandline(): String = loadWeSession()?.landline.orEmpty()

    suspend fun hasSavedWePassword(): Boolean {
        val s = loadWeSession() ?: return false
        return s.rememberPassword && s.password.isNotBlank()
    }

    fun clearIspAuthState() {
        pendingWeAuth = null
        _ispAuthState.value = IspAuthUiState(provider = IspProviderType.WE_EGYPT)
    }

    /**
     * Initiates WE (`my.te.eg`) sign-in.
     * Returns immediately if WE does not require human CAPTCHA (`requireInteraction=false`),
     * or populates [ispAuthState] with the CAPTCHA image for human verification in the UI.
     */
    suspend fun connectWeAccount(
        landline: String,
        password: String,
        rememberPassword: Boolean
    ): Boolean = ispSyncMutex.withLock {
        val saved = loadWeSession()
        val effectiveLandline = landline.trim().ifBlank { saved?.landline.orEmpty() }
        val effectivePassword = password.ifBlank { if (saved?.rememberPassword == true) saved.password else "" }

        _ispAuthState.value = IspAuthUiState(
            provider = IspProviderType.WE_EGYPT,
            isLoading = true,
            pendingLandline = effectiveLandline
        )

        when (val res = weIspClient.beginLogin(effectiveLandline, effectivePassword, rememberPassword)) {
            is WeLoginResult.CaptchaRequired -> {
                pendingWeAuth = PendingWeAuth(
                    landline = res.landline,
                    password = effectivePassword,
                    rememberPassword = rememberPassword,
                    captchaToken = res.captchaToken,
                    seedCookies = res.seedCookies
                )
                _ispAuthState.value = IspAuthUiState(
                    provider = IspProviderType.WE_EGYPT,
                    isLoading = false,
                    captchaToken = res.captchaToken,
                    captchaImageBase64 = res.captchaImageBase64,
                    pendingLandline = res.landline
                )
                false
            }
            is WeLoginResult.Authenticated -> {
                pendingWeAuth = null
                applyWeAuthenticatedSnapshot(res.session, res.snapshot)
                _ispAuthState.value = IspAuthUiState(provider = IspProviderType.WE_EGYPT)
                true
            }
            is WeLoginResult.Failure -> {
                pendingWeAuth = null
                _ispAuthState.value = IspAuthUiState(
                    provider = IspProviderType.WE_EGYPT,
                    isLoading = false,
                    pendingLandline = effectiveLandline,
                    errorKind = res.kind,
                    errorMessageEn = res.messageEn,
                    errorMessageAr = res.messageAr
                )
                false
            }
        }
    }

    /**
     * Submits the user-entered CAPTCHA code to complete WE authentication and fetch live quota.
     */
    suspend fun submitWeCaptcha(captchaCode: String): Boolean = ispSyncMutex.withLock {
        val pending = pendingWeAuth
        if (pending == null) {
            _ispAuthState.value = _ispAuthState.value.copy(
                isLoading = false,
                errorKind = IspErrorKind.CAPTCHA_WRONG,
                errorMessageEn = "Verification session expired — please tap Connect again.",
                errorMessageAr = "انتهت جلسة التحقق — اضغط اتصال مرة أخرى."
            )
            return@withLock false
        }

        _ispAuthState.value = _ispAuthState.value.copy(
            isLoading = true,
            errorKind = IspErrorKind.NONE,
            errorMessageEn = null,
            errorMessageAr = null
        )

        when (
            val res = weIspClient.completeLoginWithCaptcha(
                rawLandline = pending.landline,
                password = pending.password,
                rememberPassword = pending.rememberPassword,
                captchaToken = pending.captchaToken,
                captchaCode = captchaCode,
                seedCookies = pending.seedCookies
            )
        ) {
            is WeLoginResult.Authenticated -> {
                pendingWeAuth = null
                applyWeAuthenticatedSnapshot(res.session, res.snapshot)
                _ispAuthState.value = IspAuthUiState(provider = IspProviderType.WE_EGYPT)
                true
            }
            is WeLoginResult.CaptchaRequired -> {
                pendingWeAuth = pending.copy(captchaToken = res.captchaToken, seedCookies = res.seedCookies)
                _ispAuthState.value = IspAuthUiState(
                    provider = IspProviderType.WE_EGYPT,
                    isLoading = false,
                    captchaToken = res.captchaToken,
                    captchaImageBase64 = res.captchaImageBase64,
                    pendingLandline = res.landline
                )
                false
            }
            is WeLoginResult.Failure -> {
                if (res.kind == IspErrorKind.CAPTCHA_WRONG) {
                    // Fetch one fresh CAPTCHA image so the user can re-enter cleanly
                    val fresh = weIspClient.beginLogin(pending.landline, pending.password, pending.rememberPassword)
                    if (fresh is WeLoginResult.CaptchaRequired) {
                        pendingWeAuth = pending.copy(captchaToken = fresh.captchaToken, seedCookies = fresh.seedCookies)
                        _ispAuthState.value = IspAuthUiState(
                            provider = IspProviderType.WE_EGYPT,
                            isLoading = false,
                            captchaToken = fresh.captchaToken,
                            captchaImageBase64 = fresh.captchaImageBase64,
                            pendingLandline = pending.landline,
                            errorKind = res.kind,
                            errorMessageEn = res.messageEn,
                            errorMessageAr = res.messageAr
                        )
                        return@withLock false
                    }
                }
                if (res.kind != IspErrorKind.CAPTCHA_WRONG) {
                    pendingWeAuth = null
                }
                _ispAuthState.value = _ispAuthState.value.copy(
                    isLoading = false,
                    captchaToken = if (res.kind == IspErrorKind.CAPTCHA_WRONG) _ispAuthState.value.captchaToken else null,
                    captchaImageBase64 = if (res.kind == IspErrorKind.CAPTCHA_WRONG) _ispAuthState.value.captchaImageBase64 else null,
                    errorKind = res.kind,
                    errorMessageEn = res.messageEn,
                    errorMessageAr = res.messageAr
                )
                false
            }
        }
    }

    /**
     * Requests a fresh CAPTCHA image for the active login attempt when the current one is hard to read.
     */
    suspend fun refreshWeCaptcha() = ispSyncMutex.withLock {
        val pending = pendingWeAuth ?: return@withLock
        _ispAuthState.value = _ispAuthState.value.copy(
            isLoading = true,
            errorKind = IspErrorKind.NONE,
            errorMessageEn = null,
            errorMessageAr = null
        )
        when (val res = weIspClient.beginLogin(pending.landline, pending.password, pending.rememberPassword)) {
            is WeLoginResult.CaptchaRequired -> {
                pendingWeAuth = pending.copy(captchaToken = res.captchaToken, seedCookies = res.seedCookies)
                _ispAuthState.value = IspAuthUiState(
                    provider = IspProviderType.WE_EGYPT,
                    isLoading = false,
                    captchaToken = res.captchaToken,
                    captchaImageBase64 = res.captchaImageBase64,
                    pendingLandline = res.landline
                )
            }
            is WeLoginResult.Authenticated -> {
                pendingWeAuth = null
                applyWeAuthenticatedSnapshot(res.session, res.snapshot)
                _ispAuthState.value = IspAuthUiState(provider = IspProviderType.WE_EGYPT)
            }
            is WeLoginResult.Failure -> {
                _ispAuthState.value = _ispAuthState.value.copy(
                    isLoading = false,
                    errorKind = res.kind,
                    errorMessageEn = res.messageEn,
                    errorMessageAr = res.messageAr
                )
            }
        }
    }

    /**
     * Refreshes Monthly Plan quota directly from the linked WE account.
     * Reuses the encrypted session first; if expired and credentials are remembered, initiates a single
     * login attempt (which either refreshes silently or surfaces the human CAPTCHA prompt — never loops).
     */
    suspend fun syncQuotaFromIsp(): Boolean = ispSyncMutex.withLock {
        val isAr = Locale.getDefault().language.startsWith("ar")
        val session = loadWeSession()
        if (session == null) {
            _ispAuthState.value = IspAuthUiState(
                provider = IspProviderType.WE_EGYPT,
                requiresReauth = true,
                errorKind = IspErrorKind.SESSION_EXPIRED,
                errorMessageEn = "Connect your WE (my.te.eg) account to sync live quota.",
                errorMessageAr = "اربط حساب WE (my.te.eg) لمزامنة الباقة الفعلية."
            )
            return@withLock false
        }

        _ispAuthState.value = _ispAuthState.value.copy(
            isSyncing = true,
            errorKind = IspErrorKind.NONE,
            errorMessageEn = null,
            errorMessageAr = null
        )

        when (val res = weIspClient.fetchQuotaWithSession(session)) {
            is WeFetchResult.Success -> {
                applyWeAuthenticatedSnapshot(res.updatedSession, res.snapshot)
                _ispAuthState.value = IspAuthUiState(provider = IspProviderType.WE_EGYPT)
                true
            }
            is WeFetchResult.Failure -> {
                if (res.kind == IspErrorKind.SESSION_EXPIRED) {
                    val expiredState = _quota.value.copy(ispSessionValid = false)
                    _quota.value = expiredState
                    persistQuotaState(expiredState)

                    if (session.rememberPassword && session.password.isNotBlank()) {
                        // Single controlled re-auth attempt (never loops)
                        when (val reauth = weIspClient.beginLogin(session.landline, session.password, true)) {
                            is WeLoginResult.Authenticated -> {
                                pendingWeAuth = null
                                applyWeAuthenticatedSnapshot(reauth.session, reauth.snapshot)
                                _ispAuthState.value = IspAuthUiState(provider = IspProviderType.WE_EGYPT)
                                return@withLock true
                            }
                            is WeLoginResult.CaptchaRequired -> {
                                pendingWeAuth = PendingWeAuth(
                                    landline = reauth.landline,
                                    password = session.password,
                                    rememberPassword = true,
                                    captchaToken = reauth.captchaToken,
                                    seedCookies = reauth.seedCookies
                                )
                                _ispAuthState.value = IspAuthUiState(
                                    provider = IspProviderType.WE_EGYPT,
                                    isSyncing = false,
                                    captchaToken = reauth.captchaToken,
                                    captchaImageBase64 = reauth.captchaImageBase64,
                                    pendingLandline = reauth.landline,
                                    requiresReauth = true
                                )
                                postBanner(
                                    if (isAr) "انتهت جلسة WE — أدخل رمز التحقق لتحديث الباقة"
                                    else "WE session expired — enter the verification code to refresh"
                                )
                                return@withLock false
                            }
                            is WeLoginResult.Failure -> {
                                _ispAuthState.value = IspAuthUiState(
                                    provider = IspProviderType.WE_EGYPT,
                                    isSyncing = false,
                                    pendingLandline = session.landline,
                                    requiresReauth = true,
                                    errorKind = reauth.kind,
                                    errorMessageEn = reauth.messageEn,
                                    errorMessageAr = reauth.messageAr
                                )
                                postBanner(if (isAr) reauth.messageAr else reauth.messageEn)
                                return@withLock false
                            }
                        }
                    }

                    _ispAuthState.value = IspAuthUiState(
                        provider = IspProviderType.WE_EGYPT,
                        isSyncing = false,
                        pendingLandline = session.landline,
                        requiresReauth = true,
                        errorKind = IspErrorKind.SESSION_EXPIRED,
                        errorMessageEn = res.messageEn,
                        errorMessageAr = res.messageAr
                    )
                    postBanner(if (isAr) res.messageAr else res.messageEn)
                } else {
                    _ispAuthState.value = _ispAuthState.value.copy(
                        isSyncing = false,
                        errorKind = res.kind,
                        errorMessageEn = res.messageEn,
                        errorMessageAr = res.messageAr
                    )
                    postBanner(if (isAr) res.messageAr else res.messageEn)
                }
                false
            }
        }
    }

    /**
     * Strictly session-only silent sync invoked by [IspQuotaSyncWorker].
     * Never sends credentials or triggers CAPTCHA in the background (anti-lockout guarantee).
     */
    suspend fun syncQuotaFromIspSilentlyForWorker(): Boolean = ispSyncMutex.withLock {
        if (!_quota.value.ispAutoSyncEnabled) return@withLock false
        val session = loadWeSession() ?: return@withLock false
        when (val res = weIspClient.fetchQuotaWithSession(session)) {
            is WeFetchResult.Success -> {
                applyWeAuthenticatedSnapshot(res.updatedSession, res.snapshot, silent = true)
                true
            }
            is WeFetchResult.Failure -> {
                if (res.kind == IspErrorKind.SESSION_EXPIRED) {
                    val expiredState = _quota.value.copy(ispSessionValid = false)
                    _quota.value = expiredState
                    persistQuotaState(expiredState)
                    refreshGlanceWidget()
                }
                false
            }
        }
    }

    /**
     * One silent, session-only WE quota check when the user opens the app (foreground only).
     * No polling, no credentials, no CAPTCHA: if the saved session is gone/expired we just stop.
     * Throttled so rapid re-opens don't hit the ISP portal repeatedly.
     */
    suspend fun syncQuotaOnAppOpen(): Boolean {
        // Wait (bounded) for initialize() to hydrate quota state from prefs.
        var waitedMs = 0L
        while (!isInitializedForWorker && waitedMs < 10_000L) {
            kotlinx.coroutines.delay(250L)
            waitedMs += 250L
        }
        if (!isInitializedForWorker) return false
        return syncQuotaOnAppOpenLocked()
    }

    private suspend fun syncQuotaOnAppOpenLocked(): Boolean = ispSyncMutex.withLock {
        val q = _quota.value
        if (!q.ispConnected || !q.ispSessionValid) return@withLock false
        val now = System.currentTimeMillis()
        if (now - q.ispLastSyncedMillis < APP_OPEN_QUOTA_SYNC_MIN_GAP_MS) return@withLock false
        val session = loadWeSession() ?: return@withLock false
        when (val res = weIspClient.fetchQuotaWithSession(session)) {
            is WeFetchResult.Success -> {
                applyWeAuthenticatedSnapshot(res.updatedSession, res.snapshot, silent = true)
                true
            }
            is WeFetchResult.Failure -> {
                if (res.kind == IspErrorKind.SESSION_EXPIRED) {
                    val expiredState = _quota.value.copy(ispSessionValid = false)
                    _quota.value = expiredState
                    persistQuotaState(expiredState)
                    refreshGlanceWidget()
                }
                false
            }
        }
    }

    suspend fun setIspAutoSyncEnabled(enabled: Boolean) {
        val updated = _quota.value.copy(ispAutoSyncEnabled = enabled)
        _quota.value = updated
        persistQuotaState(updated)
        if (enabled && updated.ispConnected) {
            IspQuotaSyncWorker.schedule(context)
        } else {
            IspQuotaSyncWorker.cancel(context)
        }
        val isAr = Locale.getDefault().language.startsWith("ar")
        postBanner(
            if (enabled) {
                if (isAr) "تم تفعيل المزامنة الهادئة للباقة كل 6 ساعات"
                else "Quiet 6-hour background WE sync enabled"
            } else {
                if (isAr) "تم إيقاف المزامنة التلقائية في الخلفية"
                else "Background WE sync paused"
            }
        )
    }

    suspend fun setQuotaSaverEnabled(enabled: Boolean) {
        val current = _quotaSaver.value
        val isAr = Locale.getDefault().language.startsWith("ar")
        if (enabled && !current.isEnabled) {
            val prevMode = _smartMode.value.activeMode.name
            val prevThreshold = _speedThresholdMbps.value
            val tightenedThreshold = minOf(prevThreshold, 12.0)

            val next = current.copy(
                isEnabled = true,
                previousSmartMode = prevMode,
                previousSpeedThresholdMbps = prevThreshold,
                activatedAtMillis = System.currentTimeMillis()
            )
            _quotaSaver.value = next
            persistQuotaSaverState(next)

            runCatching {
                if (_smartMode.value.activeMode != SmartModeType.BROWSING) {
                    activateSmartMode(SmartModeType.BROWSING)
                }
                if (tightenedThreshold < prevThreshold) {
                    setSpeedThreshold(tightenedThreshold)
                }
                if (_guestWifi.value.isEnabled) {
                    disableGuestWifi()
                }
            }
            logEvent(
                category = "QUOTA",
                titleEn = "Quota Saver Enabled",
                titleAr = "تم تفعيل وضع توفير الباقة",
                detailEn = "Switched to Browsing mode and tightened high-speed alerts to ${"%.0f".format(Locale.US, tightenedThreshold)} Mbps.",
                detailAr = "تم التحويل لوضع التصفح وتشديد تنبيه السحب العالي إلى ${"%.0f".format(Locale.US, tightenedThreshold)} ميجا.",
                severity = AuditSeverity.INFO
            )
            postBanner(
                if (isAr) "تم تفعيل وضع توفير الباقة (وضع التصفح + تنبيه سحب ${"%.0f".format(Locale.US, tightenedThreshold)} ميجا)"
                else "Quota Saver ON (Browsing mode + ${"%.0f".format(Locale.US, tightenedThreshold)} Mbps alert)"
            )
        } else if (!enabled && current.isEnabled) {
            val restoreMode = runCatching {
                SmartModeType.valueOf(current.previousSmartMode)
            }.getOrDefault(SmartModeType.NORMAL)
            val restoreThreshold = current.previousSpeedThresholdMbps.coerceIn(5.0, 500.0)

            val next = current.copy(isEnabled = false, activatedAtMillis = 0L)
            _quotaSaver.value = next
            persistQuotaSaverState(next)

            runCatching {
                if (_smartMode.value.activeMode != restoreMode) {
                    activateSmartMode(restoreMode)
                }
                setSpeedThreshold(restoreThreshold)
            }
            postBanner(
                if (isAr) "تم إيقاف وضع توفير الباقة واستعادة إعداداتك السابقة"
                else "Quota Saver OFF — previous mode & alert threshold restored"
            )
        }
    }

    suspend fun setQuotaSaverAuto(enabled: Boolean, thresholdPercent: Int = _quotaSaver.value.autoEnableThresholdPercent) {
        val safePct = thresholdPercent.coerceIn(5, 50)
        val next = _quotaSaver.value.copy(
            autoEnableEnabled = enabled,
            autoEnableThresholdPercent = safePct
        )
        _quotaSaver.value = next
        persistQuotaSaverState(next)
    }

    private suspend fun persistQuotaSaverState(s: QuotaSaverState) {
        persistCurrentPlaceBundle()
    }

    suspend fun disconnectIspAccount() = ispSyncMutex.withLock {
        pendingWeAuth = null
        IspQuotaSyncWorker.cancel(context)
        val pid = activeProfileId()
        context.appPrefs.edit {
            it.remove(placeWeSessionKey(pid))
        }
        val updated = _quota.value.copy(
            usageSource = if (_quota.value.consumedGb > 0.0) QuotaUsageSource.ROUTER_PLUS_BASELINE else QuotaUsageSource.MANUAL,
            ispProvider = "",
            ispPlanName = "",
            ispMaskedNumber = "",
            ispBalanceEgp = null,
            ispRenewalCostEgp = null,
            ispPlanSpeedDownMbps = null,
            ispBundles = emptyList(),
            ispConnected = false,
            ispLastSyncedMillis = 0L,
            ispSessionValid = false,
            ispLandlineStatus = "",
            ispLandlineHasDueBill = false,
            ispLandlineMaskedNumber = ""
        )
        _quota.value = updated
        persistQuotaState(updated)
        refreshGlanceWidget()
        _ispAuthState.value = IspAuthUiState(provider = IspProviderType.WE_EGYPT)
        val isAr = Locale.getDefault().language.startsWith("ar")
        postBanner(
            if (isAr) "تم فصل حساب WE ومسح الجلسة المشفّرة محلياً"
            else "WE account disconnected and local encrypted session cleared"
        )
    }

    private suspend fun applyWeAuthenticatedSnapshot(
        session: WeIspSession,
        snapshot: IspQuotaSnapshot,
        silent: Boolean = false
    ) {
        saveWeSession(session)
        val isAr = Locale.getDefault().language.startsWith("ar")
        val prevPct = _quota.value.usagePercent
        val prevNextRenewal = _quota.value.nextRenewalMillis
        val updated = quotaTracker.applyIspAccountReading(
            current = _quota.value,
            snapshot = snapshot,
            isArabic = isAr
        )
        _quota.value = updated
        persistQuotaState(updated)
        recordQuotaSnapshot(updated)
        refreshGlanceWidget()

        if (updated.ispAutoSyncEnabled) {
            IspQuotaSyncWorker.schedule(context)
        }

        // Auto-deactivate Quota Saver if the monthly cycle just renewed cleanly
        if (prevNextRenewal > 0L && updated.nextRenewalMillis > prevNextRenewal + 7L * 86_400_000L && _quotaSaver.value.isEnabled) {
            setQuotaSaverEnabled(false)
        }
        // Auto-enable Quota Saver if remaining percentage dropped below user's auto threshold
        val saver = _quotaSaver.value
        if (saver.autoEnableEnabled && !saver.isEnabled && updated.remainingPercent <= saver.autoEnableThresholdPercent) {
            setQuotaSaverEnabled(true)
        }

        quotaTracker.checkThresholdAlert(prevPct, updated)?.let { pct ->
            notifications.notifySystemInfo(
                8000 + pct,
                if (isAr) "تنبيه استهلاك الباقة ($pct%)" else "Monthly Quota Alert ($pct%)",
                "${"%.1f".format(Locale.US, updated.consumedGb)} / ${"%.0f".format(Locale.US, updated.monthlyCapGb)} GB"
            )
        }
        maybeSendRenewalAndArdyAlerts(updated, isAr)

        val remText = String.format(Locale.US, "%.1f", updated.remainingGb)
        val totalText = String.format(Locale.US, "%.0f", updated.monthlyCapGb)
        val planLabel = updated.ispPlanName.ifBlank { "WE" }
        logEvent(
            category = "QUOTA",
            titleEn = if (silent) "WE Auto-Sync" else "WE Account Synced",
            titleAr = if (silent) "مزامنة تلقائية لحساب WE" else "تمت مزامنة حساب WE",
            detailEn = "$planLabel • $remText GB left of $totalText GB (${updated.daysUntilRenewal}d left)",
            detailAr = "$planLabel • متبقي $remText GB من $totalText GB (التجديد بعد ${updated.daysUntilRenewal} يوم)",
            severity = if (updated.usagePercent >= 0.85f) AuditSeverity.WARNING else AuditSeverity.INFO
        )
        if (!silent) {
            postBanner(
                if (isAr) "تم تحديث باقة WE: متبقي $remText GB من $totalText GB ($planLabel)"
                else "Synced WE plan: $remText GB left of $totalText GB ($planLabel)"
            )
        }
    }

    private suspend fun recordQuotaSnapshot(q: QuotaState) {
        val now = System.currentTimeMillis()
        runCatching {
            val pid = activeProfileId()
            db.quotaSnapshotDao().insert(
                QuotaSnapshotEntity(
                    profileId = pid,
                    timestampMillis = now,
                    dayKey = MonthlyQuotaTracker.formatDayKey(now),
                    consumedGb = q.consumedGb,
                    totalGb = q.monthlyCapGb,
                    remainingGb = q.remainingGb,
                    source = q.usageSource.name
                )
            )
            db.quotaSnapshotDao().pruneOlderThan(pid, now - 60L * 86_400_000L)
        }
    }

    private suspend fun maybeSendRenewalAndArdyAlerts(q: QuotaState, isAr: Boolean) {
        val todayKey = MonthlyQuotaTracker.formatDayKey()
        val prefs = context.appPrefs.data.first()
        val lastRenewalDay = prefs[KEY_QUOTA_LAST_RENEWAL_ALERT_DAY].orEmpty()

        val readiness = quotaTracker.evaluateRenewalReadiness(q.ispBalanceEgp, q.ispRenewalCostEgp)
        if (q.daysUntilRenewal in 0..2 && !readiness.isReady && readiness.shortfallEgp >= 1.0 && lastRenewalDay != todayKey) {
            val needText = String.format(Locale.US, "%.0f", readiness.shortfallEgp)
            notifications.notifySystemInfo(
                8102,
                if (isAr) "تذكير شحن باقة WE" else "WE Renewal Recharge Reminder",
                if (isAr) "التجديد خلال ${q.daysUntilRenewal} يوم — اشحن حوالي $needText ج.م زيادة لتغطية التجديد بالضريبة"
                else "Renews in ${q.daysUntilRenewal}d — recharge ~$needText EGP more to cover renewal (incl. 14% VAT)"
            )
            context.appPrefs.edit { it[KEY_QUOTA_LAST_RENEWAL_ALERT_DAY] = todayKey }
        }

        val lastArdyDay = prefs[KEY_QUOTA_LAST_ARDY_ALERT_DAY].orEmpty()
        if (q.ispLandlineHasDueBill && lastArdyDay != todayKey) {
            notifications.notifySystemInfo(
                8103,
                if (isAr) "تنبيه فاتورة التليفون الأرضي (WE Ardy)" else "WE Landline Bill Alert",
                if (isAr) "توجد فاتورة مستحقة على خط الأرضي ${q.ispLandlineMaskedNumber} — سددها لتفادي توقف الإنترنت"
                else "Your WE landline (${q.ispLandlineMaskedNumber}) has a due bill — pay it to keep home internet active"
            )
            context.appPrefs.edit { it[KEY_QUOTA_LAST_ARDY_ALERT_DAY] = todayKey }
        }
    }

    private suspend fun refreshGlanceWidget() {
        runCatching { RouterGlanceWidget().updateAll(context) }
    }

    private suspend fun saveWeSession(session: WeIspSession, profileId: Long = activeProfileId()) {
        val raw = ispJson.encodeToString(session)
        val enc = crypto.encrypt(raw)
        if (enc.isNotBlank()) {
            context.appPrefs.edit { it[placeWeSessionKey(profileId)] = enc }
        }
    }

    private suspend fun loadWeSession(profileId: Long = activeProfileId()): WeIspSession? {
        val enc = context.appPrefs.data.first()[placeWeSessionKey(profileId)].orEmpty()
        if (enc.isBlank()) return null
        val plain = crypto.decrypt(enc)
        if (plain.isBlank()) return null
        return runCatching { ispJson.decodeFromString<WeIspSession>(plain) }.getOrNull()
    }

    suspend fun resetQuotaNow() {
        val bounds = quotaTracker.computeCycleBounds(_quota.value.renewalDayOfMonth)
        val updated = _quota.value.copy(
            archivedLastCycleGb = _quota.value.consumedGb,
            consumedGb = 0.0,
            dailyAverageGb = 0.0,
            estimatedDaysRemaining = bounds.daysUntilRenewal.coerceAtLeast(1),
            cycleStartMillis = bounds.cycleStartMillis,
            nextRenewalMillis = bounds.nextRenewalMillis,
            daysUntilRenewal = bounds.daysUntilRenewal,
            lastSyncedMillis = System.currentTimeMillis()
        )
        _quota.value = updated
        persistQuotaState(updated)
        refreshGlanceWidget()
        postBanner("Monthly usage reset to 0 GB")
    }

    private suspend fun persistQuotaState(q: QuotaState) {
        persistCurrentPlaceBundle()
    }

    private suspend fun persistGuestWifiState(g: GuestWifiState) {
        persistCurrentPlaceBundle()
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.appPrefs.edit { it[KEY_THEME] = mode.name }
    }

    suspend fun setAccentSeedArgb(argb: Long) {
        context.appPrefs.edit { it[KEY_ACCENT_SEED_ARGB] = argb }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.appPrefs.edit { it[KEY_BIOMETRIC] = enabled }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.appPrefs.edit { it[KEY_HAPTICS_ENABLED] = enabled }
    }

    suspend fun setSpeedThreshold(mbps: Double) {
        _speedThresholdMbps.value = mbps
        context.appPrefs.edit { it[KEY_SPEED_THRESHOLD] = mbps }
    }

    suspend fun setNotifyAllConnections(enabled: Boolean) {
        _notifyAllConnections.value = enabled
        context.appPrefs.edit { it[KEY_NOTIFY_ALL_CONNECTIONS] = enabled }
    }

    suspend fun setLiveGuardEnabled(enabled: Boolean) {
        _liveGuardEnabled.value = enabled
        context.appPrefs.edit { it[KEY_LIVE_GUARD] = enabled }
        if (enabled) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, RouterMonitorService::class.java))
            }
            postBanner("Background network alerts ON")
        } else if (!_alexaBridgeEnabled.value) {
            runCatching {
                context.stopService(Intent(context, RouterMonitorService::class.java))
            }
            postBanner("Background network alerts OFF")
        }
    }

    suspend fun setAlexaBridgeEnabled(enabled: Boolean) {
        _alexaBridgeEnabled.value = enabled
        context.appPrefs.edit { it[KEY_ALEXA_BRIDGE] = enabled }
        if (enabled) {
            alexaBridge.start(scope)
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, RouterMonitorService::class.java))
            }
            postBanner("Local Smart Bridge ON (${getLocalBridgeEndpoint()}) — say 'Alexa, discover devices'")
        } else {
            alexaBridge.stop()
            if (!_liveGuardEnabled.value) {
                runCatching {
                    context.stopService(Intent(context, RouterMonitorService::class.java))
                }
            }
            postBanner("Local Smart Bridge stopped")
        }
    }

    suspend fun setAdultContentShield(enabled: Boolean, provider: FamilyShieldProvider = FamilyShieldProvider.CLOUDFLARE_FAMILY) {
        val lockedProvider = FamilyShieldProvider.CLOUDFLARE_FAMILY
        val (primaryDns, secondaryDns) = adultShieldEngine.resolveDnsPair(enabled, lockedProvider)
        val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
        val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
        if (profile.encryptedPassword.isNotBlank()) {
            driver.login(creds)
        }
        val res = driver.setDnsServers(creds, primaryDns, secondaryDns)
        val newState = adultShieldEngine.buildState(
            enabled = enabled,
            provider = lockedProvider,
            appliedNatively = res.success,
            needsDeviceRefresh = true
        )
        _adultShield.value = newState
        persistCurrentPlaceBundle()
        logEvent(
            category = "Family Shield",
            titleEn = if (enabled) "Family Protection ON (${lockedProvider.primaryDns})" else "Family Protection OFF",
            titleAr = if (enabled) "تم تفعيل حماية العائلة (${lockedProvider.primaryDns})" else "تم إيقاف حماية العائلة",
            detailEn = newState.statusNoteEn,
            detailAr = newState.statusNoteAr,
            severity = if (enabled) AuditSeverity.PASS else AuditSeverity.INFO
        )
        postBanner(newState.statusNoteEn)
        refreshAll()
    }

    fun canRenewWanIp(): Boolean {
        val drvType = _activeProfile.value.driverType
        return runCatching { driverRegistry.getDriver(drvType).capabilities.canRenewWanIp }.getOrDefault(false)
    }

    suspend fun renewWanIp(): DriverActionResult = withContext(Dispatchers.IO) {
        val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
        if (!driver.capabilities.canRenewWanIp) {
            return@withContext DriverActionResult(false, "Renew WAN IP is not supported by this router", fallbackRequired = false)
        }
        val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
        if (profile.encryptedPassword.isNotBlank()) {
            driver.login(creds)
        }
        val res = driver.renewWanIp(creds)
        logEvent(
            category = "WAN",
            titleEn = if (res.success) "WAN IP renewed" else "WAN IP renewal failed",
            titleAr = if (res.success) "تم تجديد الـ IP الخارجي" else "فشل تجديد الـ IP الخارجي",
            detailEn = res.message,
            detailAr = res.message,
            severity = if (res.success) AuditSeverity.PASS else AuditSeverity.WARNING
        )
        postBanner(res.message)
        if (res.success) {
            refreshAll()
        }
        res
    }

    fun dismissAdultShieldRefreshPrompt() {
        _adultShield.value = _adultShield.value.copy(needsDeviceRefresh = false)
    }

    // =========================================================================
    // Router Settings Tab: Global DNS, 2.4/5 GHz Channels, Main Wi-Fi Credentials
    // =========================================================================

    suspend fun loadMainWifiSettings(silent: Boolean = false): RouterWifiSettings {
        if (_isLoadingWifiSettings.value) return _wifiSettings.value
        _isLoadingWifiSettings.value = true
        val isAr = Locale.getDefault().language.startsWith("ar")
        return try {
            val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
            val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
            if (profile.encryptedPassword.isNotBlank()) {
                runCatching { driver.login(creds) }
            }
            val loaded = withTimeoutOrNull(20_000L) {
                runCatching { driver.getMainWifiSettings(creds) }.getOrNull()
            }
            val cfg = runCatching {
                withTimeoutOrNull(12_000L) { driver.getRouterConfig(creds) }
            }.getOrNull()
            if (cfg != null) {
                _routerConfig.value = cfg
            }
            val activeCfg = cfg ?: _routerConfig.value
            val currentSsid = _networkStatus.value.ssid
                .takeIf { it.isNotBlank() && !it.equals("Wi-Fi Network", ignoreCase = true) }
                .orEmpty()
            val merged = if (loaded != null) {
                _routerConfig.value = _routerConfig.value.copy(
                    wifiChannel24 = if (loaded.radio24.channel > 0) loaded.radio24.channel else _routerConfig.value.wifiChannel24,
                    wifiChannel5 = if (loaded.radio5.channel > 0) loaded.radio5.channel else _routerConfig.value.wifiChannel5,
                    autoChannel24 = loaded.radio24.autoChannel,
                    autoChannel5 = loaded.radio5.autoChannel,
                    ssid24 = loaded.radio24.ssid.ifBlank { _routerConfig.value.ssid24 },
                    password24 = loaded.radio24.password.ifBlank { _routerConfig.value.password24 },
                    ssid5 = loaded.radio5.ssid.ifBlank { _routerConfig.value.ssid5 },
                    password5 = loaded.radio5.password.ifBlank { _routerConfig.value.password5 }
                )
                loaded
            } else {
                RouterWifiSettings(
                    radio24 = WifiRadioInfo(
                        band = "2.4G",
                        ssid = activeCfg.ssid24.ifBlank { currentSsid },
                        password = activeCfg.password24,
                        channel = if (activeCfg.autoChannel24) 0 else activeCfg.wifiChannel24,
                        autoChannel = activeCfg.autoChannel24
                    ),
                    radio5 = WifiRadioInfo(
                        band = "5G",
                        ssid = activeCfg.ssid5,
                        password = activeCfg.password5,
                        channel = if (activeCfg.autoChannel5) 0 else activeCfg.wifiChannel5,
                        autoChannel = activeCfg.autoChannel5
                    ),
                    hasDualBand = true,
                    loadedFromRouter = false
                )
            }
            _wifiSettings.value = merged
            if (!silent) {
                postBanner(
                    if (merged.loadedFromRouter) {
                        if (isAr) "تم تحديث إعدادات الراوتر بنجاح" else "Router settings refreshed"
                    } else {
                        if (isAr) "تم تحديث الحالة الأساسية — بعض الإعدادات قد تتطلب فتح صفحة الراوتر"
                        else "Synced basic status — some settings may open the router page"
                    }
                )
            }
            merged
        } finally {
            _isLoadingWifiSettings.value = false
        }
    }

    suspend fun benchmarkGlobalDns(): List<DnsBenchmarkResult> {
        if (_isBenchmarkingDns.value) return _dnsBenchmarks.value
        _isBenchmarkingDns.value = true
        val isAr = Locale.getDefault().language.startsWith("ar")
        return try {
            val currentPrimary = _routerConfig.value.currentDnsPrimary
            val results = auditor.benchmarkDnsServers(currentDnsPrimary = currentPrimary)
            _dnsBenchmarks.value = results
            _auditReport.value = _auditReport.value?.copy(dnsBenchmarks = results)
            val best = RouterAuditorEngine.pickFastestStandardDns(results)
            if (best != null) {
                postBanner(
                    if (isAr) "أفضل DNS لشبكتك: ${best.name} (${best.latencyMs} ms)"
                    else "Best DNS for your router: ${best.name} (${best.latencyMs} ms)"
                )
            } else {
                postBanner(
                    if (isAr) "تعذّر الوصول لخوادم DNS أثناء الاختبار — تحقق من الاتصال"
                    else "No DNS servers responded during test — check your connection"
                )
            }
            results
        } finally {
            _isBenchmarkingDns.value = false
        }
    }

    suspend fun applyCustomDns(
        primaryDns: String,
        secondaryDns: String,
        label: String = ""
    ): DriverActionResult {
        val isAr = Locale.getDefault().language.startsWith("ar")
        val cleanPrimary = primaryDns.trim()
        val cleanSecondary = secondaryDns.trim()
        if (!RouterAuditorEngine.isValidIpv4(cleanPrimary)) {
            val msg = if (isAr) "عنوان DNS الأساسي غير صالح" else "Primary DNS address is not a valid IPv4"
            postBanner(msg)
            return DriverActionResult(false, msg)
        }
        if (cleanSecondary.isNotBlank() && !RouterAuditorEngine.isValidIpv4(cleanSecondary)) {
            val msg = if (isAr) "عنوان DNS الثانوي غير صالح" else "Secondary DNS address is not a valid IPv4"
            postBanner(msg)
            return DriverActionResult(false, msg)
        }
        _isApplyingRouterSetting.value = true
        return try {
            val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
            val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
            if (profile.encryptedPassword.isNotBlank()) {
                runCatching { driver.login(creds) }
            }
            val res = withTimeoutOrNull(25_000L) {
                driver.setDnsServers(creds, cleanPrimary, cleanSecondary)
            } ?: DriverActionResult(
                success = false,
                message = if (isAr) "انتهت مهلة الاتصال بالراوتر" else "Router timed out while updating DNS",
                fallbackRequired = true
            )
            val displayLabel = label.ifBlank { cleanPrimary }
            if (res.success) {
                _routerConfig.value = _routerConfig.value.copy(
                    currentDnsPrimary = cleanPrimary,
                    currentDnsSecondary = cleanSecondary
                )
                logEvent(
                    category = "DNS",
                    titleEn = "DNS updated to $displayLabel",
                    titleAr = "تم تغيير DNS إلى $displayLabel",
                    detailEn = "$cleanPrimary${if (cleanSecondary.isNotBlank()) " / $cleanSecondary" else ""}",
                    detailAr = "$cleanPrimary${if (cleanSecondary.isNotBlank()) " / $cleanSecondary" else ""}",
                    severity = AuditSeverity.PASS
                )
                postBanner(
                    if (isAr) "تم تغيير DNS إلى $displayLabel ($cleanPrimary)"
                    else "DNS updated to $displayLabel ($cleanPrimary)"
                )
            } else if (res.fallbackRequired) {
                postBanner(res.message)
                val diagSuffix = res.message.substringAfter("(", "").substringBefore(")", "")
                    .takeIf { it.isNotBlank() && (it.contains("=") || it.startsWith("h")) }
                    ?.let { " [$it]" }
                    .orEmpty()
                openRouterAdminWebView(
                    titleEn = "Change Router DNS",
                    titleAr = "تغيير DNS الراوتر",
                    hintEn = "Set Primary DNS to $cleanPrimary${if (cleanSecondary.isNotBlank()) " and Secondary to $cleanSecondary" else ""} in DHCP/DNS settings.$diagSuffix",
                    hintAr = "اضبط DNS الأساسي على $cleanPrimary${if (cleanSecondary.isNotBlank()) " والثانوي على $cleanSecondary" else ""} من إعدادات DHCP/DNS.$diagSuffix"
                )
            } else {
                postBanner(res.message)
            }
            res
        } finally {
            _isApplyingRouterSetting.value = false
        }
    }

    suspend fun scanWifiChannels(): WifiChannelScanReport {
        if (_isScanningChannels.value) return _channelScanReport.value ?: WifiChannelScanReport()
        _isScanningChannels.value = true
        val isAr = Locale.getDefault().language.startsWith("ar")
        return try {
            val gw = gatewayDiscovery.discover()
            val scanResults = if (gw.isOnWifi) gatewayDiscovery.getWifiScanResults() else emptyList()
            val externalScans = filterExternalWifiScans(scanResults, gw)
            val counts24 = externalScans
                .filter { it.frequency in 2400..2500 }
                .groupingBy { GatewayDiscovery.frequencyToChannel(it.frequency) }
                .eachCount()
            val counts5 = externalScans
                .filter { it.frequency in 5150..5850 }
                .groupingBy { GatewayDiscovery.frequencyToChannel(it.frequency) }
                .eachCount()

            val current24 = _routerConfig.value.wifiChannel24.takeIf { it in 1..13 }
            val current5 = _routerConfig.value.wifiChannel5.takeIf { it in 36..165 }
            val best24 = RouterAuditorEngine.recommendBestChannel24(counts24, currentChannel = current24)
            val best5 = RouterAuditorEngine.recommendBestChannel5(counts5, currentChannel = current5)
            val report = WifiChannelScanReport(
                channelCounts24 = counts24,
                channelCounts5 = counts5,
                recommendedChannel24 = best24,
                recommendedChannel5 = best5,
                totalNetworks24 = counts24.values.sum(),
                totalNetworks5 = counts5.values.sum(),
                scanSucceeded = scanResults.isNotEmpty(),
                scannedAtMillis = System.currentTimeMillis()
            )
            _channelScanReport.value = report
            if (counts24.isNotEmpty() || counts5.isNotEmpty()) {
                _auditReport.value?.let { current ->
                    _auditReport.value = current.copy(
                        channelCongestion = if (counts24.isNotEmpty()) counts24 else current.channelCongestion,
                        recommendedChannel24 = if (counts24.isNotEmpty()) best24 else current.recommendedChannel24,
                        channelCongestion5 = if (counts5.isNotEmpty()) counts5 else current.channelCongestion5,
                        recommendedChannel5 = if (counts5.isNotEmpty()) best5 else current.recommendedChannel5
                    )
                }
            }
            postBanner(
                if (report.scanSucceeded) {
                    if (isAr) "أفضل قناة مقترحة: 2.4G → $best24 • 5G → $best5"
                    else "Best channels found: 2.4G → $best24 • 5G → $best5"
                } else {
                    if (isAr) "لم تتوفر نتائج فحص الشبكات القريبة — تأكد من تفعيل الواي فاي والموقع"
                    else "No nearby Wi-Fi scan results — check Wi-Fi & Location permission"
                }
            )
            report
        } finally {
            _isScanningChannels.value = false
        }
    }

    suspend fun applyWifiChannel(is5Ghz: Boolean, channel: Int): DriverActionResult {
        val isAr = Locale.getDefault().language.startsWith("ar")
        val bandLabel = if (is5Ghz) "5 GHz" else "2.4 GHz"
        val chLabel = if (channel <= 0) {
            if (isAr) "تلقائي" else "Auto"
        } else {
            channel.toString()
        }
        _isApplyingRouterSetting.value = true
        return try {
            val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
            val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
            if (profile.encryptedPassword.isNotBlank()) {
                runCatching { driver.login(creds) }
            }
            val res = withTimeoutOrNull(25_000L) {
                if (is5Ghz) driver.setWifiChannel5(creds, channel) else driver.setWifiChannel(creds, channel)
            } ?: DriverActionResult(
                success = false,
                message = if (isAr) "انتهت مهلة الاتصال بالراوتر" else "Router timed out while changing channel",
                fallbackRequired = true
            )
            if (res.success) {
                if (is5Ghz) {
                    _routerConfig.value = _routerConfig.value.copy(
                        wifiChannel5 = if (channel > 0) channel else _routerConfig.value.wifiChannel5,
                        autoChannel5 = channel <= 0
                    )
                    _wifiSettings.value = _wifiSettings.value.copy(
                        radio5 = _wifiSettings.value.radio5.copy(
                            channel = channel.coerceAtLeast(0),
                            autoChannel = channel <= 0
                        )
                    )
                } else {
                    _routerConfig.value = _routerConfig.value.copy(
                        wifiChannel24 = if (channel > 0) channel else _routerConfig.value.wifiChannel24,
                        autoChannel24 = channel <= 0
                    )
                    _wifiSettings.value = _wifiSettings.value.copy(
                        radio24 = _wifiSettings.value.radio24.copy(
                            channel = channel.coerceAtLeast(0),
                            autoChannel = channel <= 0
                        )
                    )
                }
                logEvent(
                    category = "Wi-Fi",
                    titleEn = "$bandLabel channel set to $chLabel",
                    titleAr = "تم تغيير قناة $bandLabel إلى $chLabel",
                    detailEn = res.message,
                    detailAr = res.message,
                    severity = AuditSeverity.PASS
                )
                postBanner(
                    if (isAr) "تم ضبط قناة $bandLabel على $chLabel"
                    else "$bandLabel channel set to $chLabel"
                )
            } else if (res.fallbackRequired) {
                postBanner(res.message)
                openRouterAdminWebView(
                    titleEn = "Change $bandLabel Channel",
                    titleAr = "تغيير قناة $bandLabel",
                    hintEn = "Open Wireless Advanced Settings and set $bandLabel channel to $chLabel.",
                    hintAr = "افتح إعدادات الواي فاي المتقدمة واضبط قناة $bandLabel على $chLabel."
                )
            } else {
                postBanner(res.message)
            }
            res
        } finally {
            _isApplyingRouterSetting.value = false
        }
    }

    suspend fun saveMainWifiCredentials(
        is5Ghz: Boolean,
        ssid: String,
        password: String
    ): DriverActionResult {
        val isAr = Locale.getDefault().language.startsWith("ar")
        val bandLabel = if (is5Ghz) "5 GHz" else "2.4 GHz"
        val cleanSsid = ssid.trim()
        val ssidErr = RouterAuditorEngine.validateWifiSsid(cleanSsid)
        if (ssidErr != null) {
            val msg = when (ssidErr) {
                "empty" -> if (isAr) "اسم الشبكة لا يمكن أن يكون فارغاً" else "Wi-Fi name cannot be empty"
                "too_long" -> if (isAr) "اسم الشبكة يجب ألا يتجاوز 32 بايت" else "Wi-Fi name must be 32 bytes or fewer"
                else -> if (isAr) "اسم الشبكة يحتوي على رموز غير صالحة" else "Wi-Fi name contains invalid characters"
            }
            postBanner(msg)
            return DriverActionResult(false, msg)
        }
        val passErr = RouterAuditorEngine.validateWifiPassword(password)
        if (passErr != null) {
            val msg = when (passErr) {
                "too_short" -> if (isAr) "كلمة المرور يجب أن تكون 8 أحرف على الأقل" else "Password must be at least 8 characters"
                "too_long" -> if (isAr) "كلمة المرور يجب ألا تتجاوز 63 حرفاً" else "Password must be 63 characters or fewer"
                else -> if (isAr) "تجنب الرموز ; : \" ' & \\ أو الأحرف العربية في كلمة مرور الواي فاي" else "Use printable ASCII chars (avoid ; : \" ' & \\)"
            }
            postBanner(msg)
            return DriverActionResult(false, msg)
        }
        _isApplyingRouterSetting.value = true
        return try {
            val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
            val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
            if (profile.encryptedPassword.isNotBlank()) {
                runCatching { driver.login(creds) }
            }
            val res = withTimeoutOrNull(25_000L) {
                driver.setMainWifiCredentials(creds, is5Ghz, cleanSsid, password)
            } ?: DriverActionResult(
                success = false,
                message = if (isAr) "انتهت مهلة الاتصال بالراوتر — تحقق مما إذا كانت الشبكة أعيد تشغيلها"
                else "Router timed out — check if Wi-Fi restarted with the new details",
                fallbackRequired = true
            )
            if (res.success) {
                if (is5Ghz) {
                    _routerConfig.value = _routerConfig.value.copy(ssid5 = cleanSsid, password5 = password)
                    _wifiSettings.value = _wifiSettings.value.copy(
                        radio5 = _wifiSettings.value.radio5.copy(ssid = cleanSsid, password = password)
                    )
                } else {
                    _routerConfig.value = _routerConfig.value.copy(ssid24 = cleanSsid, password24 = password)
                    _wifiSettings.value = _wifiSettings.value.copy(
                        radio24 = _wifiSettings.value.radio24.copy(ssid = cleanSsid, password = password)
                    )
                }
                logEvent(
                    category = "Wi-Fi",
                    titleEn = "$bandLabel Wi-Fi updated ($cleanSsid)",
                    titleAr = "تم تحديث واي فاي $bandLabel ($cleanSsid)",
                    detailEn = "SSID and password updated. Reconnect devices with the new password.",
                    detailAr = "تم تحديث اسم الشبكة وكلمة المرور. أعد توصيل الأجهزة بكلمة المرور الجديدة.",
                    severity = AuditSeverity.PASS
                )
                postBanner(
                    if (isAr) "تم تحديث شبكة $bandLabel إلى «$cleanSsid»"
                    else "$bandLabel Wi-Fi updated to \"$cleanSsid\""
                )
            } else if (res.fallbackRequired) {
                postBanner(res.message)
                openRouterAdminWebView(
                    titleEn = "Update $bandLabel Wi-Fi",
                    titleAr = "تحديث واي فاي $bandLabel",
                    hintEn = "Open $bandLabel Basic Wi-Fi settings and update SSID to \"$cleanSsid\" and password.",
                    hintAr = "افتح إعدادات الواي فاي الأساسية $bandLabel وحدّث الاسم إلى «$cleanSsid» وكلمة المرور."
                )
            } else {
                postBanner(res.message)
            }
            res
        } finally {
            _isApplyingRouterSetting.value = false
        }
    }

    suspend fun sendWakeOnLan(mac: String): Result<Unit> {
        val res = toolkit.sendWakeOnLan(mac)
        postBanner(if (res.isSuccess) "Wake-on-LAN packet sent to $mac" else "WoL failed: ${res.exceptionOrNull()?.message}")
        return res
    }

    suspend fun runPingDiagnostic(host: String): PingStats = toolkit.runPingTest(host)
    suspend fun scanHostPorts(host: String): List<Int> = toolkit.scanCommonPorts(host)

    suspend fun exportEncryptedBackup(passphrase: String): String {
        val payload = RouterBackupPayload(
            profiles = listOf(_activeProfile.value),
            accessPoints = _accessPoints.value,
            devices = _devices.value,
            schedules = db.scheduleDao().getEnabledByProfile(activeProfileId()).map { it.toDomain() }
        )
        return backupManager.encryptBackup(payload, passphrase)
    }

    suspend fun importEncryptedBackup(encoded: String, passphrase: String): Result<Unit> = runCatching {
        val payload = backupManager.decryptBackup(encoded, passphrase)
        val pid = activeProfileId()
        payload.devices.forEach { db.deviceDao().upsert(it.toEntity(pid)) }
        payload.accessPoints.forEach { db.accessPointDao().upsert(it.copy(routerProfileId = pid).toEntity()) }
        payload.schedules.forEach { db.scheduleDao().upsert(it.toEntity(pid)) }
        refreshAll()
        postBanner("Encrypted backup restored successfully")
    }

    suspend fun checkGitHubUpdate(silent: Boolean = false): UpdateCheckResult {
        val res = updater.checkForUpdate()
        if (res is UpdateCheckResult.UpdateAvailable) {
            val prevTag = _availableUpdate.value?.tagName
            _availableUpdate.value = res.release
            if (prevTag != res.release.tagName) {
                notifications.notifySystemInfo(
                    7001,
                    "Update Available (${res.release.tagName})",
                    "Tap inside Router Control to install ${res.release.tagName} in place."
                )
            }
        } else if (res is UpdateCheckResult.UpToDate) {
            _availableUpdate.value = null
        } else if (!silent && res is UpdateCheckResult.Error) {
            postBanner(res.message)
        }
        return res
    }

    suspend fun installAvailableUpdate() {
        val release = _availableUpdate.value ?: return
        if (!updater.canRequestPackageInstalls()) {
            updater.openInstallPermissionSettings()
            postBanner("Allow 'Install unknown apps' for Router Control, then tap Install again.")
            return
        }
        _updateDownloadProgress.value = 0f
        val result = updater.downloadAndVerifyApk(release) { progress ->
            _updateDownloadProgress.value = progress
        }
        _updateDownloadProgress.value = -1f
        result
            .onSuccess { apkFile -> updater.launchInPlaceInstaller(apkFile) }
            .onFailure { err -> postBanner("Update failed: ${err.message}") }
    }

    fun dismissUpdateBanner() {
        _updateDismissedTag.value = _availableUpdate.value?.tagName
    }

    fun readLiveWifiSignalDbm(): Pair<Int, Int> {
        val gw = gatewayDiscovery.discover()
        return gw.rssiDbm to gw.linkSpeedMbps
    }

    fun getSavedRouterUsername(): String =
        crypto.decrypt(_activeProfile.value.encryptedUsername).ifBlank { "admin" }

    fun hasSavedRouterPassword(): Boolean =
        _activeProfile.value.encryptedPassword.isNotBlank()

    fun clearBanner() {
        _lastActionBanner.value = null
    }

    fun clearWebViewFallback() {
        _webViewFallbackRequest.value = null
    }

    fun openRouterAdminWebView(
        titleEn: String = "Router Admin Panel",
        titleAr: String = "لوحة تحكم الراوتر",
        hintEn: String = "Sign in below to manage your router directly inside Router Control.",
        hintAr: String = "سجّل الدخول أدناه للتحكم المباشر في الراوتر من داخل التطبيق."
    ) {
        val profile = _activeProfile.value
        val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
        _webViewFallbackRequest.value = RouterAdminWebViewRequest(
            url = creds.baseUrl,
            titleEn = titleEn,
            titleAr = titleAr,
            hintEn = hintEn,
            hintAr = hintAr,
            username = creds.username,
            password = creds.password
        )
    }

    /**
     * When the profile is on AUTO or GENERIC, attempts live vendor fingerprinting (HTTP + HTTPS)
     * and persists any newly detected vendor driver automatically.
     */
    private suspend fun ensureBestDriverForProfile(profile: RouterProfile): Pair<RouterProfile, com.routercontrol.app.data.drivers.RouterDriver> {
        if (profile.driverType != RouterDriverType.AUTO && profile.driverType != RouterDriverType.GENERIC) {
            return profile to driverRegistry.getDriver(profile.driverType)
        }
        val detected = driverRegistry.autoDetect(profile.gatewayIp, profile.useHttps)
        if (detected.driver.type != RouterDriverType.GENERIC) {
            val upgraded = profile.copy(
                driverType = detected.driver.type,
                useHttps = detected.useHttps,
                port = if (detected.useHttps) 443 else 80
            )
            db.routerProfileDao().upsert(upgraded.toEntity())
            _activeProfile.value = upgraded
            return upgraded to detected.driver
        }
        return profile to detected.driver
    }

    private suspend fun handleAlexaSwitchCommand(sw: VirtualSmartSwitch, turnOn: Boolean) {
        when (sw.actionType) {
            "REBOOT_ROUTER" -> if (turnOn) rebootMainRouter()
            "TOGGLE_WIFI" -> {
                val profile = _activeProfile.value
                driverRegistry.getDriver(profile.driverType)
                    .setWifiEnabled(buildCredentials(profile, _networkStatus.value.ssid, true), turnOn)
            }
            "TOGGLE_GUEST_WIFI" -> {
                if (turnOn) startGuestWifi(_guestWifi.value.ssid, _guestWifi.value.password, 0, _guestWifi.value.clientIsolation, 0)
                else disableGuestWifi()
            }
            "TOGGLE_ADULT_SHIELD" -> setAdultContentShield(turnOn)
            "SMART_MODE" -> {
                val mode = if (turnOn) {
                    runCatching { SmartModeType.valueOf(sw.targetId.orEmpty()) }.getOrDefault(SmartModeType.NORMAL)
                } else {
                    SmartModeType.NORMAL
                }
                activateSmartMode(mode)
            }
            "REBOOT_AP" -> if (turnOn) {
                _accessPoints.value.firstOrNull { it.bssid == sw.targetId }?.let { rebootAccessPoint(it) }
            }
            "TOGGLE_AP_WIFI" -> {
                _accessPoints.value.firstOrNull { it.bssid == sw.targetId }?.let { ap ->
                    logEvent(
                        category = "Alexa Voice",
                        titleEn = "Alexa toggled ${ap.name} Wi-Fi -> ${if (turnOn) "ON" else "OFF"}",
                        titleAr = "أليكسا غيّرت واي فاي ${ap.name} إلى ${if (turnOn) "تشغيل" else "إيقاف"}",
                        detailEn = "Executed offline via Local Smart Bridge.",
                        detailAr = "تم التنفيذ محلياً أوفلاين عبر الجسر الذكي.",
                        severity = AuditSeverity.INFO
                    )
                }
            }
        }
    }

    private fun buildCredentials(profile: RouterProfile, currentSsid: String, isOnWifi: Boolean): RouterCredentials {
        val resolved = remoteSwitcher.resolveEndpoint(profile, currentSsid, isOnWifi, isOnWifi)
        return RouterCredentials(
            baseUrl = resolved.baseUrl,
            username = crypto.decrypt(profile.encryptedUsername).ifBlank { "admin" },
            password = crypto.decrypt(profile.encryptedPassword),
            allowLanFallback = isOnWifi && !resolved.isRemote
        )
    }

    private fun guessDriverFromVendor(vendor: String): RouterDriverType = when {
        vendor.contains("Huawei", true) -> RouterDriverType.WE_HUAWEI
        vendor.contains("ZTE", true) -> RouterDriverType.WE_ZTE
        vendor.contains("TP-Link", true) -> RouterDriverType.TP_LINK
        vendor.contains("MikroTik", true) -> RouterDriverType.MIKROTIK
        else -> RouterDriverType.GENERIC
    }

    private suspend fun logEvent(
        category: String,
        titleEn: String,
        titleAr: String,
        detailEn: String,
        detailAr: String,
        severity: AuditSeverity
    ) {
        db.timelineDao().insert(
            TimelineEventEntity(
                profileId = activeProfileId(),
                timestampMillis = System.currentTimeMillis(),
                category = category,
                titleEn = titleEn,
                titleAr = titleAr,
                detailEn = detailEn,
                detailAr = detailAr,
                severity = severity.name
            )
        )
    }

    // =========================================================================
    // Cloud-to-Cloud Smart Home (Google Home ROUTER + Amazon Alexa v3)
    // Primary Phone defaults to CONTROLLER (ZERO background services).
    // Dedicated old phone (e.g. Redmi Note 7) opts into HOME_RELAY_HUB (24/7).
    // =========================================================================

    private fun buildFriendlyDeviceName(): String {
        val mfr = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        if (model.isBlank()) return "Android Device"
        return if (mfr.isNotBlank() && !model.startsWith(mfr, ignoreCase = true)) {
            "${mfr.replaceFirstChar { it.uppercase() }} $model"
        } else {
            model
        }
    }

    private suspend fun loadSmartHomePrefs(prefs: androidx.datastore.preferences.core.Preferences) {
        val deviceId = prefs[KEY_SH_DEVICE_ID]?.takeIf { it.isNotBlank() } ?: run {
            val generated = "dev_${UUID.randomUUID().toString().replace("-", "").take(12)}"
            context.appPrefs.edit { it[KEY_SH_DEVICE_ID] = generated }
            generated
        }
        val savedRole = runCatching {
            SmartHomeDeviceRole.valueOf(prefs[KEY_SH_ROLE] ?: SmartHomeDeviceRole.CONTROLLER.name)
        }.getOrDefault(SmartHomeDeviceRole.CONTROLLER)
        val rawBridgeUrl = prefs[KEY_SH_BRIDGE_URL].orEmpty()
        val bridgeUrl = SmartHomeCapabilityResolver.normalizeCloudBridgeUrl(rawBridgeUrl)
        if (bridgeUrl.isNotBlank() && bridgeUrl != rawBridgeUrl) {
            context.appPrefs.edit { it[KEY_SH_BRIDGE_URL] = bridgeUrl }
        }
        val homeId = prefs[KEY_SH_HOME_ID].orEmpty()
        val encToken = prefs[KEY_SH_ENC_DEVICE_TOKEN].orEmpty()
        cachedEncryptedSmartHomeToken = encToken
        val exposure = prefs[KEY_SH_EXPOSURE_JSON]?.let { raw ->
            runCatching { SmartHomeCapabilityResolver.protocolJson.decodeFromString<SmartHomeExposurePrefs>(raw) }.getOrNull()
        } ?: SmartHomeExposurePrefs()

        val hardwareCaps = resolveCurrentHardwareCapabilities()
        val effectiveCaps = SmartHomeCapabilityResolver.applyExposurePrefs(hardwareCaps, exposure)

        _smartHomeState.value = _smartHomeState.value.copy(
            deviceRole = savedRole,
            thisDeviceId = deviceId,
            thisDeviceName = buildFriendlyDeviceName(),
            bridgeUrl = bridgeUrl,
            homeId = homeId,
            isPaired = bridgeUrl.isNotBlank() && homeId.isNotBlank() && encToken.isNotBlank(),
            effectiveCapabilities = effectiveCaps,
            exposurePrefs = exposure
        )
    }

    fun getDecryptedSmartHomeDeviceToken(): String {
        val enc = cachedEncryptedSmartHomeToken
        if (enc.isBlank()) return ""
        return runCatching { crypto.decrypt(enc) }.getOrDefault("")
    }

    fun resolveCurrentHardwareCapabilities(): SmartHomeCapabilitySet {
        val profile = _activeProfile.value
        val driver = driverRegistry.getDriver(profile.driverType)
        return SmartHomeCapabilityResolver.resolveForDriver(driver, profile.gatewayIp)
    }

    fun refreshEffectiveSmartHomeCapabilities() {
        val hw = resolveCurrentHardwareCapabilities()
        val effective = SmartHomeCapabilityResolver.applyExposurePrefs(hw, _smartHomeState.value.exposurePrefs)
        _smartHomeState.value = _smartHomeState.value.copy(effectiveCapabilities = effective)
    }

    fun startRelayHubServiceIfDedicatedHub() {
        val st = _smartHomeState.value
        if (st.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB && st.isPaired) {
            runCatching {
                ContextCompat.startForegroundService(context, Intent(context, SmartHomeRelayService::class.java))
            }
        } else {
            stopRelayHubService()
        }
    }

    fun stopRelayHubService() {
        runCatching {
            context.stopService(Intent(context, SmartHomeRelayService::class.java))
        }
    }

    fun updateRelayConnectionStatus(state: RelayConnectionState, message: String) {
        _smartHomeState.value = _smartHomeState.value.copy(
            connectionState = state,
            connectionMessage = message
        )
    }

    fun recordRelayHeartbeat() {
        _smartHomeState.value = _smartHomeState.value.copy(lastHeartbeatMs = System.currentTimeMillis())
    }

    fun updateHubBatteryHealth(percent: Int, isCharging: Boolean, tempC: Double) {
        _smartHomeState.value = _smartHomeState.value.copy(
            hubBatteryPercent = percent,
            hubIsCharging = isCharging,
            hubBatteryTempC = tempC
        )
    }

    fun buildThisDeviceRelayInfo(
        batteryPercent: Int = _smartHomeState.value.hubBatteryPercent,
        isCharging: Boolean = _smartHomeState.value.hubIsCharging,
        batteryTempC: Double = _smartHomeState.value.hubBatteryTempC
    ): RelayDeviceInfo {
        val st = _smartHomeState.value
        val profile = _activeProfile.value
        val hw = resolveCurrentHardwareCapabilities()
        val effective = SmartHomeCapabilityResolver.applyExposurePrefs(hw, st.exposurePrefs)
        return RelayDeviceInfo(
            deviceId = st.thisDeviceId,
            deviceName = st.thisDeviceName.ifBlank { buildFriendlyDeviceName() },
            model = Build.MODEL.orEmpty(),
            manufacturer = Build.MANUFACTURER.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            role = st.deviceRole.name,
            isOnline = st.deviceRole == SmartHomeDeviceRole.HOME_RELAY_HUB && st.connectionState == RelayConnectionState.CONNECTED,
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            batteryTempC = batteryTempC,
            lastSeenMs = System.currentTimeMillis(),
            routerModel = _routerConfig.value.modelName.ifBlank { profile.name },
            driverType = profile.driverType.name,
            capabilities = effective,
            requireRebootConfirmation = st.exposurePrefs.requireRebootConfirmation
        )
    }

    suspend fun buildRouterLiveStateSnapshot(syncLiveFromRouter: Boolean): RouterLiveStateSnapshot {
        val profile = _activeProfile.value
        if (syncLiveFromRouter && profile.encryptedPassword.isNotBlank()) {
            runCatching { syncGuestWifiFromRouter() }
        }
        val gw = _guestWifi.value
        val bw = _bandwidth.value
        val cfg = _routerConfig.value
        return RouterLiveStateSnapshot(
            online = true,
            routerModel = cfg.modelName.ifBlank { profile.name },
            driverType = profile.driverType.name,
            mainWifiEnabled = cfg.wifiEnabled,
            mainSsid = _networkStatus.value.ssid.ifBlank { profile.wifiSsid },
            guestWifiEnabled = gw.isEnabled,
            guestSsid = gw.ssid,
            guestPassword = if (gw.isEnabled) gw.password else "",
            guestClientIsolation = gw.clientIsolation,
            familyShieldEnabled = _adultShield.value.isEnabled,
            activeMode = _smartMode.value.activeMode.name,
            connectedDevicesCount = _devices.value.count { it.isOnline && !it.isBlocked },
            lastDownloadMbps = bw.downloadMbps,
            lastUploadMbps = bw.uploadMbps,
            updatedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun setSmartHomeDeviceRole(role: SmartHomeDeviceRole) {
        val current = _smartHomeState.value
        if (role == SmartHomeDeviceRole.CONTROLLER) {
            // Guarantee ZERO background activity on the Primary Phone immediately
            stopRelayHubService()
        }
        context.appPrefs.edit { it[KEY_SH_ROLE] = role.name }
        _smartHomeState.value = current.copy(
            deviceRole = role,
            connectionState = if (role == SmartHomeDeviceRole.CONTROLLER) RelayConnectionState.IDLE else current.connectionState,
            connectionMessage = if (role == SmartHomeDeviceRole.CONTROLLER) {
                "Controller mode — zero background activity"
            } else {
                current.connectionMessage
            }
        )

        val st = _smartHomeState.value
        val token = getDecryptedSmartHomeDeviceToken()
        if (st.isPaired && token.isNotBlank()) {
            val hw = resolveCurrentHardwareCapabilities()
            val effective = SmartHomeCapabilityResolver.applyExposurePrefs(hw, st.exposurePrefs)
            smartHomeBridgeClient.updateSelf(
                bridgeUrl = st.bridgeUrl,
                homeId = st.homeId,
                deviceToken = token,
                payload = UpdateSelfRequest(
                    role = role.name,
                    deviceName = st.thisDeviceName,
                    routerModel = _routerConfig.value.modelName.ifBlank { _activeProfile.value.name },
                    driverType = _activeProfile.value.driverType.name,
                    capabilities = effective,
                    requireRebootConfirmation = st.exposurePrefs.requireRebootConfirmation
                )
            ).onSuccess { resp ->
                _smartHomeState.value = _smartHomeState.value.copy(registeredRelays = resp.relays)
            }
        }

        if (role == SmartHomeDeviceRole.HOME_RELAY_HUB) {
            startRelayHubServiceIfDedicatedHub()
            postBanner("Home Relay Hub (24/7) enabled on this device")
        } else {
            stopRelayHubService()
            postBanner("Switched to Controller mode (zero background activity)")
        }
    }

    suspend fun bootstrapCloudHome(bridgeUrlInput: String, role: SmartHomeDeviceRole): Result<String> {
        val cleanUrl = SmartHomeCapabilityResolver.normalizeCloudBridgeUrl(bridgeUrlInput)
        if (cleanUrl.isBlank()) return Result.failure(IllegalArgumentException("Bridge URL is required"))
        val health = smartHomeBridgeClient.checkHealth(cleanUrl)
        if (health.isFailure || health.getOrDefault(false).not()) {
            val msg = health.exceptionOrNull()?.message ?: "Could not reach Cloud Bridge at $cleanUrl"
            postBanner(msg)
            return Result.failure(IllegalStateException(msg))
        }

        val st = _smartHomeState.value
        val hw = resolveCurrentHardwareCapabilities()
        val effective = SmartHomeCapabilityResolver.applyExposurePrefs(hw, st.exposurePrefs)
        val req = CreateHomeRequest(
            deviceId = st.thisDeviceId,
            deviceName = st.thisDeviceName.ifBlank { buildFriendlyDeviceName() },
            model = Build.MODEL.orEmpty(),
            manufacturer = Build.MANUFACTURER.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            role = role.name,
            routerModel = _routerConfig.value.modelName.ifBlank { _activeProfile.value.name },
            driverType = _activeProfile.value.driverType.name,
            capabilities = effective,
            requireRebootConfirmation = st.exposurePrefs.requireRebootConfirmation
        )

        return smartHomeBridgeClient.createHome(cleanUrl, req).map { resp ->
            val encToken = crypto.encrypt(resp.deviceToken)
            cachedEncryptedSmartHomeToken = encToken
            val qr = RelayPairingPayload(
                bridgeUrl = cleanUrl,
                homeId = resp.homeId,
                pairingToken = resp.pairingToken,
                hubName = st.thisDeviceName
            ).toUriString()

            context.appPrefs.edit {
                it[KEY_SH_ROLE] = role.name
                it[KEY_SH_BRIDGE_URL] = cleanUrl
                it[KEY_SH_HOME_ID] = resp.homeId
                it[KEY_SH_ENC_DEVICE_TOKEN] = encToken
            }

            _smartHomeState.value = _smartHomeState.value.copy(
                deviceRole = role,
                bridgeUrl = cleanUrl,
                homeId = resp.homeId,
                isPaired = true,
                effectiveCapabilities = effective,
                pairingQrPayload = qr
            )

            if (role == SmartHomeDeviceRole.HOME_RELAY_HUB) {
                startRelayHubServiceIfDedicatedHub()
            } else {
                stopRelayHubService()
            }
            refreshSmartHomeRelays()
            postBanner("Cloud Home created (${resp.homeId})")
            qr
        }.onFailure { err ->
            postBanner("Bridge setup failed: ${err.message}")
        }
    }

    suspend fun pairWithCloudHome(rawPairingInput: String, targetRole: SmartHomeDeviceRole): Result<Unit> {
        val parsed = RelayPairingPayload.parse(rawPairingInput)
            ?: return Result.failure(IllegalArgumentException("Invalid pairing code or QR URI"))

        val st = _smartHomeState.value
        val hw = resolveCurrentHardwareCapabilities()
        val effective = SmartHomeCapabilityResolver.applyExposurePrefs(hw, st.exposurePrefs)
        val req = PairDeviceRequest(
            pairingToken = parsed.pairingToken,
            deviceId = st.thisDeviceId,
            deviceName = st.thisDeviceName.ifBlank { buildFriendlyDeviceName() },
            model = Build.MODEL.orEmpty(),
            manufacturer = Build.MANUFACTURER.orEmpty(),
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            role = targetRole.name,
            routerModel = _routerConfig.value.modelName.ifBlank { _activeProfile.value.name },
            driverType = _activeProfile.value.driverType.name,
            capabilities = effective,
            requireRebootConfirmation = st.exposurePrefs.requireRebootConfirmation
        )

        return smartHomeBridgeClient.pairDevice(parsed.bridgeUrl, parsed.homeId, req).map { resp ->
            val encToken = crypto.encrypt(resp.deviceToken)
            cachedEncryptedSmartHomeToken = encToken
            context.appPrefs.edit {
                it[KEY_SH_ROLE] = targetRole.name
                it[KEY_SH_BRIDGE_URL] = parsed.bridgeUrl
                it[KEY_SH_HOME_ID] = resp.homeId
                it[KEY_SH_ENC_DEVICE_TOKEN] = encToken
            }
            _smartHomeState.value = _smartHomeState.value.copy(
                deviceRole = targetRole,
                bridgeUrl = parsed.bridgeUrl,
                homeId = resp.homeId,
                isPaired = true,
                registeredRelays = resp.relays
            )
            if (targetRole == SmartHomeDeviceRole.HOME_RELAY_HUB) {
                startRelayHubServiceIfDedicatedHub()
            } else {
                stopRelayHubService()
            }
            postBanner("Paired with ${parsed.hubName} successfully")
        }.onFailure { err ->
            postBanner("Pairing failed: ${err.message}")
        }
    }

    suspend fun generateSmartHomePairingQr(): Result<String> {
        val st = _smartHomeState.value
        val token = getDecryptedSmartHomeDeviceToken()
        if (!st.isPaired || token.isBlank()) {
            return Result.failure(IllegalStateException("Connect to Cloud Bridge first"))
        }
        return smartHomeBridgeClient.generatePairingCode(st.bridgeUrl, st.homeId, token).map { resp ->
            val qr = RelayPairingPayload(
                bridgeUrl = st.bridgeUrl,
                homeId = resp.homeId,
                pairingToken = resp.pairingToken,
                hubName = st.thisDeviceName
            ).toUriString()
            _smartHomeState.value = _smartHomeState.value.copy(pairingQrPayload = qr)
            postBanner("Fresh pairing code ready (valid for 10 min): ${resp.pairingToken}")
            qr
        }.onFailure { err ->
            postBanner("Could not generate pairing code: ${err.message}")
        }
    }

    suspend fun refreshSmartHomeRelays() {
        val st = _smartHomeState.value
        val token = getDecryptedSmartHomeDeviceToken()
        if (!st.isPaired || token.isBlank()) return
        _smartHomeState.value = st.copy(isRefreshingRelays = true)
        smartHomeBridgeClient.listRelays(st.bridgeUrl, st.homeId, token)
            .onSuccess { resp ->
                _smartHomeState.value = _smartHomeState.value.copy(
                    registeredRelays = resp.relays,
                    googleLinked = resp.googleLinked,
                    alexaLinked = resp.alexaLinked,
                    isRefreshingRelays = false
                )
                if (isPairedController()) {
                    applyCloudSnapshotToLocalState(resp.lastState, respectLocalGraceWindow = true)
                }
            }
            .onFailure {
                _smartHomeState.value = _smartHomeState.value.copy(isRefreshingRelays = false)
            }
    }

    suspend fun selectActiveSmartHomeRelay(targetDeviceId: String) {
        val st = _smartHomeState.value
        val token = getDecryptedSmartHomeDeviceToken()
        if (!st.isPaired || token.isBlank()) return
        smartHomeBridgeClient.setActiveRelay(st.bridgeUrl, st.homeId, token, targetDeviceId)
            .onSuccess { resp ->
                _smartHomeState.value = _smartHomeState.value.copy(registeredRelays = resp.relays)
                val chosen = resp.relays.firstOrNull { it.deviceId == targetDeviceId }?.deviceName ?: targetDeviceId
                postBanner("Active Home Relay set to $chosen")
            }
            .onFailure { err ->
                postBanner("Could not switch relay: ${err.message}")
            }
    }

    suspend fun revokeSmartHomeRelay(targetDeviceId: String) {
        val st = _smartHomeState.value
        val token = getDecryptedSmartHomeDeviceToken()
        if (!st.isPaired || token.isBlank()) return
        smartHomeBridgeClient.revokeRelay(st.bridgeUrl, st.homeId, token, targetDeviceId)
            .onSuccess { resp ->
                if (targetDeviceId == st.thisDeviceId) {
                    disconnectSmartHomeCloud()
                } else {
                    _smartHomeState.value = _smartHomeState.value.copy(registeredRelays = resp.relays)
                    postBanner("Device removed from Home Relay list")
                }
            }
            .onFailure { err ->
                postBanner("Could not remove device: ${err.message}")
            }
    }

    suspend fun disconnectSmartHomeCloud() {
        stopRelayHubService()
        cachedEncryptedSmartHomeToken = ""
        context.appPrefs.edit {
            it[KEY_SH_ROLE] = SmartHomeDeviceRole.CONTROLLER.name
            it.remove(KEY_SH_BRIDGE_URL)
            it.remove(KEY_SH_HOME_ID)
            it.remove(KEY_SH_ENC_DEVICE_TOKEN)
        }
        _smartHomeState.value = _smartHomeState.value.copy(
            deviceRole = SmartHomeDeviceRole.CONTROLLER,
            bridgeUrl = "",
            homeId = "",
            isPaired = false,
            connectionState = RelayConnectionState.IDLE,
            connectionMessage = "",
            registeredRelays = emptyList(),
            googleLinked = false,
            alexaLinked = false,
            pairingQrPayload = ""
        )
        postBanner("Cloud Smart Home disconnected")
    }

    suspend fun updateSmartHomeExposurePrefs(newPrefs: SmartHomeExposurePrefs) {
        val encoded = SmartHomeCapabilityResolver.protocolJson.encodeToString(newPrefs)
        context.appPrefs.edit { it[KEY_SH_EXPOSURE_JSON] = encoded }
        val hw = resolveCurrentHardwareCapabilities()
        val effective = SmartHomeCapabilityResolver.applyExposurePrefs(hw, newPrefs)
        _smartHomeState.value = _smartHomeState.value.copy(
            exposurePrefs = newPrefs,
            effectiveCapabilities = effective
        )
        val st = _smartHomeState.value
        val token = getDecryptedSmartHomeDeviceToken()
        if (st.isPaired && token.isNotBlank()) {
            smartHomeBridgeClient.updateSelf(
                bridgeUrl = st.bridgeUrl,
                homeId = st.homeId,
                deviceToken = token,
                payload = UpdateSelfRequest(
                    role = st.deviceRole.name,
                    deviceName = st.thisDeviceName,
                    routerModel = _routerConfig.value.modelName.ifBlank { _activeProfile.value.name },
                    driverType = _activeProfile.value.driverType.name,
                    capabilities = effective,
                    requireRebootConfirmation = newPrefs.requireRebootConfirmation
                )
            )
        }
    }

    suspend fun requestVoiceLinkAuthCode(
        clientId: String,
        redirectUri: String,
        provider: String
    ): Result<String> {
        val st = _smartHomeState.value
        val token = getDecryptedSmartHomeDeviceToken()
        if (!st.isPaired || token.isBlank()) {
            return Result.failure(IllegalStateException("Cloud Bridge is not configured"))
        }
        return smartHomeBridgeClient.requestAppFlipAuthCode(
            bridgeUrl = st.bridgeUrl,
            homeId = st.homeId,
            deviceToken = token,
            clientId = clientId,
            redirectUri = redirectUri,
            provider = provider
        )
    }

    suspend fun sendControllerTestCommand(action: String, enabled: Boolean? = null): Result<CloudRelayCommandResult> {
        val st = _smartHomeState.value
        val token = getDecryptedSmartHomeDeviceToken()
        if (!st.isPaired || token.isBlank()) {
            return Result.failure(IllegalStateException("Pair with Cloud Bridge first"))
        }
        val cmd = CloudRelayCommand(
            commandId = "ctrl_${UUID.randomUUID().toString().take(8)}",
            source = "controller",
            action = action,
            enabled = enabled,
            confirmed = true
        )
        return smartHomeBridgeClient.sendControllerCommand(st.bridgeUrl, st.homeId, token, cmd)
            .onSuccess { res ->
                if (res.ok && res.state != null) {
                    applyCloudSnapshotToLocalState(res.state)
                }
                postBanner(if (res.ok) "Relay OK: ${res.message.ifBlank { action }}" else "Relay: ${res.message.ifBlank { res.errorCode ?: "Error" }}")
            }
            .onFailure { err ->
                postBanner("Relay test failed: ${err.message}")
            }
    }

    /**
     * Executes an incoming Cloud-to-Cloud command on the dedicated Home Relay Hub
     * strictly serialized by [smartHomeCommandMutex] to avoid Huawei/ZTE session lockouts.
     */
    suspend fun executeCloudRelayCommand(cmd: CloudRelayCommand): CloudRelayCommandResult =
        smartHomeCommandMutex.withLock {
            isExecutingSmartHomeCommand = true
            try {
                val hw = resolveCurrentHardwareCapabilities()
                val prefs = _smartHomeState.value.exposurePrefs
                val caps = SmartHomeCapabilityResolver.applyExposurePrefs(hw, prefs)

                when (cmd.action.uppercase()) {
                    "PING" -> CloudRelayCommandResult(
                        commandId = cmd.commandId,
                        ok = true,
                        message = "Pong from ${_smartHomeState.value.thisDeviceName}",
                        state = buildRouterLiveStateSnapshot(syncLiveFromRouter = false),
                        capabilities = caps
                    )

                    "SYNC" -> CloudRelayCommandResult(
                        commandId = cmd.commandId,
                        ok = true,
                        message = "Capabilities synced",
                        state = buildRouterLiveStateSnapshot(syncLiveFromRouter = true),
                        capabilities = caps
                    )

                    "QUERY" -> CloudRelayCommandResult(
                        commandId = cmd.commandId,
                        ok = true,
                        message = "Live router state queried",
                        state = buildRouterLiveStateSnapshot(syncLiveFromRouter = true),
                        capabilities = caps
                    )

                    "REBOOT" -> {
                        if (!caps.canReboot) {
                            return@withLock CloudRelayCommandResult(
                                commandId = cmd.commandId,
                                ok = false,
                                errorCode = "functionNotSupported",
                                message = "Reboot is disabled or not supported by this router."
                            )
                        }
                        if (prefs.rebootPin.isNotBlank() && cmd.pin != prefs.rebootPin && cmd.source != "controller") {
                            return@withLock CloudRelayCommandResult(
                                commandId = cmd.commandId,
                                ok = false,
                                errorCode = "pinIncorrect",
                                message = "Invalid reboot PIN."
                            )
                        }
                        val res = rebootMainRouter()
                        recordSmartHomeCommandSummary("Reboot (${cmd.source}): ${if (res.success) "OK" else res.message}")
                        CloudRelayCommandResult(
                            commandId = cmd.commandId,
                            ok = res.success,
                            errorCode = if (res.success) null else "transientError",
                            message = res.message,
                            state = buildRouterLiveStateSnapshot(syncLiveFromRouter = false)
                        )
                    }

                    "SYNC_GUEST_STATE" -> {
                        if (cmd.source != "controller") {
                            return@withLock CloudRelayCommandResult(
                                commandId = cmd.commandId,
                                ok = false,
                                errorCode = "authFailure",
                                message = "SYNC_GUEST_STATE is restricted to paired Controllers."
                            )
                        }
                        val turnOn = cmd.enabled == true
                        val validPass = if (turnOn) {
                            SmartHomeCapabilityResolver.validateGuestPassword(cmd.password).orEmpty()
                        } else {
                            ""
                        }
                        applyLiveGuestStatus(
                            enabled = turnOn,
                            ssid = cmd.ssid.orEmpty(),
                            password = validPass,
                            clientIsolation = cmd.clientIsolation
                        )
                        recordSmartHomeCommandSummary("Guest Wi-Fi synced -> ${if (turnOn) "ON" else "OFF"} (controller)")
                        CloudRelayCommandResult(
                            commandId = cmd.commandId,
                            ok = true,
                            message = "Guest Wi-Fi state synced",
                            state = buildRouterLiveStateSnapshot(syncLiveFromRouter = false),
                            capabilities = caps
                        )
                    }

                    "SET_GUEST_WIFI" -> {
                        if (!caps.canManageGuestWifi) {
                            return@withLock CloudRelayCommandResult(
                                commandId = cmd.commandId,
                                ok = false,
                                errorCode = "functionNotSupported",
                                message = "Guest Wi-Fi is disabled or not supported by this router."
                            )
                        }
                        val turnOn = cmd.enabled == true
                        val currentGuest = _guestWifi.value
                        val explicitPassValid = SmartHomeCapabilityResolver.validateGuestPassword(cmd.password)
                        if (turnOn && cmd.password != null && explicitPassValid == null) {
                            return@withLock CloudRelayCommandResult(
                                commandId = cmd.commandId,
                                ok = false,
                                errorCode = "transientError",
                                message = "Guest Wi-Fi password must be 8–63 characters."
                            )
                        }

                        // Check-before-act idempotency for voice assistants (Google Home / Alexa):
                        // If Hub believes Guest Wi-Fi is already in the requested state (e.g. opened by Controller),
                        // verify live on the router first so we never overwrite a Controller password or toggle unnecessarily.
                        if (cmd.source != "controller" && currentGuest.isEnabled == turnOn) {
                            runCatching { syncGuestWifiFromRouter() }
                            if (_guestWifi.value.isEnabled == turnOn) {
                                val verifiedSnap = buildRouterLiveStateSnapshot(syncLiveFromRouter = false)
                                recordSmartHomeCommandSummary("Guest Wi-Fi already ${if (turnOn) "ON" else "OFF"} (${cmd.source})")
                                return@withLock CloudRelayCommandResult(
                                    commandId = cmd.commandId,
                                    ok = true,
                                    message = "Guest Wi-Fi already ${if (turnOn) "enabled" else "disabled"}",
                                    state = verifiedSnap
                                )
                            }
                        }

                        val g = _guestWifi.value
                        val targetSsid = SmartHomeCapabilityResolver.sanitizeGuestSsid(cmd.ssid, g.ssid)
                        val targetPass = explicitPassValid
                            ?: SmartHomeCapabilityResolver.validateGuestPassword(g.password)
                            ?: guestWifiManager.generateStrongPassword()
                        val targetIso = cmd.clientIsolation ?: g.clientIsolation

                        val actionRes = if (turnOn) {
                            startGuestWifi(targetSsid, targetPass, 0, targetIso, 0)
                        } else {
                            disableGuestWifi()
                        }
                        val live = buildRouterLiveStateSnapshot(syncLiveFromRouter = false)
                        val matched = actionRes.success && live.guestWifiEnabled == turnOn
                        recordSmartHomeCommandSummary(
                            "Guest Wi-Fi -> ${if (turnOn) "ON" else "OFF"} (${cmd.source}): ${if (matched) "OK" else actionRes.message}"
                        )
                        CloudRelayCommandResult(
                            commandId = cmd.commandId,
                            ok = matched,
                            errorCode = if (matched) null else "transientError",
                            message = if (matched) {
                                "Guest Wi-Fi ${if (turnOn) "enabled" else "disabled"}"
                            } else {
                                actionRes.message.ifBlank { "Router did not confirm Guest Wi-Fi change" }
                            },
                            state = live
                        )
                    }

                    "SET_MAIN_WIFI" -> {
                        if (!caps.canToggleMainWifi) {
                            return@withLock CloudRelayCommandResult(
                                commandId = cmd.commandId,
                                ok = false,
                                errorCode = "functionNotSupported",
                                message = "Main Wi-Fi toggle is not supported on this router firmware."
                            )
                        }
                        val turnOn = cmd.enabled == true
                        val (profile, driver) = ensureBestDriverForProfile(_activeProfile.value)
                        val creds = buildCredentials(profile, _networkStatus.value.ssid, true)
                        if (profile.encryptedPassword.isNotBlank()) driver.login(creds)
                        val res = driver.setWifiEnabled(creds, turnOn)
                        if (res.success) {
                            _routerConfig.value = _routerConfig.value.copy(wifiEnabled = turnOn)
                        }
                        recordSmartHomeCommandSummary("Home Wi-Fi -> ${if (turnOn) "ON" else "OFF"} (${cmd.source})")
                        CloudRelayCommandResult(
                            commandId = cmd.commandId,
                            ok = res.success,
                            errorCode = if (res.success) null else "transientError",
                            message = res.message,
                            state = buildRouterLiveStateSnapshot(syncLiveFromRouter = false)
                        )
                    }

                    "SET_FAMILY_SHIELD" -> {
                        if (!caps.canToggleFamilyShield) {
                            return@withLock CloudRelayCommandResult(
                                commandId = cmd.commandId,
                                ok = false,
                                errorCode = "functionNotSupported",
                                message = "Family Shield DNS is disabled or not supported by this router."
                            )
                        }
                        val turnOn = cmd.enabled == true
                        setAdultContentShield(turnOn)
                        val shieldState = _adultShield.value
                        val applied = shieldState.isEnabled == turnOn &&
                            !shieldState.statusNoteEn.contains("manual", ignoreCase = true)
                        recordSmartHomeCommandSummary("Family Shield -> ${if (turnOn) "ON" else "OFF"} (${cmd.source})")
                        CloudRelayCommandResult(
                            commandId = cmd.commandId,
                            ok = applied,
                            errorCode = if (applied) null else "transientError",
                            message = if (applied) "Family Shield ${if (turnOn) "enabled" else "disabled"}" else "Router DNS update failed",
                            state = buildRouterLiveStateSnapshot(syncLiveFromRouter = false)
                        )
                    }

                    "SET_SMART_MODE" -> {
                        if (!caps.canApplySmartModes) {
                            return@withLock CloudRelayCommandResult(
                                commandId = cmd.commandId,
                                ok = false,
                                errorCode = "functionNotSupported",
                                message = "Hardware QoS Smart Modes are not supported on this router."
                            )
                        }
                        if (_isTogglingGuestWifi.value || _isApplyingSmartMode.value) {
                            return@withLock CloudRelayCommandResult(
                                commandId = cmd.commandId,
                                ok = false,
                                errorCode = "deviceBusy",
                                message = "Router is busy with another operation."
                            )
                        }
                        val targetMode = runCatching {
                            SmartModeType.valueOf(cmd.mode.orEmpty().uppercase())
                        }.getOrDefault(SmartModeType.NORMAL)
                        activateSmartMode(targetMode)
                        val after = _smartMode.value
                        val appliedOk = !after.activationError && !after.autoRolledBack
                        recordSmartHomeCommandSummary(
                            if (appliedOk) "Smart Mode -> ${targetMode.name} (${cmd.source})"
                            else "Smart Mode failed -> ${targetMode.name} (${cmd.source})"
                        )
                        CloudRelayCommandResult(
                            commandId = cmd.commandId,
                            ok = appliedOk,
                            errorCode = if (appliedOk) null else "transientError",
                            message = after.statusNoteEn.ifBlank { "Mode set to ${after.activeMode.name}" },
                            state = buildRouterLiveStateSnapshot(syncLiveFromRouter = false)
                        )
                    }

                    "RUN_SPEED_TEST" -> {
                        if (!caps.canRunSpeedTest) {
                            return@withLock CloudRelayCommandResult(
                                commandId = cmd.commandId,
                                ok = false,
                                errorCode = "functionNotSupported",
                                message = "Speed test is disabled."
                            )
                        }
                        runOnDemandSpeedTest()
                        recordSmartHomeCommandSummary("Speed Test (${cmd.source}): %.1f / %.1f Mbps".format(_bandwidth.value.downloadMbps, _bandwidth.value.uploadMbps))
                        CloudRelayCommandResult(
                            commandId = cmd.commandId,
                            ok = true,
                            message = "Speed test completed",
                            state = buildRouterLiveStateSnapshot(syncLiveFromRouter = false)
                        )
                    }

                    else -> CloudRelayCommandResult(
                        commandId = cmd.commandId,
                        ok = false,
                        errorCode = "functionNotSupported",
                        message = "Unknown command: ${cmd.action}"
                    )
                }
            } finally {
                isExecutingSmartHomeCommand = false
            }
        }

    private suspend fun recordSmartHomeCommandSummary(summary: String) {
        _smartHomeState.value = _smartHomeState.value.copy(lastCommandSummary = summary)
        logEvent(
            category = "Smart Home",
            titleEn = summary,
            titleAr = summary,
            detailEn = "Executed via Home Relay Hub (${_smartHomeState.value.thisDeviceName}).",
            detailAr = "تم التنفيذ عبر جسر المنزل (${_smartHomeState.value.thisDeviceName}).",
            severity = AuditSeverity.INFO
        )
    }

    private fun postBanner(msg: String) {
        _lastActionBanner.value = msg
    }

    companion object {
        private val TRANSIENT_QOS_DIAG_CODES = setOf("busy", "h403", "h401", "timeout", "unreachable")
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_ACCENT_SEED_ARGB = longPreferencesKey("accent_seed_argb")
        private val KEY_BIOMETRIC = booleanPreferencesKey("biometric_lock")
        private val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        private val KEY_ONBOARDING_DONE = booleanPreferencesKey("onboarding_completed")
        private val KEY_AUTO_UPDATES = booleanPreferencesKey("auto_check_updates")
        private val KEY_GITHUB_REPO = stringPreferencesKey("github_repo_slug")
        private val KEY_SPEED_THRESHOLD = doublePreferencesKey("speed_threshold_mbps")
        private val KEY_QUOTA_CAP = doublePreferencesKey("quota_cap_gb")
        private val KEY_QUOTA_CONSUMED_GB = doublePreferencesKey("quota_consumed_gb")
        private val KEY_QUOTA_RENEWAL = intPreferencesKey("quota_renewal_day")
        private val KEY_QUOTA_CYCLE_START = longPreferencesKey("quota_cycle_start_ms")
        private val KEY_QUOTA_NEXT_RENEWAL = longPreferencesKey("quota_next_renewal_ms")
        private val KEY_QUOTA_LAST_RX = longPreferencesKey("quota_last_rx_bytes")
        private val KEY_QUOTA_LAST_TX = longPreferencesKey("quota_last_tx_bytes")
        private val KEY_QUOTA_LAST_SYNCED = longPreferencesKey("quota_last_synced_ms")
        private val KEY_QUOTA_ARCHIVED_GB = doublePreferencesKey("quota_archived_gb")
        private val KEY_QUOTA_SOURCE = stringPreferencesKey("quota_source")
        private val KEY_WE_ENC_SESSION = stringPreferencesKey("we_isp_enc_session")
        private val KEY_QUOTA_ISP_PROVIDER = stringPreferencesKey("quota_isp_provider")
        private val KEY_QUOTA_ISP_PLAN_NAME = stringPreferencesKey("quota_isp_plan_name")
        private val KEY_QUOTA_ISP_MASKED_NUM = stringPreferencesKey("quota_isp_masked_num")
        private val KEY_QUOTA_ISP_BALANCE = doublePreferencesKey("quota_isp_balance_egp")
        private val KEY_QUOTA_ISP_RENEWAL_COST = doublePreferencesKey("quota_isp_renewal_cost_egp")
        private val KEY_QUOTA_ISP_SPEED_DOWN = doublePreferencesKey("quota_isp_speed_down_mbps")
        private val KEY_QUOTA_ISP_BUNDLES_JSON = stringPreferencesKey("quota_isp_bundles_json")
        private val KEY_QUOTA_ISP_CONNECTED = booleanPreferencesKey("quota_isp_connected")
        private val KEY_QUOTA_ISP_LAST_SYNCED = longPreferencesKey("quota_isp_last_synced_ms")
        private val KEY_QUOTA_ISP_SESSION_VALID = booleanPreferencesKey("quota_isp_session_valid")
        private val KEY_QUOTA_ISP_LANDLINE_STATUS = stringPreferencesKey("quota_isp_landline_status")
        private val KEY_QUOTA_ISP_LANDLINE_DUE = booleanPreferencesKey("quota_isp_landline_due")
        private val KEY_QUOTA_ISP_LANDLINE_NUM = stringPreferencesKey("quota_isp_landline_num")
        private val KEY_QUOTA_ISP_AUTO_SYNC = booleanPreferencesKey("quota_isp_auto_sync")
        private val KEY_QUOTA_BG_SYNC_MIGRATED = booleanPreferencesKey("quota_bg_sync_off_default_v1")
        private const val APP_OPEN_QUOTA_SYNC_MIN_GAP_MS = 10L * 60_000L
        private val KEY_QUOTA_LAST_RENEWAL_ALERT_DAY = stringPreferencesKey("quota_last_renewal_alert_day")
        private val KEY_QUOTA_LAST_ARDY_ALERT_DAY = stringPreferencesKey("quota_last_ardy_alert_day")
        private val KEY_QUOTA_SAVER_ON = booleanPreferencesKey("quota_saver_enabled")
        private val KEY_QUOTA_SAVER_AUTO = booleanPreferencesKey("quota_saver_auto")
        private val KEY_QUOTA_SAVER_THRESHOLD = intPreferencesKey("quota_saver_threshold_pct")
        private val KEY_QUOTA_SAVER_PREV_MODE = stringPreferencesKey("quota_saver_prev_mode")
        private val KEY_QUOTA_SAVER_PREV_SPEED = doublePreferencesKey("quota_saver_prev_speed")
        private val KEY_QUOTA_SAVER_ACTIVATED_AT = longPreferencesKey("quota_saver_activated_at")
        private val KEY_GUEST_ENABLED = booleanPreferencesKey("guest_enabled")
        private val KEY_GUEST_SSID = stringPreferencesKey("guest_ssid")
        private val KEY_GUEST_PASS = stringPreferencesKey("guest_pass")
        private val KEY_GUEST_ISOLATION = booleanPreferencesKey("guest_isolation")
        private val KEY_GUEST_MAX_SPEED = intPreferencesKey("guest_max_speed_mbps")
        private val KEY_GUEST_DURATION = intPreferencesKey("guest_duration_mins")
        private val KEY_GUEST_EXPIRES = longPreferencesKey("guest_expires_ms")
        private val KEY_ALEXA_BRIDGE = booleanPreferencesKey("alexa_bridge_enabled")
        private val KEY_LIVE_GUARD = booleanPreferencesKey("live_guard_enabled")
        private val KEY_NOTIFY_ALL_CONNECTIONS = booleanPreferencesKey("notify_all_connections")
        private val KEY_PAUSED_GROUPS_JSON = stringPreferencesKey("paused_groups_json")
        private val KEY_SAVED_GROUPS_JSON = stringPreferencesKey("saved_groups_json")
        private val KEY_ADULT_SHIELD_ON = booleanPreferencesKey("adult_shield_enabled")
        private val KEY_ADULT_SHIELD_PROVIDER = stringPreferencesKey("adult_shield_provider")
        private val KEY_SH_ROLE = stringPreferencesKey("smarthome_device_role")
        private val KEY_SH_DEVICE_ID = stringPreferencesKey("smarthome_device_id")
        private val KEY_SH_BRIDGE_URL = stringPreferencesKey("smarthome_bridge_url")
        private val KEY_SH_HOME_ID = stringPreferencesKey("smarthome_home_id")
        private val KEY_SH_ENC_DEVICE_TOKEN = stringPreferencesKey("smarthome_enc_device_token")
        private val KEY_SH_EXPOSURE_JSON = stringPreferencesKey("smarthome_exposure_json")
        private val KEY_AUTO_CLEAN_CACHE_V203 = booleanPreferencesKey("auto_clean_cache_v203")
        private val KEY_LEGACY_PLACE_MIGRATED_ID = longPreferencesKey("legacy_place_migrated_id_v1")
        private val KEY_AWAY_DISPLAY_MODE = stringPreferencesKey("away_display_mode")
    }
}

private val profileMapperJson = Json { ignoreUnknownKeys = true }

private fun RouterProfileEntity.toDomain() = RouterProfile(
    id = id,
    name = name,
    gatewayIp = gatewayIp,
    port = port,
    useHttps = useHttps,
    driverType = runCatching { RouterDriverType.valueOf(driverType) }.getOrDefault(RouterDriverType.AUTO),
    wifiSsid = wifiSsid,
    encryptedUsername = encryptedUsername,
    encryptedPassword = encryptedPassword,
    remoteMode = runCatching { RemoteAccessMode.valueOf(remoteMode) }.getOrDefault(RemoteAccessMode.DISABLED),
    remoteEndpoint = remoteEndpoint,
    encryptedRemoteToken = encryptedRemoteToken,
    isActive = isActive,
    tlsCertSha256 = tlsCertSha256,
    ssdpUuid = ssdpUuid,
    gatewayMac = gatewayMac,
    knownBssids = runCatching { profileMapperJson.decodeFromString<List<String>>(knownBssidsJson) }.getOrDefault(emptyList()),
    knownSsids = runCatching { profileMapperJson.decodeFromString<List<String>>(knownSsidsJson) }.getOrDefault(emptyList()),
    subnetPrefix = subnetPrefix,
    lastSeenMillis = lastSeenMillis
)

private fun RouterProfile.toEntity() = RouterProfileEntity(
    id = id,
    name = name,
    gatewayIp = gatewayIp,
    port = port,
    useHttps = useHttps,
    driverType = driverType.name,
    wifiSsid = wifiSsid,
    encryptedUsername = encryptedUsername,
    encryptedPassword = encryptedPassword,
    remoteMode = remoteMode.name,
    remoteEndpoint = remoteEndpoint,
    encryptedRemoteToken = encryptedRemoteToken,
    isActive = isActive,
    tlsCertSha256 = tlsCertSha256,
    ssdpUuid = ssdpUuid,
    gatewayMac = gatewayMac,
    knownBssidsJson = runCatching { profileMapperJson.encodeToString(knownBssids) }.getOrDefault("[]"),
    knownSsidsJson = runCatching { profileMapperJson.encodeToString(knownSsids) }.getOrDefault("[]"),
    subnetPrefix = subnetPrefix,
    lastSeenMillis = lastSeenMillis
)

private fun IgnoredNetworkEntity.toDomain() = IgnoredNetworkEntry(
    id = id,
    label = label,
    gatewayIp = gatewayIp,
    subnetPrefix = subnetPrefix,
    ssid = ssid,
    bssid = bssid,
    tlsCertSha256 = tlsCertSha256,
    ssdpUuid = ssdpUuid,
    gatewayMac = gatewayMac,
    createdAtMillis = createdAtMillis
)

private fun IgnoredNetworkEntry.toEntity() = IgnoredNetworkEntity(
    id = id,
    label = label,
    gatewayIp = gatewayIp,
    subnetPrefix = subnetPrefix,
    ssid = ssid,
    bssid = bssid,
    tlsCertSha256 = tlsCertSha256,
    ssdpUuid = ssdpUuid,
    gatewayMac = gatewayMac,
    createdAtMillis = createdAtMillis
)

private fun AccessPointEntity.toDomain() = AccessPointNode(
    id = id,
    routerProfileId = routerProfileId,
    name = name,
    bssid = bssid,
    ipAddress = ipAddress,
    vendor = vendor,
    driverType = runCatching { RouterDriverType.valueOf(driverType) }.getOrDefault(RouterDriverType.GENERIC),
    ssid = ssid,
    band = band,
    channel = channel,
    rssiDbm = rssiDbm,
    backhaulType = backhaulType,
    connectedClientsCount = connectedClientsCount,
    useMainRouterCredentials = useMainRouterCredentials,
    encryptedUsername = encryptedUsername,
    encryptedPassword = encryptedPassword,
    isAuthenticated = isAuthenticated,
    isOnline = isOnline,
    customName = customName,
    customIcon = customIcon
)

private fun AccessPointNode.toEntity() = AccessPointEntity(
    id = id,
    routerProfileId = routerProfileId,
    name = name,
    bssid = bssid,
    ipAddress = ipAddress,
    vendor = vendor,
    driverType = driverType.name,
    ssid = ssid,
    band = band,
    channel = channel,
    rssiDbm = rssiDbm,
    backhaulType = backhaulType,
    connectedClientsCount = connectedClientsCount,
    useMainRouterCredentials = useMainRouterCredentials,
    encryptedUsername = encryptedUsername,
    encryptedPassword = encryptedPassword,
    isAuthenticated = isAuthenticated,
    isOnline = isOnline,
    customName = customName,
    customIcon = customIcon
)

private fun ClientDevice.toEntity(profileId: Long = 1L) = DeviceEntity(
    profileId = profileId,
    mac = mac.uppercase(),
    ip = ip,
    hostname = hostname,
    customName = customName,
    vendor = vendor,
    category = category.name,
    isTrusted = isTrusted,
    isBlocked = isBlocked,
    totalConsumedGb = totalConsumedGb,
    parentalGroup = parentalGroup,
    blockedUntilMillis = blockedUntilMillis,
    customIcon = customIcon,
    lastSeenMillis = lastSeenMillis
)

private fun DeviceEntity.toDomain() = ClientDevice(
    mac = DeviceDeduplicator.normalizeMac(mac),
    ip = ip,
    hostname = hostname,
    customName = customName,
    vendor = vendor,
    category = runCatching { DeviceCategory.valueOf(category) }.getOrDefault(DeviceCategory.UNKNOWN),
    isOnline = false,
    isTrusted = isTrusted,
    isBlocked = isBlocked,
    totalConsumedGb = totalConsumedGb,
    parentalGroup = parentalGroup,
    blockedUntilMillis = blockedUntilMillis,
    customIcon = customIcon,
    lastSeenMillis = lastSeenMillis
)

private fun ScheduleEntity.toDomain() = RouterSchedule(
    id = id,
    title = title,
    type = runCatching { ScheduleType.valueOf(type) }.getOrDefault(ScheduleType.WIFI_SLEEP),
    targetId = targetId,
    startHour = startHour,
    startMinute = startMinute,
    endHour = endHour,
    endMinute = endMinute,
    daysOfWeekMask = daysOfWeekMask,
    enabled = enabled,
    syncToRouterNative = syncToRouterNative
)

private fun RouterSchedule.toEntity(profileId: Long = 1L) = ScheduleEntity(
    id = id,
    profileId = profileId,
    title = title,
    type = type.name,
    targetId = targetId,
    startHour = startHour,
    startMinute = startMinute,
    endHour = endHour,
    endMinute = endMinute,
    daysOfWeekMask = daysOfWeekMask,
    enabled = enabled,
    syncToRouterNative = syncToRouterNative
)

private fun TimelineEventEntity.toDomain() = TimelineEvent(
    id = id,
    timestampMillis = timestampMillis,
    category = category,
    titleEn = titleEn,
    titleAr = titleAr,
    detailEn = detailEn,
    detailAr = detailAr,
    severity = runCatching { AuditSeverity.valueOf(severity) }.getOrDefault(AuditSeverity.INFO)
)
