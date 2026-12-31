<p align="center">
  <img src="assets/brand/logo.png" alt="Router Control Logo" width="140" />
</p>

<h1 align="center">Router Control</h1>

<p align="center">
  <strong>100% Offline-First Android App for Multi-Vendor Router &amp; Access Point Control</strong><br/>
  Manage connected devices, optimize Wi-Fi &amp; Access Points, activate Gaming/Streaming modes, block adult content, and receive instant network alerts — all processed locally on your phone.
</p>

<p align="center">
  <a href="https://github.com/madalee100/RouterControl/releases/latest/download/RouterControl-latest.apk"><img src="https://img.shields.io/github/v/release/madalee100/RouterControl?label=Download%20APK&color=0066FF&style=for-the-badge" alt="Download Latest APK" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3-0038D8?style=for-the-badge" alt="License: GPL v3" /></a>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Platform-Android%208.0%2B-18B8FF.svg" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Built%20With-Kotlin%20%2B%20Jetpack%20Compose-7F52FF.svg" alt="Kotlin + Jetpack Compose" />
  <img src="https://img.shields.io/badge/Privacy-100%25%20Offline%20%7C%20Zero%20Cloud-00E5B0.svg" alt="100% Offline" />
  <img src="https://img.shields.io/badge/Languages-English%20%7C%20Arabic%20(RTL)-F59E0B.svg" alt="English and Arabic" />
</p>

<p align="center">
  <a href="#download--install"><strong>Download &amp; Install</strong></a> •
  <a href="https://github.com/madalee100/RouterControl/wiki"><strong>Wiki</strong></a> •
  <a href="#key-features"><strong>Features</strong></a> •
  <a href="#supported-routers"><strong>Supported Routers</strong></a> •
  <a href="#live-in-app-updates"><strong>Live Updates</strong></a> •
  <a href="#build-from-source"><strong>Build</strong></a> •
  <a href="#license"><strong>License</strong></a>
</p>

<!-- AUTO-SYNC:START -->
> **Current Version:** `v2.6.3` (Build `60` • Released `2026-12-31 — Calm Home UI Redesign (Jetpack Compose)`) • **Android:** `API 26–35` • **Router Drivers:** `6`
>
> **What's New in `v2.6.3`:**
> - **Shared Redesign Primitives (`CalmRedesign.kt`):** Added `CalmStatusPill`, `CalmTabHero` (3D matte-white hero with luminous ring/bloom, loading sweep, RTL-aware mirroring for left-facing assets, red failure/down state), `CalmHeroStage`, `CalmFailureBadge` and `CalmEmptyCard` plus `ltrIsolate` BiDi helper.
> - **Home (`DashboardScreen`):** Rebuilt per the Calm Home mockup — glass router hero with 320 GB / 68% quota box (derived from consumed ÷ cap), offline red ring/LED/arcs, side-by-side health + devices cards, unified speed bar with inline animated test button/counters/dual arrows/ping, 4 quick actions (Pause, Guest Wi-Fi, Moods bottom sheet, Reboot), and retained update/auth/reboot banners.
> - **Devices (`DevicesScreen`):** Hero with mirrored 3D devices asset + online/saved counts, offline red state with rescan empty card, single new-device review card, search with clear + horizontally scrollable filter chips, no-results (with query + clear search) and reset-filter empty cards, expanded device cards retaining trust/pause/edit/WoL/groups actions.
> - **Network (`NetworkScreen`, `GuestWifiScreen`, `AccessPointsScreen`, `RouterSettingsScreen`):** Glass 3-segment switcher with count badges; Guest tab hero/credentials/QR/connected guests plus expired (red ring + reactivate CTA) and off states; Access Points hero, 3-stat strip, signal-bar AP rows with placement tags + tip card; Router Settings Best DNS card, 13-bar 2.4/5 GHz spectrum card with suggested/ideal channel picks, main Wi-Fi credentials card + editor, and admin page button. All existing callbacks and dialogs preserved.
<!-- AUTO-SYNC:END -->

