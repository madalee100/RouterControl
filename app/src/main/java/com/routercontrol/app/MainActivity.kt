/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MonitorSmartphone
import com.composables.icons.lucide.Router
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.SlidersHorizontal
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.core.view.WindowCompat
import com.routercontrol.app.core.security.BiometricGate
import com.routercontrol.app.core.smarthome.GoogleAppActionHandler
import com.routercontrol.app.core.smarthome.VoiceAppAction
import com.routercontrol.app.data.repository.RouterControlRepository
import com.routercontrol.app.domain.model.AppThemeMode
import com.routercontrol.app.domain.model.PlacePromptState
import com.routercontrol.app.ui.accesspoints.AccessPointsScreen
import com.routercontrol.app.ui.audit.AuditAndToolsScreen
import androidx.compose.runtime.CompositionLocalProvider
import com.routercontrol.app.ui.components.CalmAmbientAuraBackdrop
import com.routercontrol.app.ui.components.CalmFloatingNavBar
import com.routercontrol.app.ui.components.CalmTopBar
import com.routercontrol.app.ui.components.LocalCalmHaptics
import com.routercontrol.app.ui.components.PillNavItem
import com.routercontrol.app.ui.components.PreferencesBottomSheet
import com.routercontrol.app.ui.components.rememberCalmHaptics
import com.routercontrol.app.ui.theme.DEFAULT_ACCENT_SEED_ARGB
import com.routercontrol.app.ui.dashboard.DashboardScreen
import com.routercontrol.app.ui.dashboard.RouterRebootScreen
import com.routercontrol.app.ui.dashboard.SuperMrRouterScreen
import com.routercontrol.app.ui.devices.DevicesScreen
import com.routercontrol.app.ui.guest.GuestWifiScreen
import com.routercontrol.app.ui.guest.SchedulesScreen
import com.routercontrol.app.ui.guest.TimelineScreen
import com.routercontrol.app.ui.smarthome.SmartHomeScreen
import com.routercontrol.app.ui.moods.MoodsScreen
import com.routercontrol.app.ui.more.MoreScreen
import com.routercontrol.app.ui.network.NetworkScreen
import com.routercontrol.app.ui.network.NetworkTab
import com.routercontrol.app.ui.onboarding.OnboardingScreen
import com.routercontrol.app.ui.places.NewRouterDetectedSheet
import com.routercontrol.app.ui.places.PasswordChangedSheet
import com.routercontrol.app.ui.places.PlacesManagerSheet
import com.routercontrol.app.ui.places.SwitchSavedPlaceSheet
import com.routercontrol.app.ui.protection.ProtectionScreen
import com.routercontrol.app.ui.quota.QuotaHubScreen
import com.routercontrol.app.ui.settings.SettingsScreen
import com.routercontrol.app.ui.settings.SettingsSection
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
            // Silent one-shot WE quota check on open (no background polling).
            repo.syncQuotaOnAppOpen()
        }

        setContent {
            val themeMode by repo.themeMode.collectAsState(initial = AppThemeMode.LIGHT)
            val accentSeedArgb by repo.accentSeedArgb.collectAsState(initial = DEFAULT_ACCENT_SEED_ARGB)
            val biometricEnabled by repo.biometricLockEnabled.collectAsState(initial = false)
            val hapticsEnabled by repo.hapticsEnabled.collectAsState(initial = true)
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

            val appDark = when (themeMode) {
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }
            val rootView = LocalView.current
            SideEffect {
                WindowCompat.getInsetsController(window, rootView).apply {
                    isAppearanceLightStatusBars = !appDark
                    isAppearanceLightNavigationBars = !appDark
                }
            }

            val calmHaptics = rememberCalmHaptics(enabled = hapticsEnabled)
            CompositionLocalProvider(LocalCalmHaptics provides calmHaptics) {
                RouterControlTheme(themeMode = themeMode, accentSeedArgb = accentSeedArgb) {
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
                                accentSeedArgb = accentSeedArgb,
                                biometricEnabled = biometricEnabled,
                                hapticsEnabled = hapticsEnabled
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        (application as RouterControlApp).container.repository.startNetworkMonitoring()
    }

    override fun onStop() {
        (application as RouterControlApp).container.repository.stopNetworkMonitoring()
        super.onStop()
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
                        it.displayLabel.contains(action.apQuery, ignoreCase = true) ||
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

private val MAIN_ROUTES = setOf("dashboard", "devices", "network", "protection", "more")

private fun parentRouteOf(route: String): String = when (route) {
    "guest", "aps" -> "network"
    "moods" -> "dashboard"
    "audit", "settings", "schedules", "smarthome", "timeline", "game" -> "more"
    else -> "dashboard"
}

@Composable
private fun RouterControlRootScaffold(
    repo: RouterControlRepository,
    themeMode: AppThemeMode,
    accentSeedArgb: Long,
    biometricEnabled: Boolean,
    hapticsEnabled: Boolean
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var currentRoute by rememberSaveable { mutableStateOf("dashboard") }
    var isRefreshing by remember { mutableStateOf(false) }
    var isAuditing by remember { mutableStateOf(false) }
    var showPreferencesSheet by remember { mutableStateOf(false) }
    var showPlacesSheet by remember { mutableStateOf(false) }
    var settingsSection by rememberSaveable { mutableStateOf(SettingsSection.ALL) }
    var networkTab by rememberSaveable { mutableStateOf(NetworkTab.GUEST_WIFI) }
    var timelineReturnRoute by rememberSaveable { mutableStateOf("dashboard") }
    var quotaReturnRoute by rememberSaveable { mutableStateOf("more") }
    var guestReturnRoute by rememberSaveable { mutableStateOf("network") }

    val status by repo.networkStatus.collectAsState()
    val bandwidth by repo.bandwidth.collectAsState()
    val isSpeedTesting by repo.isSpeedTesting.collectAsState()
    val devices by repo.devices.collectAsState()
    val isScanningDevices by repo.isScanningDevices.collectAsState()
    val accessPoints by repo.accessPoints.collectAsState()
    val isDiscoveringAps by repo.isDiscoveringAps.collectAsState()
    val routerConfig by repo.routerConfig.collectAsState()
    val auditReport by repo.auditReport.collectAsState()
    val wifiSettings by repo.wifiSettings.collectAsState()
    val dnsBenchmarks by repo.dnsBenchmarks.collectAsState()
    val channelScanReport by repo.channelScanReport.collectAsState()
    val isLoadingWifiSettings by repo.isLoadingWifiSettings.collectAsState()
    val isBenchmarkingDns by repo.isBenchmarkingDns.collectAsState()
    val isScanningChannels by repo.isScanningChannels.collectAsState()
    val isApplyingRouterSetting by repo.isApplyingRouterSetting.collectAsState()
    var isRenewingWanIp by remember { mutableStateOf(false) }
    val smartMode by repo.smartMode.collectAsState()
    val smartModePrefs by repo.smartModePrefs.collectAsState()
    val guestWifi by repo.guestWifi.collectAsState()
    val isTogglingGuestWifi by repo.isTogglingGuestWifi.collectAsState()
    val quota by repo.quota.collectAsState()
    val quotaHistory by repo.quotaHistory.collectAsState(initial = emptyList())
    val quotaSaver by repo.quotaSaver.collectAsState()
    val ispAuthState by repo.ispAuthState.collectAsState()
    val adultShield by repo.adultShield.collectAsState()
    val profile by repo.activeProfile.collectAsState()
    val allProfiles by repo.allProfiles.collectAsState(initial = listOf(profile))
    val ignoredNetworks by repo.ignoredNetworks.collectAsState(initial = emptyList())
    val placesWithWeLinked by repo.placesWithWeLinked.collectAsState(initial = emptySet())
    val placePrompt by repo.placePrompt.collectAsState()
    val awayDisplayMode by repo.awayDisplayMode.collectAsState()
    val isAwayFromActivePlace by repo.isAwayFromActivePlace.collectAsState()
    val lastDetectedFingerprint by repo.lastDetectedFingerprint.collectAsState()
    var savedWeLandline by remember { mutableStateOf("") }
    var hasSavedWePassword by remember { mutableStateOf(false) }
    LaunchedEffect(profile.id, quota.ispConnected, quota.ispLastSyncedMillis) {
        savedWeLandline = repo.getSavedWeLandline()
        hasSavedWePassword = repo.hasSavedWePassword()
    }
    val schedules by repo.schedules.collectAsState(initial = emptyList())
    val timeline by repo.timeline.collectAsState(initial = emptyList())
    val smartHomeState by repo.smartHomeState.collectAsState()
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

    val isArabic = androidx.compose.ui.platform.LocalConfiguration.current
        .locales[0].language.startsWith("ar")

    val onlineDevices = devices.count { it.isOnline && !it.isBlocked }
    val newDevices = devices.count { !it.isTrusted && !it.isBlocked }
    val hasNotificationDot = timeline.isNotEmpty() || newDevices > 0

    val navItems = listOf(
        PillNavItem("dashboard", stringResource(R.string.nav_dashboard), Lucide.House),
        PillNavItem("devices", stringResource(R.string.nav_devices), Lucide.MonitorSmartphone),
        PillNavItem("network", stringResource(R.string.nav_network), Lucide.Router),
        PillNavItem("protection", stringResource(R.string.nav_protection), Lucide.ShieldCheck),
        PillNavItem("more", stringResource(R.string.nav_more), Lucide.Ellipsis)
    )

    val showBottomBar = webViewRequest == null &&
        !rebootScreenVisible &&
        currentRoute in MAIN_ROUTES
    val showHeader = webViewRequest == null && !rebootScreenVisible

    // Header copy per route
    val headerHi: String
    val headerTitle: String
    val headerSubtitle: String
    when (currentRoute) {
        "dashboard" -> {
            headerHi = stringResource(R.string.header_hi_home)
            headerTitle = stringResource(R.string.header_title_home)
            headerSubtitle = when {
                status.connectionMode == "OFFLINE" -> stringResource(R.string.header_sub_offline)
                status.connectionMode.startsWith("REMOTE") ->
                    stringResource(R.string.header_sub_connected_remote, status.gatewayIp)
                else -> stringResource(R.string.header_sub_connected_local, status.gatewayIp)
            }
        }
        "moods" -> {
            headerHi = stringResource(R.string.header_hi_moods)
            headerTitle = stringResource(R.string.header_title_moods)
            headerSubtitle = stringResource(R.string.header_sub_moods)
        }
        "devices" -> {
            headerHi = stringResource(R.string.header_hi_devices)
            headerTitle = stringResource(R.string.header_title_devices)
            headerSubtitle = stringResource(R.string.header_sub_devices, onlineDevices, newDevices)
        }
        "network" -> {
            headerHi = stringResource(R.string.header_hi_network)
            headerTitle = stringResource(R.string.header_title_network)
            headerSubtitle = stringResource(
                R.string.header_sub_network,
                accessPoints.size,
                status.ssid.ifBlank { status.routerModel }
            )
        }
        "protection" -> {
            val issues = listOf(
                routerConfig.usingDefaultAdminPassword,
                auditReport?.openGatewayPorts?.any { it == 21 || it == 23 } == true,
                newDevices > 0
            ).count { it }
            headerHi = stringResource(R.string.header_hi_protection)
            headerTitle = stringResource(R.string.header_title_protection)
            headerSubtitle = if (issues > 0) {
                pluralStringResource(R.plurals.header_sub_protection_attention, issues, issues)
            } else {
                stringResource(R.string.header_sub_protection_ok)
            }
        }
        "more" -> {
            headerHi = stringResource(R.string.header_hi_more)
            headerTitle = stringResource(R.string.header_title_more)
            headerSubtitle = stringResource(R.string.header_sub_more)
        }
        "guest" -> {
            headerHi = stringResource(R.string.header_hi_guest)
            headerTitle = stringResource(R.string.header_title_guest)
            headerSubtitle = stringResource(R.string.header_sub_guest)
        }
        "aps" -> {
            headerHi = stringResource(R.string.header_hi_aps)
            headerTitle = stringResource(R.string.header_title_aps)
            headerSubtitle = stringResource(R.string.header_sub_aps, accessPoints.size)
        }
        "audit" -> {
            headerHi = stringResource(R.string.header_hi_audit)
            headerTitle = stringResource(R.string.header_title_audit)
            headerSubtitle = stringResource(R.string.header_sub_audit)
        }
        "settings" -> {
            headerHi = stringResource(R.string.header_hi_settings)
            headerTitle = stringResource(R.string.header_title_settings)
            headerSubtitle = stringResource(R.string.header_sub_settings)
        }
        "schedules" -> {
            headerHi = stringResource(R.string.header_hi_schedules)
            headerTitle = stringResource(R.string.header_title_schedules)
            headerSubtitle = stringResource(
                R.string.header_sub_schedules,
                schedules.count { it.enabled }
            )
        }
        "smarthome" -> {
            headerHi = stringResource(R.string.header_hi_smarthome)
            headerTitle = stringResource(R.string.header_title_smarthome)
            headerSubtitle = stringResource(R.string.header_sub_smarthome)
        }
        "timeline" -> {
            headerHi = stringResource(R.string.header_hi_timeline)
            headerTitle = stringResource(R.string.header_title_timeline)
            headerSubtitle = stringResource(R.string.header_sub_timeline, timeline.size)
        }
        "quota" -> {
            headerHi = stringResource(R.string.header_hi_quota)
            headerTitle = stringResource(R.string.header_title_quota)
            headerSubtitle = stringResource(R.string.header_sub_quota)
        }
        "game" -> {
            headerHi = stringResource(R.string.header_hi_game)
            headerTitle = stringResource(R.string.header_title_game)
            headerSubtitle = stringResource(R.string.header_sub_game)
        }
        else -> {
            headerHi = stringResource(R.string.header_hi_home)
            headerTitle = stringResource(R.string.header_title_home)
            headerSubtitle = stringResource(R.string.header_sub_offline)
        }
    }

    BackHandler(enabled = showHeader && currentRoute !in MAIN_ROUTES) {
        currentRoute = when (currentRoute) {
            "timeline" -> timelineReturnRoute
            "quota" -> quotaReturnRoute
            "guest" -> guestReturnRoute
            else -> parentRouteOf(currentRoute)
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.padding(bottom = if (showBottomBar) 88.dp else 0.dp)
            )
        }
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            CalmAmbientAuraBackdrop()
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
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    CalmTopBar(
                        hi = headerHi,
                        title = headerTitle,
                        subtitle = headerSubtitle,
                        showBack = currentRoute !in MAIN_ROUTES,
                        onBack = {
                            currentRoute = when (currentRoute) {
                                "timeline" -> timelineReturnRoute
                                "quota" -> quotaReturnRoute
                                "guest" -> guestReturnRoute
                                else -> parentRouteOf(currentRoute)
                            }
                        },
                        onOpenPreferences = { showPreferencesSheet = true },
                        onRefresh = {
                            if (!isRefreshing) {
                                scope.launch {
                                    isRefreshing = true
                                    try {
                                        if (currentRoute == "quota" && quota.ispConnected) {
                                            repo.syncQuotaFromIsp()
                                        } else {
                                            repo.refreshAll()
                                            if (currentRoute == "aps" || (currentRoute == "network" && networkTab == NetworkTab.ACCESS_POINTS)) {
                                                repo.discoverAccessPoints()
                                            }
                                        }
                                    } finally {
                                        isRefreshing = false
                                    }
                                }
                            }
                        },
                        isRefreshing = isRefreshing,
                        hasNotificationDot = hasNotificationDot,
                        onNotifications = {
                            if (currentRoute != "timeline") {
                                timelineReturnRoute = currentRoute
                                currentRoute = "timeline"
                            }
                        },
                        isOnline = status.connectionMode != "OFFLINE",
                        placeName = profile.name,
                        isAwayFromPlace = isAwayFromActivePlace,
                        onOpenPlaces = { showPlacesSheet = true },
                        leadingTitleIcon = when (currentRoute) {
                            "dashboard" -> Lucide.House
                            "devices" -> Lucide.MonitorSmartphone
                            "network" -> Lucide.Router
                            "protection" -> Lucide.ShieldCheck
                            "more" -> Lucide.SlidersHorizontal
                            else -> null
                        }
                    )

                    val isRtlLayout = LocalLayoutDirection.current == LayoutDirection.Rtl
                    AnimatedContent(
                        targetState = currentRoute,
                        transitionSpec = {
                            val fromMain = initialState in MAIN_ROUTES
                            val toMain = targetState in MAIN_ROUTES
                            val dir = if (isRtlLayout) -1 else 1
                            when {
                                fromMain && toMain -> {
                                    (fadeIn(tween(190)) + scaleIn(tween(220), initialScale = 0.985f)) togetherWith
                                        fadeOut(tween(140))
                                }
                                fromMain && !toMain -> {
                                    (slideInHorizontally(tween(260)) { it / 4 * dir } + fadeIn(tween(200))) togetherWith
                                        (slideOutHorizontally(tween(220)) { -it / 8 * dir } + fadeOut(tween(150)))
                                }
                                else -> {
                                    (slideInHorizontally(tween(240)) { -it / 8 * dir } + fadeIn(tween(180))) togetherWith
                                        (slideOutHorizontally(tween(240)) { it / 4 * dir } + fadeOut(tween(180)))
                                }
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                        label = "routeTransition"
                    ) { activeRoute ->
                        when (activeRoute) {
                            "dashboard" -> DashboardScreen(
                                status = status,
                                bandwidth = bandwidth,
                                isSpeedTesting = isSpeedTesting,
                                devices = devices,
                                savedGroups = savedGroups,
                                pausedGroups = pausedGroups,
                                accessPointCount = accessPoints.size,
                                auditReport = auditReport,
                                smartMode = smartMode,
                                smartModePrefs = smartModePrefs,
                                guestWifi = guestWifi,
                                quota = quota,
                                adultShield = adultShield,
                                timeline = timeline,
                                availableUpdate = visibleUpdate,
                                updateDownloadProgress = updateDownloadProgress,
                                onInstallUpdate = { scope.launch { repo.installAvailableUpdate() } },
                                onDismissUpdate = { repo.dismissUpdateBanner() },
                                onRunSpeedTest = { scope.launch { repo.runOnDemandSpeedTest() } },
                                onRebootRouter = { scope.launch(Dispatchers.IO) { repo.rebootMainRouter() } },
                                onOpenRebootScreen = { repo.showRebootScreen() },
                                onOpenDevices = { currentRoute = "devices" },
                                onOpenNetwork = { currentRoute = "network" },
                                onOpenGuestWifi = {
                                    guestReturnRoute = "dashboard"
                                    currentRoute = "guest"
                                },
                                onOpenProtection = { currentRoute = "protection" },
                                onOpenMoods = { currentRoute = "moods" },
                                onSelectSmartMode = { mode ->
                                    scope.launch(Dispatchers.IO) { repo.activateSmartMode(mode) }
                                },
                                onSelectConsoleForGameMode = { mac ->
                                    scope.launch(Dispatchers.IO) { repo.selectConsoleForGameMode(mac) }
                                },
                                onToggleLimitSpeed = { enable ->
                                    scope.launch(Dispatchers.IO) { repo.setLimitSpeedEnabled(enable) }
                                },
                                onProbeQosSupport = {
                                    scope.launch(Dispatchers.IO) { repo.probeRouterQosSupport(force = true, silent = false) }
                                },
                                onToggleAutoRollback = { enabled ->
                                    scope.launch(Dispatchers.IO) {
                                        repo.updateSmartModePreferences { it.copy(autoRollbackOnHighPing = enabled) }
                                    }
                                },
                                onSelectDurationMinutes = { mins ->
                                    scope.launch(Dispatchers.IO) {
                                        repo.updateSmartModePreferences { it.copy(durationMinutes = mins) }
                                    }
                                },
                                onSelectCapMbps = { mbps ->
                                    scope.launch(Dispatchers.IO) {
                                        repo.updateSmartModePreferences {
                                            it.copy(otherDevicesCapMbps = mbps, browsingCapMbps = mbps)
                                        }
                                    }
                                },
                                onToggleExcludedMac = { mac ->
                                    scope.launch(Dispatchers.IO) { repo.toggleSmartModeExcludedMac(mac) }
                                },
                                onOpenMore = { currentRoute = "more" },
                                onOpenQuotaHub = {
                                    quotaReturnRoute = "dashboard"
                                    currentRoute = "quota"
                                },
                                onOpenTimeline = {
                                    timelineReturnRoute = "dashboard"
                                    currentRoute = "timeline"
                                },
                                onToggleFamilyShield = { en ->
                                    scope.launch { repo.setAdultContentShield(en, adultShield.provider) }
                                },
                                onPauseDevice = { mac -> scope.launch { repo.pauseDevice(mac, null) } },
                                onResumeDevice = { mac -> scope.launch { repo.resumeDevice(mac) } },
                                onPauseGroup = { grp -> scope.launch { repo.pauseParentalGroup(grp, null) } },
                                onResumeGroup = { grp -> scope.launch { repo.resumeParentalGroup(grp) } }
                            )

                            "moods" -> MoodsScreen(
                                smartMode = smartMode,
                                smartModePrefs = smartModePrefs,
                                devices = devices,
                                onSelectSmartMode = { mode ->
                                    scope.launch(Dispatchers.IO) { repo.activateSmartMode(mode) }
                                },
                                onSelectConsoleForGameMode = { mac ->
                                    scope.launch(Dispatchers.IO) { repo.selectConsoleForGameMode(mac) }
                                },
                                onProbeQosSupport = {
                                    scope.launch(Dispatchers.IO) { repo.probeRouterQosSupport() }
                                },
                                onToggleAllowRouterWrites = { allow ->
                                    scope.launch(Dispatchers.IO) {
                                        repo.updateSmartModePreferences { it.copy(allowRouterQosWrites = allow) }
                                    }
                                },
                                onToggleAutoRollback = { enabled ->
                                    scope.launch(Dispatchers.IO) {
                                        repo.updateSmartModePreferences { it.copy(autoRollbackOnHighPing = enabled) }
                                    }
                                },
                                onSelectDurationMinutes = { mins ->
                                    scope.launch(Dispatchers.IO) {
                                        repo.updateSmartModePreferences { it.copy(durationMinutes = mins) }
                                    }
                                },
                                onSelectCapMbps = { mbps ->
                                    scope.launch(Dispatchers.IO) {
                                        repo.updateSmartModePreferences {
                                            it.copy(otherDevicesCapMbps = mbps, browsingCapMbps = mbps)
                                        }
                                    }
                                },
                                onToggleExcludedMac = { mac ->
                                    scope.launch(Dispatchers.IO) { repo.toggleSmartModeExcludedMac(mac) }
                                },
                                onExtendSmartMode = {
                                    scope.launch(Dispatchers.IO) { repo.extendSmartMode(30) }
                                },
                                onMeasurePing = {
                                    scope.launch(Dispatchers.IO) { repo.measureMoodPingNow() }
                                },
                                onRunBufferbloatCheck = {
                                    scope.launch(Dispatchers.IO) { repo.runMoodBufferbloatCheck() }
                                }
                            )

                            "devices" -> DevicesScreen(
                                devices = devices,
                                savedGroups = savedGroups,
                                pausedGroups = pausedGroups,
                                isScanning = isScanningDevices,
                                isOffline = status.connectionMode == "OFFLINE",
                                networkName = status.ssid.ifBlank { status.routerModel },
                                apNameByBssid = remember(accessPoints) {
                                    accessPoints.associate {
                                        it.bssid.uppercase() to it.displayLabel
                                    }
                                },
                                onScanDevices = { scope.launch(Dispatchers.IO) { repo.scanDevicesUnified() } },
                                onPauseDevice = { mac, mins -> scope.launch { repo.pauseDevice(mac, mins) } },
                                onResumeDevice = { mac -> scope.launch { repo.resumeDevice(mac) } },
                                onTrustDevice = { mac -> scope.launch { repo.trustDevice(mac) } },
                                onTrustAllDevices = { scope.launch { repo.trustAllDevices() } },
                                onRenameDevice = { mac, name -> scope.launch { repo.renameDevice(mac, name) } },
                                onSetDeviceIcon = { mac, iconKey -> scope.launch { repo.setDeviceCustomIcon(mac, iconKey) } },
                                onAssignParentalGroup = { mac, grp -> scope.launch { repo.assignParentalGroup(mac, grp) } },
                                onPauseGroup = { grp, mins -> scope.launch { repo.pauseParentalGroup(grp, mins) } },
                                onResumeGroup = { grp -> scope.launch { repo.resumeParentalGroup(grp) } },
                                onWakeOnLan = { mac -> scope.launch { repo.sendWakeOnLan(mac) } }
                            )

                            "network" -> NetworkScreen(
                                selectedTab = networkTab,
                                onSelectTab = { networkTab = it },
                                guestWifi = guestWifi,
                                guestManager = repo.guestWifiManager,
                                guestDevices = devices.filter { it.isOnline && !it.isBlocked && it.isGuestWifi },
                                accessPoints = accessPoints,
                                mainRouterName = status.routerModel,
                                mainRouterIp = status.gatewayIp,
                                routerConfig = routerConfig,
                                wifiSettings = wifiSettings,
                                dnsBenchmarks = dnsBenchmarks,
                                channelScanReport = channelScanReport,
                                isUpdatingGuestWifi = isTogglingGuestWifi,
                                isDiscoveringAps = isDiscoveringAps,
                                isLoadingWifiSettings = isLoadingWifiSettings,
                                isBenchmarkingDns = isBenchmarkingDns,
                                isScanningChannels = isScanningChannels,
                                isApplyingRouterSetting = isApplyingRouterSetting,
                                readLiveSignal = { repo.readLiveWifiSignalDbm() },
                                onRefreshGuest = {
                                    scope.launch(Dispatchers.IO) {
                                        repo.syncGuestWifiFromRouter()
                                        repo.refreshAll(includeLanSweep = false)
                                    }
                                },
                                onStartGuest = { ssid, pass, iso ->
                                    scope.launch { repo.startGuestWifi(ssid, pass, 0, iso, 0) }
                                },
                                onDisableGuestWifi = { scope.launch { repo.disableGuestWifi() } },
                                onBlockDevice = { mac -> scope.launch { repo.toggleBlockDevice(mac, true) } },
                                onEnsureFreshAps = { scope.launch(Dispatchers.IO) { repo.ensureAccessPointsVerified() } },
                                onDiscoverAps = { scope.launch(Dispatchers.IO) { repo.discoverAccessPoints() } },
                                onUpdateApAppearance = { ap, name, iconKey ->
                                    scope.launch { repo.updateAccessPointAppearance(ap, name, iconKey) }
                                },
                                onSaveApCredentials = { ap, ip, drv, useMain, user, pass ->
                                    scope.launch { repo.saveAndTestAccessPointCredentials(ap, ip, drv, useMain, user, pass) }
                                },
                                onRebootAp = { ap -> scope.launch { repo.rebootAccessPoint(ap) } },
                                onRefreshRouterSettings = {
                                    scope.launch(Dispatchers.IO) { repo.loadMainWifiSettings(silent = true) }
                                },
                                onBenchmarkDns = {
                                    scope.launch(Dispatchers.IO) { repo.benchmarkGlobalDns() }
                                },
                                onApplyDns = { primary, secondary, label ->
                                    scope.launch(Dispatchers.IO) { repo.applyCustomDns(primary, secondary, label) }
                                },
                                onScanWifiChannels = {
                                    scope.launch(Dispatchers.IO) { repo.scanWifiChannels() }
                                },
                                onApplyWifiChannel = { is5Ghz, ch ->
                                    scope.launch(Dispatchers.IO) { repo.applyWifiChannel(is5Ghz, ch) }
                                },
                                onSaveMainWifiCredentials = { is5Ghz, ssid, pass ->
                                    scope.launch(Dispatchers.IO) { repo.saveMainWifiCredentials(is5Ghz, ssid, pass) }
                                },
                                onOpenRouterAdminPage = {
                                    repo.openRouterAdminWebView(
                                        titleEn = "Router Settings",
                                        titleAr = "إعدادات الراوتر",
                                        hintEn = "Open LAN/DHCP for DNS or Wireless Settings for 2.4/5 GHz channel, name, and password.",
                                        hintAr = "افتح إعدادات LAN/DHCP لتغيير DNS أو إعدادات الواي فاي للقناة والاسم وكلمة المرور."
                                    )
                                },
                                canRenewWanIp = remember(status.activeDriverName) { repo.canRenewWanIp() },
                                isRenewingWanIp = isRenewingWanIp,
                                onRenewWanIp = {
                                    if (!isRenewingWanIp) {
                                        scope.launch(Dispatchers.IO) {
                                            isRenewingWanIp = true
                                            try {
                                                repo.renewWanIp()
                                            } finally {
                                                isRenewingWanIp = false
                                            }
                                        }
                                    }
                                }
                            )

                            "protection" -> ProtectionScreen(
                                auditReport = auditReport,
                                routerConfig = routerConfig,
                                adultShield = adultShield,
                                timeline = timeline,
                                isAuditing = isAuditing,
                                onRunAudit = {
                                    if (!isAuditing) {
                                        scope.launch {
                                            isAuditing = true
                                            try {
                                                repo.runFullAudit()
                                            } finally {
                                                isAuditing = false
                                            }
                                        }
                                    }
                                },
                                onFixIssue = { rec ->
                                    scope.launch(Dispatchers.IO) { repo.fixAuditIssue(rec) }
                                },
                                onFixAllSafe = {
                                    scope.launch(Dispatchers.IO) { repo.fixAllSafeIssues() }
                                },
                                onSetAdultShield = { enabled, provider ->
                                    scope.launch { repo.setAdultContentShield(enabled, provider) }
                                },
                                onOpenTimeline = {
                                    timelineReturnRoute = "protection"
                                    currentRoute = "timeline"
                                },
                                onOpenDevices = { currentRoute = "devices" }
                            )

                            "more" -> MoreScreen(
                                quota = quota,
                                status = status,
                                availableUpdate = visibleUpdate,
                                ispAuthState = ispAuthState,
                                savedWeLandline = savedWeLandline,
                                hasSavedWePassword = hasSavedWePassword,
                                quotaSaverEnabled = quotaSaver.isEnabled,
                                onOpenQuotaHub = {
                                    quotaReturnRoute = "more"
                                    currentRoute = "quota"
                                },
                                onSaveQuota = { cap, day, used ->
                                    scope.launch { repo.updateQuotaSettings(cap, day, used) }
                                },
                                onSyncQuotaFromIsp = {
                                    scope.launch(Dispatchers.IO) { repo.syncQuotaFromIsp() }
                                },
                                onConnectWeAccount = { landline, pass, rememberPass ->
                                    scope.launch(Dispatchers.IO) {
                                        repo.connectWeAccount(landline, pass, rememberPass)
                                    }
                                },
                                onSubmitWeCaptcha = { code ->
                                    scope.launch(Dispatchers.IO) { repo.submitWeCaptcha(code) }
                                },
                                onRefreshWeCaptcha = {
                                    scope.launch(Dispatchers.IO) { repo.refreshWeCaptcha() }
                                },
                                onDisconnectIsp = {
                                    scope.launch(Dispatchers.IO) { repo.disconnectIspAccount() }
                                },
                                onClearIspAuthState = { repo.clearIspAuthState() },
                                onResetQuota = {
                                    scope.launch { repo.resetQuotaNow() }
                                },
                                onOpenSchedules = { currentRoute = "schedules" },
                                onOpenSmartHome = { currentRoute = "smarthome" },
                                onOpenToolkit = { currentRoute = "audit" },
                                onOpenTimeline = {
                                    timelineReturnRoute = "more"
                                    currentRoute = "timeline"
                                },
                                onOpenSettings = {
                                    settingsSection = SettingsSection.ALL
                                    currentRoute = "settings"
                                },
                                onOpenRouterSettings = {
                                    settingsSection = SettingsSection.ROUTER
                                    currentRoute = "settings"
                                },
                                onOpenUpdatesSettings = {
                                    settingsSection = SettingsSection.UPDATES
                                    currentRoute = "settings"
                                },
                                onOpenGame = { currentRoute = "game" }
                            )

                            "game" -> SuperMrRouterScreen()

                            "quota" -> QuotaHubScreen(
                                quota = quota,
                                quotaHistory = quotaHistory,
                                quotaSaver = quotaSaver,
                                ispAuthState = ispAuthState,
                                savedWeLandline = savedWeLandline,
                                hasSavedWePassword = hasSavedWePassword,
                                onSaveQuota = { cap, day, used ->
                                    scope.launch { repo.updateQuotaSettings(cap, day, used) }
                                },
                                onSyncQuotaFromIsp = {
                                    scope.launch(Dispatchers.IO) { repo.syncQuotaFromIsp() }
                                },
                                onConnectWeAccount = { landline, pass, rememberPass ->
                                    scope.launch(Dispatchers.IO) {
                                        repo.connectWeAccount(landline, pass, rememberPass)
                                    }
                                },
                                onSubmitWeCaptcha = { code ->
                                    scope.launch(Dispatchers.IO) { repo.submitWeCaptcha(code) }
                                },
                                onRefreshWeCaptcha = {
                                    scope.launch(Dispatchers.IO) { repo.refreshWeCaptcha() }
                                },
                                onDisconnectIsp = {
                                    scope.launch(Dispatchers.IO) { repo.disconnectIspAccount() }
                                },
                                onClearIspAuthState = { repo.clearIspAuthState() },
                                onResetQuota = {
                                    scope.launch { repo.resetQuotaNow() }
                                },
                                onToggleQuotaSaver = { en ->
                                    scope.launch(Dispatchers.IO) { repo.setQuotaSaverEnabled(en) }
                                },
                                onUpdateQuotaSaverAuto = { en, pct ->
                                    scope.launch { repo.setQuotaSaverAuto(en, pct) }
                                },
                                onToggleAutoSync = { en ->
                                    scope.launch { repo.setIspAutoSyncEnabled(en) }
                                }
                            )

                            "aps" -> AccessPointsScreen(
                                mainRouterName = status.routerModel,
                                mainRouterIp = status.gatewayIp,
                                accessPoints = accessPoints,
                                isDiscovering = isDiscoveringAps,
                                readLiveSignal = { repo.readLiveWifiSignalDbm() },
                                onEnsureFreshAps = { scope.launch(Dispatchers.IO) { repo.ensureAccessPointsVerified() } },
                                onDiscoverAps = { scope.launch(Dispatchers.IO) { repo.discoverAccessPoints() } },
                                onUpdateApAppearance = { ap, name, iconKey ->
                                    scope.launch { repo.updateAccessPointAppearance(ap, name, iconKey) }
                                },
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
                                accentSeedArgb = accentSeedArgb,
                                biometricEnabled = biometricEnabled,
                                notifyAllConnections = notifyAllConnections,
                                liveGuardEnabled = liveGuardEnabled,
                                speedThresholdMbps = speedThreshold,
                                availableUpdateHint = visibleUpdate,
                                initialSection = settingsSection,
                                updater = repo.updater,
                                onAutoDetectIp = { repo.autoDetectGatewayIp() },
                                onSaveProfile = { name, ip, drv, user, pass, remMode, remUrl ->
                                    scope.launch { repo.saveRouterProfile(name, ip, drv, user, pass, remMode, remUrl) }
                                },
                                onOpenRouterAdmin = { repo.openRouterAdminWebView() },
                                onOpenPreferencesSheet = { showPreferencesSheet = true },
                                onBiometricChange = { enabled -> scope.launch { repo.setBiometricLock(enabled) } },
                                onNotifyAllConnectionsChange = { enabled -> scope.launch { repo.setNotifyAllConnections(enabled) } },
                                onLiveGuardChange = { enabled -> scope.launch { repo.setLiveGuardEnabled(enabled) } },
                                onSpeedThresholdChange = { mbps -> scope.launch { repo.setSpeedThreshold(mbps) } },
                                onExportBackup = { pass -> repo.exportEncryptedBackup(pass) },
                                onImportBackup = { blob, pass -> repo.importEncryptedBackup(blob, pass) }
                            )

                            "guest" -> GuestWifiScreen(
                                guestState = guestWifi,
                                guestManager = repo.guestWifiManager,
                                guestDevices = devices.filter { it.isOnline && !it.isBlocked && it.isGuestWifi },
                                isUpdating = isTogglingGuestWifi,
                                onRefreshGuest = { scope.launch(Dispatchers.IO) { repo.syncGuestWifiFromRouter() } },
                                onStartGuest = { ssid, pass, iso ->
                                    scope.launch { repo.startGuestWifi(ssid, pass, 0, iso, 0) }
                                },
                                onDisableGuest = { scope.launch { repo.disableGuestWifi() } },
                                onBlockDevice = { mac -> scope.launch { repo.toggleBlockDevice(mac, true) } },
                                onBack = { currentRoute = guestReturnRoute }
                            )

                            "schedules" -> SchedulesScreen(
                                schedules = schedules,
                                onUpsert = { sched -> scope.launch { repo.upsertSchedule(sched) } },
                                onDelete = { sched -> scope.launch { repo.deleteSchedule(sched) } },
                                onBack = { currentRoute = parentRouteOf("schedules") }
                            )

                            "smarthome" -> SmartHomeScreen(
                                state = smartHomeState,
                                hardwareCapabilities = repo.resolveCurrentHardwareCapabilities(),
                                routerModel = routerConfig.modelName.ifBlank { profile.name },
                                qrGenerator = repo.guestWifiManager,
                                onSelectRole = { role -> scope.launch { repo.setSmartHomeDeviceRole(role) } },
                                onCreateCloudHome = { url, role -> scope.launch { repo.bootstrapCloudHome(url, role) } },
                                onPairWithCloudHome = { raw, role -> scope.launch { repo.pairWithCloudHome(raw, role) } },
                                onGeneratePairingQr = { scope.launch { repo.generateSmartHomePairingQr() } },
                                onRefreshRelays = { scope.launch { repo.refreshSmartHomeRelays() } },
                                onSelectActiveRelay = { id -> scope.launch { repo.selectActiveSmartHomeRelay(id) } },
                                onRevokeRelay = { id -> scope.launch { repo.revokeSmartHomeRelay(id) } },
                                onDisconnectCloud = { scope.launch { repo.disconnectSmartHomeCloud() } },
                                onPingActiveRelay = { scope.launch { repo.sendControllerTestCommand("PING") } },
                                onUpdateExposure = { prefs -> scope.launch { repo.updateSmartHomeExposurePrefs(prefs) } },
                                onSyncGoogleShortcuts = { repo.syncGoogleHomeShortcuts() },
                                onBack = { currentRoute = parentRouteOf("smarthome") }
                            )

                            "timeline" -> TimelineScreen(
                                events = timeline,
                                onBack = { currentRoute = timelineReturnRoute }
                            )
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = showBottomBar,
                enter = slideInVertically(tween(240)) { it } + fadeIn(tween(180)),
                exit = slideOutVertically(tween(200)) { it } + fadeOut(tween(150)),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                CalmFloatingNavBar(
                    items = navItems,
                    selectedRoute = currentRoute,
                    onSelect = { currentRoute = it }
                )
            }

            if (showPreferencesSheet) {
                PreferencesBottomSheet(
                    themeMode = themeMode,
                    accentSeedArgb = accentSeedArgb,
                    isArabic = isArabic,
                    hapticsEnabled = hapticsEnabled,
                    onSelectTheme = { mode -> scope.launch { repo.setThemeMode(mode) } },
                    onSelectLanguage = { tag ->
                        AppCompatDelegate.setApplicationLocales(
                            LocaleListCompat.forLanguageTags(tag)
                        )
                    },
                    onSelectAccentColor = { argb -> scope.launch { repo.setAccentSeedArgb(argb) } },
                    onToggleHaptics = { enabled -> scope.launch { repo.setHapticsEnabled(enabled) } },
                    onDismiss = { showPreferencesSheet = false }
                )
            }

            if (showPlacesSheet) {
                PlacesManagerSheet(
                    activeProfile = profile,
                    allProfiles = allProfiles.ifEmpty { listOf(profile) },
                    placesWithWeLinked = placesWithWeLinked,
                    ignoredNetworks = ignoredNetworks,
                    awayDisplayMode = awayDisplayMode,
                    isAwayFromActivePlace = isAwayFromActivePlace,
                    lastDetectedFingerprint = lastDetectedFingerprint,
                    onSwitchPlace = { id -> scope.launch(Dispatchers.IO) { repo.switchActivePlace(id) } },
                    onAddNewPlace = { name, ip, driver, useHttps, user, pass ->
                        repo.addNewPlace(
                            name = name,
                            gatewayIp = ip,
                            driverType = driver,
                            useHttps = useHttps,
                            username = user,
                            password = pass
                        )
                    },
                    onRenamePlace = { id, newName -> scope.launch(Dispatchers.IO) { repo.renamePlace(id, newName) } },
                    onDeletePlace = { id -> scope.launch(Dispatchers.IO) { repo.deletePlace(id) } },
                    onSetAwayMode = { mode -> scope.launch(Dispatchers.IO) { repo.setAwayDisplayMode(mode) } },
                    onRemoveIgnoredNetwork = { id -> scope.launch(Dispatchers.IO) { repo.removeIgnoredNetwork(id) } },
                    onDismiss = { showPlacesSheet = false }
                )
            }

            if (!rebootScreenVisible && webViewRequest == null && !showPlacesSheet) {
                when (val prompt = placePrompt) {
                    is PlacePromptState.SwitchToSavedPlace -> SwitchSavedPlaceSheet(
                        prompt = prompt,
                        currentPlaceName = profile.name,
                        onSwitchToPlace = { id -> scope.launch(Dispatchers.IO) { repo.switchActivePlace(id) } },
                        onStayWithAwayMode = { mode -> repo.dismissPlacePromptForSession(newAwayMode = mode) },
                        onDismiss = { repo.dismissPlacePromptForSession() }
                    )

                    is PlacePromptState.NewRouterDetected -> NewRouterDetectedSheet(
                        prompt = prompt,
                        activePlaceName = profile.name,
                        currentUsername = repo.getSavedRouterUsername(),
                        onAddNewPlace = { name, ip, driver, useHttps, user, pass ->
                            repo.addNewPlace(
                                name = name,
                                gatewayIp = ip,
                                driverType = driver,
                                useHttps = useHttps,
                                username = user,
                                password = pass,
                                fingerprint = prompt.fingerprint
                            )
                        },
                        onLinkSameHomeAp = { fp ->
                            repo.attachCurrentNetworkToActivePlace(
                                fingerprint = fp,
                                replaceRouterCredentials = false
                            )
                        },
                        onReplaceActiveRouter = { fp, ip, driver, useHttps, user, pass ->
                            repo.attachCurrentNetworkToActivePlace(
                                fingerprint = fp,
                                replaceRouterCredentials = true,
                                newGatewayIp = ip,
                                newDriverType = driver,
                                newUseHttps = useHttps,
                                newUsername = user,
                                newPassword = pass
                            )
                        },
                        onIgnoreNetwork = { fp -> scope.launch(Dispatchers.IO) { repo.ignoreCurrentNetwork(fp) } },
                        onDismiss = { repo.dismissPlacePromptForSession() }
                    )

                    is PlacePromptState.PasswordChanged -> PasswordChangedSheet(
                        prompt = prompt,
                        currentUsername = repo.getSavedRouterUsername(),
                        onUpdatePassword = { user, pass ->
                            repo.updateActivePlacePassword(user, pass)
                        },
                        onDismiss = { repo.dismissPlacePromptForSession() }
                    )

                    PlacePromptState.None -> Unit
                }
            }
            }
        }
    }
}
