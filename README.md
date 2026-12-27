<p align="center">
  <img src="assets/brand/logo.png" alt="Router Control Logo" width="140" />
</p>

<h1 align="center">Router Control</h1>

<p align="center">
  <strong>Offline-First Android App for Multi-Vendor Router & Access Point Control</strong><br/>
  تطبيق أندرويد مفتوح المصدر وأوفلاين 100% للتحكم في الراوتر والـ Access Points ومراقبة الشبكة بذكاء
</p>

<p align="center">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPLv3-0066FF.svg" alt="License: GPL v3" /></a>
  <img src="https://img.shields.io/badge/Platform-Android%208.0%2B-18B8FF.svg" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Tech-Kotlin%20%2B%20Jetpack%20Compose-7F52FF.svg" alt="Kotlin + Jetpack Compose" />
  <img src="https://img.shields.io/badge/Privacy-100%25%20Offline%20%7C%20Zero%20Cloud-00E5B0.svg" alt="100% Offline" />
  <img src="https://img.shields.io/badge/Languages-AR%20%7C%20EN-F59E0B.svg" alt="Arabic and English" />
</p>

---

## Overview | نظرة عامة

**Router Control** is a privacy-first, offline-first native Android application built with **Kotlin & Jetpack Compose (2027 Spatial Tactile Glass & Expressive Bento UI)**. All router communication, device discovery, security auditing, speed anomaly detection, and Access Point placement analysis run **100% locally on your phone** with zero cloud tracking, zero ads, and hardware-backed **Android Keystore (AES-256-GCM)** credential encryption.

---

## Key Features | أبرز المميزات (25 ميزة متكاملة)

- **Multi-Vendor Router Drivers + Universal Fallback:** Dedicated drivers for WE Huawei (`HG630/HG633/DG8045/DN8245V`), WE ZTE (`H168N/H188A/H108N`), TP-Link/Mercusys, OpenWrt (LuCI), MikroTik, plus a universal offline LAN Scanner + Smart WebView fallback & offline Demo Mode.
- **Auto Gateway Discovery & Encrypted Multi-Profile Storage:** Automatically detects router Gateway IP (`ConnectivityManager`) and encrypts credentials with Android Keystore AES-256-GCM + optional Biometric Lock.
- **Device Control & Intruder Alerts:** Block/unblock connected devices with one tap, label trusted devices with offline OUI vendor detection, and receive instant high-priority alerts with `[Block]` / `[Trust]` notification actions when an unknown device joins.
- **Abnormal Speed & Bandwidth Anomaly Alerts:** Local real-time monitoring (threshold + adaptive EMA) alerts you when any device consumes unusual bandwidth.
- **Multi-Access Point Discovery, Independent Login & Placement Radar:** Automatically discovers all Access Points / Repeaters / Mesh nodes, prompts and saves independent encrypted credentials per AP, lets you control/reboot each AP, and provides an interactive **Live Placement Radar** (dBm Sweet Spot `-55` to `-67 dBm`) recommending the optimal location.
- **4 Smart Network Modes (`Game`, `Streaming`, `Downloading`, `Browsing`):** Auto-detects consoles (PS5/PS4/Xbox/Switch/Steam Deck) & smart TVs, optimizes QoS/bandwidth priority, monitors live Ping/Jitter/Loss, and auto-restores settings when finished.
- **Timed Guest Wi-Fi & Instant QR Code:** Enable Guest Wi-Fi for a set duration (30m / 1h / 2h / 4h / custom) with instant scannable QR code, client isolation, automatic shutoff, and `+30m Extend` notification action.
- **Router Security & Performance Auditor (Health Score 0–100):** Checks Wi-Fi encryption, WPS, default credentials, UPnP, open gateway ports, 2.4/5GHz channel congestion graph, DNS latency, and VDSL line quality (SNR / Attenuation).
- **Quick Reboot & Smart Schedules:** One-tap reboot with live auto-reconnect tracker, plus Wi-Fi Sleep Schedule, Device Bedtime Pause, and Scheduled Auto-Reboot.
- **Offline Alexa & Google Home Support:** Local-only **Google Assistant App Actions** (`shortcuts.xml`) and an embedded **Alexa Local Smart Bridge** (SSDP/UPnP Hue emulator) supporting the main router, every Access Point, Guest Wi-Fi, and all 4 Smart Modes.
- **Opt-In Remote Control (From Work / 4G-5G):** Disabled by default; optionally switch automatically between Local LAN and Remote access via WireGuard/Tailscale VPN, HTTPS-only DDNS, or Home Hub Relay Mode.
- **Monthly Quota Tracker:** Track home broadband data caps (e.g., 140/250/400 GB), forecast exhaustion date, alert at 75%/90%, and rank top consuming devices.
- **1-Tap Adult Content Blocker (Family Shield) & Parental Groups:** Group kids' devices for one-tap pause/schedules + one-tap Adult Content & SafeSearch blocking across all home devices via AdGuard Family (`94.140.14.15`), Cloudflare Family (`1.1.1.3`), CleanBrowsing Family, or OpenDNS FamilyShield (also controllable via Alexa voice).
- **Pro Offline Network Toolkit:** Wake-on-LAN (WoL), Ping, Traceroute, Port Scanner, and Local Speed Test.
- **Security Timeline & Encrypted Backup/Restore:** Chronological network event log + password-protected AES-256-GCM config backup/restore.
- **2027 Home Screen Widgets & Quick Settings Tiles:** Jetpack Glance Bento widgets + Quick Settings tiles for instant Game Mode, Guest Wi-Fi, or Reboot.
- **Live In-App Updates via GitHub Releases:** Checks `madalee100/RouterControl` releases, verifies `SHA-256`, and installs in-place APK upgrades without uninstalling or losing saved data.
- **Full Arabic (RTL) & English (LTR) + Light / True OLED Dark / System Theme.**