---

## Download & Install

Scan the QR code below with your Android phone camera, or click the button to **directly download the latest APK immediately**:

<table align="center">
  <tr>
    <td align="center">
      <a href="https://github.com/madalee100/RouterControl/releases/latest/download/RouterControl-latest.apk">
        <img src="assets/brand/download-qr.png" alt="Scan QR Code to Directly Download Router Control APK" width="210" />
      </a>
      <br/>
      <sub><strong>Scan to download APK directly</strong></sub>
    </td>
    <td valign="middle">
      <h3>Direct APK Download</h3>
      <p>
        <a href="https://github.com/madalee100/RouterControl/releases/latest/download/RouterControl-latest.apk">
          <img src="https://img.shields.io/badge/Download_APK_Directly-Android_8.0%2B-0066FF?style=for-the-badge&logo=android&logoColor=white" alt="Direct Download APK" />
        </a>
      </p>
      <ol>
        <li>Scan the QR code or click <a href="https://github.com/madalee100/RouterControl/releases/latest/download/RouterControl-latest.apk"><strong>Direct APK Download</strong></a> to download <code>RouterControl-latest.apk</code> immediately.</li>
        <li>Open the downloaded <code>.apk</code> file on your Android phone (Android 8.0+).</li>
        <li>If prompted, allow <strong>Install unknown apps</strong> for your browser or file manager.</li>
        <li>Launch <strong>Router Control</strong> — future updates appear automatically on the Home screen for 1-tap installation!</li>
      </ol>
      <p><sub>Prefer release notes &amp; SHA-256 checksums? View <a href="https://github.com/madalee100/RouterControl/releases">All Releases</a>.</sub></p>
    </td>
  </tr>
</table>

---

## Overview

**Router Control** is a privacy-first, open-source native Android application engineered with **Kotlin 2.0 & Jetpack Compose (2027 Spatial Tactile Glass & Expressive Bento UI)**. All router communication, LAN discovery, security auditing, speed anomaly detection, and Access Point placement analysis run **100% locally on your device** — with zero telemetry, zero ads, zero mandatory cloud servers, and hardware-backed **Android Keystore (AES-256-GCM)** credential encryption.

---

## Key Features

### Router & Device Control
- **Auto Gateway Discovery & Encrypted Multi-Profile Storage:** Automatically detects your router's default Gateway IP (`ConnectivityManager`) and stores credentials encrypted with **Android Keystore (AES-256-GCM)** + optional **Biometric Lock**.
- **Instant Device Blocking & Intruder Alerts:** Disconnect/reconnect any device with one tap, label trusted devices with offline OUI vendor detection, and receive high-priority notifications with `[Block]` and `[Trust]` quick actions whenever an unknown device connects.
- **Abnormal Speed & Bandwidth Alerts:** Offline real-time monitoring (fixed threshold + adaptive EMA) alerts you when any device consumes abnormal bandwidth.
- **Quick Reboot & Smart Reconnect Tracker:** One-tap router restart with live reconnect countdown and automatic notification when the router is back online.
- **Smart Schedules:** Wi-Fi Sleep Schedule (native router sync or local alarm), Device Bedtime Pause, and Scheduled Weekly Auto-Reboot.

### Multi-Access Point & Mesh Management
- **Auto Multi-AP Discovery & Independent Encrypted Login:** Automatically detects secondary Access Points, Repeaters, and Mesh nodes. Prompts for and saves independent encrypted credentials per AP (with a one-tap option to share main router credentials for Mesh setups), enabling per-AP reboot and control.
- **Smart Placement Advisor & Live Placement Radar:** Evaluates backhaul signal strength (`-55` to `-67 dBm` Sweet Spot), flags APs placed too far from the main router with clear recommendations (move closer, separate Wi-Fi channels, or wire Ethernet backhaul), and includes an interactive walk-test **Placement Radar**.

