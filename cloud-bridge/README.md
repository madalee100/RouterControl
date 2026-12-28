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

```bash
cd cloud-bridge
npx wrangler login
npx wrangler deploy
```

Note your deployed Worker URL, e.g.:
`https://router-control-cloud-bridge.<your-subdomain>.workers.dev`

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

1. Open **Google Home Developer Console** → Create Project → **Cloud-to-cloud**:
   - **Fulfillment URL:** `https://<your-worker>.workers.dev/google/fulfillment`
   - **Authorization URL:** `https://<your-worker>.workers.dev/oauth/authorize`
   - **Token URL:** `https://<your-worker>.workers.dev/oauth/token`
   - *(Optional Android App Flip)*:
     - **Application ID:** `com.routercontrol.app`
     - **Authorization Intent:** `com.routercontrol.app.ACTION_GOOGLE_APP_FLIP`
2. Open **Google Home App** → **Devices → + Add → Works with Google → `[test] Router Control`**.
3. Your router appears as a native **Router** device (`action.devices.types.ROUTER`) exposing only the real capabilities supported by your router (e.g. Reboot with voice confirmation, Guest Wi-Fi, Family Shield, Speed Test).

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
