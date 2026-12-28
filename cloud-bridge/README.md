# Router Control — Cloud-to-Cloud Smart Home Bridge (Google Home & Amazon Alexa)

A production-ready **Cloudflare Worker + Durable Objects** bridge that connects **Google Home** (`action.devices.types.ROUTER`) and **Amazon Alexa** (`Smart Home Skill v3`) to your home router via a dedicated **Home Relay Hub** (such as an old Android phone like a **Redmi Note 7** left at home on Wi-Fi) — with **zero background services on your primary phone**, **zero open router ports** (CGNAT-safe outbound WSS), and **zero router passwords ever leaving your local network**.

## Architecture

```text
Google Home (ROUTER + NetworkControl + Reboot + App Flip)
Amazon Alexa (Smart Home v3 + ToggleController + App-to-App)
                     ↕ HTTPS + OAuth 2.0
     Cloudflare Worker + Durable Object (HomeRelayHubDO)
                     ↕ Outbound WSS (no port forwarding)
   Dedicated Home Relay Hub (e.g. Old Redmi Note 7 — 24/7)
                     ↕ LAN Only (Keystore-encrypted router credentials)
   WE Huawei HG8145V5 / ZTE / TP-Link / OpenWrt / MikroTik
```

## 1. Deploy Free on Cloudflare Workers

> **Privacy Note:** This repository contains **zero** personal Cloudflare account IDs, Worker URLs, Google Home project IDs, or OAuth secrets. Every user deploys their own Worker and enters their own credentials in the Google Home / Alexa consoles.

```bash
cd cloud-bridge
npx wrangler login
npx wrangler deploy
```

*(On Windows PowerShell where `npx.ps1` is blocked by execution policy, use `npx.cmd wrangler login` and `npx.cmd wrangler deploy` instead.)*

Note your deployed Worker URL, e.g.:
`https://router-control-cloud-bridge.<your-subdomain>.workers.dev`

Optionally restrict `ALLOWED_OAUTH_CLIENTS`, set `PUBLIC_BASE_URL`, and — **after creating your own home** — set `ALLOW_HOME_CREATION = "false"` under `wrangler.toml` `[vars]` (or in the Cloudflare Dashboard under **Settings → Variables and secrets**) so no one else can create new homes on your private Worker while your existing home keeps working normally.

*(If updating an already-deployed Worker via the Cloudflare Dashboard **Edit code** screen, paste `cloud-bridge/src/worker.js` into `worker.js` and keep the `HOME_HUB` → `HomeRelayHubDO` Durable Object binding and `export class HomeRelayHubDO` intact.)*

## 2. Set Up Your Dedicated Old Phone (e.g. Redmi Note 7) as the 24/7 Relay Hub

1. Install **Router Control** on the old phone connected to your home Wi-Fi and configure your router credentials in **Settings**.
2. Open **More → Smart Home**:
   - Select **Home Relay Hub (24/7)**.
   - Tap **Create Home**, paste your Cloudflare Worker URL, and tap **Create & Start 24/7 Home Hub**.
   - On Xiaomi / Redmi (MIUI), tap the built-in checklist buttons:
     1. **Battery Exempt** (Ignore Battery Optimizations)
     2. **MIUI Autostart** → Enable for Router Control
     3. **MIUI Battery Saver** → **No restrictions**
     4. Lock Router Control in Recent Apps 🔒
3. Tap **Pairing QR / Code** and share/copy the pairing link to your primary phone.

## 3. Pair Your Primary Phone as Controller (Zero Background Activity)

1. On your primary phone, open **More → Smart Home**.
2. Keep the default role **Controller (Primary phone • Zero BG)** — it runs **zero** background services and **zero** WebSockets.
3. Tap **Pair Device**, paste the pairing link from the old phone, and confirm.
4. Under **Home Devices & Active Relay**, verify your old phone (e.g. `Redmi Note 7`) is marked **Active Relay ✓** and tap **Ping Relay** to test end-to-end reachability.

## 4. Link Google Home (`Works with Google` + App Flip)

