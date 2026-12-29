/*
 * Copyright (C) 2026 MADA — Licensed under GNU GPLv3.
 */
package com.routercontrol.app.di

import android.content.Context
import com.routercontrol.app.core.network.GatewayDiscovery
import com.routercontrol.app.core.network.OfflineLanScanner
import com.routercontrol.app.core.network.RouterFingerprintCollector
import com.routercontrol.app.core.notifications.NotificationHelper
import com.routercontrol.app.core.remote.LocalRemoteAutoSwitcher
import com.routercontrol.app.core.security.KeystoreCryptoManager
import com.routercontrol.app.core.updater.GitHubReleaseUpdater
import com.routercontrol.app.data.drivers.RouterDriverRegistry
import com.routercontrol.app.data.isp.WeIspQuotaClient
import com.routercontrol.app.data.local.RouterControlDatabase
import com.routercontrol.app.data.repository.RouterControlRepository
import com.routercontrol.app.domain.audit.RouterAuditorEngine
import com.routercontrol.app.domain.backup.EncryptedBackupManager
import com.routercontrol.app.domain.guest.TimedGuestWifiManager
import com.routercontrol.app.domain.modes.SmartModesEngine
import com.routercontrol.app.domain.monitor.AnomalyDetector
import com.routercontrol.app.domain.quota.MonthlyQuotaTracker
import com.routercontrol.app.domain.toolkit.NetworkToolkitEngine

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = RouterControlDatabase.getInstance(appContext)
    private val crypto = KeystoreCryptoManager()
    private val gatewayDiscovery = GatewayDiscovery(appContext)
    private val lanScanner = OfflineLanScanner()
    private val driverRegistry = RouterDriverRegistry(lanScanner)
    private val fingerprintCollector = RouterFingerprintCollector(gatewayDiscovery, driverRegistry)
    private val remoteSwitcher = LocalRemoteAutoSwitcher()
    private val weIspClient = WeIspQuotaClient()
    val notifications = NotificationHelper(appContext)

    val repository = RouterControlRepository(
        context = appContext,
        db = database,
        crypto = crypto,
        gatewayDiscovery = gatewayDiscovery,
        lanScanner = lanScanner,
        driverRegistry = driverRegistry,
        remoteSwitcher = remoteSwitcher,
        notifications = notifications,
        auditor = RouterAuditorEngine(lanScanner),
        smartModesEngine = SmartModesEngine(),
        guestWifiManager = TimedGuestWifiManager(),
        quotaTracker = MonthlyQuotaTracker(),
        toolkit = NetworkToolkitEngine(lanScanner),
        anomalyDetector = AnomalyDetector(),
        backupManager = EncryptedBackupManager(),
        updater = GitHubReleaseUpdater(appContext),
        weIspClient = weIspClient,
        fingerprintCollector = fingerprintCollector
    )
}
