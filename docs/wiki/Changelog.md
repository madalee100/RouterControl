<!-- Auto-synced from CHANGELOG.md -->

# Changelog

All notable changes to **Router Control** will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [2.7.2] - 2027-01-02 — Smart Protection Scoring, Own-AP Channel Exclusion & Home UI Polish

### Fixed & Improved
- **Own Router & Registered AP Exclusion in Channel Scans (`RouterAuditorEngine.kt`, `RouterControlRepository.kt`):**
  - Added `RouterAuditorEngine.isOwnNetworkScan` and `filterExternalWifiScans(...)` to exclude your main router (`BSSID` / `SSID`) and all registered Access Points (even with different SSIDs) from both `runFullAudit()` and `scanWifiChannels()` congestion counts.
- **Security-Focused Protection Score & Consistent Status (`RouterAuditorEngine.kt`, `ProtectionScreen.kt`, `MainActivity.kt`, `strings.xml`):**
  - Optional non-security recommendations (UPnP info, 2.4/5 GHz channel optimization, faster DNS, VDSL line health, ISP plan speed gap, and weekly reboot uptime tip) no longer deduct points from `healthScore`.
  - Protection Hero now enters the red "Needs attention" state only when actual security issues exist, distinguishes optional tips clearly (`calm_prot_no_security_tips_summary`), and renders **all** optimization tips instead of only the first one.
  - Protection header now checks only insecure ports (`21` / `23`) to match `ProtectionScreen`, and uses Android `plurals` for proper singular/plural wording (`1 thing needs review`).
- **Home Bento Cards Polish (`DashboardScreen.kt`):**
  - Balanced `HomeHealthCard` and `HomeDevicesCard` vertically with aligned headers, `50dp` badges, score-reactive health ring colors (`green` / `orange` / `danger`), and a full-width `Full scan` pill.
  - Added an overlapping connected-devices icon strip (`resolveDeviceIcon(dev)`) inside `HomeDevicesCard` ending with a clickable ellipsis (`...`) circle that opens the Devices screen.
- **Premium Quick Actions Bento Dock (`DashboardScreen.kt`):**
  - Redesigned `HomeQuickActionsCard` into a sleek two-row control dock: spacious primary tiles for **Pause**, **Family Shield** (with glowing active icon and live `On/Off` status pill), and **Guest Wi-Fi**, plus horizontal action pills for **Moods** and **Reboot**.

## [2.7.1] - 2027-01-02 — Adaptive Launcher Icon & Notification Icon Polish

