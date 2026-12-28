# Alexa, Google Home & Optional Remote Access

## Professional Cloud-to-Cloud Smart Home (Google Home & Amazon Alexa)

Router Control uses an **opt-in Cloud-to-Cloud Smart Home architecture** designed around strict privacy and **zero background battery drain on your primary phone**:

- **Primary Phone → Controller Role (Default):** Runs **zero** background services, **zero** WebSockets, and **zero** Wi-Fi locks. Use it to choose which dedicated home device acts as your **Active Relay**, monitor relay battery/temperature, customize exposed router features, and link Google Home or Amazon Alexa.
- **Dedicated Old Phone (e.g., Redmi Note 7) → Home Relay Hub (24/7):** Keeps an encrypted outbound WebSocket (`wss://`) to your Cloudflare Workers bridge with **zero open router ports** (100% CGNAT-safe for WE / Telecom Egypt and all ISPs). Your router admin password stays encrypted locally inside Android Keystore and **never leaves your home LAN**.
- **Official Device Schemas & Honest Capabilities:**
  - **Google Home:** Exposes your router as an official `action.devices.types.ROUTER` (`NetworkControl` + `Reboot` with voice confirmation protection) **plus visible clickable `SWITCH` tiles** in the Google Home app for **`Guest Wi-Fi`** (`guest-wifi`) and momentary **`Restart Router`** (`router-reboot`) — because Google Home renders no touch controls for `ROUTER` `NetworkControl`/`Reboot` traits alone. Supports **Android App Flip** one-tap account linking.
  - **Amazon Alexa:** Exposes an official `ROUTER` device via Smart Home Skill v3 (`Alexa.ToggleController`, `Alexa.ModeController`, `Alexa.EndpointHealth`, and `Router Restart` scene trigger) — plus **App-to-App Account Linking**.
  - Only controls natively supported by your active router driver are advertised (for example, Huawei `HG8145V5` ONT exposes Reboot, Guest Wi-Fi, Family Shield DNS, and Speed Test without advertising unsupported main-Wi-Fi kill switches or stub QoS).

> **Personal Use & Safety Tips (Google Home):**
> - **No company profile required** for personal use / testing — keep the integration in `DRAFT` (`[test] Router Control`).
> - **Every user deploys their own bridge:** No personal Cloudflare URLs, Google Home project IDs, or OAuth secrets are included in the repository.
> - **Re-sync after Worker updates:** Say *"Hey Google, sync my devices"* (or unlink/relink `[test] Router Control`) to load new tiles.
> - **Avoid *"turn on all switches"*** when `Restart Router` is exposed as a `SWITCH` (and note `rebootPin` configured in the app is still enforced).
> - **Test Suite note:** Because `willReportState` is `false` (no GCP service-account secret required), live controls work immediately while Google's automated Test Suite skips `NetworkControl`/`Reboot` schema tests and fails `OnlineOffline`.

### Quick Setup

1. Deploy `cloud-bridge/` for free on **Cloudflare Workers** (`npx wrangler deploy`) — see [`cloud-bridge/README.md`](../../cloud-bridge/README.md).
2. On your **dedicated old phone** (e.g., Redmi Note 7 on home Wi-Fi):
   - Open **More → Smart Home**, select **Home Relay Hub (24/7)**, enter your Worker URL, and tap **Create & Start 24/7 Home Hub**.
   - Follow the built-in **Xiaomi / MIUI 24/7 Checklist** (Battery Exempt, MIUI Autostart, MIUI Battery Saver → *No restrictions*, Lock in Recents).
   - Tap **Pairing QR / Code** and share the link to your primary phone.
3. On your **primary phone**:
   - Keep **Controller (Zero BG)** selected, tap **Pair Device**, and paste the pairing link.
   - Verify your old phone is selected as **Active Relay ✓** and tap **Ping Relay**.
4. Link **Google Home** (`Works with Google`) and/or **Amazon Alexa** (`Smart Home Skill`) from the Smart Home screen.

## On-Device Google Assistant Shortcuts

Router Control also registers optional on-device Android App Shortcuts (`shortcuts.xml`) for quick voice actions directly on your phone.

---

## Optional Remote Access (From Work / 4G-5G)

Remote Access is **disabled by default** to preserve 100% offline privacy. If you want to manage your router and Access Points from work:

1. Open **Settings → Remote Access (From Work)**.
2. Choose one of 3 secure methods:
   - **VPN Tunnel (Recommended):** Enter your home **WireGuard** or **Tailscale** router IP (e.g., `100.64.0.1`). End-to-end encrypted with zero open internet ports.
   - **HTTPS DDNS:** Enter your encrypted DDNS URL on a custom port (e.g., `https://myhome.duckdns.org:8443`). Plain HTTP and port 80 are strictly warned against.
   - **Home Hub Relay:** Point to your dedicated always-on Android phone at home.
3. **Auto Local ↔ Remote Switching:** Router Control automatically uses your local LAN IP (`192.168.1.1` / `192.168.100.1`) when connected to home Wi-Fi, and switches to your remote endpoint when away on 4G/5G or office Wi-Fi.