### Smart Network Modes & Family Protection
- **4 Smart Network Modes (`Game`, `Streaming`, `Downloading`, `Browsing`):**
  - **Game Mode:** Auto-detects consoles (**PS5/PS4, Xbox, Nintendo Switch, Steam Deck**) for lowest ping, QoS priority, and live Ping/Jitter/Loss HUD.
  - **Streaming Mode:** Auto-detects Smart TVs & streaming boxes for smooth 4K/IPTV playback.
  - **Downloading Mode:** Maximizes throughput for heavy downloads with **Auto-Exit** once the download finishes.
  - **Browsing Mode:** Fair-share balanced bandwidth for video calls, remote work, and fast DNS.
- **1-Tap Adult Content Blocker (Family Shield):** Instantly block adult sites and enforce SafeSearch across all home devices using trusted zero-account Family DNS providers (**AdGuard Family `94.140.14.15`**, **Cloudflare Family `1.1.1.3`**, **CleanBrowsing Family**, or **OpenDNS FamilyShield**).
- **Parental Device Groups:** Group kids' devices to pause/resume or schedule internet access together in one tap.
- **Timed Guest Wi-Fi & Instant QR Code:** Launch Guest Wi-Fi for a fixed timer (30m / 1h / 2h / 4h) with client isolation, instant offline QR code sharing, automatic shutoff, and `+30m Extend` notification action.

### Auditing, Diagnostics & Smart Home
- **Router Security & Performance Auditor (Health Score 0–100):** Audits Wi-Fi encryption, WPS, default credentials, UPnP, open gateway ports, 2.4 GHz channel congestion graph, DNS benchmarks, and VDSL line health (`SNR` / `Attenuation` / `CRC`).
- **Smart Quota Hub & Live WE (`my.te.eg`) ISP Sync *(Live-Verified)*:** Dedicated Calm Bento **Quota Hub** with Hero Ring, **7-Day Daily Burn Chart**, exhaustion forecasting, **14% VAT Renewal Readiness** & 48h recharge reminders, **WE Ardy** landline bill check, **1-Tap Quota Saver Mode**, **WE Plan Speed vs Line Health** auditing, upgraded **Home Screen Widget**, and quiet 6-hour session-only background sync — all over direct HTTPS with human-entered CAPTCHA & Android Keystore encryption, plus offline Router WAN fallback. See the [Monthly Plan & ISP Sync Wiki](docs/wiki/Monthly-Plan-and-ISP-Sync.md).
- **Pro Offline Network Toolkit:** Wake-on-LAN (WoL), Ping & Jitter diagnostics, and TCP Port Scanner.
- **100% Offline Alexa & Google Home Support:** Local **Google Assistant App Actions** (`shortcuts.xml`) + embedded **Alexa Local Smart Bridge** (SSDP/UPnP Hue v1 emulator) supporting the main router, every Access Point, Guest Wi-Fi, Family Shield, and all 4 Smart Modes without any cloud server.
- **Opt-In Remote Access (From Work / 4G-5G):** Disabled by default for strict offline privacy; optionally switch automatically between Local LAN and Remote control via **WireGuard/Tailscale VPN**, **HTTPS-only DDNS**, or **Home Hub Relay**.
- **Security Timeline, Encrypted Backup/Restore & 2027 Widgets:** Chronological event log, password-protected `AES-256-GCM` config export/import, **Jetpack Glance Bento Home Screen Widget**, and **Quick Settings Tiles** (`Game Mode`, `Guest Wi-Fi`, `Reboot Router`).
- **Bilingual & Dual Theme:** Full **English (LTR)** and **Arabic (RTL)** in-app localization + **Light (Porcelain)**, **True OLED Dark**, and **System** themes.

---

## Supported Routers

Compatibility below is audited directly against the app's driver code in [`app/src/main/java/com/routercontrol/app/data/drivers/`](app/src/main/java/com/routercontrol/app/data/drivers/) so only **genuinely hardware-verified** models are marked as 100% confirmed.

### ✅ Hardware-Verified (Tested on Real Hardware)