---

## Project Structure | هيكل المشروع

```text
RouterControl/
├── .github/workflows/           # CI & Automated Signed APK Release to GitHub Releases
├── assets/brand/                # Brand assets (logo.png)
├── docs/                        # Architecture & Router Driver guides
├── gradle/                      # Gradle wrapper & Version Catalog (libs.versions.toml)
├── scripts/                     # Build & signing helper scripts
├── app/src/main/
│   ├── java/com/routercontrol/app/
│   │   ├── di/                  # Dependency Injection modules
│   │   ├── core/                # security, network, notifications, updater, smarthome, remote
│   │   ├── data/                # local (Room DB), drivers (7 drivers), repository
│   │   ├── domain/              # audit, mesh, modes, guest, quota, parental, toolkit, backup, monitor, scheduler
│   │   ├── service/             # Foreground Monitor, WorkManager, Quick Settings Tiles
│   │   ├── receiver/            # Boot, Alarm & Notification Quick-Action Receivers
│   │   └── ui/                  # 2027 Compose Theme, Navigation, Widgets & Feature Screens
│   └── res/                     # values (EN), values-ar (AR), mipmaps, xml (FileProvider, shortcuts)
├── LICENSE                      # GNU General Public License v3.0
├── NOTICE                       # Copyright (C) 2026 Mohamed Mahfouz
├── README.md
├── CHANGELOG.md
├── RULES.md
├── AGENTS.md
└── HANDOFF.md
```

---

## Live Updates via GitHub Releases

1. Every official release APK is signed with the same release keystore and published as a GitHub Release on `https://github.com/madalee100/RouterControl/releases` alongside a `.sha256` checksum.
2. Inside the app (**Settings → App Updates**), the app queries `https://api.github.com/repos/madalee100/RouterControl/releases/latest`, verifies the SHA-256 hash, and launches Android's native `PackageInstaller` for a seamless **in-place upgrade** without uninstalling.

---

## Documentation

- [CHANGELOG.md](CHANGELOG.md) — Version history and release notes
- [RULES.md](RULES.md) — Strict engineering, security, privacy, and UI rules
- [AGENTS.md](AGENTS.md) — Architecture map and guide for contributors & AI agents
- [HANDOFF.md](HANDOFF.md) — Operational handoff, signing setup, and release workflow

---

## License & Copyright

Copyright © 2026 **Mohamed Mahfouz**.  
Licensed under the **GNU General Public License v3.0 (GPL-3.0)** — see the [LICENSE](LICENSE) and [NOTICE](NOTICE) files for full details.
