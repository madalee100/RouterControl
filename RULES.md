# Engineering, Security & Privacy Rules — Router Control

Copyright (C) 2026 Mohamed Mahfouz — Licensed under GNU GPLv3.

Every contributor and AI agent working on **Router Control** MUST strictly follow these rules without exception.

---

## 1. Privacy & Offline-First Law
1. **Zero Cloud Telemetry:** Never add analytics SDKs, crash reporters that transmit data externally, ad networks, or third-party tracking libraries.
2. **Local-Only Processing:** All router discovery, LAN scanning, OUI MAC vendor lookups, security auditing, speed anomaly detection, AP placement calculations, and Alexa/Google local voice actions MUST execute 100% locally on-device.
3. **Permitted External Connections Only:**
   - **GitHub Releases API** (`https://api.github.com/repos/madalee100/RouterControl/releases/latest`) strictly for user-controlled app update checks and APK downloads (must be toggleable in Settings).
   - **Opt-In Remote Access** strictly when explicitly enabled and configured by the user (VPN / HTTPS-only DDNS / user-owned Home Hub). Never enabled by default.

## 2. Security & Cryptography Rules
1. **No Plaintext Credentials:** Router usernames, router passwords, Access Point usernames/passwords, and remote tokens MUST NEVER be stored in plaintext in SharedPreferences, Room, logs, or crash dumps. Always encrypt with **Android Keystore (`AES/GCM/NoPadding`, 256-bit)**.
2. **No Secrets in Git:** Never commit `.jks`, `.keystore`, `keystore.properties`, API tokens, or real user router passwords to the repository.
3. **Safe Remote Access:** Remote DDNS mode MUST enforce **HTTPS** and warn explicitly against plain HTTP or port 80 exposure.
4. **Update Integrity:** `GitHubReleaseUpdater` MUST verify the downloaded APK's **SHA-256 checksum** (when published in the release) and enforce `versionCode > currentVersionCode` before launching `PackageInstaller`.
5. **Log Redaction:** Never log passwords, session cookies, CSRF tokens, or raw auth headers in `Logcat` (even in debug builds).

## 3. Architecture & Code Quality Rules
1. **Clean Layer Boundaries:**
   - `ui/` depends ONLY on ViewModels & `domain/model/` — never directly on OkHttp, Room DAOs, or concrete router drivers.
   - `domain/` contains pure business logic (auditing, anomaly detection, placement math, smart modes, quota math, scheduling) testable via fast JVM unit tests.
   - `data/drivers/` implements the unified `RouterDriver` interface; adding a new router brand MUST NOT require changing UI screens.
2. **Independent AP Credentials:** Every discovered Access Point (`AccessPointProfile`) MUST support its own separate encrypted username/password and driver type, while offering an optional "Use main router credentials" shortcut for Mesh systems.
3. **Graceful Degradation:** Whenever a router model does not support a native API (e.g., per-device traffic counters, native QoS, or native Guest Wi-Fi API), the app MUST cleanly fall back to its documented offline alternative (WAN spike detection, Silent Bandwidth Guard, Generic Scanner, or Smart WebView) and inform the user transparently.

## 4. Localization (AR / EN) & Accessibility Rules
1. **Zero Hardcoded UI Strings:** Every user-visible string MUST reside in both `res/values/strings.xml` (English) and `res/values-ar/strings.xml` (Arabic).
2. **True RTL & LTR Support:** Always use `Start`/`End` instead of `Left`/`Right` in Compose modifiers and layouts. Technical identifiers (IP addresses, MAC addresses, CIDR, speeds, dBm values) MUST render cleanly with `tabular-nums` and proper BiDi isolation in Arabic mode.
3. **Minimum Touch Targets:** Interactive controls MUST be at least `48dp x 48dp`.

## 5. 2027 Design System Rules
1. **Dual Theme Fidelity:** Every screen and custom Canvas widget MUST be verified in both **True OLED Obsidian Dark** (`#080C14`) and **Warm Porcelain Light** (`#F5F8FC`).
2. **Brand Consistency:** Derive primary brand accents from `assets/brand/logo.png` (`#0066FF` Electric Blue, `#18B8FF` Cyan Glow, `#0038D8` Deep Cobalt) paired with Adaptive Status Aura colors (Emerald Safe, Amber Warning, Coral Alert).
3. **Smooth Performance:** Animations use Compose spring physics; background polling must respect battery budgets (`WorkManager` by default, optional `ForegroundService` when Live Guard is enabled).

## 6. Licensing & Versioning Rules
1. Maintain **GNU GPLv3 (`LICENSE`)** and `Copyright (C) 2026 Mohamed Mahfouz` attribution in `NOTICE`, `README.md`, and the in-app About screen.
2. Update `CHANGELOG.md` and bump `versionCode` + `versionName` on every release.