| Brand / Model | Firmware / Access | Verified Native Controls | Not Supported Natively (WebView / N/A) |
| :--- | :--- | :--- | :--- |
| **WE / Huawei EchoLife HG8145V5** | `TEDATA2` GPON Fiber ONT (`https://192.168.100.1`) | • Login (`GetRandCount.asp` + `login.cgi`)<br>• Connected Devices (Wi-Fi/LAN, DHCP aliases, RSSI, Guest client tag)<br>• Device Block / Unblock (Wi-Fi `wlanmacfilter.asp` + LAN `macfilter.asp`, Blacklist-only guard & read-back)<br>• Reboot (`ResetBoard` with connection-drop detection & reconnect tracker)<br>• Guest Wi-Fi ON/OFF (hidden-slot removal + `0xf7603001` guard), live status sync (`WlanBasic.asp?2G` + `wlan_list.asp` + `WlanGuestWifi.asp`), Client Isolation, complex WPA2 password, QR & Hybrid Relay Hub sync<br>• Traffic byte counters (`ethinfo.asp` / `wlaninfo.asp`) for Monthly Quota sync | • Main Wi-Fi toggle<br>• WPS toggle<br>• 2.4 GHz channel change<br>• Real router QoS (`hasRealQos = false`)<br>• Guest speed cap / auto-off timer (removed from ONT flow for reliability)<br>• *Family DNS (`dhcp2.asp`) is implemented in code but not yet hardware-verified in docs* |

### 🟡 Implemented by Protocol (Awaiting Real-Hardware Verification)

These drivers have real HTTP/REST/RPC code (and parser unit tests where noted), **but no real-hardware test results are recorded in this repo yet** — compatibility depends on your exact firmware version:

| Driver / Platform | Targeted Models / Protocol | Implemented Calls | Important Caveats (From Code) |
| :--- | :--- | :--- | :--- |
| **WE / Huawei ONT family** (`WeHuaweiDriver`) | **EG8145V5**, **HG8245H**, **HG8245Q2**, **HG8145X6**, **EG8245H5**, **DN8245V-56** (same GPON ONT CGI/ASP protocol as `HG8145V5`) | Same ONT implementation as `HG8145V5` above | Same ONT limitations; not individually tested on each model yet |
| **WE / Huawei VDSL JSON** (`WeHuaweiDriver`) | **HG630 V2**, **HG633**, **DG8045**, **DN8245V** (`/api/system/user_login`, `/api/ntwk/*`, `/api/service/reboot.cgi`) | Login, Devices, MAC/Time Filter Block/Unblock, Reboot, WAN stats, VDSL SNR (`dslinfo`), Main Wi-Fi, Guest Wi-Fi, WPS, 2.4 GHz Channel, Family DNS | Parser unit-tested only. `applySmartModeQos()` is a local no-op (`hasRealQos = false`). Live Guest Wi-Fi status query (`getGuestWifiStatus()`) only works on ONT firmware, not VDSL JSON |
| **WE / ZTE** (`WeZteDriver`) | **ZXHN H168N (V3.5)**, **H188A**, **H288A** (ZTE Lua XML API: `?_type=loginData` / `menuData&_tag=*_lua.lua`). Probe also matches `H168N V3.1`, `H108N`, `H3600`, `F660`, `F670` | Login, Devices, MAC Filter Block/Unblock, Reboot, WAN stats, Main Wi-Fi, Guest Wi-Fi, WPS, 2.4 GHz Channel, Family DNS | Parser unit-tested only. Only the **Lua** XML API is implemented — older `.gch` firmware (such as `H108N` and some `H168N V3.1` builds) may not work natively. `applySmartModeQos()` is a no-op (`hasRealQos = false`). No per-device speed or live Guest status query |
| **TP-Link / Mercusys** (`TpLinkDriver`) | **Archer / WR / Deco / Mercusys** (unencrypted JSON `/stok=<token>/ds` API only) | Login, Devices, Block/Unblock (`set_block_flag`), Reboot, Main Wi-Fi, Guest Wi-Fi (with speed limit fields), WPS, 2.4 GHz Channel, QoS (`qos.set_priority`) | Parser unit-tested only. **Does not support** TP-Link models using RSA/AES-encrypted login or newer proprietary APIs (many newer Archer/Deco/Mercusys units). No native DNS (`canSetDns = false`), no live Guest status query, and `getBandwidthStats()` only measures ping (no WAN byte counters) |
| **OpenWrt** (`OpenWrtDriver`) | **Any OpenWrt router** with `luci-mod-rpc` (`/cgi-bin/luci/rpc`) | Login, DHCP Leases, Firewall MAC Block/Unblock (`uci`), Reboot, WAN stats (`/proc/net/dev`), Main Wi-Fi (`wifi up/down`), Guest Wi-Fi, WPS, 2.4 GHz Channel, Family DNS (`dnsmasq` + `conntrack` flush) | DHCP parser unit-tested only. Requires `luci-mod-rpc` (not installed by default on stock OpenWrt). `applySmartModeQos()` is a no-op (`hasRealQos = false`). No live Guest status query |
| **MikroTik** (`MikroTikDriver`) | **Any MikroTik router** running **RouterOS v7** with REST API (`/rest/*`) | Login, DHCP Leases, Firewall Drop Block/Unblock, Reboot, WAN stats (`/rest/interface`), Guest Simple Queue (`RouterControl-Guest`), DNS (`/rest/ip/dns/set` + cache flush) | Not hardware-tested and no parser unit test yet. Does **not** control Wi-Fi or Guest SSID natively (`setWifiEnabled()` is a no-op; `canToggleWifi = false`, `canManageGuestWifi = false`). `applySmartModeQos()` is a no-op (`hasRealQos = false`). Requires RouterOS v7 REST enabled (`www` / `www-ssl`) |

