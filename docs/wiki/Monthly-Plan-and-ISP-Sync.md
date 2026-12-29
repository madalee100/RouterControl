# Monthly Plan & Live ISP Account Sync (WE Egypt)

Router Control's **Monthly Plan** card tracks your home broadband usage, forecasts remaining days, calculates your safe daily budget (`GB/day`), and alerts you at **75%** and **90%** usage.

Starting in **`v1.9.1`**, you can connect your **WE (Telecom Egypt / `my.te.eg`)** home internet account directly to read your **exact real-time quota**, active add-on bundles, renewal date, and account balance — while keeping offline **Router WAN counter tracking** and **manual baseline calibration** as seamless fallbacks.

> **Live-Verified (`v1.9.1`):** Confirmed working end-to-end on a real **WE (Telecom Egypt)** home internet account — direct HTTPS authentication (`captcha.te.eg` + `api-my.te.eg`), human-entered CAPTCHA flow, live multi-bundle quota sync, renewal date calculation, and Keystore-encrypted local session reuse.

---

## Quota Tracking Sources

| Source | Label in App | How It Works |
| :--- | :--- | :--- |
| **`ISP_ACCOUNT`** | `WE Account (Live)` / `حساب WE (مباشر)` | Reads your exact remaining/used/total GB, active add-on bundles, exact renewal date, plan name, and balance directly from WE (`my.te.eg` / `api-my.te.eg`). |
| **`ROUTER_WAN`** | `Auto-tracked from router WAN` | Accumulates `rxBytes + txBytes` deltas directly from your local router's WAN interface (handles counter resets across router reboots). |
| **`ROUTER_PLUS_BASELINE`** | `Baseline + router live tracking` | Starts from a manual GB baseline and adds router WAN deltas forward. |
| **`MANUAL`** | `Manual baseline` | Offline manual package cap, renewal day, and used GB entry. |

> **Smart Protection:** When your WE account is linked (`ISP_ACCOUNT`), passive background router polling updates only its internal WAN watermark and **never overwrites** your authoritative WE quota reading. You can still explicitly tap **Sync Router** at any time to switch back to router WAN counters.

---

## Connecting Your WE (`my.te.eg`) Account

1. Open the **More** tab in Router Control and tap **Connect WE Account** on the Monthly Plan card (or open **Edit Plan → WE Account Sync**).
2. Enter your **Egyptian landline number with governorate code** (9–10 digits, e.g. `0223456789` or `034567890` — Arabic-Indic digits `٠١٢٣٤٥٦٧٨٩` and `+20` prefixes are automatically normalized).
3. Enter your **`my.te.eg` password**.
4. Choose whether to **Remember credentials locally** (encrypted on-device with Android Keystore for faster re-sync when WE's session expires).
5. Tap **Connect & Sync**:
   - If WE requests human verification (`requireInteraction = true`), Router Control displays WE's official CAPTCHA image right inside the sheet. Type the characters shown (or tap **New Image** for a clearer code) and tap **Verify & Sync**.
   - If WE allows instant login (`requireInteraction = false`), your quota syncs immediately.

### What Gets Synced From WE
- **Plan Name & Masked Number:** e.g. `WE Space Super 250GB` and `02****6789`.
- **Multi-Bundle Totals:** Automatically sums your primary quota plus any active extra add-on quota bundles (converting `GB`/`MB`/`KB`/`Bytes`/`TB` and ignoring non-data voice/SMS units) and displays an **Active Bundles** breakdown whenever multiple bundles are active.
- **Exact Renewal Date & Safe Daily Budget:** Derives the exact renewal date and days remaining from WE's expiry timestamp and calculates your safe daily budget (`remaining GB ÷ days left`).
- **Account Balance (Optional):** Displays your current WE account balance (`EGP`) as a pill on the Monthly Plan card.
- **Threshold Alerts & Timeline:** Fires 75% / 90% usage notifications and logs each sync to your local Security & Activity Timeline.

---

## Privacy, Security & Lockout Safeguards

- **100% Direct-to-ISP HTTPS:** Router Control connects **directly from your phone** to `https://my.te.eg`, `https://api-my.te.eg`, and `https://captcha.te.eg`. Strictly HTTPS-only (`cleartextTrafficPermitted="false"` for `te.eg` in `network_security_config.xml`). Your WE credentials and session tokens **never** pass through the Cloud Bridge or any third-party server.
- **Hardware-Backed Encryption:** Session cookies, `csrftoken`, subscriber/account IDs, and optional remembered credentials are encrypted at rest with **Android Keystore (`AES-256-GCM`)**.
- **Human-Entered CAPTCHA Only:** Router Control never bypasses or auto-solves CAPTCHAs; you always complete WE's verification directly in the app.
- **Anti-Lockout Protection:** WE temporarily locks sign-in for ~1 hour after repeated failed login attempts. Router Control reuses your encrypted session on **Sync WE** and never runs blind background login retry loops. If a session expires, it performs at most one clean re-auth attempt (or prompts you to sign in again).
- **1-Tap Disconnect:** Open **WE Account Sync → Disconnect WE Account** at any time to wipe the encrypted session and cookies from your device immediately while keeping your last synced GB total as a local baseline.

---

## Troubleshooting

- **WE says "Incorrect landline or password":** Verify you can log in at [my.te.eg](https://my.te.eg) using your landline number with governorate code (`02...`, `03...`, etc.).
- **"WE temporarily paused login attempts":** Too many incorrect logins or CAPTCHA attempts triggered WE's ~1-hour cooldown. Wait ~60 minutes and try again.
- **Session expired pill (`Sign in again`):** Tap **Sync WE** (or the status pill) to refresh your session and solve WE's CAPTCHA if prompted.
- **Notice:** Router Control is an independent, unofficial open-source app (GNU GPLv3) and is not affiliated with or endorsed by Telecom Egypt (WE).
