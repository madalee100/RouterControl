# AGENTS.md — Contributor & AI Agent Guide

Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.

This file provides a fast, structured map of **Router Control** (`com.routercontrol.app`) so human contributors and AI coding agents can navigate, build, test, and extend the codebase safely.

---

## 1. Repository Coordinates
- **Workspace:** `D:\APK`
- **GitHub Repository:** `https://github.com/madalee100/RouterControl`
- **Application ID:** `com.routercontrol.app`
- **Min SDK / Target SDK:** Android 8.0 (API 26) / Android 15 (API 35)
- **Language / UI:** Kotlin 2.x, Jetpack Compose, Material 3, Coroutines + Flow, Room, WorkManager, OkHttp3, Jetpack Glance.

## 2. Package Architecture
```text
com.routercontrol.app
├── di/                 # App-wide dependency container / Hilt modules
├── core/
│   ├── security/       # KeystoreCryptoManager (AES-256-GCM), BiometricGate
│   ├── network/        # GatewayDiscovery, OfflineLanScanner, OuiVendorDb, PingUtil
│   ├── notifications/  # 4 NotificationChannels, NotificationHelper, ActionBuilders
│   ├── updater/        # GitHubReleaseUpdater, Sha256Verifier, ApkInstaller (FileProvider)
│   ├── smarthome/      # AlexaLocalHueBridge (SSDP+HTTP), GoogleAppActionHandler
│   └── remote/         # LocalRemoteAutoSwitcher (LAN / VPN / HTTPS DDNS / HomeHub)
├── data/
│   ├── local/          # Room Database, DAOs, Entities (RouterProfile, AccessPointProfile, Device, Schedule, Alert, Quota, Timeline)
│   ├── drivers/        # RouterDriver interface, DriverRegistry, and vendor implementations:
│   │   ├── huawei/     # WE Huawei (HG630/HG633/DG8045/DN8245V)
│   │   ├── zte/        # WE ZTE (ZXHN H168N/H188A/H108N)
│   │   ├── tplink/     # TP-Link / Mercusys
│   │   ├── openwrt/    # OpenWrt LuCI JSON-RPC / ubus
│   │   ├── mikrotik/   # MikroTik RouterOS REST API
│   │   ├── generic/    # Universal Offline LAN Scanner + Smart WebView Fallback
│   │   └── demo/       # Offline Simulation Driver for UI & feature testing
│   └── repository/     # Unified repositories bridging drivers + Room DB + Keystore
├── domain/
│   ├── model/          # Immutable domain models (RouterNode, AccessPointNode, ClientDevice, AuditReport, SmartMode, etc.)
│   ├── audit/          # RouterAuditorEngine (Health Score 0-100, Ports, Wi-Fi Channels, DNS, VDSL SNR)
│   ├── mesh/           # MultiApDiscovery, PlacementAdvisor (Sweet-Spot dBm), SignalWalkTestEngine
│   ├── modes/          # SmartModesEngine (Game, Streaming, Downloading, Browsing + Auto-Restore)
│   ├── guest/          # TimedGuestWifiManager (Auto-Off Timer + QR payload + Extend)
│   ├── quota/          # MonthlyQuotaTracker (Data cap, burn-rate forecast, 75%/90% alerts)
│   ├── parental/       # DeviceGroupsManager, FamilySafeDnsPresets
│   ├── toolkit/        # WakeOnLan, Ping, Traceroute, PortScanner, LocalSpeedTest
│   ├── backup/         # EncryptedBackupManager (AES-256-GCM JSON export/import)
│   ├── monitor/        # AnomalyDetector (Threshold + EMA), NewDeviceDetector, RebootTracker, TimelineLogger
│   └── scheduler/      # ScheduleManager (AlarmManager + Router Native Schedule Sync)
├── service/            # RouterMonitorService, PeriodicAuditWorker, QuickSettingsTiles
├── receiver/           # BootReceiver, ScheduleAlarmReceiver, NotificationActionReceiver
└── ui/                 # 2027 Theme, Navigation, Reusable Bento Components, Glance Widgets & Screens
```

## 3. How to Add a New Router Driver
1. Create a new package under `app/src/main/java/com/routercontrol/app/data/drivers/<vendor>/`.
2. Implement the `RouterDriver` interface (`probe()`, `login()`, `getConnectedDevices()`, `blockDevice()`, `unblockDevice()`, `reboot()`, `getBandwidthStats()`, `getRouterConfig()`, `setWifiEnabled()`, `setGuestWifi()`, `applySmartModeQos()`).
3. Declare exact supported capabilities via `DriverCapabilities` so the UI cleanly enables native controls or activates graceful fallbacks.
4. Register the driver in `RouterDriverRegistry` with its auto-fingerprint heuristics.
5. Add unit tests for response parsing and error handling under `app/src/test/java/com/routercontrol/app/drivers/`.
6. Document the supported models in `docs/drivers/` and `README.md`.

## 4. Build & Verification Commands (Windows PowerShell)
```powershell
# Run all JVM unit tests
.\gradlew.bat testDebugUnitTest

# Lint check
.\gradlew.bat lintDebug

# Build debug APK
.\gradlew.bat assembleDebug

# Build signed release APK (requires keystore.properties or CI env vars)
.\gradlew.bat assembleRelease
```

## 5. Non-Negotiable Constraints
- Read `RULES.md` before modifying security, network, or UI code.
- Always update both `values/strings.xml` and `values-ar/strings.xml` when adding UI text.
- Never commit signing keys, passwords, or `.jks` files.
- Keep `CHANGELOG.md` and `HANDOFF.md` up to date after major milestones.