### Fixed & Improved
- **Full-Bleed Adaptive & Monochrome Launcher Icons (`ic_launcher_background.xml`, `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `mipmap-anydpi-v26/`):**
  - Added native Android Adaptive Icon support (API 26+) with a full-bleed layered blue gradient background (`#29C5FF` → `#006BFF` → `#0032C8`), eliminating the double white frame on Samsung One UI and modern launchers.
  - Centered the crisp white vector mark cleanly inside the `66dp` safe zone with a subtle drop shadow, plus a monochrome layer for **Android 13+ Material You themed icons**.
  - Regenerated all legacy `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher*.png` assets edge-to-edge without white borders.
- **Notification Icon & Brand Accent (`ic_stat_router_control.xml`, `NotificationHelper.kt`):**
  - Scaled and centered the monochrome small icon (`0.86`) inside the `24×24dp` canvas for balanced status bar and notification badge sizing.
  - Updated `BRAND_NOTIFICATION_COLOR` to `#006BFF` to match the new launcher icon.

## [2.7.0] - 2027-01-02 — Super MR Router, Home Quick Actions, ZTE H188A V6.0, What's New & UI Polish

### Added
- **Super MR Router Game (`RouterRebootScreen.kt`, `MoreScreen.kt`, `MainActivity.kt`):**
  - Replaced the retro runner with an original **Super MR Router** arcade game featuring a matte-white MR Router mascot (glowing LED eyes, dual antennas, hover-jet boots, shield bubble), cyber-calm skyline, and theme-synced fiber-optic track.
  - Added escalating difficulty levels (`Lv.1–12`), `FIREWALL_TOWER`, `DOUBLE_FIREWALL` (Lv.3+), `JAMMER_DRONE` (Lv.2+), `DATA_ORB` combos (`x1–x5`), `SHIELD_ORB`, and a Game Over overlay with **Play Again** and **Share Score**.
  - Added persistent high score, level, and orbs tracking via `MrRouterScoreStore` (`SharedPreferences`), plus a standalone `SuperMrRouterScreen` launched from **Play Super MR Router** in **More**.
- **In-App Update What's New (`CalmComponents.kt`, `DashboardScreen.kt`, `SettingsScreen.kt`):**
  - Added reusable `CalmUpdateWhatsNewBox(releaseNotes)` displaying formatted GitHub release notes inside both the Home update banner and **Settings → Updates**.
  - Shows a compact 4-line preview with a **Show more / Show less** toggle (no nested vertical scrolling).
- **Main Wi-Fi QR Code & Share (`RouterSettingsScreen.kt`, `NetworkScreen.kt`, `MainActivity.kt`):**
  - Added a **Main Wi-Fi QR Code & Share** section matching the Guest Wi-Fi card for the active 2.4 / 5 GHz band, guarded so missing passwords never generate invalid `nopass` QR codes.
- **Router-Gated Renew WAN IP (`RouterSettingsScreen.kt`, `RouterDriver.kt`, `WeZteDriver.kt`):**
  - Added **Renew WAN IP** (`canRenewWanIp`, `isRenewingWanIp`, `onRenewWanIp`), shown **only** when the active router driver declares `capabilities.canRenewWanIp = true`.
- **Home Quick Actions: Pause Sheet & Theme-Adaptive Family Shield (`DashboardScreen.kt`):**
  - Tapping **Pause** now opens a concise `ModalBottomSheet` (styled like Moods) listing **Groups** and **Devices** with direct **Pause / Release** actions.
  - Added a theme-adaptive **Family Shield** toggle button right next to Pause that lights up with dynamic theme tokens (`p.sage` / `p.sageDeep` / `p.green`) when active.

### Changed & Improved
- **Family Protection Locked to Cloudflare Family (`AdultContentShield.kt`, `DomainModels.kt`, `ProtectionScreen.kt`):**
  - Removed the multi-provider picker and locked Family Protection to **Cloudflare Family** (`1.1.1.3` / `1.0.0.3`) for a simpler, faster, zero-choice experience.
- **Protection Cleanup & Smart Status (`ProtectionScreen.kt`):**
  - Removed the **Family Protection** card and **Recent Activity** card from the Protection tab.
  - Fixed false `"Needs attention"` / red failure badges when the security score is high (e.g., 95%): security issues now filter strictly to unresolved `CRITICAL`/`WARNING` items excluding non-security optimization tips (`APPLY_FASTEST_DNS`, `OPTIMIZE_WIFI_CHANNEL`, `OPTIMIZE_WIFI_CHANNEL_5`, `ENABLE_WEEKLY_REBOOT`, `CHECK_VDSL_LINE`). Optional tips appear in a calm blue card below the green Safe card.
- **Access Points & Wi-Fi Coverage (`NetworkScreen.kt`, `AccessPointsScreen.kt`, `MainActivity.kt`):**
  - Excluded the main router from the Access Points count across header subtitles and tabs.
  - Automatically hides the **Access Points** tab when no secondary Access Points are detected (`effectiveTab = GUEST_WIFI`).
  - Removed the **Sweet-spot placement tip** card.
  - Renamed the Wi-Fi Coverage toggle button to **Explore / Hide** and moved **Check this spot** inside the expanded coverage map.
- **More Tab Cleanup (`MoreScreen.kt`):**
  - Removed the duplicate **Toolkit** and **Timeline** tiles row (keeping **Schedules** and **Smart Home** in one balanced row; **All tools** still opens Toolkit).
- **UI Polish & Touch Targets (`DashboardScreen.kt`, `RouterRebootScreen.kt`, `CalmComponents.kt`):**
  - Refined 5-tile Home quick actions sizing for 360dp phones.
  - Renamed Pause sheet bottom button from `"Done"` to `"Manage all devices"` and increased `CompactPauseRow` button height from `36.dp` to `42.dp`.
  - Moved the `Lv.` pill inside the top-left Super MR Router canvas overlay alongside `Best` to de-crowd the header strip.

### Fixed
- **Access Point Rename Persistence (`RouterDaos.kt`, `RouterControlRepository.kt`):**
  - Re-reads latest saved AP rows in `discoverAccessPoints()` before `upsert` so concurrent renames are no longer overwritten with default names.
  - Updated `updateAppearance` to return `Int` with `findByIp` / `findByBssid` fallback.
- **ZTE ZXHN H188A V6.0 Driver Upgrades (`WeZteDriver.kt`, `RouterSettingsAndZteH188aTest.kt`):**
  - Captures rotated `_sessionTOKEN` values from POST responses in `postZteForm`.
  - Upgraded `applyZteForm` to retry `RSA Check` → `plain SHA-256 Check` → `unsigned` with automatic relogin on `SessionTimeout`.
  - Upgraded `sendZteMacFilter` to warm MAC filter views, fetch live XML, and resolve real `_InstID` values via `findZteMacFilterInstId` before deleting/unblocking.
  - Added `buildZteInstanceForm` so `setWpsEnabled`, `setUpnpEnabled`, `setZteWifiChannel`, and `setDnsServers` preserve live `<Instance>` fields.
  - Added `deviceManag_lua.lua` reboot fallback tag and native PPPoE `renewWanIp()` (`IGD.WD1.WCD1.WCPPP1`) based on community documentation (`Ahmedfahmy8308/ZTE`).
  - Added unit test `zteH188aMacFilterInstIdLookupMatchesNormalizedMac` in `RouterSettingsAndZteH188aTest.kt`.

## [2.6.5] - 2026-12-31 — Theme-Adaptive Accent Polish & Compact Home Layout

### Changed & Improved
- **Theme-Adaptive Hero & Status Colors (`Theme2027.kt`, `CalmRedesign.kt`, `DashboardScreen.kt`, `QuotaHubScreen.kt`, `SmartHomeScreen.kt`):**
  - Added `heroRingSafe` and `heroStatusOnline` palette colors derived from the active accent color, so the Home hero ring/glow, status pills and smart home hub follow the selected theme color instead of a fixed mint green.
  - Home router signal color now blends with the active accent, and the quota hub / smart home hub glows use palette colors.
- **Animated Active Navigation Pill (`CalmComponents.kt`):** the floating bottom bar active pill gradient and shadow now animate with theme color changes, with a darker icon tint in dark mode for contrast.
- **Compact Home Cards (`DashboardScreen.kt`):**
  - Side-by-side Status and Health cards now share equal height (`IntrinsicSize.Min`).
  - The remaining GB value and its label in the quota box are stacked and end-aligned for a cleaner fit in English and Arabic.
  - Simplified the Connected Devices card layout and removed unused imports.

## [2.6.4] - 2026-12-31 — ZTE H188A V6.0 Fixes & Clear Failure Reasons

### Fixed
- **Fixed ZTE Wi-Fi Config Read Tag (`WeZteDriver`):** Now reads `wlan_wlansssidconf_lua.lua` (three `s` letters, verified from public ZTE H288A-family captures). The old misspelled tag stays only as a legacy fallback.
  - Fixed the previous misspelled tag, which made every ZTE write fall back to the router WebUI.
  - Added parsing for the verified ZTE response shape: `OBJ_WLANAP_ID` (`DEV.WIFI.AP1`–`AP8`, `ESSID`, `WLANViewName` RD1/RD2), `OBJ_WLANPSK_ID` (`KeyPassphrase`) and `OBJ_WLANSTATUS_ID` (channel / auto). Old format still parses.
  - WAN DNS read now prefers `DNSServers` from `wan_internetstatus_lua.lua?TypeUplink=2&pageType=1`; the DHCP tag stays as fallback.
  - Reboot now uses the RSA-2048 `Check` header flow with `IF_ACTION=Restart` on `devmgr_restartmgr_lua.lua`.

### Added & Improved
- **Visible Failure Reasons (`WeZteDriver`, `RouterSettingsAndZteH188aTest`):**
  - Every ZTE write now reports the exact reason when it fails: tag name, HTTP code, `IF_ERRORSTR` and `IF_ERRORID` (for example `tag=..., HTTP 200, IF_ERRORSTR=SessionTimeout`). The message appears in the in-app banner and WebView hint.
  - Writes are now accepted only when the router returns `IF_ERRORSTR` = `SUCC` / `SUCCESS` / `OK`; a missing status counts as a failure.
  - SSID Apply and guest Wi-Fi writes now send the full captured form field set, with one token refresh and retry after `SessionTimeout`.
  - Unconfirmed write tags (channel, WPS, UPnP, DNS write, MAC filter, legacy guest) are still tried, but report their reason instead of failing silently.
  - Changes are limited to the ZTE driver; no other router driver was touched.

### Notes
- Write tags come from public ZTE H288A-family captures. They are not yet verified on real H188A V6.0 hardware.

## [2.6.3] - 2026-12-31 — Calm Home UI Redesign (Jetpack Compose)

### Added
- **Shared Redesign Primitives (`CalmRedesign.kt`):** Added `CalmStatusPill`, `CalmTabHero` (3D matte-white hero with luminous ring/bloom, loading sweep, RTL-aware mirroring for left-facing assets, red failure/down state), `CalmHeroStage`, `CalmFailureBadge` and `CalmEmptyCard` plus `ltrIsolate` BiDi helper.
- **Home (`DashboardScreen`):** Rebuilt per the Calm Home mockup — glass router hero with 320 GB / 68% quota box (derived from consumed ÷ cap), offline red ring/LED/arcs, side-by-side health + devices cards, unified speed bar with inline animated test button/counters/dual arrows/ping, 4 quick actions (Pause, Guest Wi-Fi, Moods bottom sheet, Reboot), and retained update/auth/reboot banners.
- **Devices (`DevicesScreen`):** Hero with mirrored 3D devices asset + online/saved counts, offline red state with rescan empty card, single new-device review card, search with clear + horizontally scrollable filter chips, no-results (with query + clear search) and reset-filter empty cards, expanded device cards retaining trust/pause/edit/WoL/groups actions.
- **Network (`NetworkScreen`, `GuestWifiScreen`, `AccessPointsScreen`, `RouterSettingsScreen`):** Glass 3-segment switcher with count badges; Guest tab hero/credentials/QR/connected guests plus expired (red ring + reactivate CTA) and off states; Access Points hero, 3-stat strip, signal-bar AP rows with placement tags + tip card; Router Settings Best DNS card, 13-bar 2.4/5 GHz spectrum card with suggested/ideal channel picks, main Wi-Fi credentials card + editor, and admin page button. All existing callbacks and dialogs preserved.
- **Protection (`ProtectionScreen`):** Needs-attention hero with red ring + X badge, 3-check strip, single issue card with fix actions, Family Shield card (provider dialog, blocked-today count, history link), and activity card with timeline/synthetic scan fallback.
- **More (`MoreScreen`):** Quota hero (remaining GB, progress bar, renewal/daily avg note, ISP sync action), 2×2 quick tools, 3 settings rows with version tag/footer, retaining quota/WE ISP sheets.
- **Bilingual Strings (EN/AR):** Added all `calm_home_*`, `calm_dev_*`, `calm_net_*`, `calm_prot_*`, `calm_more_*` resources to both `values/strings.xml` and `values-ar/strings.xml`.

### Fixed
- Removed ellipsis/single-line clipping from shared `CalmPill`, `CalmSoftButton`, `CalmChip` and `CalmLtrText`, and from redesigned screens so Arabic/English text wraps and remains visible; wrapped Latin/IP/SSID/band tokens in BiDi isolates and added tabular numerals.
- Kept floating glass navigation bar without black outlines (24dp radius, 16dp active highlight, 48dp touch targets, RTL-safe).
- Restored consistent quota math (`round(consumed / cap * 100)`), device counts, and 48dp minimum touch targets across redesigned tabs.

## [2.6.2] - 2026-12-31 — Fix False UPnP Warning, Risky Port Check & Dual-Band (2.4 + 5 GHz) Protection

### Fixed
- **False "UPnP Is Active" Recommendation (`DomainModels`, `RouterAuditorEngine`, `WeZteDriver`):**
  - Changed `RouterConfigSnapshot.upnpEnabled` from defaulting to `true` to nullable `Boolean? = null` (unknown) so routers whose UPnP state isn't reported are never falsely flagged with `UPnP Is Active` / `-5` score penalty.
  - Added affirmative unicast SSDP IGD (`InternetGatewayDevice:1`) probing in `RouterAuditorEngine.runFullAudit()` only when UPnP status is unknown, and emit a `PASS` check (`UPnP Is Disabled`) when a router reports UPnP off.
  - Added strict ZTE Lua XML UPnP read/write helpers (`parseZteUpnpEnabled`, `ZTE_UPNP_ENDPOINTS`, `setUpnpEnabled`) in `WeZteDriver` requiring explicit `<IF_ERRORSTR>SUCC</IF_ERRORSTR>` and read-back verification before confirming writes.
- **False "No risky open ports: Review" Status (`ProtectionScreen`):**
  - Updated the hero check to test only insecure ports (`21`, `23`) matching `RouterAuditorEngine` instead of treating standard DNS/HTTP/HTTPS ports (`53`, `80`, `443`) as risky.
- **Fake Channel Congestion Fallback (`RouterControlRepository`):**
  - Removed the hardcoded mock congestion map (`1:2, 6:6, 11:1`) in `runFullAudit()` when Wi-Fi scan results are empty so Protection never fabricates crowded channel warnings.

### Added & Improved
- **Full Dual-Band 2.4 GHz & 5 GHz Protection & Audit (`RouterAuditorEngine`, `WeZteDriver`, `RouterControlRepository`, `AuditAndToolsScreen`, `BentoComponents`, EN/AR):**
  - Extended `RouterConfigSnapshot` with `wifiEncryption5` and `wpsEnabled5`, and `AuditReport` with `recommendedChannel5` and `channelCongestion5`, plus new `AuditFixType.OPTIMIZE_WIFI_CHANNEL_5`.
  - Audited 5 GHz Wi-Fi encryption, WPS, and non-DFS 5 GHz channel congestion (`36–48`, `149–165`) alongside 2.4 GHz with 1-click fix support (`setWifiChannel5`).
  - Synced live connected 5 GHz channel inside `refreshAll()`, mirrored 5 GHz scans into `_auditReport`, and parsed independent 2.4 GHz (`AP1`) and 5 GHz (`AP5`) encryption labels in `WeZteDriver.getRouterConfig()`.
  - Extracted shared `Channel5GhzBarChart` into `BentoComponents.kt` and added the 5 GHz congestion chart, dual-band best-channel pill, and dual-band encryption readout to `AuditAndToolsScreen`.
  - Added unit tests in `RouterSettingsAndZteH188aTest` covering unknown/off/on UPnP scoring, 5 GHz encryption/WPS/channel rules, and strict ZTE UPnP & dual-band encryption parsers.

## [2.6.1] - 2026-12-31 — Huawei ONT (HG8145V5 / DN8245V-56) Native DNS Fix

### Fixed
- **Huawei EchoLife ONT Native DNS (`WeHuaweiDriver`, `RouterControlRepository`, `RouterSettingsAndZteH188aTest`):**
  - Fixed `setOntDnsServers()` falling back to the router WebView (`Change Router DNS`) on WE / Huawei **HG8145V5 (`TEDATA2`)** and **DN8245V-56** firmware: previously it sent `x.DNSServers` (the slave DHCP pool property) and skipped `X_HW_DNSList` whenever the literal name wasn't in the HTML. It now sends the exact `dhcp2.asp` main DHCP DNS call first: `POST /html/bbsp/dhcpservercfg/set.cgi?z=InternetGatewayDevice.LANDevice.1.LANHostConfigManagement&RequestFile=html/bbsp/dhcpservercfg/dhcp2.asp` with `z.X_HW_DNSList=<primary>,<secondary>` (plus root/alias fallbacks).
  - Enabled automatic `HTTP 403` re-authentication on both subdirectory and root ONT CGI writes inside `postDnsCgi()`, and retried DNS read-back verification.
  - Upgraded `parseHuaweiOntDhcpDns()` to parse the real `dhcpmainst(...)` JS constructor's `MainDNS` column (handling `\x2e` / `\x2c` hex-escaped IPs) so both current DNS display and post-write verification read the true value from `dhcp2.asp`.
  - Added subdirectory `html/amp/wlanbasic/set.cgi` fallback to `setOntMainWifiCredentials()` to improve 2.4/5 GHz Wi-Fi updates on WE Egypt Huawei ONTs.
  - Surfaced concise CGI diagnostic codes (`[d1=...]`) in the WebView fallback hint if a router firmware ever rejects a DNS change.

## [2.6.0] - 2026-12-30 — Router Settings Tab (Global DNS, 2.4/5 GHz Channels & Wi-Fi) & ZTE ZXHN H188A V6.0 Support

### Added & Improved
- **New `Router settings` Tab in Network (`NetworkScreen`, `RouterSettingsScreen`, `MainActivity`, EN/AR):**
  - Expanded the Network frosted-glass segmented capsule switcher from 2 tabs to **3 tabs** (`Guest Wi-Fi` • `Access points` • `Router settings`) with responsive icon-above-label layout so all 3 tabs fit cleanly with zero truncation in English and Arabic RTL.
  - **Global DNS Catalog & Live Best-DNS Finder (`RouterAuditorEngine`, `RouterControlRepository`):** Added 11 curated global DNS providers (Cloudflare, Google, Quad9, OpenDNS, Control D, NextDNS, AdGuard Ad-Block, Cloudflare Security, Cloudflare Family Safe, AdGuard Family Safe, CleanBrowsing Family) with category filter chips (`All`, `Speed`, `Ad-Block`, `Family`, `Security`), custom IPv4 Primary/Secondary inputs, strict IPv4 validation, and a **Find best DNS for my router** button that runs live parallel RFC 1035 UDP:53 benchmarks and highlights the fastest server for 1-tap apply.
  - **2.4 GHz & 5 GHz Wi-Fi Channel Optimizer (`RouterAuditorEngine`, `RouterDriver`, drivers):** Added **Find best channels** assist scanning real nearby 2.4 GHz (`1–13`, non-overlapping `1/6/11` scoring) and 5 GHz (`36–48`, `149–165` non-DFS) networks with animated congestion bar charts, `Auto` (`0`) support, and native `setWifiChannel5` across `WeHuaweiDriver`, `WeZteDriver`, `OpenWrtDriver`, and `TpLinkDriver` (with safe WebView fallback on unsupported firmwares).
  - **Main 2.4 GHz & 5 GHz Wi-Fi Name & Password Editor (`RouterDriver`, `RouterSettingsScreen`, drivers):** Added native `getMainWifiSettings` and `setMainWifiCredentials` across `WeHuaweiDriver` (ONT 5-node `set.cgi` + VDSL JSON), `WeZteDriver`, `OpenWrtDriver`, and `TpLinkDriver`, complete with strong password generator, copy/show toggle, router-safe ASCII validation, reconnect confirmation dialog, and WebView fallback.
- **Full ZTE ZXHN H188A V6.0 (`V6.0.10P2_TE` / `V6.0.10P3N3_TE`) Lua XML Driver Upgrade (`WeZteDriver`, `DomainModels`, `RouterSettingsAndZteH188aTest`):**
  - Implemented 2-step authenticated ZTE Lua login (`GET login_entry` → `sess_token` + `login_token` → SHA-256 → `POST login_entry` with `_sessionTOKEN`), lockout seconds reporting, `login_need_refresh` reload, and `\xNN` hex-unescaped `_sessionTmpToken` parsing.
  - Updated connected device discovery to use real H188A/H288A/H168A endpoints (`accessdev_ssiddev_lua.lua`, `accessdev_landevs_lua.lua`, `localnet_lan_dhcps_lua.lua` with legacy fallbacks) and `localNetStatus` view warm-up with strict XML `<IF_ERRORSTR>SessionTimeout</IF_ERRORSTR>` handling.
  - Added signed reboot (`devmgr_restartmgr_lua.lua` with `Check` header using RSA-2048 PKCS#1 v1.5 and plain SHA-256 / legacy fallbacks + connection-drop detection).
  - Added real **VDSL2 line health parsing** (`dsl_interface_status_lua.lua` → SNR, attenuation, max/actual rate, CRC errors), CPU/RAM/uptime parsing (`devmgr_statusmgr_lua.lua`), dual-band Wi-Fi read/write & channel switching (`wlan_wlanbasicadconf_lua.lua` / `wlan_wlanssidconf_lua.lua`), MAC filter fallback (`fw_macfilter_lua.lua`), and DHCP DNS read/write.
  - Added unit tests in `RouterSettingsAndZteH188aTest` covering DNS catalog validation, 2.4/5 GHz channel recommenders, Wi-Fi SSID/password rules, Huawei ONT 5 GHz channel parsing, and ZTE H188A V6.0 login/token/XML/DSL/RSA-Check helpers.
  - *Protocol note:* ZTE Lua XML endpoint mappings & signed `Check`-header flow adapted from GPL-3.0 reference [`juacas/zte_tracker`](https://github.com/juacas/zte_tracker); strictly uses user-entered admin credentials (never uses unauthenticated bypasses).

## [2.5.0] - 2026-12-30 — Full-App Glass Bento Redesign & Studio 3D Hardware Suite

### Added & Improved
- **Unified Frosted-Glass Bento System Across All Screens (`CalmComponents`, `MainActivity`):**
  - Upgraded `CalmCard` and `CalmIconButton` globally to the themed translucent frosted-glass Bento aesthetic with specular borders in Dark Mode and high-contrast soft frosted glass in Light Mode — seamlessly unifying every screen, sub-screen, and sheet across all 8 accent presets and custom wheel colors.
  - Added reusable `Bento3DVisualStage` and `BentoHero3DCard` featuring protruding matte-white 3D hardware models, breathing core neon rings, staggered expanding ripple waves, and optional live radar scan sweeps.
  - Added matching tab title icons in `CalmTopBar` across all 5 main tabs (`Home`, `Devices`, `Network`, `Protection`, `More`).
- **7 New Studio Matte-White 3D Transparent WebP Assets (~93 KB Total):**
  - **Devices (`DevicesScreen`, `img_hero_devices_3d.webp`):** Protruding 3D Laptop + Smartphone hero stage with live status/scanning radar rings and interactive Online / Paused / New stat strip.
  - **Network — Guest Wi-Fi & Access Points (`NetworkScreen`, `SecondaryFeatureSheets`, `AccessPointsScreen`):** Frosted-glass 2-tab capsule switcher, protruding **3D Guest Pass** (`img_hero_guest_3d.webp`) with live active/inactive rings, and protruding **3D Mesh Node** (`img_hero_mesh_3d.webp`) with glowing front LED slit.
  - **Protection & Audit (`ProtectionScreen`, `AuditAndToolsScreen`, `img_hero_shield_3d.webp`):** Protruding **3D Security Shield** with a live animated glowing checkmark/alert emblem drawn inside the shield, pulsing status rings, and integrated frosted security checks.
  - **More & Quota Hub (`MoreScreen`, `QuotaHubScreen`, `img_hero_quota_3d.webp`):** Protruding **3D Data Core** with live quota-reactive rings (Emerald → Amber → Coral) and glowing progress bar.
  - **Smart Home, Schedules, Reboot, Onboarding & Android Widget (`SmartHomeScreen`, `SchedulesScreen`, `RouterRebootScreen`, `OnboardingScreen`, `RouterGlanceWidget`):** Added protruding **3D Smart Home Hub** (`img_hero_smarthome_3d.webp`), **3D Bedtime Clock** (`img_hero_schedule_3d.webp`), live **3D Router / Mesh Node** reboot tracker (auto-switching when rebooting an AP), flagship **3D Router** onboarding welcome stage, and the **3D Router** inside the Android Home Screen Glance Widget.
- **App-Wide Zero-Truncation Sweep (`CalmSoftButton`, `DevicesScreen`, `MoreScreen`, `SettingsScreen`, `AccessPointsScreen`, `QuotaHubScreen`, `PlaceSheets`, `NetworkScreen`):**
  - Replaced rigid single-line text limits with responsive 2-line wrapping and tuned spacing across buttons, device titles, AP cards, settings rows, quota tiles, and multi-place prompts in both English and Arabic RTL.

## [2.4.1] - 2026-12-30 — Animated Pulsing 3D Router Rings & Zero-Truncation Bento Cards

### Added & Improved
- **Live Animated Neon Rings Under 3D Router (`DashboardScreen`):**
  - Added a smooth breathing core neon ring (`FastOutSlowInEasing`, growing and shrinking softly) plus two staggered expanding ripple rings radiating beneath the 3D router, synced with a gently pulsing front LED and signal glow.
  - Refined the front LED pill and offline disconnect slash for sharper hardware fidelity.
- **Zero-Truncation Layout Polish Across All Home Bento Cards (`DashboardScreen`):**
  - Moved the quota percentage (`48%`) onto the status badge row and freed full width on the plan pill (`maxLines = 2`) so long plan names like `Super speed 3-(400GB)` never truncate.
  - Adjusted the Status / Health row to a `65% / 35%` split with compact icon sizing and `maxLines = 3` so `We cannot reach the router right now` displays in full on narrow screens.
  - Rebalanced the split Devices + Run Speed Test bar (`1.08 / 0.92` weights, sleeker circular icons, `maxLines = 2` safety) so `0 devices connected`, `All devices reviewed`, and `Run Speed Test` never clip in English or Arabic RTL.

## [2.4.0] - 2026-12-30 — Modular Glass Bento Home & Live 3D Router with Dynamic Signal

### Added & Improved
- **Modular 3D Hero Router Card (`DashboardScreen`, `img_hero_router_3d.webp`):**
  - Replaced the monolithic Home hero card with a sleek 4-part glass Bento deck featuring a protruding **3D matte-white dual-antenna router** resting on a glowing neon ring.
  - Added a **status-reactive Canvas signal, front LED, and neon base ring** that smoothly morph colors across all live states: **Emerald Mint** (Local Wi-Fi connected), **Sky Cyan** (Remote Cloud Bridge), **Warm Amber** (attention needed), **Animated Scanning Wave** (router rebooting), and **Coral-Red with disconnect slash** (Offline).
  - Kept Monthly Quota (plan pill, percentage, animated progress bar, remaining GB, renewal countdown, and consumed/cap GB) plus the router model cleanly organized, with 1-tap router navigation and zero idle GPU drain.
- **Refined Glass Bento Deck (`DashboardScreen`):**
  - Split **Network Status** (61%) and **Network Health Score Ring** (39%) into side-by-side glass cards with the health label neatly beneath the ring to prevent English and Arabic RTL truncation.
  - Upgraded **Download / Upload / Ping** into a unified 3-column frosted glass bar with circular icon badges and hairline dividers.
  - Combined **Connected Devices** (with pulsing amber alert for unreviewed devices or emerald badge when all devices are reviewed) and **Run Speed Test** (with inline spinner and smooth progress bar) into a split glass action bar, keeping **Moods** visible above the bottom navigation bar.
- **Full Theme, Light/Dark & Header Polish (`MainActivity`, `CalmComponents`):**
  - Added a zero-animation-cost themed **Ambient Aura Backdrop** (`CalmAmbientAuraBackdrop`) and Home header icon (`Lucide.House`) while preserving full adaptation across all 8 accent presets, custom color wheel selections, Light/Dark modes, and Arabic RTL mirroring.

## [2.3.0] - 2026-12-30 — New Home Page Experience: Hero Quota & Devices, Inline Tactile Moods, Set Limit Speed & Global Haptics

### Added & Improved
- **Hero Command Card Redesign (`DashboardScreen`):**
  - Moved the **Monthly Quota Tracker** inside the Hero card as the very first frosted-glass module, showing plan name, remaining GB, renewal countdown, percentage, and an animated semantic progress bar (mint → amber → coral).
  - Integrated the **Connected Devices** counter into the Hero card as an interactive frosted-glass strip with online/trusted counts and a pulsing badge for newly detected devices, removing redundant standalone rows from the Home scroll.
- **Inline Tactile Moods Switcher (`DashboardScreen`, `MoodsScreen`):**
  - Tapping **Moods** on Home now smoothly expands a tactile 5-mood grid directly in place with spring physics, animated icon/color morphing, instant mode switching without leaving Home, and inline console picking for Game Mode.
- **Set Limit Speed on Home with Cached Auto-Check (`DashboardScreen`, `RouterControlRepository`, `DomainModels`, `MoodsScreen`):**
  - Softly extracted Router QoS out of Moods onto the Home Page and renamed it to **Set Limit Speed** (Arabic: **تحديد سرعة الإنترنت**).
  - Automatically runs a one-time read-only capability check by default and persists definitive router verdicts (`CachedQosCapability`) per profile/model in DataStore — unsupported routers immediately show **Unsupported via router** without re-probing every launch, while transient network/auth errors are never cached as unsupported.
  - Supported routers get instant inline ON/OFF toggling (`CalmSwitch`) plus expandable speed cap (`2/5/8/12 Mbps`), timer, auto-rollback, excluded devices, and manual re-check controls right on Home.
- **Global Tactile Vibration / Haptic Feedback (`CalmHaptics`, `CalmSwitch`, `CalmComponents`, `PreferencesSheet`, all screens):**
  - Added semantic haptic engine (`TOGGLE_ON` / `TOGGLE_OFF` / `CONFIRM` / `REJECT` / `CLOCK_TICK` / `CONTEXT_CLICK`) with a crisp `VibrationEffect` fallback and TalkBack awareness.
  - Upgraded switches, chips, buttons, nav bar, and inline Home cards across the app to tactile haptics, with a **Tactile Vibration** preference toggle in `PreferencesBottomSheet`.

## [2.2.1] - 2026-12-29 — RE200 Login Fix, Coverage Map Radar Layout, Huawei HG8145V5 Native DNS & Real UDP DNS Benchmark

### Fixed
- **TP-Link `RE200` Login Rejection Regression (`TpLinkDriver`, `TpLinkDriverTest`):**
  - Replaced fragile substring short-circuiting (`message.contains("MER")`) with explicit `MerLoginOutcome.isConfirmedMerDevice` verification.
  - Tightened `MerAuthChallenge.isConfirmedMer` and `isMerStatusOk` so non-MER HTTP 200 HTML / 403 error responses from **RE200** cleanly fall through to **LuCI** (without sending a wasted `code=7&asyn=0` request), while confirmed **RE315** MER/GDPR rejections and `00001` lockouts still stop immediately to protect against the 2-hour lockout.
- **Wi-Fi Coverage Map Radar & AP Labels (`AccessPointsScreen`):**
  - Centered the main **Router** icon and every Access Point icon strictly on their dashed-line endpoints using `absoluteOffset` (aligned in both LTR and Arabic RTL).
  - Placed AP label pills radially outward (above upper nodes, below lower nodes) so names never cover the center Router or collide with each other.
  - Added `compactMapLabel` (`Access Point Corridor` → `Corridor`, `TP-Link (192.168.100.12)` → `TP-Link .12`) and replaced redundant inline tier text with a compact colored status dot.
- **Huawei EchoLife `HG8145V5` Native DNS (`WeHuaweiDriver`, `RouterControlRepository`, `RouterControlEnginesTest`):**
  - Upgraded `setOntDnsServers` to use `fetchOntPageAuthenticated` (`dhcp2.asp` / `dhcp.asp`), one-time `hwonttoken` reuse, root `/set.cgi` (`useRootCgi = true`) with 403 re-authentication, alternate parameter/path fallbacks (`x.DNSServers`, `y.DNSServers`, subdir CGI, `X_HW_DNSList`, `X_HW_DHCPPool.1`), read-back verification, and diagnostic banner reporting on fallback.
  - Added `parseHuaweiOntDhcpDns` and populated `currentDnsPrimary` / `currentDnsSecondary` inside `fetchOntRouterConfig`.

### Added & Improved
- **Real Live UDP DNS Benchmark Before Switching (`RouterAuditorEngine`, `RouterControlRepository`, `AuditAndToolsScreen`, EN/AR strings):**
  - Replaced the single TCP:53 handshake (and fake `45 ms` timeout value) with parallel **3-sample RFC 1035 UDP:53** queries (median RTT, `txId`/`QR=1`/`RCODE=0` validation, TCP:53 fallback, `-1` for unreachable).
  - Added **Quad9 (`9.9.9.9`)**, **OpenDNS (`208.67.222.222`)**, and **Current DNS** comparison; `pickFastestStandardDns` avoids auto-switching to `Family Safe` / `Ad-Block` profiles or slower DNS servers.
  - `APPLY_FASTEST_DNS` now always runs a fresh live benchmark before updating the router and reports the winning server and latency.
  - Added bilingual **Fastest / الأسرع** and **Unreachable / غير متاح** badges with speed-colored latency pills.

## [2.2.0] - 2026-12-29 — Firmware-Safe Smart Moods & QoS Engine, Live Ping/Bufferbloat Check, Zero-Scroll Color Wheel & Flag Badges

### Added
- **Firmware-Safe Smart Moods & Hardware QoS (`RouterDriver`, `WeHuaweiDriver`, `OpenWrtDriver`, `MikroTikDriver`, `TpLinkDriver`, `WeZteDriver`):**
  - **Safe Read-Only Mode by default (`allowRouterQosWrites = false`):** Moods never send write commands to your router firmware unless you first run the **Check QoS Support (Read-Only)** probe and explicitly enable QoS writes.
  - **Huawei EchoLife ONT (`HG8145V5` / `TEDATA2`) Safety Guards:** parses `html/bbsp/qosconfig/qosconfig.asp` read-only first, refuses writes on hidden/unrecognized schemas, refuses to force-enable global QoS or sleeping pre-existing user rules, caps tracked rules at `4`, allocates dedicated non-shared policers (`x.X_HW_Dircetion`), verifies after write, rolls back on partial failure, omits `Origin`, and pauses `refreshAll()` polling during probes/writes.
  - **OpenWrt SQM/CAKE & MikroTik Simple Queue Support:** OpenWrt switches `diffserv4` profiles only on pre-configured `sqm` sections (with section-name sanitization); MikroTik creates/removes only queues tagged `comment="RouterControl-Mood"`; TP-Link gates QoS writes behind explicit opt-in; ZTE stays transparently `ADVISORY_ONLY`.
- **Live Telemetry, Customization & Auto-Rollback (`SmartModesEngine`, `RouterControlRepository`, `MoodsScreen`, `MoodUi`):**
  - Replaced hardcoded fallback ping values with real on-demand **Ping / Jitter / Packet Loss** measurements and a **Bufferbloat Check (`A+`–`F`)**.
  - Added per-place saved preferences (`SmartModePreferences`), owned rule persistence (`RouterQosRuleRef`), timed durations (`30m`/`1h`/`2h`/`4h`/unlimited) with `Extend +30m`, speed cap chips (`2`/`5`/`8`/`12 Mbps`), **Excluded devices** picker, and **Auto-Rollback on Ping spike**.
  - Added EN/AR strings for all Moods safety controls and hardened SmartHome `SET_SMART_MODE` responses.
  - Added unit tests in `SmartModeQosSafetyTest` covering Huawei ONT parsing/guards, OpenWrt sanitization, MikroTik queue payloads, auto-rollback, and bufferbloat grading.

### Changed & Improved
- **Zero-Scroll Custom Color Wheel (`PreferencesSheet`):** opening the custom color wheel now switches into a dedicated compact view with Back arrow, live `#HEX` preview, color wheel, brightness slider, and an always-visible **Apply color** button (no scrolling required).
- **Language Flag Badges (`PreferencesSheet`):** replaced generic icons with crisp Canvas-drawn circular **US** (for US English) and **Egypt** (for Arabic) flags that render consistently across all Android devices.

## [2.1.0] - 2026-12-29 — Multi-Place & Smart New-Router Detection, Per-Place WE Quota, Huawei ONT Channel Switch & Guest Wi-Fi Reliability

### Added
- **Multi-Place & Smart New-Router Detection (`RouterFingerprintCollector`, `PlaceMatchEngine`, `PlaceSheets`, `CalmTopBar`):**
  - Unauthenticated hardware fingerprinting (gateway TLS certificate SHA-256, unicast SSDP UUID, known BSSID & 5-octet prefix matching, opportunistic ARP MAC, and subnet) identifies whether you are at your active home, a different saved place, or an unknown router **before** sending any admin credentials.
  - **Strict Credential Gate:** saved router passwords are never sent to an unrecognized or ignored router, and a 1-strike auth-rejection guard prompts you to update the password instead of triggering router login lockouts.
  - **Always Ask Before Switching:** when connecting to another saved place or a new router, RouterControl always asks you first — switch places, add as a new place, link a new Access Point/extender to the same home, replace your home router (preserving devices & WE quota), or ignore the network (cafe/work/friend).
  - **Top-Bar Place Switcher & My Places Manager (`PlacesManagerSheet`):** 1-tap place pill in the header to switch places, add/rename/delete places, manage ignored Wi-Fi networks, and choose your preferred away display mode (**Read-only cached devices** or **Hide devices until home**).
  - **Per-Place Data & WE ISP Quota Isolation (Room v6 `MIGRATION_5_6`):** every place keeps its own isolated devices, Access Points, schedules, timeline events, Guest Wi-Fi, Quota Saver, and encrypted **WE ISP Quota** account & history. Existing single-home data and WE session migrate automatically into Place #1.
  - **Zero Background Battery Drain:** network-change detection uses a foreground-only `ConnectivityManager.NetworkCallback` registered in `onStart()` and unregistered in `onStop()`.

### Fixed
- **Huawei EchoLife ONT 2.4 GHz Wi-Fi Channel Switching (`WeHuaweiDriver`, `RouterControlRepository`):**
  - Implemented native 2.4 GHz channel switching (`setOntWifiChannel` via `WlanAdvance.asp` + `set.cgi`) and live 2.4 GHz channel parsing (`parseHuaweiOntWifiChannel24`), so "Optimize Wi-Fi Channel" in Protection/Audit actually switches the router's channel instead of falling back.
- **Guest Wi-Fi Intermittent Timeouts & Clean Active UI (`WeHuaweiDriver`, `RouterControlRepository`, `SecondaryFeatureSheets`):**
  - Reused fresh `hwonttoken` values returned by `set.cgi`, eliminated redundant GET fetches and unnecessary unhide calls on already-visible guest slots, handled transient Wi-Fi radio-reconfiguration drops gracefully, raised toggle timeout to `35s` with live post-timeout verification, and hid the `Network Settings` card automatically while Guest Wi-Fi is ON.

## [2.0.6] - 2026-12-29 — Security Hardening: Strict TLS for Remote Hosts & Opt-In Password Manager Saving

### Security
- **Strict TLS outside the home network (`RouterHttpClientFactory`):** the router HTTP client no longer trusts every certificate. Self-signed certificates are accepted only for loopback / private-LAN / link-local peers (routers and APs); public and remote-access hosts (DDNS, workers.dev, ...) are validated against the system trust store, preventing man-in-the-middle capture of router credentials.
- **`Save to system password manager` is now OFF by default** in Onboarding, Settings and Access Point login, so router passwords are never offered to Google Password Manager unless you opt in.
- Dependency & network audit: no analytics, crash-reporting, advertising or tracking SDKs; the only automatic outbound request is the GitHub release check (app version header only).

## [2.0.5] - 2026-12-29 — Branded Notification Icon, Battery-First Background Policy & Full UI Alignment Pass

### Fixed
- **Notifications show the app icon instead of a system triangle (`NotificationHelper`):** all notifications now use a dedicated monochrome brand small icon (`ic_stat_router_control`) with the brand accent color, and tapping any notification opens the app.
- **Alignment audit across the app:** equal-height tile rows and baseline-aligned values on Devices, Dashboard, Quota Hub (`WE Balance` / `Renewal` boxes), Access Points, Reboot, Protection, More, Audit & Tools and preference sheets; ellipsis and spacing for long labels in English and Arabic.
- **Quota daily burn chart mirrored in Arabic (RTL):** bars, values and day labels now line up.
- Schedule rows show localized type names instead of raw `WIFI_SLEEP`; duplicate IP suffixes removed from device pickers; Arabic detection now follows live language changes.

### Changed (Battery & Background)
- **`Quiet Background Sync (6h)` is now OFF by default.** A one-time migration turns it off for existing users; enable it manually only if you want an extra 6-hourly check.
- **Silent one-shot WE quota check when the app opens** (saved session only, throttled to once per 10 minutes, no polling while the app stays open, no credentials or CAPTCHA).
- Live Guard monitor runs a single loop (30s refresh, full LAN sweep roughly every 2 minutes) instead of potentially stacking loops every 15s.
- Idle animations removed or gated: static Home hero highlights, radar animates only when active, Devices countdown ticks only while a timed pause exists.

## [2.0.4] - 2026-12-29 — Zero-Clipping Pro Device Cards, In-Hero Radar Scanner & Pull-to-Refresh, Groups `+ New` Fix

### Changed & Improved
- **Zero-Clipping Pro Device Cards (`DevicesScreen`):**
  - Rebuilt each device row with a spacious full-width header (status-colored icon + full-width device title + accurate type & IP) and a full-width wrapping **`FlowRow`** underneath for Band, SSID, AP, Group, and Guest tags — completely eliminating mid-word clipping like `AP...`, `Access Poi`, and `Camera`.
  - Removed repetitive `Online` badges on normal trusted online cards (reserving status pills for **New**, **Paused**, **Timed**, and **Offline** devices) and stopped coloring trusted `2.4 GHz` device icons orange like intruder alerts.
  - Mapped `friendlyDeviceTypeLabel()` directly to all 35 icon options so custom icons (like **Vacuum**, **CCTV**, **Dishwasher**, **AC**) always display their exact matching localized type label instead of falling back to `Phone`.
- **Pro-Grade In-Hero Morphing Radar Scan & Pull-to-Refresh (`DevicesScreen`):**
  - Removed the separate clunky scan banner card; the Hero Card's circular gauge now morphs directly into a **UniFi/Fing-style concentric Radar Sweep** with expanding sonar waves and a sleek `3dp` glowing bottom progress edge during scans, plus native **`PullToRefreshBox`** swipe-to-scan support.

### Fixed
- **Groups Bottom Sheet `+ New` Button & Edit Dropdown (`DevicesScreen`):**
  - Weighted the title/subtitle column in the Groups sheet header (`Modifier.weight(1f)`) and built a dedicated non-squishable `+ New` pill CTA so the `+` icon never crushes or distorts on narrow screens or Arabic RTL.
  - Removed duplicate `+ +` prefix inside the Edit Device dialog's *Create new group* dropdown item.

## [2.0.3] - 2026-12-29 — Ground-Up Devices Tab Redesign, 1-Tap Trust All, Smart Device Icons & Automatic Cache Self-Healing

### Added & Redesigned
- **Complete Ground-Up Devices Tab Redesign (`DevicesScreen`, `MainActivity`, `strings.xml` EN & AR):**
  - Replaced the flat stat strip with a flagship **Spatial Glass Network Hero Card** (matching the v2.0.1 Quota Hub) featuring live Wi-Fi / Mobile-Data cached status pill (`CalmPulseDot` / `WifiOff`), compact **Groups** pill, animated online counter & active-ratio ring, interactive 3-tile glass stat filters (**Online**, **Paused**, **New**), and tactile **Scan Now** + **Trust All** action buttons.
  - Rebuilt every device row with crisp visual hierarchy, deduplicated titles (no repeated `(192.168.x.x)`), clean band/SSID/group/guest mini-tags, and a spacious **2×2 Technical Specs Bento Grid** inside the smoothly expanded drawer (**IP Address**, **MAC Address**, **Manufacturer**, **Connection**, plus **Hostname** when present).
- **1-Tap `Trust All Devices` (`RouterControlRepository`, `DeviceDao`, `DevicesScreen`):**
  - Added atomic `trustAllUnblocked()` SQL query and `trustAllDevices()` action surfaced in the Hero Card, the **Needs Review** card, and the Devices section header so users never have to trust devices one by one.
- **Smart Auto-Icon Inference Engine (`DeviceIcons`, `OuiVendorDatabase`, `DomainModels`):**
  - Rebuilt `resolveDeviceIcon(device)` with `inferAutoIconKey()` to inspect custom names, hostnames, vendors, and categories — accurately mapping tablets (`iPad`/`Tab`), smartwatches, headphones, speakers, CCTV cameras (`Tapo C*`/Hikvision/Dahua), smart plugs (`Tapo P*`/Shelly/Sonoff), smart bulbs, appliances, desktops (`iMac`), laptops, servers/NAS, and phones, with a crisp `Wifi` fallback for generic Wi-Fi clients.
  - Fixed `CONSOLE_NAME_REGEX` and `OuiVendorDatabase` so network switches (such as `switch0baaca`) and smart wall switches are classified as network/IoT devices instead of Nintendo Switch gaming consoles.

### Fixed
- **Automatic Self-Healing Device Cache Cleanup — Zero Clear Data Needed (`DeviceDeduplicator`, `RouterControlRepository`):**
  - Added a one-time automatic upgrade migration (`KEY_AUTO_CLEAN_CACHE_V203`) plus `DeviceDeduplicator.findPollutedCacheMacsToPrune()` that automatically deletes stale uncustomized synthetic-MAC (`02:A1:...`) rows left over from pre-v2.0.2 mobile-data scans and repairs misclassified `switch*` network switches on startup, while preserving all trusted, blocked, and customized home devices.
  - Enabled automatic pruning of offline uncustomized synthetic rows on explicit **Scan Now** even in Generic LAN-only mode.
- **Unit Tests (`RouterControlEnginesTest`):**
  - Added unit tests covering `findPollutedCacheMacsToPrune()`, `switch0baaca` vs `Nintendo Switch` classification, and `inferAutoIconKey()` across 9 device archetypes.

## [2.0.2] - 2026-12-29 — Block Mobile-Data LAN Scans, Fix First-Scan Alert Flood & Clean Up Device Notifications

### Fixed
- **Prevented Local Router/LAN Scanning Over Mobile Data (`RouterControlRepository`, `GatewayDiscovery`, `OfflineLanScanner`, All 6 Drivers):**
  - Short-circuited `refreshAllInternal()`, `scanDevicesUnified()`, `saveRouterProfile()`, `autoDetectGatewayIp()`, and `runFullAudit()` whenever the phone is on cellular/mobile data (`isOnWifi == false`) with no Remote Access enabled, preventing false scans against carrier internal/CGNAT `192.168.1.x` nodes and preserving cached home devices cleanly as offline instead of wiping or polluting Room DB.
  - Updated `GatewayDiscovery.discover()` so cellular link properties (`10.x.x.x` / `100.64.x.x`) and placeholder SSIDs are never captured as a home router profile when not on Wi-Fi/Ethernet.
  - Added `RouterCredentials.allowLanFallback` (disabled off Wi-Fi and on remote endpoints) across all 6 router drivers (`WeHuaweiDriver`, `WeZteDriver`, `TpLinkDriver`, `GenericRouterDriver`, `OpenWrtDriver`, `MikroTikDriver`) plus RFC1918 private-subnet validation (`isPrivateLanSubnetPrefix`) in `OfflineLanScanner.scanSubnet()`.
- **Eliminated First-Scan `New Device Connected` Notification Flood (`AnomalyDetector`, `RouterControlRepository`):**
  - Guarded `AnomalyDetector.detectNewUnknownDevices()` with `hasKnownBaseline` so fresh installs silently establish the home device baseline instead of firing an alert for every existing device, and added `ignoreSyntheticMacs` protection when real router MAC history exists plus self-device IP exclusion.
- **Fixed Duplicate IP & Placeholder MAC Text in Device Alerts (`NotificationHelper`):**
  - Added `stripDuplicateIpSuffix()` and `formatUnknownDeviceBody()` so alerts no longer repeat the IP twice (e.g., `Wi-Fi Device (192.168.1.169) (192.168.1.169 • 02:...)`) or expose synthetic `02:A1:...` placeholder MACs.
- **Unit Tests (`RouterControlEnginesTest`):**
  - Added unit tests covering RFC1918 subnet prefix validation, `GenericRouterDriver` LAN-fallback gating, baseline & synthetic-MAC alert suppression, and notification body formatting.

## [2.0.1] - 2026-12-29 — Complete Quota Hub Redesign, Smooth Animations, Zero Text Clipping & Cleaner WE-First Sync

### Changed & Improved
- **Complete Quota Hub Redesign (`QuotaHubScreen`, `strings.xml` EN & AR):**
  - Replaced the flat summary card with a full-bleed **Spatial Glass Gradient Hero Card** featuring ambient light orbs, a pulsing live WE status pill (`CalmPulseDot`), smoothly animated Remaining GB counter, and an animated sweep-gradient circular gauge showing `% Left`.
  - Replaced cramped 3-column mini-tiles with a spacious **2×2 Glass Bento Metric Grid** (**Daily Budget**, **Next Renewal**, **Forecast**, **Daily Average**) with distinctive icons (`Gauge`, `CalendarDays`, `CircleCheck`/`TriangleAlert`, `Activity`) so Arabic (RTL) and English text never clip or truncate.
  - Added a tactile full-width glass **Sync WE** button with continuous spinning animation while syncing.
  - Upgraded the **7-Day Daily Burn Chart** with smooth rise animations on entry, gradient-filled capsules, a dashed safe-budget guide line, and **tap-to-inspect** day selection pills.
  - Redesigned **Renewal & Landline** into a spacious vertical layout (2-column large balance vs 14% VAT renewal cost + full-width unclipped status banner + dedicated WE Ardy landline row) and added smooth `AnimatedVisibility` expand/collapse transitions on **Quota Saver** threshold chips.
  - Dedicated **Active Bundles** card with per-bundle progress bars when add-on quotas are active.
- **Removed `Sync Router` From Quota UI (`QuotaHubScreen`, `MoreScreen`, `MainActivity`):**
  - Removed the redundant **Sync Router** button from both the Monthly Plan card in **More** and the **Quota Hub** footer now that live WE (`my.te.eg`) sync is verified, leaving a clean full-width WE sync CTA on **More** and two spacious footer buttons (**WE Account** + **Edit Plan**) in **Quota Hub**.

## [2.0.0] - 2026-12-29 — Smart Quota Hub, Daily Burn Chart, Renewal & WE Ardy Alerts, Plan vs Line Audit & Quota Saver

### Added
- **Dedicated Calm Bento Quota Hub (`QuotaHubScreen`, `MainActivity`, `DashboardScreen`, `MoreScreen`):**
  - Tapping the Monthly Plan card on either the Home or More screen now opens the dedicated **Quota Hub** (`route = "quota"`) without adding bottom-bar clutter.
  - Features a dynamic **Hero Quota Ring** showing exact remaining GB, 3 Bento mini-tiles (**Daily Budget**, **Exhaustion Forecast**, **Renewal Date**), and progressive-disclosure **Active Bundles** pills when add-on bundles are active.
- **Daily Burn History & Exhaustion Forecaster (`RouterControlDatabase` v5 `MIGRATION_4_5`, `QuotaSnapshotEntity`, `QuotaSnapshotDao`, `MonthlyQuotaTracker`):**
  - Stores timestamped daily quota snapshots locally in Room DB (`quota_snapshots`, auto-pruned after 60 days).
  - Renders a native Jetpack Compose `Canvas` **7-Day Daily Usage Bar Chart** with a dashed **Safe Daily Budget** guide line (green bars under budget, soft orange bars above budget) and forecasts whether remaining data will last until renewal.
- **14% VAT Renewal Readiness & WE Ardy Landline Check (`WeIspQuotaClient`, `MonthlyQuotaTracker`, `RouterControlRepository`):**
  - Compares your live WE balance against estimated monthly renewal cost including Egypt's **14% telecom VAT**, displaying `Ready for renewal ✓` or the exact recharge shortfall — plus a single daily notification 48 hours before renewal if balance is insufficient.
  - Best-effort `getAssociatedLines` check detects your home **WE Ardy** voice landline status and warns if an unpaid landline bill risks interrupting home internet.
- **1-Tap Quota Saver Mode (`RouterControlRepository`, `QuotaHubScreen`):**
  - Switches to **Browsing** Smart Mode, disables Guest Wi-Fi if active, and tightens high-speed bandwidth hog alerts to `12 Mbps` — with optional **Auto-Enable** when remaining quota drops below a chosen percentage (`10%` / `15%` / `20%` / `25%`), and automatic restoration of your previous mode & threshold when turned off or when the billing cycle renews.
- **WE Plan Speed vs Actual Line Health Audit (`RouterAuditorEngine`):**
  - Automatically compares your subscribed WE download tier (`planDownMbps`) against your router's VDSL line rate (or latest speed test) inside the Security & Performance Auditor, flagging lines delivering `< 70%` of subscribed speed with actionable steps.
- **Upgraded Home Screen Widget & Quiet Background Sync (`RouterGlanceWidget`, `IspQuotaSyncWorker`):**
  - Upgraded the Glance widget to show live remaining GB, renewal countdown, and a dynamic green/orange/red linear progress bar, updated automatically after every sync.
  - Added optional 6-hour **Quiet Background Sync** (`WorkManager`) that strictly reuses the active encrypted WE session only — never submits login credentials or CAPTCHA requests in the background, guaranteeing zero account lockout risk.

### Fixed
- **CI / CodeQL Docs-Only Build Cache Failure (`.github/workflows/security-and-quality.yml`):**
  - Updated the CodeQL manual Android build step to run `./gradlew clean assembleDebug --no-daemon --no-build-cache` so docs-only commits never fail CodeQL finalization due to cached compilation tasks.

## [1.9.1] - 2026-12-29 — Live WE (Telecom Egypt) ISP Account Monthly Quota Sync

### Added
- **Direct WE (`my.te.eg`) ISP Account Quota Sync (`WeIspQuotaClient`, `MonthlyQuotaTracker`, `RouterControlRepository`):**
  - Connects directly over strict HTTPS (`te.eg` added to `network_security_config.xml`) to WE's E-Channel self-care endpoints (`captcha.te.eg` + `api-my.te.eg`) with **zero cloud relays or third-party servers**.
  - **Human-Entered CAPTCHA Verification (`WeIspAccountSheet`):** Displays WE's CAPTCHA image natively inside a Calm UI bottom sheet whenever `requireInteraction=true` (with 1-tap **New Image** refresh and zero automated CAPTCHA bypass).
  - **Accurate Multi-Bundle Quota & Renewal Tracking:** Parses WE's 2026 `freeUnitBeanDetailList` (and legacy flat schema) to aggregate your primary plan plus active extra add-on quota bundles (converting GB/MB/KB/Bytes/TB and ignoring non-data units), along with your exact plan name, renewal date, remaining days, safe daily budget (`GB/day`), and optional account balance (`EGP`).
  - **Hardware-Backed Encrypted Session Storage & Lockout Protection:** Encrypts `WeIspSession` tokens, cookies, and optional remembered credentials locally via **Android Keystore (`AES-256-GCM`)**, reuses active sessions on **Sync WE**, protects against WE's ~1-hour failed-login lockout (no blind background retry loops), and guards live `ISP_ACCOUNT` readings from being overwritten by passive background router WAN polling.
- **Upgraded Monthly Plan UI & Bilingual EN/AR Localization (`MoreScreen`, `DashboardScreen`, `WeIspAccountSheet`, `strings.xml`):**
  - Shows your live WE plan name, masked landline (`02****6789`), linked/re-login status pill, balance pill (`EGP`), safe daily budget, and multi-bundle breakdown card alongside 1-tap **Sync WE** and **Sync Router** fallback buttons.
  - Supports Egyptian landline normalization (including Arabic-Indic digits `٠١٢٣٤٥٦٧٨٩`, `+20`/`0020` prefixes, and 9–10 digit governorate codes) and clean 1-tap **Disconnect WE Account** that wipes the local encrypted session.
- **Unit Tests & Documentation (`WeIspQuotaClientTest`, `docs/wiki/Monthly-Plan-and-ISP-Sync.md`):**
  - Added comprehensive unit tests covering landline normalization/masking, WE 2026 offerings & multi-bundle `queryFreeUnit` parsing, balance/error-code classification, and ISP-protected `MonthlyQuotaTracker` behavior.
  - Added a dedicated Wiki guide covering setup, human CAPTCHA flow, privacy guarantees, and router WAN fallback.

## [1.9.0] - 2026-12-29 — Access Point Rename & Custom Icons, Zero-Neighbor AP Sync & Device Cache Overhaul

### Added
- **Access Point Rename & Custom Icons (`RouterEntities`, `RouterDaos`, `RouterControlDatabase` v4, `AccessPointIcons`, `AccessPointsScreen`):**
  - Added Room DB migration `MIGRATION_3_4` (`customName` and `customIcon` columns on `access_points`) so custom AP names and icons survive rescans, reboots, and app restarts.
  - Added 18 room & hardware AP icons (Wi-Fi, Router, Repeater, Mesh Hub, Home, Bedroom, Living Room, Office, Gaming, Kitchen, Dining, Balcony, Garage, Entrance, Hallway, Server, Outdoor, Default) with a 1-tap Icon Picker on the AP icon box and a unified **Edit** dialog to rename and pick an icon.
  - Custom AP names & icons now appear across AP cards, the Wi-Fi Coverage Map, Devices screen AP badges, Alexa Local Bridge, Google Home Shortcuts, and reboot screens.
  - Polished the Wi-Fi Coverage Map with 360° spacing and staggered radii so multiple APs in the same signal tier no longer overlap.

### Fixed
- **Access Points Showing Neighbor Networks on Open (`RouterControlRepository`, `AccessPointSanitizer`, `WeHuaweiDriver`):**
  - Sanitized and deduplicated cached `access_points` on startup before emission, moved initial AP discovery to run *after* `refreshAll()` (so the router's live LAN device table is populated), and auto-verified APs once per Wi-Fi session upon opening the Access Points tab — no manual Scan required.
  - Fixed zombie/duplicate Room rows surviving `discoverAccessPoints()` by strictly syncing `access_points` to only verified persisted IDs (`deleteNotInIds` / `deleteAll`) instead of leaving duplicate IP/BSSID rows behind.
  - Excluded non-AP LAN devices (Smart TVs, Phones, Consoles, Printers, IoT / TP-Link Tapo plugs) from AP discovery candidates and scoped `WeHuaweiDriver` ONT firmware detection per host URL so secondary AP probes never clobber the main router's ONT state.
- **Devices Caching Old Devices With Wrong Names & Stacking New on Old (`DeviceDeduplicator`, `OfflineLanScanner`, `RouterControlRepository`):**
  - Fixed inverted `sortedByDescending + associateBy` lookup bug that was selecting the *oldest* cached device instead of the *newest* on recycled DHCP IPs, MAC suffixes, and hostnames.
  - Stopped `fetchAccessPointDevices()` from injecting synthetic `02:A1:...` subnet-scan fallback results from AP drivers (e.g. TP-Link RE315/RE200) directly into `routerDevices`, which had been bypassing `filterLanSweepAgainstRouter` and stacking ghosts on top of live router devices.
  - Restricted `ip neigh` ARP lookup in `OfflineLanScanner` to actively `REACHABLE` entries only and updated `filterLanSweepAgainstRouter()` to drop stale conflicting ARP MACs on IPs already owned by an online router device.
  - Added `DeviceDeduplicator.reconcileWithKnownDevices()` with guarded IP/hostname fallbacks (expanded generic brand/TV exclusion list), fresh live-hostname priority, automatic stale-IP clearing (`clearIpForOtherMacs`) on offline rows, and pruning of synthetic/expired un-customized offline cache rows (plus full un-customized offline flush on manual Scan).

## [1.8.9] - 2026-12-29 — Hybrid Guest Wi-Fi Status & QR Password Sync, Validations & MADA Attribution

### Added & Improved
- **Hybrid Guest Wi-Fi Multi-Device Sync (`SmartHomeProtocol`, `RouterControlRepository`, `SmartHomeRelayService`, `SmartHomeCloudBridgeTest`):**
  - Added backward-compatible `guestPassword` & `guestClientIsolation` to `RouterLiveStateSnapshot` and `ssid`/`password`/`clientIsolation` to `CloudRelayCommand` (zero Cloudflare Worker changes required). When Guest Wi-Fi is OFF, `guestPassword` is automatically cleared to `""` in outbound snapshots while preserving saved local settings in DataStore.
  - Added status-only `SYNC_GUEST_STATE` command (restricted to paired `controller` devices): after a Controller toggles Guest Wi-Fi directly on the local router, it pushes the new ON/OFF state, SSID, password, and isolation to the Active Home Relay Hub without making the Hub touch the router a second time (with automatic `QUERY` fallback if the Hub is on an older APK).
  - When Google Home / Alexa turns Guest Wi-Fi ON via the Relay Hub, any Controller opening the app automatically syncs the live state, SSID, password, and Client Isolation so the **QR Code** stays accurate.
  - Added **Check-Before-Act Idempotency** on the Relay Hub (`SET_GUEST_WIFI`): if Google Home / Alexa requests a state that appears already active, the Hub verifies live router status first and returns `OK` immediately without overwriting the Controller's password or restarting the radio.
  - Added **SSID sanitization** (trimmed, control-char stripped, clamped to 32 chars), **WPA2-PSK password validation** (8–63 chars, automatic strong password fallback if Hub password is unset), a **15s local-write grace window** against stale passive Bridge snapshots, automatic self-healing when router ground truth diverges from Cloud `lastState`, and non-blocking live `STATE_PUSH` immediately after Relay Hub `HELLO`.
- **Cleaner Guest Wi-Fi UI (`SecondaryFeatureSheets`, EN/AR strings):**
  - Removed the temporary `"Already on? Turn off on router"` button now that bidirectional Controller ↔ Relay Hub synchronization keeps the main switch accurate.
- **License & Privacy Cleanup:**
  - Updated all copyright headers, `NOTICE`, `BuildConfig.COPYRIGHT_HOLDER`, README, Wiki docs, and test fixtures to **`MADA`** only, with zero personal identity or email references.

## [1.8.8] - 2026-12-28 — Fix Guest Wi-Fi False-Disabled Relay Response & Infinite Loading Stall

### Fixed
- **False `"Guest Wi-Fi disabled"` From Relay Hub & Local-First Home Wi-Fi Control (`RouterControlRepository`):**
  - Made `disableGuestWifi()` return `DriverActionResult` and updated `executeCloudRelayCommand("SET_GUEST_WIFI")` to require `actionRes.success && live.guestWifiEnabled == turnOn`, eliminating the bug where a Relay Hub reported `"Guest Wi-Fi disabled"` whenever its cached state was already `false` even though the router call failed.
  - Switched `syncGuestWifiFromRouter()`, `refreshAll()`, `startGuestWifi()`, and `disableGuestWifi()` on paired `CONTROLLER` phones to prefer direct local router control while on Home Wi-Fi (so disabling/enabling uses the phone's latest driver immediately even if the secondary Relay Hub phone has not updated yet), automatically falling back to the Active Home Relay Hub when off-LAN or when Huawei ONT reports a busy/locked admin session, and triggering a background `QUERY` resync to keep Google Home & Cloud Bridge updated.
- **Guest Wi-Fi Infinite Loading & Timeout Protection (`WeHuaweiDriver`, `RouterControlRepository`):**
  - Added an `8s` socket / `10s` `callTimeout` on `WeHuaweiDriver.ontClient`, a `25s` `withTimeoutOrNull` safety cap on `startGuestWifi()` and `disableGuestWifi()`, and paused background `refreshAll()` polling while `_isTogglingGuestWifi` is active to prevent Huawei ONT single-session collisions.
  - Streamlined `setOntGuestWifi()` to target only detected guest slots or the primary non-ISP slot (`2..4`) instead of firing 40+ CGI calls across 3 candidate slots, break immediately on `0xf7603001` duplicate SSID, and check `WlanGuestWifi.asp` / `simplewificfg.asp` in `getGuestWifiStatus()` whenever no guest slot is listed in `WlanBasic.asp`.

## [1.8.7] - 2026-12-28 — Huawei ONT Hidden Guest Wi-Fi Disable & `0xf7603001` Fix

### Fixed
- **Huawei ONT Guest Wi-Fi Staying On After "Disabled" & `add=0xf7603001` (`WeHuaweiDriver`, `RouterControlEnginesTest`):**
  - When `WlanBasic.asp?2G` / `wlan_list.asp` only expose 2 radios (`slots=2`, SSID-1 & SSID-5), turning Guest Wi-Fi OFF now clears `X_HW_GuestNetwork=0` on all non-ISP candidate slots (`2..4`), re-reads live radios, **immediately disables** the radio (`Enable=0`, `SSIDAdvertisementEnabled=0` with `WLANConfigAction`/`WifiCoverSetWlanBasic` commit trigger) **before** attempting `ParallelDelSsid` + `del.cgi?` deletion per slot, and also disables `X_HW_GuestWifi` if present.
  - Stopped falsely claiming Guest Wi-Fi was removed when `del.cgi?` returned HTTP 200 without verifying either `ParallelDelSsid`, `Enable=0`, or `X_HW_GuestWifi` disable succeeded.
  - When enabling Guest Wi-Fi with `slots=2`, unhide `X_HW_GuestNetwork=0` on candidate slots `2..4` before calling `addcfg.cgi`, removed unsupported `y.IsolationEnable` from `addcfg.cgi`, cleared `X_HW_GuestNetwork=0` after accepted `set.cgi` writes before verification, avoided slow 3× retry sleeps on failed add attempts (preventing 9.5s Cloud Relay timeouts), and logged per-attempt diagnostics (`a1/a2/a3`, `s1/s2/s3`, `after`, `unh`).
  - Broadened `extractQuotedJsArgs` to handle single-quoted JS string literals and `parseHuaweiOntWlanEntries` to parse `stWlanWifi` / `stWlanData` variants alongside `stWlanInfo` / `stWlan`.

## [1.8.6] - 2026-12-28 — Guest Wi-Fi Cloud Relay Sync & Huawei ONT Detection Fix

### Fixed
- **Guest Wi-Fi Out of Sync After Google Home Toggle (`RouterControlRepository`):**
  - Applied `lastState` returned by the Cloud Bridge (`/api/homes/:homeId/relays` and `/command`) so a paired primary phone (`CONTROLLER`) immediately reflects Guest Wi-Fi changes made via Google Home or Alexa.
  - Updated `syncGuestWifiFromRouter()` and `refreshAll()` to read Guest Wi-Fi state from the paired Active Home Relay Hub before falling back to direct router polling (avoiding Huawei single-session conflicts and working remotely off-LAN).
  - Routed `disableGuestWifi()` through the Active Home Relay Hub when in `CONTROLLER` mode (falling back to direct router access only when the Hub is offline), keeping both phones, the bridge, and Google Home in sync.
- **Huawei ONT Guest SSID Detection (`WeHuaweiDriver`, `RouterControlEnginesTest`):**
  - Added `mergeOntWlanRadios()` so `getGuestWifiStatus()` and `setOntGuestWifi()` merge `wlan_list.asp` entries with `WlanBasic.asp` instead of ignoring `wlan_list.asp` when `WlanBasic.asp?2G` returns a partial radio list.
  - Added fallback checks across `WlanBasic.asp`, `WlanGuestWifi.asp`, and `simplewificfg.asp`, and prioritized enabled guest slots over disabled ones.
  - Added unit test verifying partial `WlanBasic.asp?2G` + `wlan_list.asp` merge behavior.

### Improved
- **Guest Wi-Fi Manual Turn-Off Escape Hatch (`SecondaryFeatureSheets`, EN/AR strings):**
  - Added an `"Already on? Turn off on router"` / `"مفتوحة بالفعل؟ إغلاق من الراوتر"` button inside the Guest Wi-Fi card when the switch appears OFF, so users can always disable a Guest network enabled externally.

## [1.8.5] - 2026-12-28 — Exact RE315 Two-Stage MER/GDPR Auth & Lockout Protection

### Fixed
- **TP-Link `RE315` Login & Lockout Bug (`TpLinkDriver`, `TpLinkDriverTest`):**
  - Fixed the off-by-one challenge parser (`parseMerAuthChallenge`): RE315 `POST /?code=7&asyn=1` prefixes HTTP `401` responses with `00007\r\n`, placing `authInfo[3]` (challenge key) and `authInfo[4]` (255-char dictionary) at lines `[3]` and `[4]` rather than `[2]` and `[3]`.
  - Fixed two-stage XOR hashing (`computeMerSessionId`) to match RE315 `localLogin/controllers.js` verbatim: Stage 1 `doEncrypt` (`$.su.encrypt(rawPassword)` with default key/dict) followed by Stage 2 `localLoginProxy.auth` (`$.su.encrypt(authInfo[3], hashedPwd, authInfo[4])`).
  - Added lockout protection: checks status `00001` before attempting login, stops immediately when a confirmed MER/GDPR device rejects auth instead of falling through to other protocols, and never retries login twice after a fresh auth failure (preventing TP-Link's 10-attempt 2-hour lockout).
  - Added `.gitleaks.toml` allowlisting TP-Link's public firmware XOR table constant (`RDpbLfCPsJZ7fiv`) so GitHub's `Secret & Privacy Guard` stays green across future edits.

## [1.8.4] - 2026-12-28 — Unified Full-Screen Reboot Experience for Access Points

### Improved
- **Access Point Reboot Screen (`RouterControlRepository`, `RouterRebootScreen`, `DomainModels`):**
  - Rebooting any Access Point (e.g., `TP-Link RE315`, `RE200`) now opens the exact same full-screen live reboot experience used for the main router — featuring the prominent countdown timer, interactive 60fps retro `Wi-Fi Runner` mini-game, and 3-step reconnect tracker.
  - Displays the target Access Point name & IP in the top badge (e.g., `TP-Link RE315 • 192.168.100.2`), monitors that specific AP's IP (`55s` expected window) until it responds again, refreshes Access Points automatically upon reconnect, and falls back cleanly to WebView if direct reboot fails.

## [1.8.3] - 2026-12-28 — Security & Code Quality Zero-Alert Hardening, Retro Reboot Game, Scan Animation & RE315 Name Fix

### Added
- **Retro Wi-Fi Runner Mini-Game on Reboot Screen (`RouterRebootScreen`):**
  - Replaced the old radar animation during router reboot with a prominent live countdown timer card and an interactive 60fps Super Mario-inspired pixel runner mini-game (auto-play + tap-to-jump / double-jump, pipes, golden coins, and victory celebration when the router comes back online).
- **Animated Device Scan Banner (`DevicesScreen`):**
  - Added a smooth live scanning card with pulsing radar rings, animated progress bar, and step status while scanning Wi-Fi devices.

### Security & Code Quality (281 → 0 GitHub Code Scanning Alerts)
- **Protected Broadcast Verification (`AppReceivers`):** Validated `intent.action` against `ACTION_BOOT_COMPLETED`, `ACTION_MY_PACKAGE_REPLACED`, and `ACTION_LOCKED_BOOT_COMPLETED` in `BootReceiver`, and guarded empty schedule actions in `ScheduleAlarmReceiver`.
- **WebView Lockdown (`RouterAdminWebViewScreen`):** Explicitly disabled `allowContentAccess`, `allowFileAccess`, `allowFileAccessFromFileURLs`, and `allowUniversalAccessFromFileURLs`, and removed deprecated `saveFormData`.
- **LAN-Scoped HTTPS Hostname Verification (`RouterHttpClientFactory`):** Restricted self-signed hostname acceptance strictly to private RFC1918 LAN / `localhost` / `.local` hosts; public internet hosts fall back to `HttpsURLConnection.getDefaultHostnameVerifier()`.
- **Absolute Binary Path (`OfflineLanScanner`):** Resolved `/system/bin/ip` or `/sbin/ip` explicitly before invoking `ProcessBuilder` instead of relying on relative `PATH` lookup.
- **Cryptography, Reliability & Compose Performance:** Reused a single `SecureRandom` instance in `EncryptedBackupManager`, refactored `WeHuaweiDriver.parseHuaweiOntInterfaceStats` loops to avoid boxed lambda captures and constant-comparison warnings, fixed operator-precedence clarity in `PreferencesSheet`, migrated `GatewayDiscovery` to prefer `NetworkCapabilities.transportInfo` on API 29+, switched `CalmFloatingNavBar` to lambda `.offset { IntOffset(...) }`, fixed `WifiChannelGraph` default `Modifier`, removed unused locals across 5 screens, fixed `remote_access_warning` format escaping & Unicode ellipses, and added strict Android `data_extraction_rules.xml` & `backup_rules.xml`.
- **CI Security Scanners (`app/lint.xml`, `.github/codeql/codeql-config.yml`, `.gitleaksignore`):** Verified **0** Android Lint SARIF findings locally, configured clean CodeQL exclusions solely for hardware-mandated router protocols & Compose compiler synthetic fields, and allowlisted TP-Link's public firmware XOR table constant in Gitleaks so all GitHub security jobs pass green.

### Fixed
- **TP-Link `RE315` Stale Neighbor Name (`RouterControlRepository`):** Stopped matching Wi-Fi scan results by previously persisted neighbor SSIDs during `discoverAccessPoints()`; enrichment now strictly requires a verified 5-octet hardware MAC prefix match and resets stale neighbor SSIDs to the real AP model name.

## [1.8.2] - 2026-12-28 — Real RE315/RE200 Protocols, LAN-Only AP Discovery & Crisp Glass Nav Bar

### Fixed
- **TP-Link `RE315` Native Reboot (`TpLinkDriver`, `TpLinkDriverTest`):**
  - Added full **TP-Link MER/GDPR** wire protocol (`POST /?code=16&asyn=0` `enable`/`get`/`set`, `POST /?code=7&asyn=1`/`0` with dictionary-XOR session `id`, and `POST /?code=6&asyn=1` encrypted `sign`/`data` AES+RSA reboot) plus `/config/device.json` probe detection.
- **TP-Link `RE200 v4.0` Native Reboot (`TpLinkDriver`):**
  - Added `?form=login` (`operation=read`) RSA public key fetch alongside `?form=keys` and switched LuCI `/admin/system?form=reboot` to send `operation=write` first (matching RE200 v4.0 firmware verbatim).
- **LAN-Only Access Point Discovery (`RouterControlRepository`):**
  - Removed Wi-Fi neighbor SSID matching that pulled nearby third-party networks into Access Points and the Coverage Map.
  - Discovery now verifies real Access Points strictly on the local LAN subnet (static AP IPs, router-known networking devices, and user-saved APs with HTTP driver verification), uses Wi-Fi scans only to enrich confirmed LAN AP signal/channel by BSSID prefix/SSID, and automatically purges stale neighbor rows on scan.

### Improved
- **Bottom Glass Navigation Bar (`CalmComponents`):**
  - Changed the active highlight from a wide oval pill to a crisp rounded square (`12.dp`) so tab labels never clip at the edges.
  - Added a real dark outline (`Stroke`) and soft drop shadow behind white bottom-bar labels plus higher-contrast inactive labels so text stays legible over bright white content.

## [1.8.1] - 2026-12-28 — Glass Nav Bar, Visual Wi-Fi Map, 2.4G/5G Colors & SSID, RE200/RE315 Reboot & Google Home Tiles

### Added
- **TP-Link Range Extender Support (`RE200`, `RE315`, `RE305`, `RE450`, `TL-WA850RE`) (`TpLinkDriver`, `RouterControlRepository`, `TpLinkDriverTest`):**
  - Added multi-protocol TP-Link support: **LuCI AES+RSA** (`form=keys` + `form=auth` + `form=reboot`), **LuCI RSA** (`form=keys` + `form=login` + `form=reboot`), **Classic UserRpm** (`/userRpm/SysRebootRpm.htm`), and **TDDP JSON** (`/stok=.../ds`).
  - Isolated sessions per AP URL (`ConcurrentHashMap`), handled immediate reboot TCP drops without falling back to WebView, retried login once on expired sessions, and upgraded `GENERIC`/`AUTO` APs automatically via `driverRegistry.autoDetect()` before login and reboot.
- **Visual Wi-Fi Coverage Map (TP-Link Deco Style) (`AccessPointsScreen`):**
  - Replaced the technical Placement Radar with a visual concentric coverage map: Router in the center emitting animated Wi-Fi waves, 3 simple rings (**`Excellent`**, **`Good`**, **`Poor`**), AP nodes placed closer/farther by signal strength, and a live **`Check this spot`** marker with plain-language advice.
  - Simplified AP status pills to **`Excellent` / `Good` / `Poor`** and tucked technical details (`IP`, `dBm`, `Channel`, `BSSID`) behind an optional **`Details`** toggle.
- **2.4 GHz vs 5 GHz Band Colors & Connected Network Name (`SSID`) (`DevicesScreen`, `DomainModels`, `WeHuaweiDriver`, `DeviceDeduplicator`):**
  - Distinct color-coding per band (**`2.4 GHz`** amber, **`5 GHz`** blue, **`Ethernet`** green, **`Guest Wi-Fi`** purple) plus quick `2.4 GHz` / `5 GHz` filter chips.
  - Reads real Wi-Fi SSID names from Huawei ONT `html/amp/common/wlan_list.asp` and displays the connected network name beside each device's band pill and inside expanded details (zero DB migration).
- **16 New IoT Device Icons (`DeviceIcons`, `DevicesScreen`):**
  - Expanded from 20 to **36** persistent Lucide icons: `CCTV`, `Webcam`, `Vacuum`, `Dishwasher`, `Washer`, `Fridge`, `AC`, `Thermostat`, `Smart Lock`, `Doorbell`, `Microwave`, `Coffee`, `Lamp`, `Fan`, `Blinds`, and `Smoke Sensor`, plus an interactive top stat strip (`Online` / `Paused` / `New`) and instant search bar.
- **Activity News Icon & Timeline Date Filter (`CalmTopBar`, `MainActivity`, `TimelineScreen`):**
  - Replaced the header bell icon with **`News`** (`Lucide.Newspaper`) opening `Timeline` with smart back navigation (`timelineReturnRoute`).
  - Added date filter chips defaulting to **`Today`** (`Today`, `Yesterday`, `Last 7 days`, `Pick date` dialog, and `All`).
- **Visible Google Home App Tiles (`cloud-bridge/src/worker.js`, `cloud-bridge/test/worker.test.mjs`):**
  - Added two virtual `action.devices.types.SWITCH` (`OnOff`) devices alongside the voice-first `main-router` (`action.devices.types.ROUTER`):
    - **`Guest Wi-Fi` (`guest-wifi`):** Real ON/OFF toggle tile reflecting live `guestWifiEnabled` state (added only when `canManageGuestWifi` is `true`).
    - **`Restart Router` (`router-reboot`):** Momentary push-button tile that triggers `REBOOT` when toggled ON (still enforcing `rebootPin` if set) and resets to `OFF` immediately (added only when `canReboot` is `true`).
  - Updated `QUERY` and per-device `EXECUTE` handling so mixed-device commands dispatch safely, while keeping `ackNeeded` voice confirmation on `main-router` `action.devices.commands.Reboot`.
- **Google Home Troubleshooting & Self-Hosting Docs (`cloud-bridge/README.md`, `docs/wiki/Alexa-Google-Home-and-Remote-Access.md`):**
  - Documented Windows `npx.cmd wrangler` usage, Dashboard Quick Edit notes (`HOME_HUB` / `HomeRelayHubDO`), optional `Company profile` for personal `DRAFT` testing, `Unlinked Action` fix, `willReportState: false` Test Suite behavior, `"sync my devices"` refresh step, and the *"turn on all switches"* safety tip.

### Improved
- **Home Screen Layout & Glass Bottom Bar (`DashboardScreen`, `CalmComponents`):**
  - Rebuilt the 4 quick actions (`Pause device`, `Guest Wi-Fi`, `Moods`, `Restart router`) as a balanced **`2×2`** grid with uniform `84.dp` height and zero truncated labels.
  - Removed redundant `Security Check` card (Hero score ring covers it), `new device(s) waiting` tip, and `Recent Activity` card (moved to top News icon).
  - Upgraded `CalmFloatingNavBar` to a frosted-glass bar with specular rim highlight and a luminous gradient sliding pill.
- **Network / Guest Wi-Fi Cleanup (`NetworkScreen`, `SecondaryFeatureSheets`):**
  - Removed the redundant `Strong` password badge and eliminated duplicate Guest Wi-Fi ON/OFF buttons (single master toggle in the hero card; `Save & Apply` appears only when edits are unsaved).

### Fixed & Security
- **Private Worker Lock (`ALLOW_HOME_CREATION`) (`cloud-bridge/src/worker.js`, `wrangler.toml`, `worker.test.mjs`):**
  - Added optional `ALLOW_HOME_CREATION` environment variable (defaults to `"true"` for new self-hosters; setting it to `"false"` on Cloudflare returns `403 home_creation_disabled` on `POST /api/homes/create` so strangers cannot create homes on a private Worker while existing homes continue working normally).
- **Removed Personal Cloudflare Subdomain From Unit Test (`SmartHomeCloudBridgeTest.kt`):**
  - Replaced hardcoded personal `workers.dev` test fixtures with `router-control-cloud-bridge.example.workers.dev`.
- **Hardened `.gitignore`:**
  - Ignored `.dev.vars`, `.dev.vars.*`, and `.wrangler/` so local Cloudflare Wrangler secrets/caches are never committed.

## [1.8.0] - 2026-12-28 — Calm Home UI/UX Overhaul, Animations, Custom Device Icons & Full i18n

### Added
- **Custom Persistent Device Icons (`DeviceIcons`, `DevicesScreen`, `RouterControlDatabase` `MIGRATION_2_3`):**
  - Choose from 20 **Lucide** icons (including **Auto**) per device via 1-tap on the device icon box or inside **Devices → Edit**.
  - Stored in a dedicated `customIcon` column (`known_devices`, Room DB v3) so network rescans never overwrite your choice and Game Mode console detection stays intact.
  - Non-lazy 4-column `DeviceIconPickerGrid` renders all 20 icons cleanly inside `EditDeviceDialog` and `DeviceIconPickerDialog` with zero nested scrolling.
- **Bundled `IBM Plex Sans Arabic` Typography (`Theme2027`):**
  - Shipped local Regular/Medium/SemiBold/Bold weights in `res/font/` wired into `ExpressiveTypography` with a `11.sp` minimum text size.
- **Calm Motion System (`CalmMotion`, `CalmComponents`, `MainActivity`):**
  - Press-scale feedback, color/spring transitions, `CalmPulseDot`, `CalmRadarPulse`, staggered card entrances, animated `CalmScoreRing` (`--` before scan), drifting hero accents, animated `CalmFloatingNavBar` sliding indicator, and RTL-aware route transitions.

### Changed
- **Full Calm Home UI/UX Overhaul Across Core & Sub-Screens:**
  - Upgraded `DashboardScreen`, `DevicesScreen`, `ProtectionScreen`, `MoreScreen`, `AccessPointsScreen`, `MoodsScreen`, `OnboardingScreen`, `RouterRebootScreen`, `SecondaryFeatureSheets`, `AuditAndToolsScreen`, `RouterAdminWebViewScreen`, `SmartHomeScreen`, `SettingsScreen`, and `RouterGlanceWidget` to **Calm Home** + **Lucide** icons + `calmSwitchColors()`.
  - Fixed WCAG AA contrast ratios across light and dark palettes (`>= 4.5:1`).
  - Renamed `OLED Dark` / `داكن OLED` to **`Dark Mode`** / **`الوضع الداكن`**.
  - Removed duplicate cards/actions (`Dashboard` Guest Wi-Fi duplicate, `More` duplicate edit button, 31-chip renewal selector replaced with stepper + presets) and added interactive `ScheduleHourStepper` start/end pickers in `SchedulesScreen`.
- **Full EN/AR String Externalization:**
  - Moved remaining inline Compose strings across UI screens into `values/strings.xml` and `values-ar/strings.xml`.

## [1.7.2] - 2026-12-28 — Enforce HTTPS on Cloud Bridge & Voice Setup URLs

### Fixed
- **Automatic `http://` → `https://` Cloud Bridge URL Upgrade (`SmartHomeProtocol`, `SmartHomeBridgeClient`, `RouterControlRepository`, `SmartHomeScreen`):**
  - Added `SmartHomeCapabilityResolver.normalizeCloudBridgeUrl()` to enforce `https://` on all remote Cloud Bridge hosts (e.g. `*.workers.dev`) while preserving `http://` only for local dev addresses (`localhost`, `127.0.0.1`, LAN IPs).
  - Automatically migrates and persists any previously saved `http://` Worker URL in DataStore to `https://` so **Google Home Fulfillment URL**, **Authorization URL**, **Token URL**, **Alexa Endpoint**, **pairing QR links**, and WebSocket connections (`wss://`) always copy and connect securely over HTTPS.
- **1-Tap `OAuth Client Secret` Generator (`SmartHomeScreen`):**
  - Added a local `SecureRandom` 32-character **Client Secret** row with **Copy** and **Generate** buttons right below **OAuth Client ID** (`router-control-google`).

## [1.7.1] - 2026-12-28 — Guided 1-Tap Smart Home Setup (Google Home & Alexa)

### Improved
- **Guided, Zero-Puzzle `SmartHomeScreen` (Calm Home UI + Lucide Icons):**
  - Replaced the misleading public-store hint with an honest explanation of why private Cloud-to-Cloud projects appear as **`[test] Router Control`** once registered in Google Home Developer Console.
  - Added a top **3-Step Progress Tracker** (`1. Role` → `2. Cloud` → `3. Voice`) with live completion checkmarks.
  - Split voice assistant setup into clean **Google Home** and **Amazon Alexa** tabs with numbered steps, **1-tap Open Console / Open App buttons**, and **1-tap Copy** field rows auto-filled from your Worker URL (`Fulfillment URL`, `Authorization URL`, `Token URL`, `Client ID`, `Privacy Policy URL`).
  - Added **1-tap `Paste` buttons** on both Worker URL and Pairing Link text fields, plus a **1-tap Open Cloudflare Workers** shortcut.
  - Auto-parsed and displayed your **Home ID** and **8-character Link Code** (`pairingToken`) as separate copyable fields so you never have to extract them manually from a `routercontrol://pair` URI.
  - Collapsed **Exposed Router Controls** into a clean expandable card to keep the setup screen calm and scannable.

## [1.7.0] - 2026-12-28 — Cloud-to-Cloud Smart Home, Dedicated Relay Hub, Redesigned Settings & 2-Tab Network

### Added & Changed
- **Cloud-to-Cloud Smart Home (`Google Home` & `Amazon Alexa` + Dedicated Relay Hub):**
  - Added unified `SmartHomeProtocol` and `SmartHomeDeviceRole` separating **Controller** (default on primary phone — **zero** background services, WebSockets, or Wi-Fi locks) from **Home Relay Hub (24/7)** (for a dedicated home phone such as a **Redmi Note 7**).
  - Upgraded `cloud-bridge/` to a full **Cloudflare Workers + Durable Objects** bridge (`cloud-bridge/src/worker.js`, `wrangler.toml`) with real OAuth 2.0 (single-use auth codes + SHA-256-hashed refresh tokens), **Google Home `action.devices.types.ROUTER`** (`NetworkControl`, `Reboot` with `ackNeeded` voice confirmation, honest `OFFLINE` reporting), **Amazon Alexa Smart Home Skill v3** (`ROUTER`, `ToggleController`, `ModeController`, `EndpointHealth`, `router-reboot` scene), and a **Multi-Relay Registry**.
  - Added `SmartHomeRelayService` (outbound encrypted WSS, `WifiLock`, heartbeat, exponential backoff, battery & thermal monitoring, strict `CONTROLLER` guard), `MiuiBackgroundHelper` (1-tap Xiaomi/MIUI Autostart, Battery Saver, and Doze exemption checklist), `SmartHomeLinkActivity` (official **Google Home App Flip** SHA-256 verification + **Alexa App-to-App** linking), and `SmartHomeBridgeClient`.
  - Audited honest hardware capabilities across all 6 router drivers (`canSetDns`, `hasRealQos`, `canQueryLiveGuestStatus`) and guarded `refreshAll()` with `smartHomeCommandMutex` to prevent Huawei/ZTE session lockouts.
  - Redesigned `SmartHomeScreen` with Device Role selector, QR pairing/sharing, Active Relay switcher, Ping Relay test, voice linking cards, and per-capability exposure toggles.
  - Added automated tests in `cloud-bridge/test/worker.test.mjs` and `SmartHomeCloudBridgeTest.kt`.
- **Completely Redesigned Settings Hub (`SettingsScreen`, `MoreScreen`, `MainActivity`):**
  - Rebuilt `SettingsScreen` using the **Calm Home UI + Lucide Icons** design system with clean collapsible cards (`Router & Connection` with nested `Remote Access`, `Preferences & Security`, `Alerts & Monitoring`, `Updates & Encrypted Backup`, and `About`).
  - Removed duplicated controls: **Monthly Quota Cap** stays exclusively in `More → Monthly Plan`, and **Theme / Language / Colors** open the global `PreferencesBottomSheet` from one summary row.
  - Deep-linked `MoreScreen` rows directly to their corresponding `SettingsSection` (`ROUTER`, `UPDATES`, `ALL`) and added password visibility toggles plus backup Copy/Share actions.
- **Animated APK Update Progress Bar (`CalmAnimatedUpdateBar`):**
  - Replaced plain `LinearProgressIndicator` on both the **Home update banner** (`DashboardScreen`) and **Settings → Updates** with a smooth, glossy shimmer-sweep animated progress bar with pulsing edge dot and indeterminate gliding startup state.
- **2-Tab Network Screen & Guest Wi-Fi Connected Clients (`NetworkScreen`, `GuestWifiScreen`, `AccessPointsScreen`):**
  - Split `NetworkScreen` into 2 smooth animated segmented tabs: **Guest Wi-Fi** and **Access Points**.
  - Tagged Huawei ONT Guest Wi-Fi clients via `lastGuestSsidIndex` + `ClientDevice.isGuestWifi` (zero Room DB migration, preserved in `DeviceDeduplicator`) and added a live **Connected Guest Devices** card with refresh and 1-tap Block actions.
  - Redesigned `AccessPointsScreen` to **Calm Home UI + Lucide Icons** with main router root summary, live Placement Radar progress bar, client count badges, and upgraded encrypted login dialog.

## [1.6.7] - 2026-12-28 — Huawei ONT Reboot Connection-Drop Fix & WebView Diagnostics

### Fixed
- **Huawei EchoLife ONT (`HG8145V5`) Reboot False Failure (`WeHuaweiDriver`):**
  - Confirmed on real hardware that `ResetBoard` executes the reboot and immediately aborts the active TCP/TLS socket before returning HTTP 200; previously this `IOException` was treated as a failure and opened the embedded WebView right as the router went down (`net::ERR_CONNECTION_ABORTED`).
  - Added `isRebootConnectionDrop()` + 2-stage reachability probe against `/asp/GetRandCount.asp` (~1.5s, then +2.0s) so reboot-triggered socket drops transition cleanly to the reconnect countdown instead of opening the WebView.
  - Hardened `rebootOnt()` with fresh per-attempt `hwonttoken`/`onttoken` (including `id="onttoken"` and `index.asp` fallback), `Connection: close`, `retryOnConnectionFailure(false)`, single `HTTP 403` / session-expiry re-login retry, `ErrCode` checks, `ontmngt.asp` fallback, and clearing `ontSessionCookie` on reboot.
- **Polling Guard & Clearer Reboot/WebView Diagnostics (`RouterControlRepository`, `RouterAdminWebViewScreen`):**
  - Paused background `refreshAll()` polling during active reboot phases (`SENDING` / `WAITING_DOWN` / `REBOOTING`) and while the embedded Router Admin WebView is open to avoid overlapping Huawei ONT session lockouts.
  - Displayed the actual failure reason instead of a hardcoded "isn't supported" message when a reboot-capable driver falls back to WebView.
  - Added a **Retry / إعادة المحاولة** button, cleared stale errors on `onPageStarted`, and showed clear Arabic/English guidance for `ERR_CONNECTION_ABORTED` / connection-drop errors.
- **Documentation (`Supported-Routers.md`):**
  - Added Huawei HG8145V5 `ResetBoard` reboot notes, polling guard details, and `net::ERR_CONNECTION_ABORTED` troubleshooting guidance.

## [1.6.6] - 2026-12-28 — Redesigned Guest Wi-Fi UI & Complex Password Generator

### Added & Improved
- **Professional Guest Wi-Fi Screen Redesign (`GuestWifiScreen`, `NetworkScreen`):**
  - Added a Hero Status card with animated active/inactive border & icon tones, live status pills (`Active`, `2.4 GHz`, `WPA2-AES`, `Isolated`), and an instant 1-tap Master Switch with inline progress feedback while applying changes to the router.
  - Made the **Turn Off Guest Wi-Fi** button and the white-framed QR Code card strictly appear only when Guest Wi-Fi is active (with smooth expand/collapse animations) — no longer shown when Guest Wi-Fi is OFF.
  - Added a quick credentials strip with show/hide password toggle, **Copy Password** (with confirmation state), and native **Share** intent for WhatsApp/messaging.
  - Upgraded **Client Isolation** from a plain checkbox to a dedicated rounded toggle tile and added smart dirty-state tracking (`Turn On Guest Wi-Fi` / `Update Guest Wi-Fi` / `Up to date`) on the primary button.
  - Synced `NetworkScreen`'s Guest Wi-Fi card with matching active green tones, live SSID display, and double-tap protection while updating.
- **Complex WPA2 Password Generator & Live Strength Indicator (`TimedGuestWifiManager`, `GuestWifiScreen`):**
  - Added `generateStrongPassword()` using `SecureRandom` to generate router- and QR-safe 14-character complex WPA2 passwords containing uppercase, lowercase, digits, and symbols (`@#$!*-_?`), paired with a live **Weak / Medium / Strong** strength pill and a 1-tap **Generate strong password** button.

## [1.6.5] - 2026-12-28 — Explicit Huawei ONT Session Cookie Client & `HTTP 403` Fix

### Fixed
- **Huawei ONT `HTTP 403` (`off=h403`) Root Cause (`WeHuaweiDriver`, `RouterHttpClientFactory`):**
  - Replaced `CookieJar`-managed ONT cookies with a dedicated `ontClient` (`CookieJar.NO_COOKIES`) and explicit synchronized `ontSessionCookie` interceptor so unauthenticated/403 responses or concurrent refreshes can never corrupt the `sid=` cookie or overwrite `login.cgi`'s `Cookie=body:english:id=-1` header.
  - Removed the false-positive `GetRandToken.asp` check from `hasActiveOntSession()` (which returned a token even when unauthenticated, causing `loginOnt()` to skip `login.cgi` and triggering `HTTP 403` on every `set.cgi`/`del.cgi` call); active sessions are now strictly verified against `WlanBasic.asp?2G` with an authenticated `hwonttoken`.
  - Added `fetchOntPageTokenAuthenticated()` + automatic single-retry re-login on `403`, prioritized `WlanBasic.asp?2G` before legacy `WlanGuestWifi.asp`, omitted `Origin` header on ONT CGI writes, and reported full per-step diagnostics (`r, unh, pdel, del, s5, sx`).

## [1.6.4] - 2026-12-28 — Huawei ONT Stale Cookie Login Fix & 2-Step Guest SSID Removal

### Fixed
- **Huawei ONT Re-Login Bug (`InMemoryCookieJar`, `WeHuaweiDriver`):**
  - Purged stale `sid=` cookies from `InMemoryCookieJar` right before `GetRandCount.asp` and `login.cgi` so OkHttp's `BridgeInterceptor` never overwrites the required `Cookie=body:Language:english:id=-1` login header with an expired session cookie (which caused persistent `Huawei ONT auth rejected (HTTP 200)` errors).
- **2-Step Guest SSID Removal & WebUI Visibility (`WeHuaweiDriver`, `GuestWifiScreen`):**
  - Stopped setting `X_HW_GuestNetwork=1` on `X_HW_AttachConf` (which hid the Guest SSID from WE/TEDATA HG8145V5's own `2.4G Basic Network Settings` page), keeping `X_HW_IsolationEnable` + `X_HW_PortIsolation` for client isolation.
  - Updated Turn Off on Huawei ONT to clear `X_HW_GuestNetwork=0` and cleanly delete the Guest SSID via Huawei's 2-step `ParallelDelSsid` + `del.cgi` (with `Enable=0` fallback), even targeting previously hidden `WLANConfiguration.2` slots.
  - Made the **Turn Off Guest Wi-Fi** button always accessible on `GuestWifiScreen` so users can immediately disable or remove an active Guest SSID at any time.

## [1.6.3] - 2026-12-28 — Live Guest Wi-Fi Status Sync & Huawei ONT Session Reuse Fix

### Fixed
- **Huawei ONT Session Reuse (`WeHuaweiDriver`):**
  - Added `hasActiveOntSession()` probe before calling `login.cgi` so `loginOnt()` reuses the already-authenticated session cookie instead of attempting a duplicate admin login (which Huawei ONTs reject with HTTP 200 / lockout errors).
  - Prevented plain-text password retries when the router indicates an active/locked admin session.
- **Live Guest Wi-Fi State Sync (`RouterDriver`, `WeHuaweiDriver`, `RouterControlRepository`, `GuestWifiScreen`):**
  - Added `getGuestWifiStatus()` to read live Guest SSID ON/OFF status directly from `WlanBasic.asp?2G` during refresh and whenever opening the Guest Wi-Fi screen, ensuring the **Turn Off Guest Wi-Fi** button and QR code always match the router's actual state.
  - Added retry backoff (`loadCurrentRadiosWithRetry`) after WLAN writes to tolerate the brief 1–2 second 2.4 GHz radio re-association on Huawei HG8145V5.

## [1.6.2] - 2026-12-28 — Simplified Guest Wi-Fi ON/OFF & Huawei ONT `addcfg.cgi` Protocol Fix

### Fixed & Changed
- **Huawei EchoLife ONT Guest Wi-Fi ON/OFF (`WeHuaweiDriver`):**
  - Switched secondary Guest SSID creation on WE / Telecom Egypt Huawei ONTs (HG8145V5 / `TEDATA2`) to root `addcfg.cgi` with `y.LowerLayers=InternetGatewayDevice.LANDevice.1.WiFi.Radio.1`, followed by the 5-node `set.cgi` (`WLANConfigAction` + `WifiCoverSetWlanBasic` + `WLANConfiguration` + `PreSharedKey`) to set password and toggle ON/OFF cleanly.
  - Added full `WlanBasic.asp` `stWlan` + `stPreSharedKey` radio parsing (`parseHuaweiOntWlanRadios`), `ErrCode` response inspection (`extractOntErrCode`), and separate best-effort `X_HW_AttachConf` Guest/Isolation flags without rate-limit or timer parameters.
- **Simplified Guest Wi-Fi to Pure ON/OFF (`GuestWifiScreen`, `NetworkScreen`, `DashboardScreen`, `RouterControlRepository`):**
  - Temporarily removed Auto-off Timer and Speed Limit controls from Guest Wi-Fi to focus cleanly on reliable Turn ON / Turn OFF, Client Isolation, WPA2 8+ character password validation, live loading indicator, and QR code sharing.
  - Fixed persisted Guest Wi-Fi state restoration across app restarts when no auto-off timer is active.

## [1.6.1] - 2026-12-27 — Huawei ONT Guest Wi-Fi, Phantom Device Elimination & Router Quota Sync Fixes

### Fixed
- **Huawei ONT Guest Wi-Fi (`WeHuaweiDriver`):**
  - Added dedicated `WlanGuestWifi.asp` / `simplewificfg.asp` support (including `UpRateLimit` / `DownRateLimit` speed cap) plus automatic secondary SSID creation via `add.cgi` on `WlanBasic.asp` when no Guest SSID slot exists yet.
  - Replaced invalid `x.IsolationEnable` with Huawei's native `x.X_HW_IsolateEnable` (applied separately so unsupported firmware never aborts Guest Wi-Fi creation), skipped primary (`1`, `5`) and ISP-reserved (`stIspWlan`) SSIDs, and added read-back verification.
- **Eliminated Phantom `MAC: Hidden by Android` Devices (`DeviceDeduplicator`, `RouterControlRepository`, `OfflineLanScanner`, `WeHuaweiDriver`):**
  - Filtered passive LAN sweep results against authoritative router/AP device tables so synthetic `02:A1:...` entries are never injected as standalone `Online` / `New` devices when the router reports real MACs, never resurrect `Offline` devices, and automatically purge stale synthetic rows from Room DB.
  - Hardened `OfflineLanScanner` to require live reachability probes and ignore disconnecting `DELAY` / `PROBE` neighbor states.
  - Enhanced `WeHuaweiDriver` to cross-reference `GetLanUserDevInfo.asp`, `GetLanUserDhcpInfo.asp`, and `getassociateddeviceinfo.asp` (with live RSSI and GET/POST fallback) and tightened `loginOnt()` cookie/error validation.
- **Monthly Quota Router Sync (`WeHuaweiDriver`, `MonthlyQuotaTracker`, `RouterControlRepository`):**
  - Added Huawei EchoLife ONT cumulative traffic byte parsing from `ethinfo.asp` (LAN ports) and `wlaninfo.asp` (Wi-Fi interfaces) via dynamic JS constructor signature inspection, plus VDSL auth before traffic queries.
  - Fixed first-sync baseline handling in `MonthlyQuotaTracker` so a fresh `0.0 GB` plan immediately seeds from the router's live counter instead of displaying `0.0 GB`, while keeping manual baselines intact without double-counting.

## [1.6.0] - 2026-12-27 — Lucide Icons, Preferences & Dynamic Color, One-Click Fixes, Speed Test & Quota Tracking

### Added & Changed
- **Modern Lucide Icon Library (`com.composables:icons-lucide:1.1.0`):**
  - Replaced legacy Material icons across Home, Devices, Network, Protection, More, Bottom Nav, Top Bar, Moods, Guest Wi-Fi, and Preferences with crisp uniform Lucide vector icons.
- **Preferences Sheet & Dynamic App Color (`PreferencesSheet.kt`, `Theme2027.kt`):**
  - Replaced the top-bar Dark/Light and Language buttons with a single **Preferences (`SlidersHorizontal`)** button opening a bottom sheet for Theme Mode, Language (**English** / **العربية** with clean Lucide icons), and **dynamic Material 3 accent colors** powered by **MaterialKolor** (`1.7.1`) + custom HSV **ColorPicker Compose** (`1.1.2`) persisted in DataStore.
- **Home Banner, Health Ring, Speed Test & Extra Cards (`DashboardScreen.kt`, `NetworkToolkitEngine.kt`):**
  - Upgraded the Home hero banner proportions and multi-layer `CalmScoreRing` (external label, gradient arc, glowing leading dot).
  - Made all 4 Quick Action tiles exact equal height (`108.dp`) and removed the duplicate "Current mood" row.
  - Added Family Shield toggle, Guest Wi-Fi status, Monthly Quota snapshot, Smart Tip, and Recent Activity cards below Connected Devices.
  - Rebuilt Speed Test with multi-endpoint download fallback (Cloudflare, OVH, Hetzner, Google CDN), real HTTP POST upload measurement, TCP 443/53/80 ping, and honest error banners.
- **Devices — Separated Groups & 59K Offline IEEE OUI + JmDNS (`DevicesScreen.kt`, `OuiVendorDatabase.kt`, `LanNameResolver.kt`):**
  - Separated Device Groups into a compact **Groups** pill button opening a dedicated `ModalBottomSheet` (create, manage members, timed pause/resume).
  - Bundled 59,219 official IEEE MAC prefixes (`assets/oui_db.txt`, 100% offline), added Private/Randomized MAC detection, and integrated **`org.jmdns:jmdns:3.6.5`** multicast Bonjour discovery + LG webOS/Roku/PlayStation/RTSP probes.
- **Guest Wi-Fi Fix & Speed Limit (`SecondaryFeatureSheets.kt`, drivers, `RouterControlRepository.kt`):**
  - Fixed driver auto-detection, login, response error validation, DataStore persistence, Huawei ONT secondary SSID CGI, WebView fallback, and added a **2–100 Mbps speed limit slider + preset chips**.
- **Protection — One-Click Auto-Fix (`ProtectionScreen.kt`, `RouterAuditorEngine.kt`, drivers):**
  - Added structured `AuditFixType`, driver methods (`setWpsEnabled`, `setWifiChannel`, `setUpnpEnabled`, `setRemoteManagementEnabled`), actionable solution cards with **1-Click Fix** buttons, and **Fix All Safe**.
- **Monthly Plan Auto-Tracking & Auto-Reset (`MoreScreen.kt`, `MonthlyQuotaTracker.kt`, drivers):**
  - Implemented router WAN Rx/Tx byte reading across drivers (handles reboots), persistent cycle bounds, automatic reset on renewal day, manual baseline calibration, **Sync Router**, and interactive **Edit Plan** sheet.
- **Interactive Preview (`docs/design/redesign-templates/v2-interactive-preview.html`):**
  - Added a standalone offline Before & After interactive preview page with inline Lucide SVG icons and fixed hero banner layout.

## [1.5.0] - 2026-12-27 — Calm Home UI Redesign

### Changed
- **Calm Home Visual System (`Theme2027.kt`, `CalmComponents.kt`, `BentoComponents.kt`):**
  - New warm sage + cream palette (`#6BA292` / `#F3F1E8`) with a matching dark theme, soft rounded cards (16–30 dp shapes), gentle shadows, and friendly Arabic-first typography.
  - Rebuilt shared `CalmTopBar` with back arrow on sub-screens, notification button with orange badge dot, light/dark theme toggle, live Arabic ↔ English language toggle, and refresh button (all 48 dp touch targets).
  - Floating bottom navigation now has five tabs: **الرئيسية / Home, الأجهزة / Devices, الشبكة / Network, الحماية / Protection, المزيد / More**.
  - Default theme is now **Light** (Calm cream); the in-app theme toggle still switches to Dark/System.
  - Language toggle uses Android per-app locales (`en` / `ar`) so layout direction switches live between RTL and LTR.
- **Simplified Home (`DashboardScreen.kt`):**
  - Single-screen layout: connection hero card with health ring + download/upload/ping metrics + router model + speed test, four quick actions (pause device, guest Wi-Fi, moods, restart router), and two quick rows (current mood, connected devices).
  - Optional banners for router login, app updates, and reboot reconnect tracker.
- **Moods Sub-screen (`ui/moods/`):**
  - New **الأوضاع / Moods** screen with current mood card + five moods (Normal, Gaming, Streaming, Downloading, Browsing) mapped to the real `SmartModeType` engine, console picker for Gaming, and turn-off action.
  - Selecting a mood updates the Home tile and current mood row immediately.
- **New Tabs (`ui/devices/`, `ui/network/`, `ui/protection/`, `ui/more/`):**
  - **Devices:** new-device review card (Trust / Pause), filter chips (All / Online / Paused / New), device groups, expandable device cards with paused/online/new pills and all existing actions (pause presets, trust, rename, parental group, Wake-on-LAN).
  - **Network:** guest Wi-Fi card with live countdown, extend +30 min, QR and setup links; access points list with signal pills and main router row.
  - **Protection:** health ring with verdict, password/ports/DNS checks, "Run new scan", Family Shield toggle with DNS provider picker and safe-search/DNS pills, and recent activity timeline with Review action.
  - **More:** monthly quota card (usage bar, remaining GB, days left, daily average, renewal day), quick tools (Schedules, Smart Home, Toolkit, Timeline), and settings rows (Router & profile, App updates, General settings).
- **Sub-screens & Resources:**
  - Removed duplicated in-screen back/title headers from Guest Wi-Fi, Schedules, Smart Home, Timeline, Access Points, Audit/Toolkit, and Settings screens now that the shared header provides back navigation and titles.
  - Added all new user-visible strings to both `values/strings.xml` and `values-ar/strings.xml`; technical values (IP, Mbps, dBm, Ping) use isolated LTR rendering with tabular numerals.

## [1.4.1] - 2026-12-27

### Added & Improved
- **Unified Router + Access Points Single-Network View (`RouterControlRepository`, `DeviceDeduplicator`, `DevicesScreen`):**
  - Treats the **Main Router and all Access Points / Extenders as one unified home network**: device refreshes now scan the Main Router, all configured Access Points, and the live local LAN subnet in parallel so devices roaming from the Router to an Access Point always appear online immediately.
  - Added a dedicated **Scan / إعادة البحث** button with a live progress indicator directly in the **Devices** screen header to rescan the entire unified network on demand.
  - **Smart Roaming Identity Merging:** Prevents devices from duplicating or appearing as "New Unknown Devices" when roaming between Main Router and Access Points — automatically recognizes **WDS / range-extender MAC-proxy translation** (identical last 3 MAC octets) and **Android/iOS Private/Randomized Wi-Fi MACs** sharing a specific hostname, preserving custom names, Trusted status, Groups, Categories, and Pause timers.
  - Preserves real hardware MAC addresses during LAN sweeps and keeps currently-paused devices visible even if omitted by the router table, while syncing Pause/Resume across both Main Router and configured Access Points.
  - Displays a clean unified node subtitle (`AP (name)` / `أكسس بوينت`) on device cards when connected via an Access Point without creating separate duplicate entries.

## [1.4.0] - 2026-12-27

### Fixed
- **Huawei ONT Wi-Fi MAC Filter Reliability & Active-SSID Targeting (`WeHuaweiDriver`, `RouterControlRepository`):**
  - Added full JS `\xNN` / `\uNNNN` unescaping and per-SSID **`stAttachConf` (`X_HW_MacFilterPolicy`)** parsing so modern 2025–2026 WE Huawei ONT firmwares (`HG8145V5`, `HG8145X6`, `EG8145V5`, `DN8245V-56`) that declare per-SSID policies instead of a global `var Mode` are properly recognized and safely switched to Blacklist (`0`) before enabling.
  - Queries **`/html/amp/wlaninfo/getassociateddeviceinfo.asp`** (`stAssociatedDevice`) and **`/html/amp/common/wlan_list.asp`** (`stWlanInfo`, excluding ISP hotspot SSIDs) to pinpoint the target device's exact active Wi-Fi SSID (e.g., `SSID-5` on 5 GHz vs `SSID-1` on 2.4 GHz), prioritize it first, and **verify the rule was actually saved on that active SSID** before reporting success.
  - Hardened ONT CGI writes with `Origin` headers, post-write commit settle delay, root-level `/add.cgi` / `/set.cgi` / `/del.cgi` fallback, `x.DeviceAlias` for LAN rules, and lowercase MAC fallback.
  - Surfaces concise router confirmation details (`port`, `en`, `mode`, `saved` SSIDs) directly in the Pause banner and Timeline log so you can immediately verify which filter and SSID enforced the block.

## [1.3.9] - 2026-12-27

### Fixed
- **Critical Huawei ONT Fix — Pausing a Wi-Fi Phone No Longer Disconnects Wired LAN Devices (`WeHuaweiDriver`):**
  - Strictly isolates **Wi-Fi blocking** (`wlanmacfilter.asp`) from **Wired Ethernet LAN blocking** (`macfilter.asp`) based on the target device's actual router port (`WIFI`/`SSID` vs `ETH`/`LAN`), so pausing a Wi-Fi phone never touches the Ethernet LAN filter (preventing wired receivers/TVs from being disconnected).
  - Enforces an ironclad **`isConfirmedBlacklist` (`modeRaw == "0"`)** guard: never enables `MacFilterRight=1` or `WlanMacFilterRight=1` unless a fresh read-back explicitly confirms Blacklist mode (`0`), eliminating any possibility of accidentally activating an unparsed/Whitelist LAN filter.
  - Added support for Huawei ONT `enableWlanMacFilter`, `stWMacFilter` / `stWlanMacFilter`, unquoted JS values, and `SSID1`/`SSID5` fallback formats so Wi-Fi clients are genuinely blocked on `wlanmacfilter.asp`.

## [1.3.8] - 2026-12-27

### Fixed
- **Huawei ONT Pause Device "Whitelist Mode" False Warning (`WeHuaweiDriver`):**
  - Fixed an issue on WE Huawei ONT routers (`HG8145V5` / `DN8245V-56`) where the router's MAC filter is **OFF (`enableFilter = '0'`)** while its unused default policy is `Mode = '1'` (Whitelist), causing Pause Device to open the admin WebView instead of blocking directly.
  - Now safely switches the unused policy to **Blacklist (`0`)** *before* enabling the filter (with an automatic rollback guard so an active Whitelist is never touched or enabled by accident), and tightens `var enableFilter` / `var Mode` parsing so unrelated JS expressions never falsely trigger Whitelist mode.

## [1.3.7] - 2026-12-27

### Improved
- **Smart Game Mode Console Verification & Live Status (`SmartModesEngine`, `DashboardScreen`, `RouterControlRepository`, `OuiVendorDatabase`):**
  - Performs a **live router check** when tapping **Game Mode** to verify in real time whether your console is online.
  - Displays a prominent **active console badge** with the exact detected console name (e.g., `PS5`, `Xbox`, `Switch`) when Game Mode activates.
  - **Refuses to activate Game Mode** if the console is turned off (**Offline**) or **Paused**, clearly showing the console's name and status (`الكونسول مقفول` / `Console Offline`) instead of falsely activating.
  - If no console is found on the network, clearly tells you no console was detected and offers a **1-tap "Select My Console"** picker that permanently tags your console and activates Game Mode immediately.
  - Expanded offline OUI database with modern PlayStation 4/5, Xbox, and Nintendo Switch prefixes plus Arabic & English console name detection (`PS4`, `PS5`, `بلايستيشن`, `اكس بوكس`, `نينتندو`, `Steam Deck`, `ROG Ally`, `Legion Go`).

## [1.3.6] - 2026-12-27

### Fixed
- **Device Pause Actually Cuts Internet (`WeHuaweiDriver`, `WeZteDriver`, `TpLinkDriver`, `OpenWrtDriver`, `RouterControlRepository`):**
  - **Huawei EchoLife ONT (`HG8145V5`, `EG8145V5`, `HG8245H`, `DN8245V-56`):**
    - Fixed the root cause where `add.cgi` added a MAC rule while the router's global MAC filter switch (`WlanMacFilterRight` / `MacFilterRight`) remained OFF (`0`), causing paused devices to keep full internet access.
    - Now explicitly enables the global MAC filter switch in Blacklist mode (`0`) while safely refusing to overwrite Whitelist (Allow-list) mode (`1`).
    - Blocks across **all active Wi-Fi SSIDs** (both 2.4 GHz `SSID-1` and 5 GHz `SSID-5`, parsed dynamically from the router) with `x.Enable=1` and a fresh one-time `hwonttoken` per write, **and** applies the Layer-2 LAN/Bridge MAC filter (`macfilter.asp`) so wired Ethernet devices and clients behind external Access Points are cut off immediately too.
    - Adds mandatory **read-back verification** after every block/unblock so the app never falsely displays "Paused" if the router rejected the rule or hit its rule limit; cleanly turns the filter switch back off when the last blocked device is resumed.
    - Eliminates back-to-back double login on Huawei ONTs by checking session liveness before re-authenticating.
  - **Huawei VDSL JSON (`HG630 V2`, `HG633`, `DG8045`):** Uses native `/api/ntwk/macfilter` rules with CSRF refresh, JSON error checking, and read-back verification.
  - **WE ZTE (`H168N`, `H188A`, `H108N`) & TP-Link / OpenWrt:** Refreshes session tokens, sends required `Enable=1` / `Policy=Discard` / `MACAddress` fields, validates router error responses (`IF_ERRORSTR`, `error_code`), and guards against pausing placeholder synthetic MACs.

## [1.3.5] - 2026-12-27

### Fixed
- **Crash-Proof Router Reboot & Thread Safety (`RouterHttpClientFactory`, `RouterControlRepository`, `RouterAdminWebViewScreen`, `MainActivity`):**
  - Fixed `InMemoryCookieJar` unsynchronized list mutations that could throw `ConcurrentModificationException` when rebooting during concurrent refreshes.
  - Wrapped `rebootMainRouter()` completely in `withContext(Dispatchers.IO)` and safe error handling, added `CoroutineExceptionHandler` to the repository coroutine scope so dropped Wi-Fi sockets never crash the app, and launched reboots on `Dispatchers.IO` from `MainActivity`.
  - Wrapped `WebView` creation in `RouterAdminWebViewScreen` with a safe fallback UI (**Open in Browser**) so WebView provider failures never crash the app.
  - Fixed premature reconnect detection (previously exiting after 6s before a Huawei ONT even dropped Wi-Fi) with a true **2-phase tracker**: wait for router to drop offline → wait for 2 consecutive live responses → automatically refresh device list.

### Added
- **Full-Screen Live Router Reboot Countdown (`RouterRebootScreen`, `NetworkStatusSummary`):**
  - Immediately shows a dedicated full-screen progress screen with an animated circular timer (`MM:SS` + estimated seconds remaining), horizontal progress bar, 3-step tracker (*Sending command → Restarting router & Wi-Fi → Back online*), timeout retry controls, and a **Hide & continue in background** option (with a clickable mini progress banner on Home to bring it back).

## [1.3.4] - 2026-12-27

### Added
- **Group Dropdown Picker (`DevicesScreen`, `RouterControlRepository`):**
  - Pick an existing group from a clean dropdown menu (or quick chips) when editing any device — zero retyping — or choose **+ Create new group** whenever you need a new one. Empty saved groups stay persisted in the dropdown.
- **Timed Pause & Guaranteed Auto-Resume for Devices and Groups (`DeviceResumeWorker`, `RouterControlDatabase` v2, `WeHuaweiDriver`, `MikroTikDriver`):**
  - Tap **Pause** on any individual device or group and choose **15 min / 30 min / 1h / 2h / 4h** or **Pause until I turn it back on**.
  - Persists `blockedUntilMillis` in Room (with safe non-destructive `MIGRATION_1_2`) and schedules both an in-app coroutine timer and a background **`WorkManager` (`DeviceResumeWorker`)** job with automatic retry so devices reliably reconnect even if the app was closed or the phone briefly left Wi-Fi.
  - Fixed Huawei EchoLife ONT (`HG8145V5`/`EG8145V5`) and MikroTik `unblockDevice` to actually delete the matching MAC filter / firewall drop rule (`del.cgi` / `DELETE /rest/ip/firewall/filter/{id}`), guaranteeing timed pauses reconnect on real hardware.
- **Connect Alerts for Any Network (`AnomalyDetector`, `NotificationHelper`, `SettingsScreen`):**
  - Instant notification whenever a device connects to **any** of your networks (main Wi-Fi, Guest Wi-Fi, or Access Points) or switches between them, with quick **Block** / **Trust** actions and simple Settings toggles for **Alert When Any Device Joins** and **Background Live Guard**.

### Improved
- **Simplified, Non-Technical Devices UI (`DevicesScreen`):**
  - Plain-language device types, friendly status pills (`Online`, `New`, `Paused`, `25m left`), live countdown badges, auto-resume notes, and collapsible **More details** for IP, MAC, band, and Wake-on-LAN.

## [1.3.3] - 2026-12-27

### Fixed
- **Family Shield DNS Refresh for Already-Connected Devices (`AdultContentShieldEngine`, `RouterControlRepository`, `DashboardScreen`, `OpenWrtDriver`, `MikroTikDriver`):**
  - Fixed satellite receivers, Smart TVs, and other already-connected devices staying stuck on stale Family Shield DNS after disabling or changing Family Shield.
  - `setAdultContentShield` now auto-detects the router driver and re-authenticates before applying DNS changes, flushes router DNS cache / conntrack on MikroTik and OpenWrt, and immediately prompts with a 1-tap **Apply New DNS to All Devices (Reboot Router)** dialog & inline card action to clear all active DHCP DNS leases and NAT sessions.
- **Zero Duplicate Devices When IP Changes (`DeviceDeduplicator`, `OfflineLanScanner`, `RouterControlRepository`, All Drivers):**
  - Added canonical [`DeviceDeduplicator`](app/src/main/java/com/routercontrol/app/core/network/DeviceDeduplicator.kt) normalizing MAC addresses and collapsing duplicate entries when a device changes DHCP IP (preferring the active Online IP while preserving custom names, trust, block, and parental group flags).
  - Fixed `known_devices` IP-fallback matching accidentally copying a device's custom name onto another real MAC after DHCP reused its old IP, and pruned obsolete synthetic-MAC (`02:A1:...`) rows from Room.
  - Filtered expired (`0x0`) and `FAILED`/`STALE` ARP table rows in `OfflineLanScanner` so old IPs never linger alongside a device's new IP, and upgraded Huawei ONT/VDSL, ZTE, OpenWrt, MikroTik, and TP-Link parsers to deduplicate automatically.

## [1.3.2] - 2026-12-27

### Fixed
- **Huawei ONT Device Names (`WeHuaweiDriver`):**
  - Fixed `parseHuaweiOntUserDevices` mistakenly displaying the router's connection uptime `Time` field (`0:1`, `0:2`, etc.) as the device name whenever `HostName` was empty.
  - Added per-argument JS hex/unicode unescaping (`\xHH`, `\uHHHH`), `UserDevAlias` (index 13) priority, and `GetLanUserDhcpInfo.asp` (`DHCPInfo`) hostname merging so real router aliases and DHCP names always win.
- **LAN Name Sanitization & Vendor Detection (`LanNameResolver`, `OfflineLanScanner`, `OuiVendorDatabase`):**
  - Added shared `isMeaningfulHostname` / `isGenericDhcpPlaceholder` validation so router metadata (`0:1`, `0:2`, durations, status tokens, MACs, IPs) never blocks mDNS, NetBIOS, SSDP, or self-phone discovery.
  - Fixed Ethernet devices falling back to `"Wi-Fi Device"` and expanded offline OUI prefixes (TP-Link / Tapo smart plugs, Xiaomi, Smart Innovation) plus LG smart appliance detection.

## [1.3.1] - 2026-12-27

### Fixed
- **Native Huawei EchoLife HG8145V5 (GPON / Fiber ONT) Support (`WeHuaweiDriver`):**
  - Added full native Huawei ONT web protocol (`/asp/GetRandCount.asp`, `/login.cgi` with Base64 password + `x.X_HW_Token`, `/html/bbsp/common/GetLanUserDevInfo.asp` with `\xHH` JS hex unescaping for real device hostnames & MACs, `/html/ssmp/reset/set.cgi` `ResetBoard` 1-tap reboot, MAC filtering, and Family DNS).
- **Router Reboot & Auto-Detection (`GenericRouterDriver` fallback):**
  - Fixed `AUTO` / `GENERIC` profiles failing reboot with a dead-end `"Open router admin WebView to reboot"` snackbar and starting a false reboot countdown.
  - Added live HTTP + HTTPS vendor auto-detection (`RouterDriverRegistry.autoDetect`) with stronger WE Huawei (`HG630/HG633/DG8045/DN8245V`), WE ZTE (`H168N/H188A/H108N/H288A`), and TP-Link fingerprinting, plus automatic re-login before reboot.
  - Built the in-app **Smart Router Admin WebView** (`RouterAdminWebViewScreen`) with RFC1918-only local self-signed HTTPS support, HTTP/HTTPS switcher, HTTP Basic Auth, and 1-tap **Auto-Fill Login**, automatically launched whenever a router requires WebView fallback (and directly accessible from Settings).
  - Fixed `SnackbarHost` overlapping the bottom `FloatingPillNavBar`.
- **Real LAN Device Names on Android 10–15 (`LanNameResolver` + `OfflineLanScanner`):**
  - Added 100% offline multi-protocol device name & hardware MAC discovery: **unicast mDNS reverse PTR (`:5353`)**, **NetBIOS NBNS Node Status (`:137` — hostname + real MAC)**, **SSDP / UPnP XML (`friendlyName`)**, **Samsung Smart TV (`:8001`)**, **Chromecast/Android TV (`:8008`)**, **Apple `lockdownd` (`:62078`)**, **HTTP `<title>`**, **`ip neigh` fallback**, and local phone self-identification (`Build.MANUFACTURER` + `Build.MODEL`).
  - Expanded LAN scan range from `.1..64` to full `/24` (`.1..254`) so DHCP clients on `.100–.254` are discovered and named cleanly.
- **In-Place APK Update Signing Verification (`GitHubReleaseUpdater` & CI):**
  - Added pre-flight signing certificate comparison before launching Android's PackageInstaller so mismatched keys show a clear explanation instead of Android's cryptic `"App not installed"` failure.
  - Hardened `.github/workflows/release.yml` base64 keystore decoding (`tr -d '\r\n '`) and added certificate SHA-256 verification + missing-keystore warning.

## [1.3.0] - 2026-12-27

### Added
- **Upgraded Smart Home Integration Center (`SmartHomeScreen`):**
  - Fixed Android LAN discovery for **Amazon Alexa** by acquiring `WifiManager.MulticastLock` + running `RouterMonitorService` Foreground Service when the Local Smart Bridge is enabled, plus a direct **Open Alexa App** button and live bridge IP:Port status.
  - Added **Google Home & Google Assistant** dynamic shortcut publisher (`GoogleHomeShortcutPublisher`) with 1-tap **Sync Shortcuts** and **Open Google Home App** buttons.
  - Added interactive **Exposed Smart Devices** live test toggles inside the Smart Home screen (Router Restart, Home Wi-Fi, Guest Wi-Fi, 4 Smart Modes, Family Shield, and every discovered Access Point).
  - Added ready-to-deploy free Cloudflare Worker (`cloud-bridge/google-home-worker.js`) implementing official Google Home `SYNC / QUERY / EXECUTE` intents for native **"Works with Google"** devices inside the Google Home app.

## [1.2.1] - 2026-12-27

### Improved
- **Instant Direct APK Download Link & QR Code:** GitHub Releases now also publish a permanent `RouterControl-latest.apk` asset so scanning the QR code or clicking the Download button downloads the APK immediately without visiting the Releases page.

## [1.2.0] - 2026-12-27

### Added
- **Automatic Update Check on Every App Launch:** Automatically checks GitHub Releases silently whenever you open Router Control.
- **Home Screen Live Update Banner:** When a newer release is available, displays a prominent top banner card on the Dashboard with a 1-tap **Install Update** button, live download progress bar, SHA-256 verification, and in-place Android upgrade.

### Improved
- **Complete 2027 UI & Icon Overhaul:**
  - Standardized all icons with new **BentoIconBadge** squircle containers (`40dp` container / `20dp` icon) and strict `16dp–18dp` leading button icons with compact button padding.
  - Replaced cramped Quick Action buttons with custom **BentoQuickTile** cards so Arabic and English labels never clip or wrap awkwardly.
  - Redesigned **FloatingPillNavBar** with symmetrical `weight(1f)` tabs, crisp `20dp` icons, `10sp` single-line labels, and `navigationBarsPadding()` so it never overlaps Android's bottom gesture bar.
  - Fixed crowded headers, AP action rows, Devices filter chips, Settings Passkey buttons, and Onboarding bottom bar insets across narrow 360dp phones and RTL Arabic layouts.

## [1.1.0] - 2026-12-27

### Added
- **4-Step Interactive First-Launch Onboarding Wizard:**
  1. Language selector (**English LTR** / **Arabic RTL**) applied instantly.
  2. Theme selector (**True OLED Dark** / **Warm Porcelain Light** / **System**) with live preview.
  3. Single-screen **All Features Showcase** in 2027 Bento UI.
  4. **Auto-Detect Router IP & Login** with Google Password Manager & Samsung Pass autofill/save.
- **On-Demand Speed & Ping Test:** Replaced continuous background speed polling with a strictly **on-demand Speed Test button** so Router Control consumes **0% internet quota** and causes **0% ping/router impact** when idle.

### Changed
- Removed Demo Simulation Mode (`DemoRouterDriver`) so the app connects directly to your real router and local network out of the box.
- Renamed the Smart Home Quick Action button from `Alexa/GHome` to **Smart Home**.

## [1.0.2] - 2026-12-27

### Added
- **Google Password Manager & Samsung Pass Integration (Android Credential Manager):**
  - Automatically prompts to save main router and individual Access Point credentials (`username@ip`) into **Google Password Manager**, **Samsung Pass**, or any installed Passkey/Credential Provider when tapping **Test & Save** (while preserving offline **Android Keystore AES-256-GCM** storage).
  - Added 1-tap **Auto-Fill (Google / Samsung Pass)** buttons in both the Main Router Profile settings and the Access Point login dialog.

## [1.0.1] - 2026-12-27

### Added
- **1-Tap Adult Content Blocker (Family Shield)** on the main Dashboard with instant toggle & 4 trusted zero-account Family DNS providers:
  - **AdGuard Family (`94.140.14.15` / `94.140.15.16`)** — Adult block + Ad block + SafeSearch enforcement.
  - **Cloudflare Family (`1.1.1.3` / `1.0.0.3`)** — Fastest global Adult + Malware block.
  - **CleanBrowsing Family (`185.228.168.168` / `185.228.169.168`)** — Strict Adult + SafeSearch filter.
  - **OpenDNS FamilyShield (`208.67.222.123` / `208.67.220.123`)**.
- Added `setDnsServers()` support across `RouterDriver` implementations (WE Huawei, WE ZTE, OpenWrt, MikroTik, Demo) with graceful manual DNS guidance fallback.
- Exposed **"Family Shield"** switch inside the offline **Alexa Local Smart Bridge**.

## [1.0.0] - 2026-12-27

### Added
- **2027 Spatial Tactile Glass & Expressive Bento UI** (`Kotlin 2.0` + `Jetpack Compose` + `Material 3`), brand palette derived from `assets/brand/logo.png`, with **System / Light (Porcelain) / True OLED Obsidian Dark** themes and instant **Arabic (RTL) & English (LTR)** switching.
- **Multi-Vendor `RouterDriver` Suite:** WE Huawei (`HG630/HG633/DG8045/DN8245V`), WE ZTE (`H168N/H188A/H108N`), TP-Link/Mercusys, OpenWrt (LuCI JSON-RPC), MikroTik (RouterOS v7 REST), Universal Offline LAN Scanner (`GenericRouterDriver`), and full-featured Offline Demo Simulation (`DemoRouterDriver`).
- **Auto Gateway Discovery & Hardware-Backed Encryption:** Automatic Gateway IP detection (`ConnectivityManager`), Android Keystore (`AES-256-GCM`) encrypted credentials, and optional Biometric Lock (`BiometricPrompt`).
- **Device Control, Intruder Alerts & Speed Anomalies:** One-tap disconnect/reconnect, offline OUI vendor & device-type lookup, instant high-priority intruder notifications with `[Block]` / `[Trust]` actions, and EMA + threshold abnormal speed detection.
- **Multi-Access Point Auto-Discovery, Independent Encrypted Login & Placement Radar:** Auto-discovers Access Points/Repeaters/Mesh nodes, prompts and stores separate encrypted credentials per AP (or shares main router creds), supports independent AP reboot, evaluates backhaul signal (`-55` to `-67 dBm` Sweet Spot), and provides an interactive live Placement Radar.
- **4 Smart Network Modes (`Game`, `Streaming`, `Downloading`, `Browsing`):** Auto-detects consoles (PS5/PS4/Xbox/Switch/Steam Deck) & Smart TVs, prioritizes QoS/bandwidth, tracks Ping/Jitter, and auto-exits Downloading Mode when finished.
- **Timed Guest Wi-Fi & Instant QR Code:** Configurable auto-off timer (30m–4h), client isolation, instant offline ZXing QR code, and `+30m` extend action.
- **Router Auditor (Health Score 0–100):** Evaluates Wi-Fi encryption, WPS, default credentials, open gateway ports, 2.4 GHz channel congestion graph, DNS & Family Safe DNS latency, and VDSL line health (SNR/Attenuation).
- **Monthly Quota Tracker, Parental Groups, Pro Network Toolkit (WoL/Ping/Ports), Smart Schedules, Security Timeline & Encrypted AES-256-GCM Backup/Restore.**
- **100% Offline Alexa & Google Home Support:** Google Assistant App Actions (`shortcuts.xml`) + embedded offline Alexa Local Smart Bridge (SSDP/UPnP Hue v1 emulator) covering the main router, every Access Point, Guest Wi-Fi, and all 4 Smart Modes.
- **Opt-In Remote Control (From Work / 4G-5G):** Disabled by default; supports Auto Local ↔ Remote switching via WireGuard/Tailscale VPN, HTTPS-only DDNS, or Home Hub Relay.
- **Jetpack Glance 2027 Bento Home Screen Widget & Quick Settings Tiles** (`Game Mode`, `Guest Wi-Fi`, `Reboot Router`).
- **Live In-Place APK Updates via GitHub Releases (`madalee100/RouterControl`)** with SHA-256 verification and automated GitHub Actions CI + Release workflows.
- **GNU GPLv3 (`LICENSE`)** & `NOTICE` (`Copyright (C) 2026 MADA`).

### Verified
- All JVM unit tests (`testDebugUnitTest`) passed.
- Android Release Lint (`lintVitalRelease`) passed.
- Produced minified Release APK (`app-release.apk`, 3.46 MB) and Debug APK (`app-debug.apk`, 22.39 MB).