1. Open **Google Home Developer Console** → Create your own Project → **Cloud-to-cloud**:
   - **Integration name:** `Router Control` (or your preferred name)
   - **Device type:** `Router`
   - **App icon:** Transparent PNG (`144 × 144px`)
   - **OAuth Client ID:** Enter your own client ID (default helper value in the app is `router-control-google`)
   - **Client secret:** Generate a strong secret using the **Generate** button in the app (never commit it)
   - **Fulfillment URL:** `https://<your-worker>.workers.dev/google/fulfillment`
   - **Authorization URL:** `https://<your-worker>.workers.dev/oauth/authorize`
   - **Token URL:** `https://<your-worker>.workers.dev/oauth/token`
   - *(Optional Android App Flip)*:
     - **Application ID:** `com.routercontrol.app`
     - **Authorization Intent:** `com.routercontrol.app.ACTION_GOOGLE_APP_FLIP`
2. Open **Google Home App** → **Devices → + Add → Works with Google → `[test] Router Control`**.
3. Sign in with your **Home ID** and **Pairing Code** from the Router Control app.
4. Your router exposes **honest capabilities** supported by your active router driver:
   - **`Home Router` (`main-router`, `action.devices.types.ROUTER`):** Voice-first `NetworkControl` (Guest Wi-Fi, Family Shield, Speed Test) and `Reboot` (with voice `ackNeeded` confirmation when enabled).
   - **`Guest Wi-Fi` (`guest-wifi`, `action.devices.types.SWITCH`):** Added automatically when `canManageGuestWifi` is `true` — gives a **visible ON/OFF toggle tile** directly in the Google Home app.
   - **`Restart Router` (`router-reboot`, `action.devices.types.SWITCH`):** Added automatically when `canReboot` is `true` — gives a **visible momentary button tile** in the Google Home app. Tapping it ON triggers `REBOOT` immediately (still enforcing `rebootPin` if set in the app) and resets back to `OFF`.

> **Important Google Home Tips & Troubleshooting:**
> - **No company / legal entity needed for personal use:** Leave **Company profile** incomplete while using your integration in `DRAFT` (`[test] Router Control`). Google only requires it for public Certification/Launch.
> - **Why did `Home Router` look empty?** Google Home's mobile UI renders **no touch buttons** for `ROUTER` with only `NetworkControl`/`Reboot` (those are voice-only traits). The virtual **`Guest Wi-Fi`** and **`Restart Router`** `SWITCH` tiles solve this with real clickable tiles.
> - **Safety warning:** Avoid saying *"Hey Google, turn on all switches"* while `Restart Router` is exposed as a `SWITCH`, so you don't accidentally reboot your router.
> - **After updating `worker.js`:** Say **"Hey Google, sync my devices"** (or unlink & relink `[test] Router Control`) so new tiles appear in the app.
> - **Test Suite notes:**
>   - **`Unlinked Action`:** Link `[test] Router Control` inside the Google Home app first (signed into the same Google account).
>   - **`willReportState is set to false` / `OnlineOffline` failing:** The Worker currently uses `willReportState: false` so it requires **zero Google Cloud service-account secrets**. Live app toggles and voice commands work immediately, while the automated Certification Test Suite skips `NetworkControl`/`Reboot` schema tests and fails `OnlineOffline` until HomeGraph **Report State** is configured with your own GCP service-account secret.

## 5. Link Amazon Alexa (`Smart Home Skill v3`)

1. Open **Alexa Developer Console** → Create Skill → **Smart Home** (v3).
2. Configure **Account Linking** (Auth Code Grant):
   - **Web Authorization URI:** `https://<your-worker>.workers.dev/oauth/authorize`
   - **Access Token URI:** `https://<your-worker>.workers.dev/oauth/token`
3. Forward Alexa Smart Home Lambda directives to `POST https://<your-worker>.workers.dev/alexa/fulfillment`.
4. Enable the skill in the Alexa app and say **"Alexa, discover devices"**.

## Run Automated Worker Tests

```bash
node --test cloud-bridge/test/worker.test.mjs
```
