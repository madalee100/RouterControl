# Smart Modes, Adult Content Blocker & Timed Guest Wi-Fi

## 4 Smart Network Modes
Switch modes instantly from the **Home Dashboard**, **Quick Settings Tiles**, or by voice via **Alexa / Google Home**:

- **Game Mode:** Auto-detects gaming consoles (**PlayStation 5/4, Xbox Series/One, Nintendo Switch, Steam Deck**) using offline OUI/hostname matching, applies gaming QoS / Ping Guard, warns if connected on 2.4 GHz, and monitors live Ping/Jitter/Packet Loss.
- **Streaming Mode:** Auto-detects Smart TVs and streaming boxes (**Samsung/LG/Sony TV, Apple TV, Chromecast, Fire TV, Nvidia Shield**) to maintain steady 4K/IPTV bandwidth without buffering.
- **Downloading Mode:** Prioritizes max throughput for heavy downloads and **automatically exits** back to Normal Mode once bandwidth drops below 2 Mbps (download complete).
- **Browsing Mode:** Fair-share balanced bandwidth for smooth Zoom/Teams/Meet video calls and fast web browsing.

---

## 1-Tap Adult Content Blocker (Family Shield)
Enable **Family Shield** directly from the **Home Dashboard** quick actions bar (right next to **Pause**) to protect every device on your Wi-Fi without installing anything on individual phones or TVs. The button lights up dynamically using your active theme color when enabled.

Family Shield uses **Cloudflare Family** as its single built-in DNS provider — no configuration or provider picker required:

| Provider | Primary / Secondary DNS | Features |
| :--- | :--- | :--- |
| **Cloudflare Family** *(Built-in)* | `1.1.1.3` / `1.0.0.3` | Fast global Adult Content + Malware blocking with SafeSearch |

Turning the switch **OFF** restores standard fast DNS (`1.1.1.1` / `1.0.0.1`) immediately.

---

## Timed Guest Wi-Fi & Instant QR Code
1. Tap **Guest Wi-Fi** on the Dashboard (or the **Guest Wi-Fi** Quick Settings Tile).
2. Set your Guest SSID, password, **Auto-Off Timer** (`30m`, `1h`, `2h`, `4h`), and keep **Client Isolation** enabled so guests cannot see your private devices.
3. Tap **Start Guest Wi-Fi** — an instant **QR Code** appears for guests to scan and join.
4. When 5 minutes remain, you receive a notification with a one-tap **`Extend +30m`** button, or it shuts off automatically when the timer expires.