### 🌐 Universal Offline Mode (Any Router Worldwide)

| Mode | Supported Models | What Works 100% Without a Native Driver |
| :--- | :--- | :--- |
| **Universal (Generic)** (`GenericRouterDriver`) | **Any router or Access Point** (any brand/model) | Offline LAN discovery (ICMP/ARP/mDNS/NetBIOS/SSDP + 59K IEEE OUI DB), Ping latency, Intruder alerts, Multi-AP Placement Radar, Network Toolkit (WoL/Ping/Port Scan), Manual Family DNS guide, and embedded Router Admin WebView fallback for blocking/reboot/Wi-Fi settings |

> Have a different router model working (or failing) in real life? Open an issue with your model, firmware version, and what worked so we can move verified models up to **Hardware-Verified** — see [Supported Routers Wiki](docs/wiki/Supported-Routers.md) for full technical notes.

---

## Live In-App Updates

Router Control supports **in-place live APK updates** directly from **GitHub Releases** — no manual uninstall/reinstall required, and all saved routers, Access Point credentials, and schedules are preserved:

1. Open **Settings → Live Updates (GitHub Releases)**.
2. Tap **Check for Updates**.
3. The app checks `https://api.github.com/repos/madalee100/RouterControl/releases/latest`, verifies the release **SHA-256 checksum**, downloads the APK, and opens Android's native installer to upgrade in place.

---

## Build From Source

### Prerequisites
- **JDK 17** (Eclipse Temurin recommended)
- **Android SDK API 35** (`platforms;android-35`, `build-tools;35.0.0`)

### Commands
```bash
# Run JVM unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build minified release APK
./gradlew assembleRelease
```

---

## Project Links

- [Project Wiki](https://github.com/madalee100/RouterControl/wiki) — Full user guides, Placement Radar, Smart Modes, Family Shield & Voice setup (auto-synced)
- [CHANGELOG.md](CHANGELOG.md) — Version history and release notes
- [SECURITY.md](SECURITY.md) — Security architecture and vulnerability reporting
- [Releases](https://github.com/madalee100/RouterControl/releases) — Official APK downloads & SHA-256 checksums

---

## License

Copyright © 2026 **MADA**.  
Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE) and [NOTICE](NOTICE) for details.
