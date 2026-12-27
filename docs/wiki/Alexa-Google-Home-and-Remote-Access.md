# Alexa, Google Home & Optional Remote Access

## 100% Offline Amazon Alexa Local Smart Bridge
Router Control includes a built-in **Local Smart Home Bridge** (SSDP/UPnP + Philips Hue v1 local JSON API) running entirely inside your home LAN — **no cloud account or external server required**:

1. Open **Home → Alexa/GHome** and toggle **Alexa Local Smart Bridge (Offline LAN)** ON.
2. Say to your Amazon Echo: **"Alexa, discover devices."**
3. Alexa automatically discovers local virtual switches for:
   - `Router Restart`
   - `Home Wi-Fi`
   - `Guest Wi-Fi`
   - `Game Mode`, `Streaming Mode`, `Downloading Mode`, `Browsing Mode`
   - `Family Shield` (Adult Content Blocker)
   - Every configured Access Point: `Restart <AP Name>` and `<AP Name> Wi-Fi`

## Google Assistant & Google Home App Actions
Router Control registers native Android App Actions (`shortcuts.xml`) for voice commands and Google Assistant Routines directly on your phone (e.g., *"Hey Google, restart router in Router Control"*, *"Hey Google, open Game Mode in Router Control"*).

---

## Optional Remote Access (From Work / 4G-5G)
Remote Access is **disabled by default** to preserve 100% offline privacy. If you want to manage your router and Access Points from work:

1. Open **Settings → Remote Access (From Work)**.
2. Choose one of 3 secure methods:
   - **VPN Tunnel (Recommended):** Enter your home **WireGuard** or **Tailscale** router IP (e.g., `100.64.0.1`). End-to-end encrypted with zero open internet ports.
   - **HTTPS DDNS:** Enter your encrypted DDNS URL on a custom port (e.g., `https://myhome.duckdns.org:8443`). Plain HTTP and port 80 are strictly warned against.
   - **Home Hub Relay:** Point to a dedicated always-on Android phone at home running as a secure relay over Tailscale/Cloudflare Tunnel.
3. **Auto Local ↔ Remote Switching:** Router Control automatically uses your local LAN IP (`192.168.1.1`) when connected to home Wi-Fi, and switches to your remote endpoint when away on 4G/5G or office Wi-Fi.
