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
> **Current Version:** `v1.7.0` (Build `28` • Released `2026-12-28 — Cloud-to-Cloud Smart Home, Dedicated Relay Hub, Redesigned Settings & 2-Tab Network`) • **Android:** `API 26–35` • **Router Drivers:** `6`
>
> **What's New in `v1.7.0`:**
> - **Cloud-to-Cloud Smart Home (`Google Home` & `Amazon Alexa` + Dedicated Relay Hub):**
> - Added unified `SmartHomeProtocol` and `SmartHomeDeviceRole` separating **Controller** (default on primary phone — **zero** background services, WebSockets, or Wi-Fi locks) from **Home Relay Hub (24/7)** (for a dedicated home phone such as a **Redmi Note 7**).
> - Upgraded `cloud-bridge/` to a full **Cloudflare Workers + Durable Objects** bridge (`cloud-bridge/src/worker.js`, `wrangler.toml`) with real OAuth 2.0 (single-use auth codes + SHA-256-hashed refresh tokens), **Google Home `action.devices.types.ROUTER`** (`NetworkControl`, `Reboot` with `ackNeeded` voice confirmation, honest `OFFLINE` reporting), **Amazon Alexa Smart Home Skill v3** (`ROUTER`, `ToggleController`, `ModeController`, `EndpointHealth`, `router-reboot` scene), and a **Multi-Relay Registry**.
> - Added `SmartHomeRelayService` (outbound encrypted WSS, `WifiLock`, heartbeat, exponential backoff, battery & thermal monitoring, strict `CONTROLLER` guard), `MiuiBackgroundHelper` (1-tap Xiaomi/MIUI Autostart, Battery Saver, and Doze exemption checklist), `SmartHomeLinkActivity` (official **Google Home App Flip** SHA-256 verification + **Alexa App-to-App** linking), and `SmartHomeBridgeClient`.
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
- **Monthly Quota Tracker:** Track capped broadband plans (e.g., 140 / 250 / 400 GB), forecast exhaustion date, and alert at 75% and 90%.
- **Pro Offline Network Toolkit:** Wake-on-LAN (WoL), Ping & Jitter diagnostics, and TCP Port Scanner.
- **100% Offline Alexa & Google Home Support:** Local **Google Assistant App Actions** (`shortcuts.xml`) + embedded **Alexa Local Smart Bridge** (SSDP/UPnP Hue v1 emulator) supporting the main router, every Access Point, Guest Wi-Fi, Family Shield, and all 4 Smart Modes without any cloud server.
- **Opt-In Remote Access (From Work / 4G-5G):** Disabled by default for strict offline privacy; optionally switch automatically between Local LAN and Remote control via **WireGuard/Tailscale VPN**, **HTTPS-only DDNS**, or **Home Hub Relay**.
- **Security Timeline, Encrypted Backup/Restore & 2027 Widgets:** Chronological event log, password-protected `AES-256-GCM` config export/import, **Jetpack Glance Bento Home Screen Widget**, and **Quick Settings Tiles** (`Game Mode`, `Guest Wi-Fi`, `Reboot Router`).
- **Bilingual & Dual Theme:** Full **English (LTR)** and **Arabic (RTL)** in-app localization + **Light (Porcelain)**, **True OLED Dark**, and **System** themes.

---

## Supported Routers

| Brand / Platform | Supported Models / Protocol | Native Controls |
| :--- | :--- | :--- |
| **WE / Huawei** | HG630, HG633, DG8045, DN8245V, HG8145V5 | Login, Devices, MAC Block, Reboot, Wi-Fi, Guest Wi-Fi, Family DNS, VDSL SNR |
| **WE / ZTE** | ZXHN H168N (V3.1/V3.5), H188A, H108N | Login, Devices, MAC Block, Reboot, Wi-Fi, Guest Wi-Fi, Family DNS |
| **TP-Link / Mercusys** | Archer / WR / Deco / Mercusys HTTP API | Login, Devices, MAC Block, Reboot, Wi-Fi, Guest Wi-Fi, QoS |
| **OpenWrt** | LuCI JSON-RPC (`/cgi-bin/luci/rpc`) | Full native Devices, Firewall Block, Reboot, Wi-Fi, Guest Wi-Fi, SQM/QoS, DNS |
| **MikroTik** | RouterOS v7 REST API | Full native DHCP Leases, Firewall Block, Reboot, Simple Queue QoS, DNS |
| **Universal (Any Router)** | Offline LAN Scanner (ICMP/ARP/OUI) | Auto device discovery, intruder alerts, AP Radar, Toolkit, Family DNS guide |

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

Copyright © 2026 **Mohamed Mahfouz**.  
Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE) and [NOTICE](NOTICE) for details.
