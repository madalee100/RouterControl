# Supported Routers & Driver Architecture

Router Control uses a modular **RouterDriver Adapter Architecture** (`RouterDriverRegistry`) with automatic HTTP/HTTPS probing, vendor fingerprinting, and graceful offline fallbacks.

## Supported Drivers

| Driver | Models / Firmware | Native Capabilities |
| :--- | :--- | :--- |
| **WE / Huawei** (`WeHuaweiDriver`) | HG630 V2, HG633, DG8045, DN8245V, **EchoLife HG8145V5 (`TEDATA2` Fiber ONT)** | Login, Connected Devices, MAC Filter Block/Unblock, Reboot, Wi-Fi Toggle, Guest Wi-Fi (ON/OFF + Isolation + Live/QR Sync), Family DNS, VDSL/Fiber Line Health |
| **WE / ZTE** (`WeZteDriver`) | ZXHN H168N (V3.1 / V3.5), H188A, H108N | Login, Connected Devices, MAC Filter Block/Unblock, Reboot, Wi-Fi Toggle, Guest Wi-Fi, Family DNS |
| **TP-Link / Mercusys** (`TpLinkDriver`) | Archer / WR / Deco / Mercusys HTTP API | Login, Devices, MAC Block/Unblock, Reboot, Wi-Fi Toggle, Guest Wi-Fi, QoS |
| **OpenWrt** (`OpenWrtDriver`) | LuCI JSON-RPC (`/cgi-bin/luci/rpc`) | Full native Devices, Firewall MAC Block, Reboot, Wi-Fi, Guest Wi-Fi, SQM/CAKE QoS, DNS |
| **MikroTik** (`MikroTikDriver`) | RouterOS v7 REST API | Full native DHCP Leases, Firewall Drop Rules, Reboot, Simple Queue QoS, DNS |
| **Universal (Generic)** (`GenericRouterDriver`) | Any Router Worldwide | 100% Offline LAN Scanner (ICMP/ARP/OUI), Intruder Alerts, Multi-AP Placement Radar, Pro Toolkit, Manual DNS Guide |

## Setting Up Your Router

1. Connect your Android phone to your home Wi-Fi.
2. Open **Settings → Router Connection & Profile**.
3. Tap **Auto** to automatically detect your Gateway IP (for example, `192.168.1.1` or `192.168.100.1` on Huawei fiber ONTs).
4. Select your router brand (or choose **AUTO** to auto-probe both HTTP and HTTPS endpoints).
5. Enter your router admin username and password and tap **Test & Save** — credentials are stored locally and encrypted with **Android Keystore (AES-256-GCM)**.

---

## Hardware-Verified Notes: Huawei EchoLife HG8145V5 (`TEDATA2` / WE Egypt)

Guest Wi-Fi **Turn ON / Turn OFF** (including hidden guest slot removal and anti-hang hardening), live status sync, **Client Isolation**, complex WPA2 password generation, offline QR sharing, and **Hybrid Multi-Device Relay Sync** (Google Home / Alexa ↔ Relay Hub ↔ Controller) are verified on real **Huawei EchoLife HG8145V5** hardware (`TEDATA2` firmware, `https://192.168.100.1/`) through **`v1.8.9`**.

### Key Technical Details (For Contributors & Maintainers)
- **Dedicated Cookie-less HTTP Client (`CookieJar.NO_COOKIES`):** Huawei ONT login (`POST /asp/GetRandCount.asp` and `POST /login.cgi`) strictly requires `Cookie: Cookie=body:english:id=-1` and a Base64-encoded password, returning `Set-Cookie: Cookie=sid=...`. `WeHuaweiDriver` uses a dedicated `ontClient` with an explicit synchronized `ontSessionCookie` interceptor so OkHttp's `CookieJar` never overwrites the login header with stale `sid=` cookies or corrupts sessions on `HTTP 403`/`404` responses.
- **Session Verification (`hasActiveOntSession()`):** Active sessions are verified strictly against `WlanBasic.asp?2G` containing an authenticated `hwonttoken`. Unauthenticated probes like `GetRandToken.asp` return tokens even when logged out and must **not** be used to verify login state (otherwise CGI writes fail with `HTTP 403`).
- **Guest SSID Creation (`Turn ON`):**
  1. `POST /addcfg.cgi?y=InternetGatewayDevice.LANDevice.1.WLANConfiguration&RequestFile=html/amp/wlanbasic/WlanBasic.asp` with `y.LowerLayers=InternetGatewayDevice.LANDevice.1.WiFi.Radio.1`.
  2. 5-node `POST /set.cgi?c1=WLANConfigAction&w=WifiCoverSetWlanBasic&y=<domain>&k=<domain>.PreSharedKey.1&c2=WLANConfigAction&RequestFile=html/amp/wlanbasic/WlanBasic.asp`.
  3. Apply `X_HW_IsolationEnable` + `X_HW_PortIsolation` on `X_HW_AttachConf`. Do **not** set `X_HW_GuestNetwork=1`, because WE's `TEDATA2` firmware hides SSIDs with that flag from the router's own **2.4G Basic Network Settings** WebUI.
