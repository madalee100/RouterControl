/*
 * Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.
 */
package com.routercontrol.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.routercontrol.app.core.security.BiometricGate
import com.routercontrol.app.core.smarthome.GoogleAppActionHandler
import com.routercontrol.app.core.smarthome.VoiceAppAction
import com.routercontrol.app.data.repository.RouterControlRepository
import com.routercontrol.app.domain.model.AppThemeMode
import com.routercontrol.app.ui.accesspoints.AccessPointsScreen
import com.routercontrol.app.ui.audit.AuditAndToolsScreen
import com.routercontrol.app.ui.components.FloatingPillNavBar
import com.routercontrol.app.ui.components.PillNavItem
import com.routercontrol.app.ui.dashboard.DashboardScreen
import com.routercontrol.app.ui.dashboard.RouterRebootScreen
import com.routercontrol.app.ui.devices.DevicesScreen
import com.routercontrol.app.ui.guest.GuestWifiScreen
import com.routercontrol.app.ui.guest.SchedulesScreen
import com.routercontrol.app.ui.guest.SmartHomeScreen
import com.routercontrol.app.ui.guest.TimelineScreen
import com.routercontrol.app.ui.onboarding.OnboardingScreen
import com.routercontrol.app.ui.settings.SettingsScreen
import com.routercontrol.app.ui.theme.RouterControlTheme
import com.routercontrol.app.ui.webview.RouterAdminWebViewScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : AppCompatActivity() {

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* Granted permissions automatically improve Wi-Fi & notification features */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestRuntimePermissionsIfNeeded()

        val repo = (application as RouterControlApp).container.repository
        handleIncomingVoiceAction(intent, repo)
        // Automatically check GitHub Releases for a newer version every time the app opens
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            repo.checkGitHubUpdate(silent = true)
        }

        setContent {
            val themeMode by repo.themeMode.collectAsState(initial = AppThemeMode.DARK)
            val biometricEnabled by repo.biometricLockEnabled.collectAsState(initial = false)
            val onboardingDone by repo.onboardingCompleted.collectAsState(initial = null)
            val profile by repo.activeProfile.collectAsState()
            val scope = rememberCoroutineScope()
            var isUnlocked by remember { mutableStateOf(true) }

            LaunchedEffect(Unit) {
                val requireBio = repo.biometricLockEnabled.first()
                if (requireBio && BiometricGate.isAvailable(this@MainActivity)) {
                    isUnlocked = false
                    BiometricGate.authenticate(
                        activity = this@MainActivity,
                        title = getString(R.string.app_name),
                        subtitle = getString(R.string.biometric_lock),
                        onSuccess = { isUnlocked = true },
                        onFailure = { isUnlocked = true }
                    )
                }
            }

            RouterControlTheme(themeMode = themeMode) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    when {
                        !isUnlocked -> Unit
                        onboardingDone == false -> OnboardingScreen(
                            currentThemeMode = themeMode,
                            initialGatewayIp = profile.gatewayIp,
                            onSelectTheme = { mode -> scope.launch { repo.setThemeMode(mode) } },
                            onAutoDetectIp = { repo.autoDetectGatewayIp() },
                            onSaveRouterAndFinish = { ip, driver, user, pass ->
                                repo.saveRouterProfile(
                                    name = "Home Router",
                                    gatewayIp = ip,
                                    driverType = driver,
                                    username = user,
                                    password = pass
                                )
                                repo.completeOnboarding()
                            },
                            onSkipRouterSetup = {
                                scope.launch { repo.completeOnboarding() }
                            }
                        )
                        onboardingDone == true -> RouterControlRootScaffold(
                            repo = repo,
                            themeMode = themeMode,
                            biometricEnabled = biometricEnabled
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val repo = (application as RouterControlApp).container.repository
        handleIncomingVoiceAction(intent, repo)
        // Automatically check GitHub Releases for a newer version every time the app opens
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            repo.checkGitHubUpdate(silent = true)
        }
    }

    private fun handleIncomingVoiceAction(intent: Intent?, repo: RouterControlRepository) {
        val action = GoogleAppActionHandler.parseUri(intent?.data) ?: return
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            when (action) {
                is VoiceAppAction.RebootMainRouter -> repo.rebootMainRouter()
                is VoiceAppAction.ActivateSmartMode -> repo.activateSmartMode(action.mode)
                is VoiceAppAction.StartGuestWifi -> {
                    val cur = repo.guestWifi.value
                    repo.startGuestWifi(cur.ssid, cur.password, action.minutes, cur.clientIsolation, cur.maxSpeedMbps)
                }
                is VoiceAppAction.ToggleFamilyShield -> repo.setAdultContentShield(action.enabled)
                is VoiceAppAction.RebootAccessPoint -> {
                    val ap = repo.accessPoints.value.firstOrNull {
                        it.name.contains(action.apQuery, ignoreCase = true)
                    } ?: repo.accessPoints.value.firstOrNull()
                    if (ap != null) repo.rebootAccessPoint(ap)
                }
                else -> Unit
            }
        }
    }

    private fun requestRuntimePermissionsIfNeeded() {
        val perms = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms += Manifest.permission.POST_NOTIFICATIONS
            perms += Manifest.permission.NEARBY_WIFI_DEVICES
        }
        permissionLauncher.launch(perms.toTypedArray())
    }
}