- **Guest SSID Removal (`Turn OFF`):** Clear `X_HW_GuestNetwork=0` on detected guest slots (or the primary non-ISP slot `2..4` if hidden), disable the radio immediately (`Enable=0`, `SSIDAdvertisementEnabled=0` via `WLANConfigAction`/`WifiCoverSetWlanBasic`), run Huawei's 2-step `ParallelDelSsid` + `del.cgi?RequestFile=html/amp/wlanbasic/WlanBasic.asp` removal, and also check `WlanGuestWifi.asp` / `simplewificfg.asp` if no slot was visible. `disableGuestWifi()` returns `DriverActionResult` and never claims success unless the router confirms disable/removal (`actionRes.success && !live.guestWifiEnabled`).
- **Hidden Guest Slot & `ErrCode = 0xf7603001` (`v1.8.6`–`v1.8.8`):** Confirmed on real `HG8145V5` hardware: if a Guest SSID already exists on the ONT (e.g., hidden from `WlanBasic.asp?2G` so only `slots=2` — SSID-1 & SSID-5 — are listed), `addcfg.cgi`/`add.cgi` rejects with `0xf7603001` (duplicate SSID). `WeHuaweiDriver` merges `WlanBasic.asp` + `wlan_list.asp` (`mergeOntWlanRadios()`), supports single-quoted JS constructors (`stWlanWifi`/`stWlanData`), checks `WlanGuestWifi.asp` whenever no guest slot is found in `WlanBasic.asp`, and breaks immediately on `0xf7603001` instead of retrying.
- **Live Status Sync & Anti-Hang Guards (`v1.8.8`):** `getGuestWifiStatus()` reads `WlanBasic.asp?2G` + `wlan_list.asp` (with `WlanGuestWifi.asp` fallback). To prevent infinite loading stalls and single-session lockouts on Huawei ONTs, `ontClient` enforces `8s` socket timeouts + `10s` `callTimeout`, `startGuestWifi()`/`disableGuestWifi()` enforce a `25s` `withTimeoutOrNull` cap, `setOntGuestWifi()` targets only detected slots or the primary non-ISP slot (avoiding 40+ sequential CGI calls), and background `refreshAll()` polling is paused while `_isTogglingGuestWifi` is active.
- **Hybrid Multi-Device Sync, QR Password Sync & Validations (`v1.8.9`):** Because Huawei ONT firmware enforces a single-session lockout when two devices hit `https://192.168.100.1/` concurrently, a paired `CONTROLLER` on Home Wi-Fi toggles Guest Wi-Fi directly on the local router first and then sends a status-only `SYNC_GUEST_STATE` command (restricted to paired controllers, with automatic `QUERY` fallback on older Hubs) so the Active Home Relay Hub updates its local state and Cloud Bridge `lastState` with **zero second router hit**. When Google Home / Alexa turns Guest Wi-Fi ON via the Relay Hub, `RouterLiveStateSnapshot` carries `guestSsid`, `guestPassword`, and `guestClientIsolation` back to Controllers so the **QR Code** stays accurate (`guestPassword` is cleared to `""` whenever OFF and is never exposed to Google Home or Alexa; zero Cloudflare Worker changes required). Inbound `SET_GUEST_WIFI` commands perform check-before-act idempotency (preventing duplicate SSIDs or overwriting an active Controller's password), validate SSID sanitization (`1–32` UTF-8 bytes) and WPA2-PSK passwords (`8–63` printable ASCII chars, rejecting `;:\"'&` and control chars), apply a `15s` local-write grace window + automatic self-healing when router ground truth disagrees with Cloud `lastState`, and send a non-blocking post-`HELLO` live `STATE_PUSH` (`10s` timeout) when the Relay Hub reconnects.
- **Write Headers & Retries:** Omit the `Origin` header on ONT CGI write requests and perform a single automatic re-login retry via `fetchOntPageTokenAuthenticated()` if a session expires (`HTTP 403`).
- **Guest Wi-Fi Scope:** As of `v1.8.9`, Guest Wi-Fi focuses strictly on reliable ON/OFF, Client Isolation, complex password generation, QR sharing, and bidirectional Relay Hub sync (the temporary `"Already on? Turn off on router"` workaround button has been removed). Auto-off Timer and Speed Limit are planned to be re-introduced separately without altering core ON/OFF stability.
- **Reboot (`ResetBoard`) Hardening:** `rebootOnt()` sends `POST` with a fresh per-attempt `hwonttoken` / `onttoken`, omits the `Origin` header, sets `Connection: close`, disables OkHttp `retryOnConnectionFailure`, performs a single automatic re-login retry on `HTTP 403` / session expiry, verifies `ErrCode`, clears `ontSessionCookie` after reboot, and checks these endpoints in order:
  1. `POST /set.cgi?x=InternetGatewayDevice.X_HW_DEBUG.SMP.DM.ResetBoard&RequestFile=html/ssmp/reset/reset.asp`
  2. `POST /html/ssmp/reset/set.cgi?x=InternetGatewayDevice.X_HW_DEBUG.SMP.DM.ResetBoard&RequestFile=html/ssmp/reset/reset.asp`
  3. `POST /html/ssmp/accoutcfg/set.cgi?x=InternetGatewayDevice.X_HW_DEBUG.SMP.DM.ResetBoard&RequestFile=html/ssmp/accoutcfg/ontmngt.asp` (fallback if `ontmngt.asp` exists; token parser also falls back to `id="onttoken"` / `index.asp`).
- **Reboot Connection Drops & Polling Guard:** Confirmed on real **Huawei EchoLife HG8145V5** hardware: `ResetBoard` executes the reboot and immediately aborts/resets the active TCP/TLS socket before returning an HTTP response. Previously, treating that `IOException` as failure caused the app to open the embedded WebView right as the router went down, showing `net::ERR_CONNECTION_ABORTED`. `rebootOnt()` now detects drop `IOException`s (`EOFException`, `SocketException`, `SocketTimeoutException`, `InterruptedIOException`, `ProtocolException`, `SSLException`) and performs a 2-stage reachability probe against `/asp/GetRandCount.asp` (~1.5s, then +2.0s) before treating the drop as a failure. While a reboot is active (`SENDING` / `WAITING_DOWN` / `REBOOTING`) or the embedded Router Admin WebView is open, background `refreshAll()` polling is paused to avoid session lockouts and dropped connections.

---

## Troubleshooting Tips

- **Gateway IP differs on Fiber ONTs:** Many WE/Huawei fiber routers use `https://192.168.100.1` instead of `http://192.168.1.1`. Use **Auto** detection or enter the IP printed on the router label.
- **`net::ERR_CONNECTION_ABORTED` on `https://192.168.100.1/` during Reboot:** Huawei ONTs immediately drop/abort active HTTP/HTTPS sockets when a reboot begins or when overlapping requests hit the embedded web server. Wait 60–90 seconds for the router to finish restarting, then tap **Retry** (keep `HTTPS` on EchoLife ONTs instead of forcing `HTTP`). If reboot falls back to the embedded WebView, the hint now displays the exact diagnostic reason (e.g., `h403`, `notok`, `reauth_fail`, or session busy) instead of a generic "unsupported" message.
- **Active Admin Session Lockout:** Some Huawei/ZTE firmwares reject overlapping logins if the router's web panel is open in another browser tab. As of `v1.8.9`, paired Controllers and Home Relay Hubs avoid colliding on the router via local-first control + status-only `SYNC_GUEST_STATE` (and fallback through the Relay Hub if a local session is busy); if you also have the router WebUI open in a browser, close that tab, wait 30–60 seconds, and retry.
- **Guest Wi-Fi SSID & Password Rules:** Guest SSIDs are sanitized to `1–32` UTF-8 bytes without control characters. WPA2-PSK passwords must be `8–63` printable ASCII characters and cannot contain `;:\"'&` or control characters. The built-in **Generate strong password** button creates 14-character passwords using router- and QR-safe symbols (`@#$!*-_?`).
- **No Native Driver Yet?** Choose **Generic (Universal)** to keep full offline LAN discovery, OUI vendor lookup, intruder alerts, Multi-AP Placement Radar, and diagnostic tools working on any router.