@Composable
private fun RouterControlRootScaffold(
    repo: RouterControlRepository,
    themeMode: AppThemeMode,
    biometricEnabled: Boolean
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentRoute by remember { mutableStateOf("dashboard") }

    val status by repo.networkStatus.collectAsState()
    val bandwidth by repo.bandwidth.collectAsState()
    val isSpeedTesting by repo.isSpeedTesting.collectAsState()
    val speedHistory by repo.speedHistory.collectAsState()
    val devices by repo.devices.collectAsState()
    val isScanningDevices by repo.isScanningDevices.collectAsState()
    val accessPoints by repo.accessPoints.collectAsState()
    val routerConfig by repo.routerConfig.collectAsState()
    val auditReport by repo.auditReport.collectAsState()
    val smartMode by repo.smartMode.collectAsState()
    val guestWifi by repo.guestWifi.collectAsState()
    val quota by repo.quota.collectAsState()
    val adultShield by repo.adultShield.collectAsState()
    val profile by repo.activeProfile.collectAsState()
    val schedules by repo.schedules.collectAsState(initial = emptyList())
    val timeline by repo.timeline.collectAsState(initial = emptyList())
    val alexaBridgeEnabled by repo.alexaBridgeEnabled.collectAsState()
    val liveGuardEnabled by repo.liveGuardEnabled.collectAsState()
    val notifyAllConnections by repo.notifyAllConnections.collectAsState()
    val savedGroups by repo.savedGroups.collectAsState()
    val pausedGroups by repo.pausedGroups.collectAsState()
    val speedThreshold by repo.speedThresholdMbps.collectAsState()
    val banner by repo.lastActionBanner.collectAsState()
    val webViewRequest by repo.webViewFallbackRequest.collectAsState()
    val rebootScreenVisible by repo.rebootScreenVisible.collectAsState()
    val availableUpdate by repo.availableUpdate.collectAsState()
    val updateDismissedTag by repo.updateDismissedTag.collectAsState()
    val updateDownloadProgress by repo.updateDownloadProgress.collectAsState()

    val visibleUpdate = availableUpdate?.takeIf { it.tagName != updateDismissedTag }

    LaunchedEffect(banner) {
        banner?.let {
            snackbarHostState.showSnackbar(it)
            repo.clearBanner()
        }
    }

    val navItems = listOf(
        PillNavItem("dashboard", stringResource(R.string.nav_dashboard), Icons.Rounded.Home),
        PillNavItem("devices", stringResource(R.string.nav_devices), Icons.Rounded.Devices),
        PillNavItem("aps", stringResource(R.string.nav_mesh), Icons.Rounded.Router),
        PillNavItem("audit", stringResource(R.string.nav_audit), Icons.Rounded.Security),
        PillNavItem("settings", stringResource(R.string.nav_settings), Icons.Rounded.Settings)
    )

    val showBottomBar = webViewRequest == null &&
        !rebootScreenVisible &&
        currentRoute in setOf("dashboard", "devices", "aps", "audit", "settings")

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = if (showBottomBar) 88.dp else 0.dp)
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(bottom = innerPadding.calculateBottomPadding())
        ) {
            val activeWebView = webViewRequest
            if (rebootScreenVisible) {
                RouterRebootScreen(
                    status = status,
                    onRetryCheck = { repo.retryCheckRouterOnline() },
                    onDismiss = { repo.dismissRebootScreen() }
                )
            } else if (activeWebView != null) {
                RouterAdminWebViewScreen(
                    request = activeWebView,
                    onClose = { repo.clearWebViewFallback() }
                )
            } else when (currentRoute) {
                "dashboard" -> DashboardScreen(
                    status = status,
                    bandwidth = bandwidth,
                    isSpeedTesting = isSpeedTesting,
                    speedHistory = speedHistory,
                    devices = devices,
                    accessPointCount = accessPoints.size,
                    auditReport = auditReport,
                    smartMode = smartMode,
                    guestWifi = guestWifi,
                    quota = quota,
                    adultShield = adultShield,
                    availableUpdate = visibleUpdate,
                    updateDownloadProgress = updateDownloadProgress,
                    onInstallUpdate = { scope.launch { repo.installAvailableUpdate() } },
                    onDismissUpdate = { repo.dismissUpdateBanner() },
                    onToggleAdultShield = { enabled, provider ->
                        scope.launch { repo.setAdultContentShield(enabled, provider) }
                    },
                    onDismissAdultShieldRefresh = { repo.dismissAdultShieldRefreshPrompt() },
                    onRunSpeedTest = { scope.launch { repo.runOnDemandSpeedTest() } },
                    onRefresh = { scope.launch { repo.refreshAll() } },
                    onRebootRouter = { scope.launch(Dispatchers.IO) { repo.rebootMainRouter() } },
                    onOpenRebootScreen = { repo.showRebootScreen() },
                    onSelectSmartMode = { mode -> scope.launch(Dispatchers.IO) { repo.activateSmartMode(mode) } },
                    onSelectConsoleForGameMode = { mac -> scope.launch(Dispatchers.IO) { repo.selectConsoleForGameMode(mac) } },
                    onOpenGuestWifi = { currentRoute = "guest" },
                    onOpenSchedules = { currentRoute = "schedules" },
                    onOpenSmartHome = { currentRoute = "smarthome" },
                    onOpenTimeline = { currentRoute = "timeline" },
                    onOpenToolkit = { currentRoute = "audit" },
                    onOpenDevices = { currentRoute = "devices" },
                    onOpenAudit = { currentRoute = "audit" }
                )

                "devices" -> DevicesScreen(
                    devices = devices,
                    savedGroups = savedGroups,
                    pausedGroups = pausedGroups,
                    isScanning = isScanningDevices,
                    apNameByBssid = remember(accessPoints) {
                        accessPoints.associate { it.bssid.uppercase() to it.name.ifBlank { it.ssid }.ifBlank { it.ipAddress } }
                    },
                    onScanDevices = { scope.launch(Dispatchers.IO) { repo.scanDevicesUnified() } },
                    onPauseDevice = { mac, mins -> scope.launch { repo.pauseDevice(mac, mins) } },
                    onResumeDevice = { mac -> scope.launch { repo.resumeDevice(mac) } },
                    onTrustDevice = { mac -> scope.launch { repo.trustDevice(mac) } },
                    onRenameDevice = { mac, name -> scope.launch { repo.renameDevice(mac, name) } },
                    onAssignParentalGroup = { mac, grp -> scope.launch { repo.assignParentalGroup(mac, grp) } },
                    onPauseGroup = { grp, mins -> scope.launch { repo.pauseParentalGroup(grp, mins) } },
                    onResumeGroup = { grp -> scope.launch { repo.resumeParentalGroup(grp) } },
                    onWakeOnLan = { mac -> scope.launch { repo.sendWakeOnLan(mac) } }
                )

                "aps" -> AccessPointsScreen(
                    mainRouterName = status.routerModel,
                    mainRouterIp = status.gatewayIp,
                    accessPoints = accessPoints,
                    readLiveSignal = { repo.readLiveWifiSignalDbm() },
                    onDiscoverAps = { scope.launch { repo.discoverAccessPoints() } },
                    onSaveApCredentials = { ap, ip, drv, useMain, user, pass ->
                        scope.launch { repo.saveAndTestAccessPointCredentials(ap, ip, drv, useMain, user, pass) }
                    },
                    onRebootAp = { ap -> scope.launch { repo.rebootAccessPoint(ap) } }
                )

                "audit" -> AuditAndToolsScreen(
                    auditReport = auditReport,
                    routerConfig = routerConfig,
                    gatewayIp = status.gatewayIp,
                    onRunAudit = { scope.launch { repo.runFullAudit() } },
                    onRunPing = { host -> repo.runPingDiagnostic(host) },
                    onScanPorts = { host -> repo.scanHostPorts(host) }
                )

                "settings" -> SettingsScreen(
                    profile = profile,
                    savedUsername = repo.getSavedRouterUsername(),
                    hasSavedPassword = repo.hasSavedRouterPassword(),
                    routerAuthMessage = status.routerAuthMessage,
                    isRouterAuthenticated = status.isRouterAuthenticated,
                    themeMode = themeMode,
                    biometricEnabled = biometricEnabled,
                    notifyAllConnections = notifyAllConnections,
                    liveGuardEnabled = liveGuardEnabled,
                    speedThresholdMbps = speedThreshold,
                    quota = quota,
                    updater = repo.updater,
                    onAutoDetectIp = { repo.autoDetectGatewayIp() },
                    onSaveProfile = { name, ip, drv, user, pass, remMode, remUrl ->
                        scope.launch { repo.saveRouterProfile(name, ip, drv, user, pass, remMode, remUrl) }
                    },
                    onOpenRouterAdmin = { repo.openRouterAdminWebView() },
                    onThemeChange = { mode -> scope.launch { repo.setThemeMode(mode) } },
                    onBiometricChange = { enabled -> scope.launch { repo.setBiometricLock(enabled) } },
                    onNotifyAllConnectionsChange = { enabled -> scope.launch { repo.setNotifyAllConnections(enabled) } },
                    onLiveGuardChange = { enabled -> scope.launch { repo.setLiveGuardEnabled(enabled) } },
                    onSpeedThresholdChange = { mbps -> scope.launch { repo.setSpeedThreshold(mbps) } },
                    onQuotaChange = { cap, day -> scope.launch { repo.updateQuotaSettings(cap, day) } },
                    onExportBackup = { pass -> repo.exportEncryptedBackup(pass) },
                    onImportBackup = { blob, pass -> repo.importEncryptedBackup(blob, pass) }
                )

                "guest" -> GuestWifiScreen(
                    guestState = guestWifi,
                    guestManager = repo.guestWifiManager,
                    onStartGuest = { ssid, pass, mins, iso, spd ->
                        scope.launch { repo.startGuestWifi(ssid, pass, mins, iso, spd) }
                    },
                    onExtend30m = { scope.launch { repo.extendGuestWifi(30) } },
                    onDisableGuest = { scope.launch { repo.disableGuestWifi() } },
                    onBack = { currentRoute = "dashboard" }
                )

                "schedules" -> SchedulesScreen(
                    schedules = schedules,
                    onUpsert = { sched -> scope.launch { repo.upsertSchedule(sched) } },
                    onDelete = { sched -> scope.launch { repo.deleteSchedule(sched) } },
                    onBack = { currentRoute = "dashboard" }
                )

                "smarthome" -> SmartHomeScreen(
                    alexaBridgeEnabled = alexaBridgeEnabled,
                    bridgeEndpoint = repo.getLocalBridgeEndpoint(),
                    exposedSwitches = repo.getExposedSmartSwitches(),
                    onToggleAlexaBridge = { en -> scope.launch { repo.setAlexaBridgeEnabled(en) } },
                    onTriggerSwitch = { sw, on -> scope.launch { repo.triggerSmartSwitchManually(sw, on) } },
                    onSyncGoogleShortcuts = { repo.syncGoogleHomeShortcuts() },
                    onBack = { currentRoute = "dashboard" }
                )

                "timeline" -> TimelineScreen(
                    events = timeline,
                    onBack = { currentRoute = "dashboard" }
                )
            }

            if (showBottomBar) {
                FloatingPillNavBar(
                    items = navItems,
                    selectedRoute = currentRoute,
                    onSelect = { currentRoute = it },
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}
